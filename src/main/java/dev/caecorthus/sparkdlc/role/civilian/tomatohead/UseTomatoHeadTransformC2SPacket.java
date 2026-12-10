package dev.caecorthus.sparkdlc.role.civilian.tomatohead;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Stable C2S contract {@code sparkdlc:use_tomato_head_transform}: an empty transform request sent by the Tomato Head's
 * ability key; the server reads the role, the cooldown, the coins and every lock itself. Registered by
 * {@link TomatoHeadTransformService}. Classified as a role skill in {@code config/payload-policy/actions.tsv}, like the
 * Barbarian's Smoke Breath: dropped in the opening safe time, under the Control Expert stun and the Taotie daze, in a
 * Seeker or Riftwalker session, in a Knight duel and under Grand Witch Fear.
 * 稳定 C2S 契约 {@code sparkdlc:use_tomato_head_transform}：特码头按技能键发送的空变身请求；职业、冷却、金币与所有锁都由服务端自己
 * 读取。由 {@link TomatoHeadTransformService} 注册。在 {@code config/payload-policy/actions.tsv} 中与野人的烟雾吐息一样归类为职业
 * 技能：开局安全时间、控场专家眩晕、饕餮眩晕、搜寻者或隙行者会话、骑士决斗与大魔女恐惧期间都会被丢弃。
 */
public record UseTomatoHeadTransformC2SPacket() implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("use_tomato_head_transform");
    public static final Id<UseTomatoHeadTransformC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, UseTomatoHeadTransformC2SPacket> CODEC =
            PacketCodec.unit(new UseTomatoHeadTransformC2SPacket());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
