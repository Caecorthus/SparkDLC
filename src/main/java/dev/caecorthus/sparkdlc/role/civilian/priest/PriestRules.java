/*
 * Derived from StarRailExpress PriestHeavenManager, PriestRole and ModRoles at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.priest;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Priest rules (神父, owner 2026-12-09), a crossover role adapted from StarRailExpress's {@code priest}: a civilian
 * never dealt, made only from a living Time Keeper who holds the hidden trait 神的使命 God's Mission when the round is
 * down to that Time Keeper and exactly one other living civilian. The Priest walks through doors and blocks, pushes
 * nobody, and runs faster the longer it moves ({@link PriestMobility}); it types the {@link PriestLyrics#COUNT} lines
 * of the chant, then chants for {@link #CHANT_TICKS}; if nobody kills it meanwhile, the round clock is driven to zero
 * over {@link #ACCEL_TICKS} with everyone held still, and after {@link #FINALE_TICKS} more the passengers win. Every
 * number and pure decision of the sequence lives here. Safe on both sides.
 * 神父规则（所有者 2026-12-09），改编自 StarRailExpress {@code priest} 的联动职业：从不发放的平民，只由持有隐藏词条“神的使命”的
 * 存活计时员在对局只剩他与恰好一名其他存活平民时转变而来。神父能穿过门与方块、不推挤任何人，移动越久跑得越快
 * （{@link PriestMobility}）；他逐句打出 {@link PriestLyrics#COUNT} 句咏诵台词，随后咏诵 {@link #CHANT_TICKS}；期间若无人杀死
 * 他，对局时钟会在 {@link #ACCEL_TICKS} 内被推到零，所有人原地定住，再过 {@link #FINALE_TICKS} 后乘客获胜。流程的全部数值与
 * 纯判定都在这里。两端可用。
 */
public final class PriestRules {
    public static final Identifier ROLE_ID = SparkDLC.id("priest");
    /**
     * StarRailExpress's own colour (244, 232, 192) = #F4E8C0. A crossover role keeps its StarRailExpress identity
     * colour (owner 2026-12-08), so the ΔE00 ≥ 10 rule does not apply to it.
     * StarRailExpress 原版颜色 (244, 232, 192) = #F4E8C0。联动职业保留其残月身份色（所有者 2026-12-08），不适用 ΔE00 ≥ 10 规则。
     */
    public static final int ROLE_COLOR = 0xF4E8C0;
    /**
     * Replay cause of the Time Keeper → Priest role change (key
     * {@code replay.sparkdlc.role_changed.cause.sparkdlc.gods_mission}).
     * 计时员 → 神父这次身份变化的回放原因（键 {@code replay.sparkdlc.role_changed.cause.sparkdlc.gods_mission}）。
     */
    public static final Identifier CONVERSION_CAUSE = SparkDLC.id("gods_mission");

    /** The conversion is checked on world ticks where {@code time % INTERVAL == OFFSET}. / 每秒检查一次转变。 */
    public static final int CONVERSION_CHECK_INTERVAL = 20;
    public static final int CONVERSION_CHECK_OFFSET = 7;
    /** 25 s of chanting after the last line. / 打完最后一句后咏诵 25 秒。 */
    public static final int CHANT_TICKS = 25 * 20;
    /** 30 s in which the clock is driven to zero. / 时钟被推到零所用的 30 秒。 */
    public static final int ACCEL_TICKS = 30 * 20;
    /** In the last 15 s of the acceleration the state is synced every tick. / 加速的最后 15 秒每 tick 同步一次状态。 */
    public static final int LAST_DRAMATIC_TICKS = 15 * 20;
    /** 8 s at zero before the round ends. / 时钟归零后 8 秒对局结束。 */
    public static final int FINALE_TICKS = 8 * 20;
    /** Longest text a chant submission may carry, the upstream edit box's limit. / 一次咏诵提交的最长文本，即上游输入框的上限。 */
    public static final int MAX_CHANT_TEXT_LENGTH = 80;

    private PriestRules() {
    }

    public static boolean isPriest(@Nullable Role role) {
        return role != null && ROLE_ID.equals(role.identifier());
    }

    /**
     * The conversion's census rule: exactly one living Time Keeper holding the trait, and exactly one other living
     * civilian. / 转变的人数规则：恰好一名持有词条的存活计时员，以及恰好一名其他存活平民。
     */
    public static boolean canConvert(int missionTimeKeepers, int otherLivingCivilians) {
        return missionTimeKeepers == 1 && otherLivingCivilians == 1;
    }

    /**
     * The round clock {@code accelElapsed} ticks into the acceleration that began at {@code accelStartTime}:
     * StarRailExpress's cubic ease-out (fast first, slowing towards the end), exactly zero from {@link #ACCEL_TICKS} on.
     * 加速开始时时钟为 {@code accelStartTime}，加速进行了 {@code accelElapsed} tick 时的对局时钟：StarRailExpress 的三次缓出
     * （先快后慢），自 {@link #ACCEL_TICKS} 起恰为零。
     */
    public static int clockAt(int accelStartTime, int accelElapsed) {
        if (accelElapsed >= ACCEL_TICKS) {
            return 0;
        }
        float progress = Math.clamp(accelElapsed / (float) ACCEL_TICKS, 0.0F, 1.0F);
        float eased = 1.0F - (1.0F - progress) * (1.0F - progress) * (1.0F - progress);
        int start = Math.max(accelStartTime, 1);
        return Math.max(0, Math.round(start * (1.0F - eased)));
    }

    /** Whether the state is synced on this acceleration tick (every second tick, every tick in the last 15 s). */
    public static boolean syncsOnAccelTick(int accelElapsed) {
        return accelElapsed >= ACCEL_TICKS - LAST_DRAMATIC_TICKS || accelElapsed % 2 == 0;
    }
}
