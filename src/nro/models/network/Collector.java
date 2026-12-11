package nro.models.network;

import java.io.BufferedInputStream;
import java.net.Socket;
import java.io.DataInputStream;
import java.io.IOException;
import nro.models.interfaces.IMessageHandler;
import nro.models.interfaces.IMessageSendCollect;
import nro.models.interfaces.ISession;

public final class Collector
        implements Runnable {

    private final ISession session;
    private DataInputStream dis;
    private IMessageSendCollect collect;
    private IMessageHandler messageHandler;

    public Collector(ISession session, Socket socket) {
        this.session = session;
        this.setSocket(socket);
    }

    public Collector setSocket(Socket socket) {
        try {
            this.dis = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        } catch (IOException iOException) {
        }
        return this;
    }

    @Override
    public void run() {
        try {
            while (this.session.isConnected()) {
                Message msg = this.collect.readMessage(this.session, this.dis);
                try {
                    if (!this.session.isConnected()) {
                        break;
                    }
                    if (msg.command == -27) {
                        this.session.sendKey();
                    } else {
                        this.messageHandler.onMessage(this.session, msg);
                    }
                } finally {
                    msg.cleanup();
                }
            }
        } catch (Exception ignored) {
        } finally {
            try {
                Network.gI().getAcceptHandler().sessionDisconnect(this.session);
            } catch (Exception ignored) {
            } finally {
                this.session.disconnect();
            }
        }
    }

    public void setCollect(IMessageSendCollect collect) {
        this.collect = collect;
    }

    public void setMessageHandler(IMessageHandler handler) {
        this.messageHandler = handler;
    }

    public void close() {
        if (this.dis != null) {
            try {
                this.dis.close();
            } catch (IOException iOException) {
            }
        }
    }

}
