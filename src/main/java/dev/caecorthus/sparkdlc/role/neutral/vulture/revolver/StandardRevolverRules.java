package dev.caecorthus.sparkdlc.role.neutral.vulture.revolver;

/**
 * The Standard Revolver (制式左轮, owner 2026-12-13: "制式左轮：机制同左轮手枪，但是射击需要装弹"): Wathe's revolver, except that
 * a shot spends one loaded round and an empty gun only dry-clicks. Pure: no player, no world.
 * 制式左轮（所有者 2026-12-13：“制式左轮：机制同左轮手枪，但是射击需要装弹”）：即 Wathe 的左轮，只是每次射击消耗一发已装填的
 * 子弹，空枪只会空响。纯函数：没有玩家，也没有世界。
 */
public final class StandardRevolverRules {
    /**
     * Wathe's revolver cooldown (10 s), used only if Wathe's own table has no revolver entry when the Standard Revolver
     * copies it. / Wathe 左轮的冷却（10 秒），仅当制式左轮复制时 Wathe 自己的表中没有左轮条目才使用。
     */
    public static final int FALLBACK_COOLDOWN_TICKS = 200;
    /** The cylinder holds 6 rounds (owner 2026-12-13: 「制式左轮子弹上限为 6」). / 弹巢最多 6 发（所有者 2026-12-13：「制式左轮子弹上限为 6」）。 */
    public static final int MAX_ROUNDS = 6;

    private StandardRevolverRules() {
    }

    /** Loaded rounds kept within 0..{@link #MAX_ROUNDS}. / 已装填数限制在 0..{@link #MAX_ROUNDS} 之内。 */
    public static int clamp(int rounds) {
        return Math.max(0, Math.min(MAX_ROUNDS, rounds));
    }

    /** Whether one more round fits. / 是否还能再装一发。 */
    public static boolean canLoad(int loaded) {
        return loaded < MAX_ROUNDS;
    }

    /** A pull of the trigger fires only with a round loaded. / 只有装了子弹扣扳机才会开火。 */
    public static boolean fires(int loaded) {
        return loaded > 0;
    }

    /** Rounds left after a shot. / 射击后剩余的子弹。 */
    public static int afterShot(int loaded) {
        return clamp(loaded - 1);
    }

    /** Rounds after loading one, never past {@link #MAX_ROUNDS}. / 装填一发后的子弹数，不超过 {@link #MAX_ROUNDS}。 */
    public static int afterLoad(int loaded) {
        return clamp(clamp(loaded) + 1);
    }
}
