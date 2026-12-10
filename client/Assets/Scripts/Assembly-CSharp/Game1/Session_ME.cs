using System;
using System.Collections.Generic;
using System.IO;
using System.Net.Sockets;
using System.Text;
using System.Threading;
using UnityEngine;

namespace Game1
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
				}
			}

			public void Clear()
			{
				lock (pending)
				{
					pending.Clear();
				}
			}

			public void Run(BinaryWriter writer)
			{
				try
				{
					while (Thread.CurrentThread == sendThread)
					{
						Message message = null;
						lock (pending)
						{
							if (getKeyComplete && pending.Count > 0 && Thread.CurrentThread == sendThread)
							{
								message = pending.Dequeue();
							}
						}
						if (message != null)
						{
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
						else
						{
							Thread.Sleep(5);
						}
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
					Thread.Sleep(5);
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
				receiveKeyIndex = (receiveKeyIndex + 1) % receiveKey.Length;
				return result;
			}

			private Message readMessage2(sbyte cmd)
			{
				int num = readKey(reader.ReadSByte()) + 128;
				int num2 = readKey(reader.ReadSByte()) + 128;
				int num3 = ((readKey(reader.ReadSByte()) + 128) * 256 + num2) * 256 + num;
				if (cmd == -28)
				{
					Debug.Log("data - length" + num3);
				}
				sbyte[] array = new sbyte[num3];
				Buffer.BlockCopy(reader.ReadBytes(num3), 0, array, 0, num3);
				recvByteCount += 5 + num3;
				int num4 = recvByteCount + sendByteCount;
				strRecvByteCount = num4 / 1024 + "." + num4 % 1024 / 102 + "Kb";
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
					int num3 = recvByteCount + sendByteCount;
					strRecvByteCount = num3 / 1024 + "." + num3 % 1024 / 102 + "Kb";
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

		public static string strRecvByteCount = string.Empty;

		public static bool isCancel;

		private long timeWaitConnect;

		public static int count;

		public static MyVector recieveMsg = new MyVector();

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
					connection = useTunnel ? (IDisposable)new GameWebSocketStream() : new TcpClient();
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
			Res.outz("SEND MSG: " + message.command);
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

		public static void onRecieveMsg(Message msg)
		{
			if (Thread.CurrentThread.Name == Main.mainThreadName)
			{
				messageHandler.onMessage(msg);
			}
			else
			{
				recieveMsg.addElement(msg);
			}
		}

		public static void update()
		{
			while (recieveMsg.size() > 0)
			{
				Message message = (Message)recieveMsg.elementAt(0);
				if (!Controller.isStopReadMessage)
				{
					if (message == null)
					{
						recieveMsg.removeElementAt(0);
						break;
					}
					messageHandler.onMessage(message);
					recieveMsg.removeElementAt(0);
					continue;
				}
				break;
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
