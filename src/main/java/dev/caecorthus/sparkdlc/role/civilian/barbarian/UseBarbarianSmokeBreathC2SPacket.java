package dev.caecorthus.sparkdlc.role.civilian.barbarian;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Stable C2S contract {@code sparkdlc:use_barbarian_smoke_breath}: an empty Smoke Breath request sent by the
 * Barbarian's ability key; the server reads the role, the cooldown, the coins and every lock itself. Registered by
 * {@link BarbarianSmokeService}. Classified as a role skill in {@code config/payload-policy/actions.tsv}, like the Maid
 * Sakuya's time stop: dropped in the opening safe time, under the Control Expert stun and the Taotie daze, in a Seeker
 * or Riftwalker session, in a Knight duel and under Grand Witch Fear.
 * 稳定 C2S 契约 {@code sparkdlc:use_barbarian_smoke_breath}：野人按技能键发送的空烟雾吐息请求；职业、冷却、金币与所有锁都由
 * 服务端自己读取。由 {@link BarbarianSmokeService} 注册。在 {@code config/payload-policy/actions.tsv} 中与女仆长咲夜时停一样
 * 归类为职业技能：开局安全时间、控场专家眩晕、饕餮眩晕、搜寻者或隙行者会话、骑士决斗与大魔女恐惧期间都会被丢弃。
 */
public record UseBarbarianSmokeBreathC2SPacket() implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("use_barbarian_smoke_breath");
    public static final Id<UseBarbarianSmokeBreathC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, UseBarbarianSmokeBreathC2SPacket> CODEC =
            PacketCodec.unit(new UseBarbarianSmokeBreathC2SPacket());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
