package dev.caecorthus.sparkdlc.role.killer.phantom;

import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

/**
 * Speed III for an invisible Phantom (see {@link PhantomInvisibilityRules}). Each grant is short and never outlasts the
 * invisibility, so it is never removed actively and another source's Speed (kept by vanilla as the hidden effect) is
 * never stripped. Without particles: they would give the invisible Phantom away.
 * 隐身幽灵的速度 III（见 {@link PhantomInvisibilityRules}）。每次发放都很短且不超过隐身剩余时间，因此从不主动移除，
 * 也不会顶掉其他来源的速度（原版将其保存为隐藏效果）。不带粒子：粒子会暴露隐身的幽灵。
 */
public final class PhantomInvisibilitySpeedService {
    private static boolean registered;

    private PhantomInvisibilitySpeedService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_WORLD_TICK.register(PhantomInvisibilitySpeedService::tick);
    }

    private static void tick(ServerWorld world) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            return;
        }
        for (ServerPlayerEntity player : world.getPlayers()) {
            // The role test rejects everyone but Phantoms before the other lookups.
            // 先用职业判断排除非幽灵，再做其余查询。
            if (!PhantomBackpackRules.isPhantom(game.getRole(player))) {
                continue;
            }
            StatusEffectInstance invisibility = player.getStatusEffect(StatusEffects.INVISIBILITY);
            if (invisibility == null || !GameFunctions.isPlayerPlayingAndAlive(player)) {
                continue;
            }
            applySpeed(player, PhantomInvisibilityRules.speedDurationTicks(
                    invisibility.isInfinite(), invisibility.getDuration()));
        }
    }

    private static void applySpeed(ServerPlayerEntity player, int duration) {
        StatusEffectInstance current = player.getStatusEffect(StatusEffects.SPEED);
        boolean refresh = current == null
                ? PhantomInvisibilityRules.refreshesSpeed(false, 0, false, 0, duration)
                : PhantomInvisibilityRules.refreshesSpeed(true, current.getAmplifier(), current.isInfinite(),
                        current.getDuration(), duration);
        if (!refresh) {
            return;
        }
        player.addStatusEffect(new StatusEffectInstance(
                StatusEffects.SPEED,
                duration,
                PhantomInvisibilityRules.SPEED_AMPLIFIER,
                false,
                false,
                true));
    }
}
