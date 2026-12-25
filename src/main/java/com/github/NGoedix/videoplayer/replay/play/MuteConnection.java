package com.github.NGoedix.videoplayer.replay.play;

import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.function.Consumer;

/**
 * The "server" of the theatre: a connection with nobody at the other end. Whatever the client or another mod sends is
 * dropped, so the game believes it is on a server while a replay runs without one.
 */
final class MuteConnection extends Connection {

    private volatile boolean open = true;
    private Runnable onClose = () -> {};

    MuteConnection() {
        super(PacketFlow.CLIENTBOUND);
    }

    @Override
    public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) {}

    @Override
    public void runOnceConnected(Consumer<Connection> action) {}

    @Override
    public void flushChannel() {}

    @Override
    public void tick() {}

    @Override
    public void setReadOnly() {}

    @Override
    public void handleDisconnection() {}

    /** Runs once, however the theatre is left. */
    void onClose(Runnable action) {
        onClose = action;
    }

    @Override
    public void disconnect(DisconnectionDetails details) {
        if (!open) return;
        open = false;
        onClose.run();
    }

    @Override
    public boolean isConnected() {
        return open;
    }

    @Override
    public boolean isConnecting() {
        return false;
    }

    @Override
    public SocketAddress getRemoteAddress() {
        return InetSocketAddress.createUnresolved("replay", 0);
    }

    @Override
    public String getLoggableAddress(boolean logIPs) {
        return "replay";
    }
}
