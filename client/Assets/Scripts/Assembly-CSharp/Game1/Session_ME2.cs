namespace Game1
{
	public class Session_ME2 : ISession
	{
		private static readonly Session_ME2 instance = new Session_ME2();
		private static readonly GameConnection connection = new GameConnection();

		public static bool isMainSession;

		public static bool connecting => connection.IsConnecting;

		public static Session_ME2 gI() => instance;

		public bool isConnected() => connection.IsReady;

		public void setHandler(IMessageHandler handler) => connection.SetHandler(handler);

		public void connect(string address, int port) => connection.Connect(address, port, isMainSession);

		public void sendMessage(Message message) => connection.Send(message);

		public void clearSendingMessage() => connection.ClearSending();

		public void close() => connection.Close();

		public static void update() => connection.Update();
	}
}
