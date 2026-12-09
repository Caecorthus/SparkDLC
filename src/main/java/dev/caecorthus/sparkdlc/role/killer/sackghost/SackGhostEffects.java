package dev.caecorthus.sparkdlc.role.killer.sackghost;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

/**
 * Sends the Sack Ghost's world effects ({@link SackGhostEffect}); the only sender of
 * {@link SackGhostEffectS2CPayload}. Parameters are the ones listed on each effect, in order; entity ids are passed
 * as floats. A duration of 0 cancels a running effect.
 * 发送布袋鬼的世界特效（{@link SackGhostEffect}）；{@link SackGhostEffectS2CPayload} 的唯一发送方。参数按各特效所列的顺序给出；
 * 实体 id 以 float 传入。持续时间为 0 表示取消进行中的特效。
 */
public final class SackGhostEffects {
    /** Players of the world within this many blocks of the origin receive an effect. / 原点周围这么多格内的玩家会收到特效。 */
    public static final double RANGE = 64.0D;

    private SackGhostEffects() {
    }

    /**
     * Sends the effect to every player of {@code world} within 64 blocks of {@code origin}.
     * 把特效发给 {@code world} 中距 {@code origin} 64 格内的每名玩家。
     */
    public static void send(ServerWorld world, SackGhostEffect effect, Vec3d origin, int duration, float... params) {
        SackGhostEffectS2CPayload payload = new SackGhostEffectS2CPayload(effect, origin, duration, params);
        double rangeSquared = RANGE * RANGE;
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (player.squaredDistanceTo(origin) <= rangeSquared) {
                sendTo(player, payload);
            }
        }
    }

    /** Sends the effect to one player, whatever the distance. / 把特效发给一名玩家，不论距离。 */
    public static void sendTo(ServerPlayerEntity player, SackGhostEffect effect, Vec3d origin, int duration,
                              float... params) {
        sendTo(player, new SackGhostEffectS2CPayload(effect, origin, duration, params));
    }

    private static void sendTo(ServerPlayerEntity player, SackGhostEffectS2CPayload payload) {
        if (ServerPlayNetworking.canSend(player, SackGhostEffectS2CPayload.ID)) {
            ServerPlayNetworking.send(player, payload);
        }
    }
}
