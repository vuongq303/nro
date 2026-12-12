package nro.models.network;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import nro.models.interfaces.IKeySessionHandler;
import nro.models.interfaces.IMessageHandler;
import nro.models.interfaces.IMessageSendCollect;
import nro.models.interfaces.ISession;
import nro.models.utils.StringUtil;

public class Session implements ISession {

    private static ISession instance;
    private static final AtomicInteger NEXT_ID = new AtomicInteger();

    private final int id = NEXT_ID.getAndIncrement();
    private final Socket socket;
    private final String ip;
    private byte[] KEYS = "NRO".getBytes();
    private volatile boolean sentKey;
    private final AtomicBoolean connected = new AtomicBoolean(true);

    private final Sender sender;
    private final Collector collector;
    private final Thread tSender;
    private final Thread tCollector;

    private IKeySessionHandler keyHandler;

    public static ISession gI() throws Exception {
        if (instance == null) {
            throw new Exception("Instance has not been initialized!");
        }
        return instance;
    }

    public Session(Socket socket) {
        this.socket = socket;
        try {
            this.socket.setSendBufferSize(0x100000);
            this.socket.setReceiveBufferSize(0x100000);
        } catch (SocketException ignored) {
        }

        this.ip = ((InetSocketAddress) socket.getRemoteSocketAddress()).getAddress().getHostAddress();

        this.sender = new Sender(this, socket);
        this.collector = new Collector(this, socket);

        this.tSender = new Thread(this.sender, "Sender - IP : " + ip);
        this.tCollector = new Thread(this.collector, "Collector - IP : " + ip);
    }

    protected Session(String localIdentity) {
        this.ip = localIdentity;
        this.socket = null;
        this.sender = null;
        this.collector = null;
        this.tSender = null;
        this.tCollector = null;
    }

    @Override
    public ISession start() {
        this.startSend();
        this.startCollect();
        return this;
    }

    @Override
    public ISession startSend() {
        if (this.tSender != null) {
            this.tSender.start();
        }
        return this;
    }

    @Override
    public ISession startCollect() {
        if (this.tCollector != null) {
            this.tCollector.start();
        }
        return this;
    }

    @Override
    public ISession setSendCollect(IMessageSendCollect collect) {
        if (this.sender != null) {
            this.sender.setSend(collect);
            this.collector.setCollect(collect);
        }
        return this;
    }

    @Override
    public ISession setMessageHandler(IMessageHandler handler) {
        if (this.collector != null) {
            this.collector.setMessageHandler(handler);
        }
        return this;
    }

    @Override
    public ISession setKeyHandler(IKeySessionHandler handler) {
        this.keyHandler = handler;
        return this;
    }

    @Override
    public void sendMessage(Message msg) {
        if (this.sender != null && this.isConnected() && msg != null) {
            this.sender.sendMessage(msg);
        }
    }

    @Override
    public void doSendMessage(Message msg) throws Exception {
        if (this.sender != null) {
            this.sender.doSendMessage(msg);
        }
    }

    public void queueResourceStream(Sender.ResourceStream stream) {
        if (this.sender != null) {
            this.sender.queueResourceStream(stream);
        }
    }

    void abortTransport() {
        // Closing the socket wakes the collector, which owns session cleanup.
        try {
            this.socket.close();
        } catch (IOException ignored) {
        }
    }

    @Override
    public void sendKey() throws Exception {
        if (this.keyHandler == null) {
            throw new Exception("Key handler has not been initialized!");
        }
        if (Network.gI().isRandomKey()) {
            this.KEYS = StringUtil.randomText(7).getBytes();
        }
        this.keyHandler.sendKey(this);
    }

    @Override
    public void setSentKey(boolean sent) {
        this.sentKey = sent;
    }

    @Override
    public boolean sentKey() {
        return this.sentKey;
    }

    @Override
    public boolean isConnected() {
        return this.connected.get() && (this.socket == null || !this.socket.isClosed());
    }

    @Override
    public long getID() {
        return this.id;
    }

    @Override
    public String getIP() {
        return this.ip;
    }

    @Override
    public byte[] getKey() {
        return this.KEYS;
    }

    @Override
    public int getNumMessages() {
        if (!this.isConnected()) {
            return -1;
        }
        return this.sender == null ? 0 : this.sender.getNumMessages();
    }

    @Override
    public void disconnect() {
        closeTransport();
    }

    @Override
    public void dispose() {
        closeTransport();
    }

    private void closeTransport() {
        if (!this.connected.compareAndSet(true, false)) {
            return;
        }
        this.sentKey = false;
        if (this.socket == null) {
            return;
        }
        this.abortTransport();
        this.sender.close();
        this.collector.close();

        if (this.tSender != Thread.currentThread()) {
            this.tSender.interrupt();
        }

        SessionManager.gI().removeSession(this);
    }
}
