package dev.caecorthus.sparkdlc.health;

/**
 * Pure arithmetic of the body-health pool: no Minecraft state, usable from both sides and from plain unit tests.
 *
 * <p>Two maxima exist. {@link BodyPart#maxHealth()} is a part's BASE maximum, the same for everybody; each player
 * also has a current maximum per part, {@code 1..base × }{@link #MAX_SCALE}, kept by
 * {@link BodyHealthComponent#maxHealth(BodyPart)} (lowered by a field surgery, raised by a feature that scales a
 * player's pool, {@link BodyHealthComponent#scaleMaxAndFill}; restored on reset). Whatever means "this player's
 * maximum" takes the current one as a value or an array (indexed by {@link BodyPart#ordinal()}); the helpers named
 * after the base say so.</p>
 *
 * 部位血量池的纯算术：不涉及 Minecraft 状态，两端与普通单元测试均可使用。
 *
 * <p>上限有两种。{@link BodyPart#maxHealth()} 是部位的基础上限，对所有人相同；每名玩家另有每个部位的当前上限
 * {@code 1..基础上限 × }{@link #MAX_SCALE}，由 {@link BodyHealthComponent#maxHealth(BodyPart)} 保存（临时手术会降低它，
 * 缩放玩家血量池的功能会提高它，{@link BodyHealthComponent#scaleMaxAndFill}；重置时恢复）。凡是表示“该玩家的上限”之处都以
 * 数值或数组（以 {@link BodyPart#ordinal()} 为下标）接收当前上限；按基础上限计算的辅助方法会注明。</p>
 */
public final class BodyHealthRules {
    /** Sum of every part's BASE maximum (480). / 所有部位基础上限之和（480）。 */
    public static final int TOTAL_MAX = totalMax();
    /**
     * How far above its base a player's current maximum of a part may go: {@code base × MAX_SCALE}
     * ({@link #clampMax}, {@link #maxCeiling(int)}; the base is the part's own unless a game mode set a round base,
     * {@link #MAX_BASE}). Not saved and not on the wire as such; a saved maximum is read back within its base's
     * ceiling, so lowering it would cut raised maxima down on the next load.
     * 玩家某部位当前上限最多可高出基础上限多少：{@code 基础上限 × MAX_SCALE}（{@link #clampMax}、{@link #maxCeiling(int)}；
     * 基础上限即部位自身的数值，除非游戏模式设定了对局基础上限，{@link #MAX_BASE}）。它本身不保存也不上线路；存档的上限读回时
     * 限制在其基础上限对应的最高值之内，因此调低它会在下一次读取时削低已提高的上限。
     */
    public static final int MAX_SCALE = 10;
    /**
     * The highest base maximum a game mode may give a part for a round ({@code BodyHealthComponent#setBaseMaxHealth}).
     * 游戏模式在一局中可以给予某个部位的最高基础上限（{@code BodyHealthComponent#setBaseMaxHealth}）。
     */
    public static final int MAX_BASE = 1000;

    private BodyHealthRules() {
    }

    /** {@code value} limited to {@code 0..part.maxHealth()}, the BASE maximum. / 把 {@code value} 限制在基础上限 {@code 0..part.maxHealth()}。 */
    public static int clamp(BodyPart part, int value) {
        return clampTo(part.maxHealth(), value);
    }

    /**
     * {@code value} limited to {@code 0..max}, e.g. a player's current maximum. The bound comes first, as in
     * {@link #clamp(BodyPart, int)}; the name differs from it so that two plain ints cannot be read in the wrong order
     * by analogy.
     * 把 {@code value} 限制在 {@code 0..max}（例如玩家的当前上限）。与 {@link #clamp(BodyPart, int)} 一样上限在前；名字与之不同，
     * 以免两个普通 int 参数被类推成错误的顺序。
     */
    public static int clampTo(int max, int value) {
        return Math.clamp(value, 0, Math.max(0, max));
    }

    /**
     * Whether {@code value} is a health this part can hold as it is against its BASE maximum.
     * {@code value} 按基础上限是否无需限幅即为该部位的合法血量。
     */
    public static boolean isInRange(BodyPart part, int value) {
        return isWithin(part.maxHealth(), value);
    }

    /**
     * Whether {@code value} is in {@code 0..max}; the bound first, as in {@link #isInRange(BodyPart, int)} and
     * {@link #clampTo}.
     * {@code value} 是否在 {@code 0..max} 之内；与 {@link #isInRange(BodyPart, int)} 及 {@link #clampTo} 一样上限在前。
     */
    public static boolean isWithin(int max, int value) {
        return value >= 0 && value <= max;
    }

    /**
     * A current maximum for {@code part} limited to {@code 1..}{@link #maxCeiling}: never above the base ×
     * {@link #MAX_SCALE}, never 0 (a part at 0 health is destroyed, a part that cannot be healed at all would be
     * destroyed for good).
     * 把 {@code part} 的当前上限限制在 {@code 1..}{@link #maxCeiling}：不超过基础上限 × {@link #MAX_SCALE}，也不为 0（血量为 0
     * 的部位即被打废，上限为 0 的部位将永远无法治疗）。
     */
    public static int clampMax(BodyPart part, int max) {
        return Math.clamp(max, 1, maxCeiling(part));
    }

    /**
     * The highest current maximum {@code part} may have: its base × {@link #MAX_SCALE}.
     * {@code part} 当前上限的最高值：其基础上限 × {@link #MAX_SCALE}。
     */
    public static int maxCeiling(BodyPart part) {
        return maxCeiling(part.maxHealth());
    }

    /**
     * The highest current maximum above a base maximum {@code base} (a part's own, or a player's round base,
     * {@code BodyHealthComponent#baseMaxHealth}): {@code base × }{@link #MAX_SCALE}.
     * 基础上限为 {@code base}（部位自身的数值，或玩家的对局基础上限，{@code BodyHealthComponent#baseMaxHealth}）时当前上限的
     * 最高值：{@code base × }{@link #MAX_SCALE}。
     */
    public static int maxCeiling(int base) {
        return base * MAX_SCALE;
    }

    /**
     * {@code part}'s base maximum scaled by {@code factor}, rounded half up ({@code 35 × 1.5 = 52.5 → 53}), then
     * limited like any current maximum ({@link #clampMax}). {@code factor} must be a finite positive number.
     * {@code part} 的基础上限乘以 {@code factor}，四舍五入（{@code 35 × 1.5 = 52.5 → 53}），再与任何当前上限一样限幅
     * （{@link #clampMax}）。{@code factor} 必须是有限正数。
     */
    public static int scaledMax(BodyPart part, double factor) {
        return scaledMax(part.maxHealth(), factor);
    }

    /**
     * A base maximum {@code base} (a part's own, or a player's round base) scaled by {@code factor}, rounded half up,
     * then limited to {@code 1..}{@link #maxCeiling(int)}. {@code factor} must be a finite positive number.
     * 基础上限 {@code base}（部位自身的数值，或玩家的对局基础上限）乘以 {@code factor}，四舍五入，再限制在
     * {@code 1..}{@link #maxCeiling(int)}。{@code factor} 必须是有限正数。
     */
    public static int scaledMax(int base, double factor) {
        if (!(factor > 0.0) || Double.isInfinite(factor)) {
            throw new IllegalArgumentException("a maximum is scaled by a finite positive factor: " + factor);
        }
        double scaled = base * factor;
        return Math.clamp(scaled >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) Math.floor(scaled + 0.5),
                1, maxCeiling(base));
    }

    /** A round base maximum limited to {@code 1..}{@link #MAX_BASE}. / 把对局基础上限限制在 {@code 1..}{@link #MAX_BASE}。 */
    public static int clampBase(int base) {
        return Math.clamp(base, 1, MAX_BASE);
    }

    /**
     * Every part's BASE maximum, indexed by {@link BodyPart#ordinal()}; a new array each call.
     * 每个部位的基础上限，以 {@link BodyPart#ordinal()} 为下标；每次返回新数组。
     */
    public static int[] baseMax() {
        BodyPart[] parts = BodyPart.values();
        int[] max = new int[parts.length];
        for (BodyPart part : parts) {
            max[part.ordinal()] = part.maxHealth();
        }
        return max;
    }

    /** Sum of {@code values}. / {@code values} 之和。 */
    public static int total(int[] values) {
        int total = 0;
        for (int value : values) {
            total += value;
        }
        return total;
    }

    /**
     * The points a heal of {@code points} adds to a part at {@code health} under {@code max}: {@code 0..points}, never
     * past {@code max}, 0 for a non-positive heal or a part already at or above its maximum.
     * 对血量为 {@code health}、上限为 {@code max} 的部位治疗 {@code points} 点时实际增加的点数：{@code 0..points}，不超过
     * {@code max}；治疗量非正或部位已达上限时为 0。
     */
    public static int healed(int health, int max, int points) {
        if (points <= 0 || health >= max) {
            return 0;
        }
        return Math.min(points, max - Math.max(0, health));
    }

    private static int totalMax() {
        return total(baseMax());
    }
}
