package dev.caecorthus.sparkdlc.role.jiahao.sniper;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Stable C2S contract {@code sparkdlc:use_sniper_prone}: an empty request sent by the Sniper's ability key to lie
 * prone or stand up; the server reads the role and every lock itself. Registered by {@link SniperProneService}.
 * Classified as a role skill in {@code config/payload-policy/actions.tsv}, with the cells of NoellesRoles' corpse
 * toggle: dropped in the opening safe time, under the Control Expert stun and the Taotie daze, in a Seeker or
 * Riftwalker session, in a Knight duel and under Grand Witch Fear.
 * 稳定 C2S 契约 {@code sparkdlc:use_sniper_prone}：狙击手按技能键发送的空请求，用于趴下或站起；职业与所有锁都由服务端自己
 * 读取。由 {@link SniperProneService} 注册。在 {@code config/payload-policy/actions.tsv} 中归类为职业技能，各列与 NoellesRoles
 * 的变尸体切换相同：开局安全时间、控场专家眩晕、饕餮眩晕、搜寻者或隙行者会话、骑士决斗与大魔女恐惧期间都会被丢弃。
 */
public record UseSniperProneC2SPacket() implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("use_sniper_prone");
    public static final Id<UseSniperProneC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, UseSniperProneC2SPacket> CODEC =
            PacketCodec.unit(new UseSniperProneC2SPacket());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
