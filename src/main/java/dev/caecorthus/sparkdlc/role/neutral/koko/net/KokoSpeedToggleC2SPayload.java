package dev.caecorthus.sparkdlc.role.neutral.koko.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * C2S {@code sparkdlc:koko_speed_toggle}: an empty request from her Role Skill 2 key (N) to switch the unlocked
 * Speed III on or off; the server checks everything ({@code KokoRules.speedToggleVerdict}). In the payload policy
 * table it has the cells of {@code use_koko_stream} except DUEL_PRIMARY, which allows skill key 2.
 * C2S {@code sparkdlc:koko_speed_toggle}：她的职业技能 2 键（N）发送的空请求，用于开关已解锁的速度 III；全部校验在服务端
 * 完成（{@code KokoRules.speedToggleVerdict}）。在数据包策略表中与 {@code use_koko_stream} 相同，只有 DUEL_PRIMARY 放行
 * 技能键 2。
 */
public record KokoSpeedToggleC2SPayload() implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("koko_speed_toggle");
    public static final Id<KokoSpeedToggleC2SPayload> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, KokoSpeedToggleC2SPayload> CODEC =
            PacketCodec.unit(new KokoSpeedToggleC2SPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
