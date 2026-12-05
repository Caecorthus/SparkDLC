package dev.caecorthus.sparkdlc.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.Uuids;

import java.util.UUID;

/**
 * Casts 夏目安安's hypnosis on one player: the one under her crosshair (ability key) or the one clicked in her
 * inventory target list. Only the target UUID; the server re-checks every gate and applies no range or sight limit.
 * 对一名玩家施放夏目安安的催眠：准星所指的玩家（技能键）或在背包目标名单中点击的玩家。只携带目标 UUID；服务端重新检查
 * 所有门槛，不设距离或视线限制。
 */
public record ConfirmNatsumeTargetC2SPacket(UUID target) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("confirm_natsume_target");
    public static final Id<ConfirmNatsumeTargetC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, ConfirmNatsumeTargetC2SPacket> CODEC =
            PacketCodec.tuple(Uuids.PACKET_CODEC, ConfirmNatsumeTargetC2SPacket::target,
                    ConfirmNatsumeTargetC2SPacket::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
