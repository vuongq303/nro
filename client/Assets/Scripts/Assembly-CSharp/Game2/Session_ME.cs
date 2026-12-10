using System;
using System.Collections.Generic;
using Stopwatch = System.Diagnostics.Stopwatch;
using System.IO;
using System.Net.Sockets;
using System.Text;
using System.Threading;
using UnityEngine;

namespace Game2
{
	public class Session_ME : ISession
	{
		private class Sender
		{
			private readonly Queue<Message> pending = new Queue<Message>();

			public void AddMessage(Message message)
			{
				lock (pending)
				{
					pending.Enqueue(message);
					Monitor.Pulse(pending);
				}
			}

			public void Clear()
			{
				lock (pending)
				{
					pending.Clear();
				}
			}

			public void Wake()
			{
				lock (pending)
				{
					Monitor.PulseAll(pending);
				}
			}

			public void Run(BinaryWriter writer)
			{
				try
				{
					while (true)
					{
						Message message;
						lock (pending)
						{
							while (Thread.CurrentThread == sendThread && (!getKeyComplete || pending.Count == 0))
							{
								Monitor.Wait(pending);
							}
							if (Thread.CurrentThread != sendThread)
							{
								return;
							}
							message = pending.Dequeue();
						}

						byte[] frame;
						lock (networkLock)
						{
							if (Thread.CurrentThread != sendThread)
							{
								return;
							}
							frame = encodeMessage(message);
						}
						writer.Write(frame);
						writer.Flush();
					}
				}
				catch (Exception exception)
				{
					lock (networkLock)
					{
						if (Thread.CurrentThread == sendThread)
						{
							Debug.LogWarning(exception.Message);
							activeConnection.Dispose();
						}
					}
				}
			}
		}

		private class MessageCollector
		{
			private readonly BinaryReader reader;
			private sbyte[] receiveKey;
			private int receiveKeyIndex;

			public MessageCollector(BinaryReader reader)
			{
				this.reader = reader;
			}

			public void run()
			{
				while (Thread.CurrentThread == collectorThread)
				{
					Message message = readMessage();
					if (message == null || Thread.CurrentThread != collectorThread)
					{
						break;
					}
					try
					{
						if (message.command == -27)
						{
							getKey(message);
						}
						else
						{
							onRecieveMsg(message);
						}
					}
					catch (Exception)
					{
						Cout.println("LOI NHAN  MESS THU 1");
					}
				}
				lock (networkLock)
				{
					if (Thread.CurrentThread != collectorThread)
					{
						return;
					}
					bool wasConnected = currentTimeMillis() - timeConnected > 500;
					cleanNetwork();
					if (wasConnected)
					{
						messageHandler?.onDisconnected(isMainSession);
					}
					else
					{
						messageHandler?.onConnectionFail(isMainSession);
					}
				}
			}

			private void getKey(Message message)
			{
				var packet = message.reader();
				int length = packet.readSByte();
				if (length <= 0)
				{
					throw new IOException("Invalid game session key.");
				}
				var decoded = new sbyte[length];
				for (int i = 0; i < decoded.Length; i++)
				{
					decoded[i] = packet.readSByte();
					if (i > 0)
					{
						decoded[i] ^= decoded[i - 1];
					}
				}

				lock (networkLock)
				{
					if (Thread.CurrentThread != collectorThread)
					{
						return;
					}
					receiveKey = decoded;
					receiveKeyIndex = 0;
					key = decoded;
					curW = 0;
					getKeyComplete = true;
					sender.Wake();
					try
					{
						GameMidlet.IP2 = packet.readUTF();
						GameMidlet.PORT2 = packet.readInt();
						GameMidlet.isConnect2 = packet.readByte() != 0;
						if (isMainSession && GameMidlet.isConnect2)
						{
							GameCanvas.connect2();
						}
					}
					catch (Exception)
					{
						// The game server can omit the secondary connection from the handshake.
					}
				}
			}

			private sbyte readKey(sbyte value)
			{
				sbyte result = (sbyte)(receiveKey[receiveKeyIndex] ^ value);
				if (++receiveKeyIndex == receiveKey.Length)
				{
					receiveKeyIndex = 0;
				}
				return result;
			}

			private Message readMessage2(sbyte cmd)
			{
				int num = readKey(reader.ReadSByte()) + 128;
				int num2 = readKey(reader.ReadSByte()) + 128;
				int num3 = ((readKey(reader.ReadSByte()) + 128) * 256 + num2) * 256 + num;
				sbyte[] array = new sbyte[num3];
				Buffer.BlockCopy(reader.ReadBytes(num3), 0, array, 0, num3);
				recvByteCount += 5 + num3;
				if (receiveKey != null)
				{
					for (int i = 0; i < array.Length; i++)
					{
						array[i] = readKey(array[i]);
					}
				}
				return new Message(cmd, array);
			}

			private Message readMessage()
			{
				try
				{
					sbyte b = reader.ReadSByte();
					if (receiveKey != null)
					{
						b = readKey(b);
					}
					if (b == -32 || b == -66 || b == 11 || b == -67 || b == -74 || b == -87 || b == 66 || b == 12 )
					{
						return readMessage2(b);
					}
					int num;
					if (receiveKey != null)
					{
						sbyte b2 = reader.ReadSByte();
						sbyte b3 = reader.ReadSByte();
						num = ((readKey(b2) & 0xFF) << 8) | (readKey(b3) & 0xFF);
					}
					else
					{
						sbyte num2 = reader.ReadSByte();
						sbyte b4 = reader.ReadSByte();
						num = (num2 & 0xFF00) | (b4 & 0xFF);
					}
					sbyte[] array = new sbyte[num];
					Buffer.BlockCopy(reader.ReadBytes(num), 0, array, 0, num);
					recvByteCount += 5 + num;
					if (receiveKey != null)
					{
						for (int i = 0; i < array.Length; i++)
						{
							array[i] = readKey(array[i]);
						}
					}
					return new Message(b, array);
				}
				catch (Exception ex)
				{
					Debug.Log(ex.StackTrace);
				}
				return null;
			}
		}

		protected static Session_ME instance = new Session_ME();

		private static readonly object networkLock = new object();
		private static IDisposable activeConnection;

		public static IMessageHandler messageHandler;
		public static bool isMainSession = true;
		public static volatile bool connected;
		public static volatile bool connecting;

		private static readonly Sender sender = new Sender();
		private static Thread initThread;
		private static volatile Thread collectorThread;
		private static volatile Thread sendThread;

		public static int sendByteCount;

		public static int recvByteCount;

		private static volatile bool getKeyComplete;

		public static sbyte[] key = null;

		private static int curW;

		private static int timeConnected;

		public static string strRecvByteCount
		{
			get
			{
				int bytes = recvByteCount + sendByteCount;
				return bytes / 1024 + "." + bytes % 1024 / 102 + "Kb";
			}
		}

		public static bool isCancel;

		private long timeWaitConnect;

		public static int count;

		private const int maxPendingMessages = 512;
		private static readonly Queue<Message> received = new Queue<Message>();

		public void clearSendingMessage()
		{
			sender.Clear();
		}

		public static Session_ME gI()
		{
			if (instance == null)
			{
				instance = new Session_ME();
			}
			return instance;
		}

		public bool isConnected()
		{
			return connected && !connecting;
		}

		public void setHandler(IMessageHandler msgHandler)
		{
			messageHandler = msgHandler;
		}

		public void connect(string address, int port)
		{
			lock (networkLock)
			{
				if (connected || connecting || mSystem.currentTimeMillis() < timeWaitConnect)
				{
					return;
				}
				received.Clear();
				timeWaitConnect = mSystem.currentTimeMillis() + 50;
				if (isMainSession)
				{
					ServerListScreen.testConnect = -1;
				}
				isCancel = false;
				connecting = true;
				connected = true;
				initThread = new Thread(() => NetworkInit(address, port)) { IsBackground = true };
				initThread.Start();
			}
		}

		private void NetworkInit(string address, int port)
		{
			try
			{
				bool useTunnel = Uri.TryCreate(address, UriKind.Absolute, out Uri endpoint) && endpoint.Scheme == "wss";
				IDisposable connection;
				lock (networkLock)
				{
					if (Thread.CurrentThread != initThread)
					{
						return;
					}
					connection = useTunnel ? (IDisposable)new GameWebSocketStream() : new TcpClient { NoDelay = true };
					activeConnection = connection;
				}

				Stream stream;
				if (connection is GameWebSocketStream tunnel)
				{
					tunnel.Connect(endpoint);
					stream = tunnel;
				}
				else
				{
					var client = (TcpClient)connection;
					client.Connect(address, port);
					stream = client.GetStream();
				}

				var reader = new BinaryReader(stream, Encoding.UTF8, leaveOpen: true);
				var writer = new BinaryWriter(stream, Encoding.UTF8, leaveOpen: true);
				writer.Write((sbyte)-27);
				writer.Write((ushort)0);
				writer.Flush();
				sendByteCount += 5;
				lock (networkLock)
				{
					if (Thread.CurrentThread != initThread)
					{
						return;
					}
					timeConnected = currentTimeMillis();
					connecting = false;
					sendThread = new Thread(() => sender.Run(writer)) { IsBackground = true };
					collectorThread = new Thread(new MessageCollector(reader).run) { IsBackground = true };
					sendThread.Start();
					collectorThread.Start();
					messageHandler?.onConnectOK(isMainSession);
				}
			}
			catch (Exception exception)
			{
				lock (networkLock)
				{
					if (Thread.CurrentThread == initThread)
					{
						Debug.LogWarning(exception.Message);
						cleanNetwork();
						messageHandler?.onConnectionFail(isMainSession);
					}
				}
			}
		}

		public void sendMessage(Message message)
		{
			count++;
			sender.AddMessage(message);
		}

		private static byte[] encodeMessage(Message message)
		{
			sbyte[] data = message.getData();
			int length = data?.Length ?? 0;
			var frame = new byte[length + 3];
			frame[0] = writeKey(message.command);
			frame[1] = writeKey((sbyte)(length >> 8));
			frame[2] = writeKey((sbyte)length);
			for (int i = 0; i < length; i++)
			{
				frame[i + 3] = writeKey(data[i]);
			}
			sendByteCount += 5 + length;
			return frame;
		}

		private static byte writeKey(sbyte value)
		{
			byte result = (byte)(key[curW] ^ value);
			curW = (curW + 1) % key.Length;
			return result;
		}

		private static void onRecieveMsg(Message message)
		{
			lock (networkLock)
			{
				while (Thread.CurrentThread == collectorThread && received.Count >= maxPendingMessages)
				{
					Monitor.Wait(networkLock);
				}
				if (Thread.CurrentThread == collectorThread)
				{
					received.Enqueue(message);
				}
			}
		}

		public static void update()
		{
			long deadline = Stopwatch.GetTimestamp() + Stopwatch.Frequency * 3 / 1000;
			while (!Controller.isStopReadMessage)
			{
				Message message;
				lock (networkLock)
				{
					if (received.Count == 0)
					{
						return;
					}
					message = received.Dequeue();
					if (received.Count == maxPendingMessages - 1)
					{
						Monitor.PulseAll(networkLock);
					}
				}

				messageHandler?.onMessage(message);
				if (Stopwatch.GetTimestamp() >= deadline)
				{
					return;
				}
			}
		}

		public void close()
		{
			lock (networkLock)
			{
				cleanNetwork();
			}
		}

		private static void cleanNetwork()
		{
			connected = false;
			connecting = false;
			getKeyComplete = false;
			key = null;
			curW = 0;
			initThread = null;
			collectorThread = null;
			sendThread = null;
			sender.Wake();
			Monitor.PulseAll(networkLock);
			IDisposable connection = activeConnection;
			activeConnection = null;
			connection?.Dispose();
			if (isMainSession)
			{
				ServerListScreen.testConnect = 0;
			}
		}

		public static int currentTimeMillis()
		{
			return Environment.TickCount;
		}

		public bool isCompareIPConnect()
		{
			return true;
		}
	}
}
