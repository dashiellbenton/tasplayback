package dev.dbenton.tasplayback.fabric.mc1201;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientGamePacketListener;

import java.io.IOException;

/**
 * A play-phase client connection with no server behind it, on a netty {@link EmbeddedChannel} that runs on the
 * calling (main) thread. Recorded packets are decoded and handled directly by the play listener, as they were
 * handled on the main thread while recording; whatever the client sends is discarded.
 */
final class ReplayConnection {
    final Connection connection;
    final EmbeddedChannel channel;
    final ClientPacketListener listener;

    private ReplayConnection(Connection connection, EmbeddedChannel channel, ClientPacketListener listener) {
        this.connection = connection;
        this.channel = channel;
        this.listener = listener;
    }

    static ReplayConnection open(Minecraft mc, GameProfile profile) {
        Connection c = new Connection(PacketFlow.CLIENTBOUND);
        EmbeddedChannel ch = new EmbeddedChannel(c);
        c.setProtocol(ConnectionProtocol.PLAY);
        ClientPacketListener l = new ClientPacketListener(mc, null, c, null, profile,
                mc.getTelemetryManager().createWorldSessionManager(false, null, null));
        c.setListener(l);
        ReplayConnection rc = new ReplayConnection(c, ch, l);
        rc.drainOutbound();
        return rc;
    }

    /** Decodes one recorded packet and handles it immediately on this thread. */
    @SuppressWarnings("unchecked")
    void feed(byte[] encoded) {
        try {
            ((Packet<ClientGamePacketListener>) Packets.decode(encoded)).handle(listener);
        } catch (IOException e) {
            throw new IllegalStateException("corrupt recorded packet", e);
        }
    }

    /** Discards everything the replay client tried to send. */
    void drainOutbound() {
        channel.runPendingTasks();
        Object o;
        while ((o = channel.readOutbound()) != null) ReferenceCountUtil.release(o);
    }

    void close() {
        if (channel.isOpen()) channel.close();
        channel.runPendingTasks();
        drainOutbound();
    }
}
