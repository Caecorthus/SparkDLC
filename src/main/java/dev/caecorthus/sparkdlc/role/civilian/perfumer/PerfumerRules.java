package dev.caecorthus.sparkdlc.role.civilian.perfumer;

/**
 * Pure Perfumer tuning and predicates shared by its server and client seams.
 * 调香师的纯数值与判断集中在这里，服务端与客户端接线只消费这些稳定规则。
 */
public final class PerfumerRules {
    public static final String ROLE_ID = "sparkdlc:perfumer";
    public static final String PERFUME_ESSENCE_ID = "sparkdlc:perfume_essence";
    public static final String COLOGNE_ID = "sparkdlc:cologne";

    public static final int ROLE_COLOR = 0xF2A4A4;
    public static final int BLOODY_OUTLINE_COLOR = 0xC13838;
    public static final int CORPSE_OUTLINE_COLOR = 0xD8D8D8;
    public static final int PERFUME_ESSENCE_PRICE = 100;
    public static final int COLOGNE_PRICE = 50;
    public static final int TASK_REWARD = 50;

    public static final double VISIBLE_OUTLINE_RANGE_BLOCKS = 12.0D;
    public static final double WALL_OUTLINE_RANGE_BLOCKS = 4.0D;
    public static final double CORPSE_SANITY_RANGE_BLOCKS = 4.0D;
    public static final double COLOGNE_RANGE_BLOCKS = 3.0D;

    public static final int COLOGNE_DURATION_TICKS = 200;
    public static final int COLOGNE_PULSE_INTERVAL_TICKS = 20;
    public static final float COLOGNE_MOOD_PER_PULSE = 0.05F;
    public static final float MAX_MOOD = 1.0F;

    private PerfumerRules() {
    }

    public static boolean isWithinVisibleOutlineRange(double squaredDistance) {
        return isWithinRange(squaredDistance, VISIBLE_OUTLINE_RANGE_BLOCKS);
    }

    public static boolean isWithinWallOutlineRange(double squaredDistance) {
        return isWithinRange(squaredDistance, WALL_OUTLINE_RANGE_BLOCKS);
    }

    public static boolean isWithinCorpseSanityRange(double squaredDistance) {
        return isWithinRange(squaredDistance, CORPSE_SANITY_RANGE_BLOCKS);
    }

    public static boolean isWithinCologneRange(double squaredDistance) {
        return isWithinRange(squaredDistance, COLOGNE_RANGE_BLOCKS);
    }

    public static boolean shouldOutlinePlayer(double squaredDistance, boolean hasLineOfSight) {
        return hasLineOfSight
                ? isWithinVisibleOutlineRange(squaredDistance)
                : isWithinWallOutlineRange(squaredDistance);
    }

    /**
     * Whether {@link #shouldOutlinePlayer} can be true at this distance for some line-of-sight answer. False lets a
     * caller skip every other check, the raycast included.
     * 在该距离下，{@link #shouldOutlinePlayer} 是否可能对某个视线结果为真。为 false 时调用方可跳过其余全部检查（包括射线检测）。
     */
    public static boolean canOutlineAtDistance(double squaredDistance) {
        return shouldOutlinePlayer(squaredDistance, true) || shouldOutlinePlayer(squaredDistance, false);
    }

    /**
     * Whether line of sight changes {@link #shouldOutlinePlayer} at this distance. When false, the rule gives the same
     * answer for either value, so a caller need not raycast.
     * 在该距离下视线是否会改变 {@link #shouldOutlinePlayer} 的结果。为 false 时无论传入哪个值结果都相同，调用方无需做射线检测。
     */
    public static boolean outlineDependsOnLineOfSight(double squaredDistance) {
        return shouldOutlinePlayer(squaredDistance, true) != shouldOutlinePlayer(squaredDistance, false);
    }

    /**
     * Returns one extra copy of the baseline drain whenever at least one corpse is nearby.
     * 附近尸体无论有几具都只额外结算一份基础理智下降，避免叠加。
     */
    public static float extraCorpseMoodDrain(float baselineMoodDrain, int nearbyCorpseCount) {
        return nearbyCorpseCount > 0 ? baselineMoodDrain : 0.0F;
    }

    public static float applyCologneMoodPulse(float currentMood) {
        return Math.min(MAX_MOOD, currentMood + COLOGNE_MOOD_PER_PULSE);
    }

    /**
     * Perfume Essence gate: a living user and another living player. Owner 2026-11-30: use never reads the role, so
     * the rule takes no "is a Perfumer" input; whoever holds the essence can mark with it.
     * 香精的使用判定：存活的使用者与另一名存活玩家。owner 2026-11-30：使用从不读取身份，因此本规则没有“是否调香师”这一输入；
     * 谁持有香精谁就能标记。
     */
    public static boolean canApplyPerfumeEssence(
            boolean userAlive,
            boolean targetAlive,
            boolean samePlayer
    ) {
        return userAlive && targetAlive && !samePlayer;
    }

    /**
     * Cologne gate: a living user on themself, or on a living player in sight within three blocks. Owner 2026-11-30:
     * use never reads the role, so the rule takes no "is a Perfumer" input.
     * 古龙水的使用判定：存活的使用者对自己使用，或对三格内视线无阻挡的存活玩家使用。owner 2026-11-30：使用从不读取身份，
     * 因此本规则没有“是否调香师”这一输入。
     */
    public static boolean canApplyCologne(
            boolean userAlive,
            boolean targetAlive,
            boolean samePlayer,
            double squaredDistance,
            boolean hasLineOfSight
    ) {
        return userAlive
                && targetAlive
                && (samePlayer || hasLineOfSight && isWithinCologneRange(squaredDistance));
    }

    private static boolean isWithinRange(double squaredDistance, double rangeBlocks) {
        return squaredDistance <= rangeBlocks * rangeBlocks;
    }
}
