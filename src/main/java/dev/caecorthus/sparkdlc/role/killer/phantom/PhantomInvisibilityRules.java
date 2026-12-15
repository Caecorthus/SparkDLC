package dev.caecorthus.sparkdlc.role.killer.phantom;

import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * What an invisible Phantom gets (owner, 2026-12-04): no highlight of any kind outside the Final Moment, and Speed III.
 * Owner, 2026-12-14: psycho mode voids that Speed for as long as it lasts ({@link #psychoVoidsSpeed}); the invisibility
 * and the highlight rule are untouched.
 * "Invisible" is the vanilla invisibility flag, whatever gave it (the Phantom's own ability key or another Phantom's
 * backpack); the flag is synced with the entity, so both sides ask the same question. Owner decision 2026-12-11: the
 * instinct and outline mixins also let a living killer teammate with the instinct on (hold or toggle) through, so it
 * still sees Wathe's red teammate outline; this rule itself stays viewer-free for the other vision modes (Blind,
 * Undercover thermal) and for registered reveals.
 * 隐身幽灵的加强（所有者，2026-12-04）：终局时刻以外不会被任何形式高亮，并获得速度 III。
 * 所有者 2026-12-14：疯魔期间这份速度失效（{@link #psychoVoidsSpeed}）；隐身本身与高亮规则不变。
 * “隐身”指原版隐身标记，无论来源（幽灵自身按键或另一名幽灵的背包）；该标记随实体同步，因此两端判定一致。
 * 所有者 2026-12-11 决定：本能与描边 mixin 还会对本能键开启（按住或切换）的存活杀手队友放行，使其仍能看到 Wathe 的红色队友描边；
 * 本规则本身不读取观察者，继续供其他视野模式（盲人、卧底热成像）与已注册的揭示条件使用。
 */
public final class PhantomInvisibilityRules {
    /** Speed III. / 速度 III。 */
    public static final int SPEED_AMPLIFIER = 2;
    /** Length of one Speed grant while the invisibility lasts longer. / 隐身剩余更久时单次速度的时长。 */
    public static final int SPEED_DURATION_TICKS = 40;
    /** A grant is renewed once this much of it is left. / 单次速度剩余这么多时续期。 */
    public static final int SPEED_REFRESH_AT_OR_BELOW_TICKS = 20;

    /** How far a grant's remaining time may differ from what its age predicts. / 速度剩余时间与按发放时刻推算值的容许偏差。 */
    public static final int OWN_GRANT_TOLERANCE_TICKS = 1;

    /** See {@link #registerReveal}. / 见 {@link #registerReveal}。 */
    private static final List<Predicate<Entity>> REVEALS = new CopyOnWriteArrayList<>();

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
     * which reveals everyone, and except where a registered reveal shows it ({@link #registerReveal}).
     * 目标的一切高亮是否被压制：隐身幽灵会被压制，终局时刻除外（终局时刻会显示所有人），已注册的揭示条件显示它时也除外
     * （{@link #registerReveal}）。
     */
    public static boolean suppressesHighlight(@Nullable Entity target) {
        return isInvisiblePhantom(target) && !SparkTraitsApi.isFinalMomentActive(target.getWorld())
                && !isRevealed(target);
    }

    /**
     * Adds a reveal: while it answers true for an invisible Phantom, that Phantom may be highlighted like any other
     * invisible player. For a rule that depends on who is looking, which this common class cannot know: the client
     * registers it and answers for its own local viewer (the Decree Mage's 禁止隐身 domain,
     * {@code DecreeOutline#revealsInvisible}). Nothing registers on a dedicated server, where nothing asks either.
     * Call once at start-up; a reveal is never removed.
     * 添加一个揭示条件：它对某名隐身幽灵回答 true 期间，该幽灵可以像其他隐身玩家一样被高亮。用于取决于“谁在看”的规则——这个通用类
     * 无法得知观察者：由客户端注册，并针对自己的本地观察者作答（律令法师的“禁止隐身”领域，{@code DecreeOutline#revealsInvisible}）。
     * 独立服务端上没有任何注册，那里也没有任何调用方。在启动时调用一次；揭示条件从不移除。
     */
    public static void registerReveal(Predicate<Entity> reveal) {
        REVEALS.add(Objects.requireNonNull(reveal, "reveal"));
    }

    private static boolean isRevealed(Entity target) {
        for (Predicate<Entity> reveal : REVEALS) {
            if (reveal.test(target)) {
                return true;
            }
        }
        return false;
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

    /**
     * Owner, 2026-12-14: while the Phantom is in psycho mode (Wathe's psycho ticks running, whatever started it), the
     * invisibility gives no Speed. Nothing new is granted and the grant still running is taken back at once; the
     * grants resume if the invisibility outlasts the psycho mode.
     * 所有者 2026-12-14：幽灵处于疯魔（Wathe 的疯魔计时在走，无论由什么开启）期间，隐身不给速度。不再发放，尚未到期的那一次
     * 立刻收回；若隐身比疯魔更久，疯魔结束后恢复发放。
     */
    public static boolean psychoVoidsSpeed(int psychoTicks) {
        return psychoTicks > 0;
    }

    /**
     * Whether the Speed a Phantom has now is the grant this feature made {@code elapsedTicks} ago for
     * {@code grantedTicks}: same level, finite, and exactly as old as that grant. Anything else (another source's
     * stronger, longer or endless Speed that replaced ours) is not ours to take back.
     * 幽灵当前的速度是否就是本功能在 {@code elapsedTicks} 刻前发放的那一次（时长 {@code grantedTicks}）：等级相同、有限时长，
     * 且剩余时间与发放时刻吻合。其余情况（其他来源更强、更久或无限的速度顶替了我们的）都不归我们收回。
     */
    public static boolean isOwnGrant(int amplifier, boolean infinite, int duration, int grantedTicks,
                                     long elapsedTicks) {
        if (amplifier != SPEED_AMPLIFIER || infinite || elapsedTicks < 0 || elapsedTicks >= grantedTicks) {
            return false;
        }
        return Math.abs(duration - (grantedTicks - elapsedTicks)) <= OWN_GRANT_TOLERANCE_TICKS;
    }
}
