package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Authorized tool command. Folding the drawer keeps tools enabled; OFF closes them after the draft is durable.
 * 管理员编辑工具指令；OFF 等待草稿保存和退出确认后完整关闭。
 */
public record OpenMapEditorS2CPacket(int action) implements CustomPayload {
    public static final int TOGGLE = 0, ON = 1, OFF = 2;

    public OpenMapEditorS2CPacket() { this(ON); }

    public OpenMapEditorS2CPacket {
        if (action < TOGGLE || action > OFF) throw new IllegalArgumentException("Unknown map-edit tool action");
    }
    public static final Identifier PAYLOAD_ID = SparkDLC.id("open_map_editor");
    public static final Id<OpenMapEditorS2CPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, OpenMapEditorS2CPacket> CODEC =
            PacketCodec.of((packet, buf) -> buf.writeByte(packet.action()),
                    buf -> new OpenMapEditorS2CPacket(buf.readUnsignedByte()));

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
