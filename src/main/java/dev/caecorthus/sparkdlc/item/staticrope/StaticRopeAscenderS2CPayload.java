package dev.caecorthus.sparkdlc.item.staticrope;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/**
 * Server to one player: the static rope entity the player's power ascender is clipped onto, or {@link #NONE} once it
 * lets go. Sent only to that player, whose client then drives its own movement along the rope (client physics, so
 * walls and floors stop it and latency never overshoots).
 * 服务端发给单个玩家：该玩家的动力爬绳器扣住的静力绳实体，松开时为 {@link #NONE}。只发给该玩家，由其客户端沿绳驱动自己的
 * 移动（客户端物理，墙与地面会挡住玩家，延迟也不会造成越位）。
 */
public record StaticRopeAscenderS2CPayload(int ropeEntityId) implements CustomPayload {
    public static final int NONE = -1;
    public static final Id<StaticRopeAscenderS2CPayload> ID = new Id<>(SparkDLC.id("static_rope_ascender"));
    public static final PacketCodec<RegistryByteBuf, StaticRopeAscenderS2CPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, StaticRopeAscenderS2CPayload::ropeEntityId,
            StaticRopeAscenderS2CPayload::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
