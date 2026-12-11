using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Net.Sockets;
using System.Text;
using System.Threading;

namespace Game1
{
	public class Session_ME : ISession
	{
		private static readonly Session_ME instance = new Session_ME();
		private static readonly GameConnection connection = new GameConnection();

		public static bool isMainSession = true;

		public static bool connected => connection.IsActive;
		public static bool connecting => connection.IsConnecting;

		public static Session_ME gI() => instance;

		public bool isConnected() => connection.IsReady;

		public void setHandler(IMessageHandler handler) => connection.SetHandler(handler);

		public void connect(string address, int port) => connection.Connect(address, port, isMainSession);

		public void sendMessage(Message message) => connection.Send(message);

		public void clearSendingMessage() => connection.ClearSending();

		public void close() => connection.Close();

		public static void update() => connection.Update();

		public bool isCompareIPConnect() => true;
	}

	// Each open connection owns its queues and cipher state. A worker from a closed socket
	// can only finish its own connection, never the newly opened one.
	internal sealed class GameConnection
	{
		private const int SetupTimeoutMs = 12000;
		private const int WriteTimeoutMs = 12000;
		private const int QueueMessageLimit = 512;
		private const int ReceiveByteLimit = 20 * 1024 * 1024;
		private const int SendByteLimit = 2 * 1024 * 1024;
		private const int FrameCost = 4;
		private const int ClientFrameHeaderSize = 3;
		private const int TcpReadBufferSize = 16 * 1024;
		private const int TcpWriteBatchSize = 16 * 1024;
		private const int TcpWriteBatchFrames = 32;
		private const int KeyCommand = -27;

		private readonly object sync = new object();
		private volatile Attempt active;
		private IMessageHandler handler;

		public bool IsActive => active is Attempt current && !current.Ended;
		public bool IsConnecting => active is Attempt current && !current.Ended && !current.Ready;
		public bool IsReady => active is Attempt current && !current.Ended && current.Ready;

		public void SetHandler(IMessageHandler value) => handler = value;

		public void Connect(string address, int port, bool main)
		{
			Attempt attempt;
			lock (sync)
			{
				if (active != null && !active.Ended)
				{
					return;
				}
				attempt = new Attempt(main);
				active = attempt;
				if (main)
				{
					ServerListScreen.testConnect = -1;
				}
				Monitor.PulseAll(sync);
			}
			new Thread(() => Run(attempt, address, port)) { IsBackground = true }.Start();
		}

		public void Send(Message message)
		{
			Attempt attempt;
			lock (sync)
			{
				attempt = active;
				if (attempt == null || attempt.Ended)
				{
					return;
				}
				sbyte[] data = message.getData();
				int length = data?.Length ?? 0;
				if (length > ushort.MaxValue)
				{
					UnityEngine.Debug.LogWarning("The game message is too large to send.");
					return;
				}
				if (attempt.Outgoing.Count < QueueMessageLimit
					&& attempt.OutgoingBytes + length + FrameCost <= SendByteLimit)
				{
					attempt.Outgoing.Enqueue(new OutgoingFrame(message.command, data, length));
					attempt.OutgoingBytes += length + FrameCost;
					Monitor.PulseAll(sync);
					return;
				}
			}
			End(attempt, new IOException("The game connection could not queue more outgoing data."));
		}

		public void ClearSending()
		{
			lock (sync)
			{
				active?.ClearOutgoing();
			}
		}

		public void Close()
		{
			IDisposable transport;
			lock (sync)
			{
				var attempt = active;
				active = null;
				if (attempt == null)
				{
					return;
				}
				attempt.Ended = true;
				attempt.ClearOutgoing();
				attempt.ClearIncoming();
				transport = attempt.Transport;
				attempt.Transport = null;
				if (attempt.Main)
				{
					ServerListScreen.testConnect = 0;
				}
				Monitor.PulseAll(sync);
			}
			DisposeTransport(transport);
		}

		private void Run(Attempt attempt, string address, int port)
		{
			try
			{
				using var timeout = new System.Threading.Timer(_ => End(attempt,
					new IOException("The game connection timed out during setup."), onlyWhileConnecting: true),
					null, SetupTimeoutMs, Timeout.Infinite);
				bool tunneled = Uri.TryCreate(address, UriKind.Absolute, out Uri endpoint) && endpoint.Scheme == "wss";
				IDisposable transport;
				lock (sync)
				{
					if (!IsCurrent(attempt))
					{
						return;
					}
					transport = tunneled ? (IDisposable)new GameWebSocketStream() : new TcpClient();
					attempt.Transport = transport;
				}
				Stream stream;
				if (transport is GameWebSocketStream tunnel)
				{
					tunnel.Connect(endpoint);
					stream = tunnel;
				}
				else
				{
					var tcp = (TcpClient)transport;
					var connect = tcp.ConnectAsync(address, port);
					if (!connect.Wait(SetupTimeoutMs))
					{
						// A DNS lookup can survive disposal of the socket on some runtimes.
						_ = connect.ContinueWith(failed => { _ = failed.Exception; },
							System.Threading.Tasks.TaskContinuationOptions.OnlyOnFaulted);
						throw new IOException("Timed out opening the game connection.");
					}
					// Let the runtime try every resolved address before exposing the socket.
					tcp.NoDelay = true;
					tcp.Client.SetSocketOption(SocketOptionLevel.Socket, SocketOptionName.KeepAlive, true);
					stream = tcp.GetStream();
					stream.WriteTimeout = WriteTimeoutMs;
				}

				// Buffer only the TCP reader. The sender continues to use the original stream.
				Stream inputStream = tunneled ? stream : new BufferedStream(stream, TcpReadBufferSize);
				using var input = new BinaryReader(inputStream, Encoding.UTF8, leaveOpen: true);
				byte[] hello = { unchecked((byte)KeyCommand), 0, 0 };
				stream.Write(hello, 0, hello.Length);
				stream.Flush();
				ReadHandshake(attempt, input);

				lock (sync)
				{
					if (!IsCurrent(attempt))
					{
						return;
					}
					attempt.Ready = true;
					attempt.ConnectNotice = true;
					Monitor.PulseAll(sync);
				}
				timeout.Dispose();
				new Thread(() => SendLoop(attempt, stream, batchTcpWrites: !tunneled)) { IsBackground = true }.Start();
				ReceiveLoop(attempt, input);
			}
			catch (Exception error)
			{
				End(attempt, error);
			}
		}

		private static void ReadHandshake(Attempt attempt, BinaryReader input)
		{
			if (input.ReadSByte() != KeyCommand)
			{
				throw new IOException("The game server did not send its session key.");
			}
			int length = input.ReadByte() << 8 | input.ReadByte();
			byte[] body = input.ReadBytes(length);
			if (body.Length != length || length == 0 || body[0] == 0 || body[0] >= length)
			{
				throw new IOException("The game server sent an incomplete session key.");
			}
			int keyLength = body[0];
			var key = new byte[keyLength];
			key[0] = body[1];
			for (int index = 1; index < keyLength; index++)
			{
				key[index] = (byte)(body[index + 1] ^ key[index - 1]);
			}
			attempt.ReadCipher = new Cipher(key);
			attempt.WriteCipher = new Cipher(key);
			if (length > keyLength + 1)
			{
				try
				{
					var payload = new sbyte[length - keyLength - 1];
					Buffer.BlockCopy(body, keyLength + 1, payload, 0, payload.Length);
					var extra = new Message((sbyte)KeyCommand, payload).reader();
					string address = extra.readUTF();
					int port = extra.readInt();
					if (extra.readByte() != 0 && !string.IsNullOrEmpty(address) && port is > 0 and <= 65535)
					{
						attempt.SecondaryAddress = address;
						attempt.SecondaryPort = port;
					}
				}
				catch (Exception)
				{
					// Older servers can omit the optional secondary endpoint.
				}
			}
		}

		private void SendLoop(Attempt attempt, Stream stream, bool batchTcpWrites)
		{
			try
			{
				var batch = new List<OutgoingFrame>();
				var buffer = new byte[TcpWriteBatchSize];
				var cipher = attempt.WriteCipher;
				while (true)
				{
					int batchBytes = 0;
					lock (sync)
					{
						while (IsCurrent(attempt) && attempt.Outgoing.Count == 0)
						{
							Monitor.Wait(sync);
						}
						if (!IsCurrent(attempt))
						{
							return;
						}
						do
						{
							var pending = attempt.Outgoing.Dequeue();
							attempt.OutgoingBytes -= pending.Length + FrameCost;
							batch.Add(pending);
							batchBytes += pending.Length + ClientFrameHeaderSize;
						}
						while (batchTcpWrites && batch.Count < TcpWriteBatchFrames && attempt.Outgoing.Count > 0
							&& batchBytes + attempt.Outgoing.Peek().Length + ClientFrameHeaderSize <= TcpWriteBatchSize);
					}
					if (batchBytes > buffer.Length)
					{
						Array.Resize(ref buffer, batchBytes);
					}
					int offset = 0;
					foreach (var pending in batch)
					{
						buffer[offset++] = cipher.Apply(unchecked((byte)pending.Command));
						buffer[offset++] = cipher.Apply((byte)(pending.Length >> 8));
						buffer[offset++] = cipher.Apply((byte)pending.Length);
						for (int index = 0; index < pending.Length; index++)
						{
							buffer[offset++] = cipher.Apply(unchecked((byte)pending.Payload[index]));
						}
					}
					batch.Clear();
					stream.Write(buffer, 0, offset);
					stream.Flush();
				}
			}
			catch (Exception error)
			{
				End(attempt, error);
			}
		}

		private void ReceiveLoop(Attempt attempt, BinaryReader input)
		{
			var buffer = new byte[8192];
			var cipher = attempt.ReadCipher;
			while (IsCurrent(attempt))
			{
				sbyte command = unchecked((sbyte)cipher.Apply(input.ReadByte()));
				int length = ReadFrameLength(input, cipher, command);
				lock (sync)
				{
					while (IsCurrent(attempt) && (attempt.Incoming.Count >= QueueMessageLimit
						|| attempt.IncomingBytes + length + FrameCost > ReceiveByteLimit))
					{
						Monitor.Wait(sync);
					}
					if (!IsCurrent(attempt))
					{
						return;
					}
				}
				var data = new sbyte[length];
				int offset = 0;
				while (offset < length)
				{
					int count = input.Read(buffer, 0, System.Math.Min(buffer.Length, length - offset));
					if (count == 0)
					{
						throw new EndOfStreamException("The game connection closed before a frame was complete.");
					}
					for (int index = 0; index < count; index++)
					{
						data[offset + index] = unchecked((sbyte)cipher.Apply(buffer[index]));
					}
					offset += count;
				}
				lock (sync)
				{
					if (!IsCurrent(attempt))
					{
						return;
					}
					attempt.Incoming.Enqueue(new IncomingFrame(new Message(command, data), length));
					attempt.IncomingBytes += length + FrameCost;
				}
			}
		}

		private static int ReadFrameLength(BinaryReader input, Cipher cipher, sbyte command)
		{
			if (!IsExtended(command))
			{
				return cipher.Apply(input.ReadByte()) << 8 | cipher.Apply(input.ReadByte());
			}
			// Extended server frames send three length bytes in least significant byte order.
			int low = (cipher.Apply(input.ReadByte()) + 128) & 255;
			int middle = (cipher.Apply(input.ReadByte()) + 128) & 255;
			int high = (cipher.Apply(input.ReadByte()) + 128) & 255;
			return low | middle << 8 | high << 16;
		}

		private static bool IsExtended(sbyte command)
		{
			return command == -32 || command == -66 || command == 11 || command == -67
				|| command == -74 || command == -87 || command == 66 || command == 12;
		}

		public void Update()
		{
			long deadline = Stopwatch.GetTimestamp() + Stopwatch.Frequency * 3 / 1000;
			do
			{
				Message message = null;
				Attempt attempt;
				bool reportConnected = false;
				bool reportEnded = false;
				lock (sync)
				{
					attempt = active;
					if (attempt == null)
					{
						return;
					}
					if (attempt.ConnectNotice)
					{
						if (LifecycleEventPending())
						{
							return;
						}
						attempt.ConnectNotice = false;
						reportConnected = true;
					}
					else if (attempt.Incoming.Count > 0 && !Controller.isStopReadMessage)
					{
						var next = attempt.Incoming.Dequeue();
						attempt.IncomingBytes -= next.Length + FrameCost;
						message = next.Message;
						Monitor.PulseAll(sync);
					}
					else if (attempt.Ended)
					{
						if (LifecycleEventPending())
						{
							return;
						}
						active = null;
						reportEnded = true;
					}
					else
					{
						return;
					}
				}
				try
				{
					if (reportConnected)
					{
						handler?.onConnectOK(attempt.Main);
						if (attempt.Main && !attempt.Ended)
						{
							GameMidlet.IP2 = attempt.SecondaryAddress;
							GameMidlet.PORT2 = attempt.SecondaryPort;
							GameMidlet.isConnect2 = attempt.SecondaryAddress != null;
							if (GameMidlet.isConnect2)
							{
								GameCanvas.connect2();
							}
						}
						return;
					}
					if (reportEnded)
					{
						if (attempt.Main)
						{
							ServerListScreen.testConnect = 0;
						}
						if (attempt.Ready)
						{
							handler?.onDisconnected(attempt.Main);
						}
						else
						{
							handler?.onConnectionFail(attempt.Main);
						}
						return;
					}
					handler?.onMessage(message);
				}
				catch (Exception error)
				{
					UnityEngine.Debug.LogWarning(error.Message);
				}
			}
			while (Stopwatch.GetTimestamp() < deadline);
		}

		private static bool LifecycleEventPending()
		{
			// The shared Controller has a single isMain field for all three callbacks.
			return Controller.isConnectOK || Controller.isConnectionFail || Controller.isDisconnected;
		}

		private bool IsCurrent(Attempt attempt) => active == attempt && !attempt.Ended;

		private void End(Attempt attempt, Exception error, bool onlyWhileConnecting = false)
		{
			IDisposable transport;
			lock (sync)
			{
				if (!IsCurrent(attempt) || (onlyWhileConnecting && attempt.Ready))
				{
					return;
				}
				attempt.Ended = true;
				attempt.ClearOutgoing();
				if (attempt.ConnectNotice && attempt.Incoming.Count == 0)
				{
					// The attempt failed before the UI observed a successful connection.
					attempt.ConnectNotice = false;
					attempt.Ready = false;
				}
				transport = attempt.Transport;
				attempt.Transport = null;
				Monitor.PulseAll(sync);
			}
			if (!(error is EndOfStreamException))
			{
				UnityEngine.Debug.LogWarning(error.Message);
			}
			DisposeTransport(transport);
		}

		private static void DisposeTransport(IDisposable transport)
		{
			try
			{
				transport?.Dispose();
			}
			catch (Exception error)
			{
				UnityEngine.Debug.LogWarning(error.Message);
			}
		}

		private sealed class Attempt
		{
			public readonly bool Main;
			public readonly Queue<OutgoingFrame> Outgoing = new Queue<OutgoingFrame>();
			public readonly Queue<IncomingFrame> Incoming = new Queue<IncomingFrame>();
			public IDisposable Transport;
			public Cipher ReadCipher;
			public Cipher WriteCipher;
			public volatile bool Ready;
			public volatile bool Ended;
			public bool ConnectNotice;
			public string SecondaryAddress;
			public int SecondaryPort;
			public int OutgoingBytes;
			public int IncomingBytes;

			public Attempt(bool main) => Main = main;

			public void ClearOutgoing()
			{
				Outgoing.Clear();
				OutgoingBytes = 0;
			}

			public void ClearIncoming()
			{
				Incoming.Clear();
				IncomingBytes = 0;
			}
		}

		private sealed class Cipher
		{
			private readonly byte[] key;
			private int index;

			public Cipher(byte[] key) => this.key = key;

			public byte Apply(byte value)
			{
				byte result = (byte)(key[index] ^ value);
				if (++index == key.Length)
				{
					index = 0;
				}
				return result;
			}
		}

		private readonly struct OutgoingFrame
		{
			public readonly sbyte Command;
			public readonly sbyte[] Payload;
			public readonly int Length;

			public OutgoingFrame(sbyte command, sbyte[] payload, int length)
			{
				Command = command;
				Payload = payload;
				Length = length;
			}
		}

		private readonly struct IncomingFrame
		{
			public readonly Message Message;
			public readonly int Length;

			public IncomingFrame(Message message, int length)
			{
				Message = message;
				Length = length;
			}
		}
	}
}
