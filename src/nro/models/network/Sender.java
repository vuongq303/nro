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

    private static final int MAX_BATCH_MESSAGES = 32;
    @NonNull
    private final ISession session;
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
        this.session = session;
        this.setSocket(socket);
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
        try {
            Object pending = null;
            while (this.session.isConnected()) {
                if (pending == null) {
                    pending = this.messages.take();
                }
                if (pending instanceof Message message) {
                    pending = this.writeBatch(message);
                } else if (pending instanceof ResourceStream stream) {
                    try {
                        if (this.session.isConnected()) {
                            stream.send();
                        }
                    } finally {
                        this.resourceStreamPending.set(false);
                    }
                    pending = null;
                }
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Exception exception) {
            if (this.session instanceof Session origin) {
                origin.abortTransport();
            }
        }
    }

    private synchronized Object writeBatch(Message first) throws Exception {
        Object pending = first;
        int remaining = MAX_BATCH_MESSAGES;
        while (pending instanceof Message message) {
            try {
                if (!this.session.isConnected()) {
                    return null;
                }
                this.sendCollect.writeMessage(this.session, this.dos, message);
            } finally {
                message.cleanup();
            }
            pending = --remaining > 0 ? this.messages.poll() : null;
        }
        this.dos.flush();
        return pending;
    }

    @FunctionalInterface
    public interface ResourceStream {
        void send() throws Exception;
    }

    void queueResourceStream(ResourceStream stream) {
        if (this.session.isConnected() && this.resourceStreamPending.compareAndSet(false, true)) {
            this.messages.add(stream);
        }
    }

    public synchronized void doSendMessage(Message message) throws Exception {
        this.sendCollect.doSendMessage(this.session, this.dos, message);
    }

    public void sendMessage(Message msg) {
        if (this.session.isConnected()) {
            this.messages.add(msg);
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
        this.resourceStreamPending.set(false);
    }
}
