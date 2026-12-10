package dev.caecorthus.sparkdlc.role.civilian.conductor;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Stable C2S contract {@code sparkdlc:conductor_door_control}: the Conductor's door-control request, {@code open} true
 * from the shared ability key (force every door open), false from Role Skill 2 (force every door shut). The server
 * reads the role, the cooldown and every lock itself. Registered by {@link ConductorDoorControlService}; classified as
 * a role skill in {@code config/payload-policy/actions.tsv}.
 * 稳定 C2S 契约 {@code sparkdlc:conductor_door_control}：列车长的车门控制请求，共享技能键发送 {@code open} 为 true（强行打开
 * 所有门），职业技能 2 发送 false（强行关上所有门）。职业、冷却与所有锁都由服务端自己读取。由
 * {@link ConductorDoorControlService} 注册；在 {@code config/payload-policy/actions.tsv} 中归类为职业技能。
 */
public record ConductorDoorControlC2SPacket(boolean open) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("conductor_door_control");
    public static final Id<ConductorDoorControlC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, ConductorDoorControlC2SPacket> CODEC = PacketCodec.tuple(
            PacketCodecs.BOOL, ConductorDoorControlC2SPacket::open, ConductorDoorControlC2SPacket::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
