package dev.caecorthus.sparkdlc.health.ward;

/**
 * The arithmetic of the ward ({@link WardComponent}), pure. The unit is the body point of the body-health pool.
 * 灵障（{@link WardComponent}）的算术，纯函数。单位是部位血量池的部位伤害点。
 */
public final class WardRules {
    private WardRules() {
    }

    /**
     * A stored amount: never below 0, and no upper limit but the int's own (owner 2026-12-13: "护盾无上限").
     * 存储的数值：不低于 0，除 int 自身之外没有上限（所有者 2026-12-13：“护盾无上限”）。
     */
    public static int clamp(long points) {
        return (int) Math.clamp(points, 0L, (long) Integer.MAX_VALUE);
    }

    /**
     * {@code ward} after {@code points} are added to it (negative: taken away), saturating at both ends.
     * 给 {@code ward} 加上 {@code points}（负数即扣除）之后的值，两端饱和。
     */
    public static int added(int ward, int points) {
        return clamp((long) Math.max(0, ward) + points);
    }

    /**
     * How much of a hit of {@code incoming} body points a ward of {@code ward} takes: all of it while the ward lasts
     * (owner 2026-12-13: "护盾可以百分百吸收伤害（直到失效）"), so the smaller of the two.
     * {@code ward} 点灵障从一次 {@code incoming} 点的受击中承受多少：灵障尚存时全部承受（所有者 2026-12-13：“护盾可以百分百吸收
     * 伤害（直到失效）”），即两者中较小的一个。
     */
    public static int soaked(int ward, int incoming) {
        return Math.max(0, Math.min(ward, incoming));
    }

    /**
     * What is left on each part of a hit of {@code points} body points per part once the ward took {@code soaked} of
     * them in all: every part loses its proportional share (rounded down), and what rounding left over is taken from
     * the parts in order, so the result sums to exactly the total minus {@code soaked} and no part goes below 0. The
     * ward itself has no parts (owner 2026-12-13: "护盾不分身体部位"); this only says where the rest of the hit lands.
     * 灵障总共承受了 {@code soaked} 点之后，每个部位 {@code points} 点的受击各自还剩多少：每个部位按比例扣除（向下取整），取整剩下的
     * 部分按顺序从各部位扣除，因此结果之和恰为总量减去 {@code soaked}，且没有部位低于 0。灵障本身不分部位（所有者 2026-12-13：
     * “护盾不分身体部位”）；这里只说明受击剩余的部分落在哪里。
     */
    public static int[] remaining(int[] points, int soaked) {
        int[] rest = new int[points.length];
        long total = 0;
        for (int part = 0; part < points.length; part++) {
            rest[part] = Math.max(0, points[part]);
            total += rest[part];
        }
        long take = Math.max(0L, Math.min(soaked, total));
        if (take == 0 || total == 0) {
            return rest;
        }
        long taken = 0;
        for (int part = 0; part < rest.length; part++) {
            int share = (int) (take * rest[part] / total);
            rest[part] -= share;
            taken += share;
        }
        for (int part = 0; part < rest.length && taken < take; part++) {
            int more = (int) Math.min(rest[part], take - taken);
            rest[part] -= more;
            taken += more;
        }
        return rest;
    }
}
