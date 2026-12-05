package dev.caecorthus.sparkdlc.item.staticrope;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/**
 * A clipped player's client lets go of the rope by itself: jump still held at the top of the climb, or sneak still held
 * at the bottom. Only ever releases the sender, so it is allowed in every locked state, like a cancel packet.
 * 扣绳玩家的客户端自行松开绳索：爬到顶端仍按住跳跃，或滑到底部仍按住潜行。只会松开发送者本人，因此与取消包一样在所有锁定
 * 状态下放行。
 */
public record StaticRopeReleaseC2SPayload() implements CustomPayload {
    public static final StaticRopeReleaseC2SPayload INSTANCE = new StaticRopeReleaseC2SPayload();
    public static final Id<StaticRopeReleaseC2SPayload> ID = new Id<>(SparkDLC.id("static_rope_release"));
    public static final PacketCodec<RegistryByteBuf, StaticRopeReleaseC2SPayload> CODEC = PacketCodec.unit(INSTANCE);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
