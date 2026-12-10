package dev.caecorthus.sparkdlc.role.killer.sackghost;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Stable S2C contract {@code sparkdlc:sack_ghost_realm}: the open realm of one Sack Ghost, for everyone's realm HUD,
 * music and screen filter. Sent to every player of the ghost's world at the opening, every 20 ticks while it lasts,
 * and once with {@code remaining = 0} when it ends (which closes it on the client). The client counts
 * {@code remaining} down by itself between two packets. Wire: varint entity id of the ghost, varint remaining ticks,
 * varint full duration, byte stage.
 * 稳定 S2C 契约 {@code sparkdlc:sack_ghost_realm}：某名布袋鬼开启中的里世界，供所有人的里世界 HUD、音乐与屏幕滤镜使用。开启时、
 * 持续期间每 20 刻发给布袋鬼所在世界的每名玩家，结束时再发一次 {@code remaining = 0}（客户端据此关闭）。两个包之间由客户端自行倒数
 * {@code remaining}。线路格式：布袋鬼实体 id（varint）、剩余刻数（varint）、总时长（varint）、阶段（byte）。
 */
public record SackGhostRealmS2CPayload(int ownerEntityId, int remaining, int duration, int stage)
        implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SackGhostRules.REALM_PAYLOAD_ID;
    public static final Id<SackGhostRealmS2CPayload> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, SackGhostRealmS2CPayload> CODEC =
            PacketCodec.of(SackGhostRealmS2CPayload::write, SackGhostRealmS2CPayload::read);

    public SackGhostRealmS2CPayload {
        remaining = Math.max(0, remaining);
        duration = Math.max(0, duration);
        stage = Math.clamp(stage, SackGhostRules.STAGE_NOT_STARTED, SackGhostRules.MAX_STAGE);
    }

    /** The packet that closes the realm of {@code ownerEntityId} on a client. / 在客户端关闭该布袋鬼的里世界的数据包。 */
    public static SackGhostRealmS2CPayload closed(int ownerEntityId) {
        return new SackGhostRealmS2CPayload(ownerEntityId, 0, 0, SackGhostRules.STAGE_NOT_STARTED);
    }

    public boolean open() {
        return remaining > 0;
    }

    private void write(RegistryByteBuf buf) {
        buf.writeVarInt(ownerEntityId);
        buf.writeVarInt(remaining);
        buf.writeVarInt(duration);
        buf.writeByte(stage);
    }

    private static SackGhostRealmS2CPayload read(RegistryByteBuf buf) {
        return new SackGhostRealmS2CPayload(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readByte());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
