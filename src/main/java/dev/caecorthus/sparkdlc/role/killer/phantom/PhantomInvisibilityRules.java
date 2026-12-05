package dev.caecorthus.sparkdlc.role.killer.phantom;

import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * What an invisible Phantom gets (owner, 2026-12-04): no highlight of any kind outside the Final Moment, and Speed III.
 * "Invisible" is the vanilla invisibility flag, whatever gave it (the Phantom's own ability key or another Phantom's
 * backpack); the flag is synced with the entity, so both sides ask the same question.
 * 隐身幽灵的加强（所有者，2026-12-04）：终局时刻以外不会被任何形式高亮，并获得速度 III。
 * “隐身”指原版隐身标记，无论来源（幽灵自身按键或另一名幽灵的背包）；该标记随实体同步，因此两端判定一致。
 */
public final class PhantomInvisibilityRules {
    /** Speed III. / 速度 III。 */
    public static final int SPEED_AMPLIFIER = 2;
    /** Length of one Speed grant while the invisibility lasts longer. / 隐身剩余更久时单次速度的时长。 */
    public static final int SPEED_DURATION_TICKS = 40;
    /** A grant is renewed once this much of it is left. / 单次速度剩余这么多时续期。 */
    public static final int SPEED_REFRESH_AT_OR_BELOW_TICKS = 20;

    private PhantomInvisibilityRules() {
    }

    /**
     * Whether the target is a living, playing Phantom that is invisible right now. Works on the client and the server.
     * 目标是否为当前隐身、存活且在局内的幽灵。客户端与服务端均可调用。
     */
    public static boolean isInvisiblePhantom(@Nullable Entity target) {
        if (!(target instanceof PlayerEntity player) || !player.isInvisible()) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return PhantomBackpackRules.isPhantom(game.getRole(player)) && GameFunctions.isPlayerPlayingAndAlive(player);
    }

    /**
     * Whether every highlight of the target is suppressed: an invisible Phantom, except during the Final Moment,
     * which reveals everyone.
     * 目标的一切高亮是否被压制：隐身幽灵会被压制，终局时刻除外（终局时刻会显示所有人）。
     */
    public static boolean suppressesHighlight(@Nullable Entity target) {
        return isInvisiblePhantom(target) && !SparkTraitsApi.isFinalMomentActive(target.getWorld());
    }

    /**
     * Duration of the Speed grant: never past the invisibility, so the speed ends with it.
     * 速度效果的时长：不超过隐身剩余时间，使速度随隐身一同结束。
     */
    public static int speedDurationTicks(boolean invisibilityInfinite, int invisibilityTicksLeft) {
        return invisibilityInfinite
                ? SPEED_DURATION_TICKS
                : Math.min(SPEED_DURATION_TICKS, invisibilityTicksLeft);
    }

    /**
     * Whether the Speed grant is (re)applied. A stronger or endless Speed is left alone. While the invisibility has
     * more than one grant left, ours is renewed at {@link #SPEED_REFRESH_AT_OR_BELOW_TICKS}; in the invisibility's
     * last {@link #SPEED_DURATION_TICKS} it is stretched once to end with it, after which both count down together.
     * 是否（重新）施加速度。更强或无限的速度保持不动。隐身剩余超过一次时长时，我们的速度在剩余
     * {@link #SPEED_REFRESH_AT_OR_BELOW_TICKS} 时续期；进入隐身最后 {@link #SPEED_DURATION_TICKS} 刻后只补齐一次，
     * 使其与隐身同时结束，此后两者同步倒数。
     */
    public static boolean refreshesSpeed(boolean present, int amplifier, boolean infinite, int duration,
                                         int wantedDuration) {
        if (wantedDuration <= 0) {
            return false;
        }
        if (!present || amplifier < SPEED_AMPLIFIER) {
            return true;
        }
        if (amplifier > SPEED_AMPLIFIER || infinite) {
            return false;
        }
        return wantedDuration < SPEED_DURATION_TICKS
                ? duration < wantedDuration
                : duration <= SPEED_REFRESH_AT_OR_BELOW_TICKS;
    }
}
