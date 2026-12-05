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
 * out, and forgotten as soon as Blindness leaves the player (expired, removed, the blackout end's removal); a source
 * whose Blindness merged into the blackout's longer one cannot remove it early, so its record then lasts until its own
 * original end. Sources that refresh their Blindness each
 * tick (hypnosis, Black Raven Perception, the restricted Wraith) keep extending it.
 * 两部分都在每个失明必经之处观察：原版 LivingEntity#addStatusEffect 内效果已作用到实体的位置（新加、延长或被更长的
 * 同类效果吸收）；被拒绝的效果（canHaveStatusEffect）以及被其他注入器取消的调用都到不了这里。在 Wathe 的
 * applyBlackoutEffects 施加自身失明期间（由 SabotageBlackoutEffectsMixin 包裹）到达的失明，把玩家标记为被熄灯致盲；
 * Wathe 在熄灯的每一刻、在 BlackoutEffect.BEFORE 放行后都会这样做，因此无论监听器顺序如何，某个监听器开始取消后
 * 一刻标记即失效。其他任何失明都记录其结束刻，并在失明离开玩家时（到期、被移除、熄灯结束时的移除）立即忘记，
 * 已并入熄灯更长失明的来源无法提前移除它，此时记录会保留到该来源原定的结束刻。每刻刷新失明的来源（催眠、黑鸦感知、受限冤魂）会不断延长记录。</p>
 *
 * <p>A lights sabotage outage blinds nobody: the same wrapper skips Wathe's Blindness and marks the player as darkened
 * by the outage instead ({@link #outageDarkened}), at the same point and so for the same players, tick by tick. A
 * player so marked has no Blindness of the blackout's, which is why any Blindness on them withholds the lines.
 * 灯光破坏的熄灯不致盲任何人：同一个包装跳过 Wathe 的失明，改为把玩家标记为被破坏熄灯笼罩（见 outageDarkened），位置相同，
 * 因此逐刻作用于同一批玩家。这样标记的玩家身上没有熄灯的失明，所以他们身上的任何失明都会让线条不再给予。</p>
 *
 * <p>Server thread only. Ticks are server ticks, the same in every world.
 * 仅限服务端线程。刻数为服务端刻，各世界相同。</p>
 */
public final class BlackoutBlindnessLedger {
    /** Server tick of each player's latest blackout Blindness. / 每名玩家最近一次熄灯失明的服务端刻。 */
    private static final Map<UUID, Long> BLACKOUT_MARKS = new HashMap<>();
    /**
     * Server tick of the latest blackout Blindness a lights outage skipped for each player.
     * 每名玩家最近一次被灯光破坏熄灯跳过的熄灯失明的服务端刻。
     */
    private static final Map<UUID, Long> OUTAGE_MARKS = new HashMap<>();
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

    /**
     * Wathe was about to blind {@code player} and a lights sabotage outage skipped it: darkened by the outage.
     * Wathe 正要致盲该玩家，而灯光破坏的熄灯跳过了这一步：该玩家被破坏熄灯笼罩。
     */
    public static void outageDarkened(ServerPlayerEntity player) {
        OUTAGE_MARKS.put(player.getUuid(), (long) player.server.getTicks());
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
        boolean blackoutBlinded = fresh(BLACKOUT_MARKS.get(id), now);
        boolean outageDarkened = fresh(OUTAGE_MARKS.get(id), now);
        if (!blackoutBlinded && !outageDarkened) {
            return false;
        }
        Long until = OTHER_UNTIL.get(id);
        boolean playingAndAlive = GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator();
        boolean blind = player.hasStatusEffect(StatusEffects.BLINDNESS);
        boolean nightVision = player.hasStatusEffect(StatusEffects.NIGHT_VISION);
        boolean otherBlindness = (until != null && BlackoutLineSightRules.otherBlindnessLasts(until, now))
                || BlackoutLineSightVetoes.vetoed(player);
        return BlackoutLineSightRules.granted(true, playingAndAlive, blackoutBlinded, blind, nightVision,
                otherBlindness)
                || BlackoutLineSightRules.grantedInOutage(true, playingAndAlive, outageDarkened, blind, nightVision,
                otherBlindness);
    }

    private static boolean fresh(Long mark, long now) {
        return mark != null && BlackoutLineSightRules.blackoutMarkFresh(mark, now);
    }

    /**
     * A blackout just ended in the world of {@code players}: their blackout marks go (Wathe's last blackout tick still
     * applies a zero-length Blindness, so a time-based prune would keep it), and expired other-source records anywhere.
     * Marks of players in other worlds stay, since another world may still be in a blackout.
     * {@code players} 所在世界的熄灯刚结束：删除他们的熄灯标记（Wathe 在熄灯最后一刻仍会施加零时长失明，按时间清理会把它留下），
     * 并清理各处已过期的其他来源记录。其他世界玩家的标记保留，因为那里可能仍在熄灯。
     */
    static void blackoutEnded(Iterable<? extends ServerPlayerEntity> players, long nowTick) {
        for (ServerPlayerEntity player : players) {
            BLACKOUT_MARKS.remove(player.getUuid());
            OUTAGE_MARKS.remove(player.getUuid());
        }
        OTHER_UNTIL.values().removeIf(until -> !BlackoutLineSightRules.otherBlindnessLasts(until, nowTick));
    }

    static void forget(UUID player) {
        BLACKOUT_MARKS.remove(player);
        OUTAGE_MARKS.remove(player);
        OTHER_UNTIL.remove(player);
    }

    static void clear() {
        BLACKOUT_MARKS.clear();
        OUTAGE_MARKS.clear();
        OTHER_UNTIL.clear();
        blackoutCallDepth = 0;
    }
}
