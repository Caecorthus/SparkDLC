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
     * them in all. The ward itself has no parts (owner 2026-12-13: "护盾不分身体部位"); this only says where the
     * rest of the hit lands. The ward takes the points one at a time, each from the part with the largest
     * {@code points / (2 × taken + 1)} (the highest-averages rule of Sainte-Laguë; a tie goes to the earlier part),
     * never more from a part than it has. So:
     * <ul>
     *     <li>the result sums to exactly the total minus {@code soaked}, and every part loses its proportional share
     *     to within a point;</li>
     *     <li>a larger ward never leaves more on any part: the points are taken in one fixed order, of which a
     *     larger ward only takes more. (Rounding each part's share separately does not have this property: one more
     *     point of ward could then put a point back on a part.)</li>
     * </ul>
     * 灵障总共承受了 {@code soaked} 点之后，每个部位 {@code points} 点的受击各自还剩多少。灵障本身不分部位（所有者 2026-12-13：
     * “护盾不分身体部位”）；这里只说明受击剩余的部分落在哪里。灵障一次扣一点，每次都从 {@code points / (2 × 已扣 + 1)} 最大的
     * 部位扣（圣拉古最高均数法；相同时取靠前的部位），且从不超过该部位本身的点数。因此：
     * <ul>
     *     <li>结果之和恰为总量减去 {@code soaked}，每个部位扣除的量与其按比例应扣的量相差不到一点；</li>
     *     <li>灵障越大，任何部位剩下的都不会更多：各点按一个固定的顺序被扣除，更大的灵障只是沿着它多扣一些。（各部位分别对自己的
     *     份额取整就没有这个性质：灵障多一点，反而可能让某个部位多挨一点。）</li>
     * </ul>
     */
    public static int[] remaining(int[] points, int soaked) {
        int[] rest = new int[points.length];
        long total = 0;
        int struck = 0;
        for (int part = 0; part < points.length; part++) {
            rest[part] = Math.max(0, points[part]);
            total += rest[part];
            if (rest[part] > 0) {
                struck++;
            }
        }
        long take = Math.max(0L, Math.min(soaked, total));
        if (take == 0) {
            return rest;
        }
        if (take == total || struck == 1) {
            // Everything, or the one part there is. / 全部扣完，或只有一个部位可扣。
            for (int part = 0; part < rest.length; part++) {
                rest[part] -= (int) Math.min(rest[part], take);
            }
            return rest;
        }
        int[] taken = new int[rest.length];
        for (long point = 0; point < take; point++) {
            int next = -1;
            for (int part = 0; part < rest.length; part++) {
                if (taken[part] >= Math.max(0, points[part])) {
                    continue;
                }
                // points[part] / (2 taken[part] + 1) > points[next] / (2 taken[next] + 1), cross-multiplied.
                // 交叉相乘比较 points[part] / (2 taken[part] + 1) 与 points[next] / (2 taken[next] + 1)。
                if (next < 0 || (long) points[part] * (2L * taken[next] + 1)
                        > (long) points[next] * (2L * taken[part] + 1)) {
                    next = part;
                }
            }
            taken[next]++;
            rest[next]--;
        }
        return rest;
    }
}
