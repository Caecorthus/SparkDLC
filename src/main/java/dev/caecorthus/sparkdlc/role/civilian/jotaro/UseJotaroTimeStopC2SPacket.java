package dev.caecorthus.sparkdlc.role.civilian.jotaro;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Stable C2S contract {@code sparkdlc:use_jotaro_time_stop}: an empty time-stop request sent by Jotaro's
 * ability key; the server reads the role, the cooldown and every lock itself. Registered by
 * {@link JotaroTimeStopService}. Classified as a role skill in {@code config/payload-policy/actions.tsv}, like the
 * Maid Sakuya's time stop: dropped in the opening safe time, under the Control Expert stun and the Taotie daze, in a
 * Seeker or Riftwalker session, in a Knight duel and under Grand Witch Fear.
 * 稳定 C2S 契约 {@code sparkdlc:use_jotaro_time_stop}：承太郎按技能键发送的空时停请求；职业、冷却与所有锁都由服务端
 * 自己读取。由 {@link JotaroTimeStopService} 注册。在 {@code config/payload-policy/actions.tsv} 中与女仆长咲夜时停一样归类为
 * 职业技能：开局安全时间、控场专家眩晕、饕餮眩晕、搜寻者或隙行者会话、骑士决斗与大魔女恐惧期间都会被丢弃。
 */
public record UseJotaroTimeStopC2SPacket() implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("use_jotaro_time_stop");
    public static final Id<UseJotaroTimeStopC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, UseJotaroTimeStopC2SPacket> CODEC =
            PacketCodec.unit(new UseJotaroTimeStopC2SPacket());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
