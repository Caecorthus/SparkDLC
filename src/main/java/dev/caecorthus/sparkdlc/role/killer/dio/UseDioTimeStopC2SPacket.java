package dev.caecorthus.sparkdlc.role.killer.dio;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Stable C2S contract {@code sparkdlc:use_dio_time_stop}: an empty time-stop request sent by Dio's ability key; the
 * server reads the role, the charges, the cooldown and every lock itself. Registered by {@link DioTimeStopService}.
 * Classified as a role skill in {@code config/payload-policy/actions.tsv}, like the Maid Sakuya's: dropped in the
 * opening safe time, under the Control Expert stun (which is also what drops it for a Dio frozen by another time
 * stop) and the Taotie daze, in a Seeker or Riftwalker session, in a Knight duel and under Grand Witch Fear.
 * 稳定 C2S 契约 {@code sparkdlc:use_dio_time_stop}：迪奥按技能键发送的空时停请求；职业、充能、冷却与所有锁都由服务端自己读取。
 * 由 {@link DioTimeStopService} 注册。在 {@code config/payload-policy/actions.tsv} 中与女仆长咲夜的一样归类为职业技能：开局安全
 * 时间、控场专家眩晕（被他人时停冻结的迪奥也因这一列被丢弃）、饕餮眩晕、搜寻者或隙行者会话、骑士决斗与大魔女恐惧期间都会被丢弃。
 */
public record UseDioTimeStopC2SPacket() implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("use_dio_time_stop");
    public static final Id<UseDioTimeStopC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, UseDioTimeStopC2SPacket> CODEC =
            PacketCodec.unit(new UseDioTimeStopC2SPacket());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
