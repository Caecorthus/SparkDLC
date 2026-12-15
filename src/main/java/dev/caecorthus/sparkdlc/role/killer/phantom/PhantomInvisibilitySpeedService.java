package dev.caecorthus.sparkdlc.role.killer.phantom;

import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Speed III for an invisible Phantom (see {@link PhantomInvisibilityRules}). Each grant is short and never outlasts the
 * invisibility, so the end of the invisibility never removes it actively. Without particles: they would give the
 * invisible Phantom away.
 * 隐身幽灵的速度 III（见 {@link PhantomInvisibilityRules}）。每次发放都很短且不超过隐身剩余时间，因此隐身结束时无需主动移除。
 * 不带粒子：粒子会暴露隐身的幽灵。
 *
 * <p>Psycho mode voids it (owner, 2026-12-14): while the Phantom's psycho ticks run, nothing is granted and the grant
 * still running is taken back at once. Only our own grant is taken ({@link PhantomInvisibilityRules#isOwnGrant}); a
 * weaker Speed from another source that vanilla kept hidden under it is put back.
 * 疯魔会让它失效（所有者，2026-12-14）：幽灵的疯魔计时在走时不再发放，尚未到期的那一次立刻收回。只收回我们自己发的
 * （{@link PhantomInvisibilityRules#isOwnGrant}）；原版藏在它下面的、其他来源的更弱速度会放回去。</p>
 */
public final class PhantomInvisibilitySpeedService {
    private static final String ID_NBT_KEY = "id";
    private static final String HIDDEN_EFFECT_NBT_KEY = "hidden_effect";
    /** The grant each Phantom last got from us. Server thread only. / 每名幽灵最近一次由我们发放的速度。仅服务端线程。 */
    private static final Map<UUID, Grant> OWN_GRANTS = new HashMap<>();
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
        long now = world.getTime();
        // A grant that has run out is nobody's any more (also drops players who left).
        // 已到期的发放不再属于任何人（同时清掉已离开的玩家）。
        if (!OWN_GRANTS.isEmpty()) {
            OWN_GRANTS.values().removeIf(grant -> now - grant.worldTime() >= grant.durationTicks()
                    || now < grant.worldTime());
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
            if (PhantomInvisibilityRules.psychoVoidsSpeed(PlayerPsychoComponent.KEY.get(player).getPsychoTicks())) {
                takeBackOwnGrant(player, now);
                continue;
            }
            applySpeed(player, now, PhantomInvisibilityRules.speedDurationTicks(
                    invisibility.isInfinite(), invisibility.getDuration()));
        }
    }

    private static void applySpeed(ServerPlayerEntity player, long now, int duration) {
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
        OWN_GRANTS.put(player.getUuid(), new Grant(duration, now));
    }

    private static void takeBackOwnGrant(ServerPlayerEntity player, long now) {
        Grant grant = OWN_GRANTS.remove(player.getUuid());
        if (grant == null) {
            return;
        }
        StatusEffectInstance speed = player.getStatusEffect(StatusEffects.SPEED);
        if (speed == null || !PhantomInvisibilityRules.isOwnGrant(speed.getAmplifier(), speed.isInfinite(),
                speed.getDuration(), grant.durationTicks(), now - grant.worldTime())) {
            return;
        }
        StatusEffectInstance hidden = hiddenEffect(speed);
        player.removeStatusEffect(StatusEffects.SPEED);
        if (hidden != null) {
            player.addStatusEffect(hidden);
        }
    }

    /**
     * Vanilla stores a weaker Speed from another source as our instance's private hidden effect, and removing ours
     * deletes it too. Its public NBT form exposes it under "hidden_effect" without the effect id, which is the only
     * accessor-free way to read it back.
     * 原版把其他来源的更弱速度存成我们实例的私有隐藏效果，移除我们的会连它一起删掉。公开 NBT 形式以 "hidden_effect" 暴露它
     * （不含效果 id），这是无需 accessor 的唯一读回方式。
     */
    @Nullable
    private static StatusEffectInstance hiddenEffect(StatusEffectInstance effect) {
        if (!(effect.writeNbt() instanceof NbtCompound nbt)
                || !nbt.contains(HIDDEN_EFFECT_NBT_KEY, NbtElement.COMPOUND_TYPE)) {
            return null;
        }
        NbtCompound hidden = nbt.getCompound(HIDDEN_EFFECT_NBT_KEY).copy();
        hidden.putString(ID_NBT_KEY, nbt.getString(ID_NBT_KEY));
        return StatusEffectInstance.fromNbt(hidden);
    }

    private record Grant(int durationTicks, long worldTime) {
    }
}
