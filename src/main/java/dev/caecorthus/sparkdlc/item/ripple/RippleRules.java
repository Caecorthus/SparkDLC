/*
 * Derived from StarRailExpress HamoonItem at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.ripple;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import net.minecraft.util.Identifier;

/**
 * Stable numbers and pure decisions of the Ripple (波纹之力; owner 2026-12-09: "右键使用，将半径5格内的玩家拉向自己，并使其
 * 缓慢I 5秒、理智提高30%。使用冷却1分钟"). Nothing here reads a role.
 * 波纹之力的稳定数值与纯判定（所有者 2026-12-09）。此处不读取任何职业。
 */
public final class RippleRules {
    public static final Identifier ITEM_ID = SparkDlcItems.RIPPLE_ID;

    /** Reach, feet to feet in all three axes; walls do not stop it. / 作用半径，三轴脚到脚的距离；墙挡不住。 */
    public static final double RADIUS = 5.0D;
    public static final int SLOWNESS_TICKS = 5 * 20;
    /** Slowness I. / 缓慢 I。 */
    public static final int SLOWNESS_AMPLIFIER = 0;
    /** Sanity gained: 30 points of the whole bar, capped at full. / 提高的理智：整条的 30%，封顶为满。 */
    public static final float MOOD_GAIN = 0.30F;
    /** Horizontal speed of the pull. / 拉拽的水平速度。 */
    public static final double PULL_SPEED = 1.15D;
    /** Upward speed given to a pulled player who stands on the ground. / 站在地面上的被拉玩家获得的向上速度。 */
    public static final double PULL_LIFT = 0.28D;
    /** Item cooldown after a use. / 使用后的物品冷却。 */
    public static final int USE_COOLDOWN_TICKS = 60 * 20;

    private RippleRules() {
    }

    /** Inside the sphere, its surface included. / 在球内，含球面。 */
    public static boolean inReach(double squaredDistance) {
        return squaredDistance <= RADIUS * RADIUS;
    }

    public static float moodAfter(float mood) {
        return Math.min(1.0F, mood + MOOD_GAIN);
    }

    /**
     * Velocity of a pulled player: {@link #PULL_SPEED} straight towards the user on the horizontal plane, plus
     * {@link #PULL_LIFT} when he stands on the ground, his own vertical speed otherwise. A player on the user's very
     * spot is sent the way StarRailExpress sends him (behind the user's facing).
     * 被拉玩家的速度：水平面上以 {@link #PULL_SPEED} 直指使用者；站在地面上时再加 {@link #PULL_LIFT}，否则保留他自己的垂直速度。
     * 与使用者完全重合的玩家按 StarRailExpress 的方式处理（送往使用者朝向的反方向）。
     */
    public static double[] pullVelocity(double dx, double dz, float userYaw, boolean onGround, double verticalSpeed) {
        double lengthSquared = dx * dx + dz * dz;
        if (lengthSquared < 1.0E-4D) {
            double yaw = Math.toRadians(userYaw);
            dx = Math.sin(yaw);
            dz = -Math.cos(yaw);
            lengthSquared = 1.0D;
        }
        double scale = PULL_SPEED / Math.sqrt(lengthSquared);
        return new double[] {dx * scale, onGround ? PULL_LIFT : verticalSpeed, dz * scale};
    }
}
