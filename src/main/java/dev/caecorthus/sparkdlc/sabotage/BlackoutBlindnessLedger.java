package dev.caecorthus.sparkdlc.sabotage;

import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * Where each player's Blindness came from, as far as blackout line vision cares ({@link BlackoutLineSightRules}).
 * 就熄灯线条视野而言（见 BlackoutLineSightRules），记录每名玩家的失明来自何处。
 *
 * <p>Both halves are observed at the one place every Blindness passes: the point inside vanilla
 * {@code LivingEntity#addStatusEffect} where the effect has reached the entity (added, lengthened or absorbed by a
 * longer one), which a refused effect ({@code canHaveStatusEffect}) or an injector that cancelled the call never
 * reaches. A Blindness that arrives while Wathe's {@code applyBlackoutEffects} is applying its own (wrapped by
 * {@code SabotageBlackoutEffectsMixin}) marks the player as blinded by the blackout; Wathe does that every tick of a
 * blackout, after {@code BlackoutEffect.BEFORE} let the player through, so the mark goes stale one tick after a
 * listener starts cancelling, whatever the listener order. Any other Blindness is recorded with the tick it runs
 * out, and forgotten as soon as Blindness leaves the player (expired, removed, the blackout end's removal), so a
 * source that ends early (hypnosis broken, gin) frees the lines at once. Sources that refresh their Blindness each
 * tick (hypnosis, Black Raven Perception, the restricted Wraith) keep extending it.
 * 两部分都在每个失明必经之处观察：原版 LivingEntity#addStatusEffect 内效果已作用到实体的位置（新加、延长或被更长的
 * 同类效果吸收）；被拒绝的效果（canHaveStatusEffect）以及被其他注入器取消的调用都到不了这里。在 Wathe 的
 * applyBlackoutEffects 施加自身失明期间（由 SabotageBlackoutEffectsMixin 包裹）到达的失明，把玩家标记为被熄灯致盲；
 * Wathe 在熄灯的每一刻、在 BlackoutEffect.BEFORE 放行后都会这样做，因此无论监听器顺序如何，某个监听器开始取消后
 * 一刻标记即失效。其他任何失明都记录其结束刻，并在失明离开玩家时（到期、被移除、熄灯结束时的移除）立即忘记，
 * 所以提前结束的来源（催眠被打断、金酒）会立刻放出线条。每刻刷新失明的来源（催眠、黑鸦感知、受限冤魂）会不断延长记录。</p>
 *
 * <p>Server thread only. Ticks are server ticks, the same in every world.
 * 仅限服务端线程。刻数为服务端刻，各世界相同。</p>
 */
public final class BlackoutBlindnessLedger {
    /** Server tick of each player's latest blackout Blindness. / 每名玩家最近一次熄灯失明的服务端刻。 */
    private static final Map<UUID, Long> BLACKOUT_MARKS = new HashMap<>();
    /** Server tick each player's other-source Blindness runs out. / 每名玩家其他来源失明的结束服务端刻。 */
    private static final Map<UUID, Long> OTHER_UNTIL = new HashMap<>();
    /** Depth of Wathe's blackout Blindness calls in progress. / 正在进行的 Wathe 熄灯失明调用层数。 */
    private static int blackoutCallDepth;

    private BlackoutBlindnessLedger() {
    }

    /**
     * Runs Wathe's own blackout Blindness call; whatever Blindness lands during it is the blackout's.
     * 执行 Wathe 自己的熄灯失明调用；期间落下的失明都算熄灯的。
     */
    public static boolean applyingBlackoutBlindness(BooleanSupplier call) {
        blackoutCallDepth++;
        try {
            return call.getAsBoolean();
        } finally {
            blackoutCallDepth--;
        }
    }

    /** A status effect reached {@code entity}. / 某个状态效果已作用到 entity。 */
    public static void reached(LivingEntity entity, StatusEffectInstance effect) {
        if (!(entity instanceof ServerPlayerEntity player) || !effect.getEffectType().matches(StatusEffects.BLINDNESS)) {
            return;
        }
        long now = player.server.getTicks();
        UUID id = player.getUuid();
        if (blackoutCallDepth > 0) {
            BLACKOUT_MARKS.put(id, now);
            return;
        }
        long until = BlackoutLineSightRules.otherBlindnessUntil(now, effect.getDuration());
        OTHER_UNTIL.merge(id, until, BlackoutLineSightRules::extend);
    }

    /** A status effect left {@code entity}. / 某个状态效果已离开 entity。 */
    public static void removed(LivingEntity entity, StatusEffectInstance effect) {
        if (entity instanceof ServerPlayerEntity player && effect.getEffectType().matches(StatusEffects.BLINDNESS)) {
            OTHER_UNTIL.remove(player.getUuid());
        }
    }

    /**
     * Whether {@code player} is granted line vision; {@code blackoutActive} is their world's Wathe blackout.
     * 是否给予该玩家线条视野；blackoutActive 为其所在世界的 Wathe 熄灯状态。
     */
    public static boolean granted(ServerPlayerEntity player, boolean blackoutActive) {
        if (!blackoutActive) {
            return false;
        }
        long now = player.server.getTicks();
        UUID id = player.getUuid();
        Long mark = BLACKOUT_MARKS.get(id);
        Long until = OTHER_UNTIL.get(id);
        boolean blackoutBlinded = mark != null && BlackoutLineSightRules.blackoutMarkFresh(mark, now);
        if (!blackoutBlinded) {
            return false;
        }
        return BlackoutLineSightRules.granted(true,
                GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(),
                true,
                player.hasStatusEffect(StatusEffects.BLINDNESS),
                player.hasStatusEffect(StatusEffects.NIGHT_VISION),
                (until != null && BlackoutLineSightRules.otherBlindnessLasts(until, now))
                        || BlackoutLineSightVetoes.vetoed(player));
    }

    /** Drops what no longer matters once a blackout or round is over. / 熄灯或对局结束后丢弃不再有用的记录。 */
    static void prune(long nowTick) {
        BLACKOUT_MARKS.values().removeIf(mark -> !BlackoutLineSightRules.blackoutMarkFresh(mark, nowTick));
        OTHER_UNTIL.values().removeIf(until -> !BlackoutLineSightRules.otherBlindnessLasts(until, nowTick));
    }

    static void forget(UUID player) {
        BLACKOUT_MARKS.remove(player);
        OTHER_UNTIL.remove(player);
    }

    static void clear() {
        BLACKOUT_MARKS.clear();
        OTHER_UNTIL.clear();
        blackoutCallDepth = 0;
    }
}
