package com.pisan.bots;

import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.concurrent.ConcurrentLinkedQueue;

/** Agi olmayan baglanti: sunucunun oyuncuya gonderdiklerinden gerekenleri (isinlanma, savrulma, sohbet satiri) bota aktarir, gerisini atar. */
final class Link extends Connection {

    private static final Field LISTENER;
    static {
        try { LISTENER = Connection.class.getDeclaredField("packetListener"); LISTENER.setAccessible(true); }
        catch (ReflectiveOperationException e) { throw new ExceptionInInitializerError(e); }
    }

    int self = -1;
    volatile int teleport = -1;
    volatile Vec3 push;      // yeni hiz (vurulma)
    volatile Vec3 blast;     // eklenen hiz (patlama)
    final ConcurrentLinkedQueue<String> lines = new ConcurrentLinkedQueue<>();

    Link() {
        super(PacketFlow.SERVERBOUND);
        channel = new EmbeddedChannel();
        address = new InetSocketAddress(InetAddress.getLoopbackAddress(), 0);
        preparing = false;
    }

    @Override public <T extends PacketListener> void setupInboundProtocol(ProtocolInfo<T> protocol, T listener) {
        try { LISTENER.set(this, listener); } catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    }
    @Override public void setupOutboundProtocol(ProtocolInfo<?> protocol) { }

    @Override public void send(Packet<?> packet) { send(packet, null, true); }
    @Override public void send(Packet<?> packet, ChannelFutureListener l) { send(packet, l, true); }
    @Override public void send(Packet<?> packet, ChannelFutureListener l, boolean flush) {
        seen(packet);
        if (l != null) try { l.operationComplete(channel.newSucceededFuture()); } catch (Exception ignored) { }
    }

    private void seen(Packet<?> p) {
        if (p instanceof ClientboundPlayerPositionPacket t) teleport = t.id();
        else if (p instanceof ClientboundSetEntityMotionPacket m) { if (m.id() == self) push = m.movement(); }
        else if (p instanceof ClientboundExplodePacket x) x.playerKnockback().ifPresent(v -> blast = v);
        else if (p instanceof ClientboundSystemChatPacket c && !c.overlay()) { if (lines.size() < 60) lines.add(c.content().getString()); }
        else if (p instanceof ClientboundBundlePacket b) for (Packet<?> x : b.subPackets()) seen(x);
    }

    @Override public void tick() { }
    @Override public void flushChannel() { }

    void leave() {
        if (channel.isOpen()) channel.close();
        disconnectionDetails(new DisconnectionDetails(Component.translatable("multiplayer.disconnect.generic")));
        handleDisconnection();
    }

    private void disconnectionDetails(DisconnectionDetails d) { try { disconnect(d); } catch (RuntimeException ignored) { } }
}
