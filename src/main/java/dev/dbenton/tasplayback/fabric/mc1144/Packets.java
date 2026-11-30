package dev.dbenton.tasplayback.fabric.mc1144;

import io.netty.buffer.Unpooled;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;

import java.io.IOException;

/**
 * Play-phase packet (de)serialization with the game's own codecs. In 1.20.1 the singleplayer channel passes
 * packet objects (no bytes to copy, unlike 1.20.5+), so the recorder encodes each packet when the main
 * thread handles it, as on 1.12.2.
 */
final class Packets {
    private Packets() {}

    /** Encodes {@code [varint id][payload]}, or returns null for a packet without a clientbound play id. Read-only on the packet. */
    static byte[] encode(Packet<?> packet) throws IOException {
        Integer id;
        try {
            id = ConnectionProtocol.PLAY.getPacketId(PacketFlow.CLIENTBOUND, packet);
        } catch (Exception e) { // declared "throws Exception" in 1.14.4
            return null;
        }
        if (id == null) return null;
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer(256));
        try {
            b.writeVarInt(id);
            packet.write(b);
            byte[] out = new byte[b.readableBytes()];
            b.readBytes(out);
            return out;
        } finally {
            b.release();
        }
    }

    static Packet<?> decode(byte[] data) throws IOException {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
        int id = b.readVarInt();
        Packet<?> p;
        try {
            p = ConnectionProtocol.PLAY.createPacket(PacketFlow.CLIENTBOUND, id);
        } catch (ReflectiveOperationException e) {
            throw new IOException("cannot create packet " + id, e);
        }
        if (p == null) throw new IOException("unknown clientbound packet id " + id);
        p.read(b);
        if (b.isReadable()) throw new IOException("packet " + id + " left " + b.readableBytes() + " bytes unread");
        return p;
    }
}
