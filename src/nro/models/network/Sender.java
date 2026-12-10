package nro.models.network;

import java.net.Socket;
import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.concurrent.BlockingDeque;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.NonNull;
import nro.models.interfaces.IMessageSendCollect;
import nro.models.interfaces.ISession;

public final class Sender implements Runnable {

    @NonNull
    private ISession session;
    @NonNull
    private final BlockingDeque<Object> messages = new LinkedBlockingDeque<>();
    private final AtomicBoolean resourceStreamPending = new AtomicBoolean();
    private DataOutputStream dos;
    private IMessageSendCollect sendCollect;

    public Sender(@NonNull ISession session, @NonNull Socket socket) {
        if (session == null) {
            throw new NullPointerException("session is marked non-null but is null");
        }
        if (socket == null) {
            throw new NullPointerException("socket is marked non-null but is null");
        }
        try {
            this.session = session;
            this.setSocket(socket);
        } catch (Exception exception) {
        }
    }

    public Sender setSocket(@NonNull Socket socket) {
        if (socket == null) {
            throw new NullPointerException("socket is marked non-null but is null");
        }
        try {
            this.dos = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
        } catch (IOException iOException) {
        }
        return this;
    }

    @Override
    public void run() {
        ISession current = this.session;
        try {
            while (current != null && current.isConnected()) {
                Object pending = this.messages.take();
                if (pending instanceof Message message) {
                    try {
                        if (current.isConnected()) {
                            this.doSendMessage(message);
                        }
                    } finally {
                        message.cleanup();
                    }
                } else if (pending instanceof ResourceStream stream) {
                    try {
                        if (current.isConnected()) {
                            stream.send();
                        }
                    } finally {
                        this.resourceStreamPending.set(false);
                    }
                }
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Exception exception) {
            if (current instanceof Session origin) {
                origin.abortTransport();
            }
        }
    }

    @FunctionalInterface
    public interface ResourceStream {
        void send() throws Exception;
    }

    void queueResourceStream(ResourceStream stream) {
        ISession current = this.session;
        if (current != null && current.isConnected() && this.resourceStreamPending.compareAndSet(false, true)) {
            this.messages.add(stream);
        }
    }

    public synchronized void doSendMessage(Message message) throws Exception {
        this.sendCollect.doSendMessage(this.session, this.dos, message);
    }

    public void sendMessage(Message msg) {
        try {
            if (this.session.isConnected()) {
                this.messages.add(msg);
            }
        } catch (Exception exception) {
        }
    }

    public void setSend(IMessageSendCollect sendCollect) {
        this.sendCollect = sendCollect;
    }

    public int getNumMessages() {
        return this.messages.size();
    }

    public void close() {
        this.messages.clear();
        if (this.dos != null) {
            try {
                this.dos.close();
            } catch (IOException iOException) {
            }
        }
    }

    public void dispose() {
        this.session = null;
        this.messages.clear();
        this.sendCollect = null;
        this.dos = null;
    }
}
