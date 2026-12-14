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

    private StandardRevolverRules() {
    }

    /**
     * Loaded rounds read from a stack, never below 0. No upper bound: the owner set no cylinder size, and every round is
     * bought one at a time.
     * 从物品堆读取的已装填数，不小于 0。没有上限：所有者未规定弹巢容量，每发子弹都是单独购买的。
     */
    public static int clamp(int rounds) {
        return Math.max(0, rounds);
    }

    /** A pull of the trigger fires only with a round loaded. / 只有装了子弹扣扳机才会开火。 */
    public static boolean fires(int loaded) {
        return loaded > 0;
    }

    /** Rounds left after a shot. / 射击后剩余的子弹。 */
    public static int afterShot(int loaded) {
        return clamp(loaded - 1);
    }

    /** Rounds after loading one (saturating). / 装填一发后的子弹数（饱和不溢出）。 */
    public static int afterLoad(int loaded) {
        return loaded >= Integer.MAX_VALUE ? Integer.MAX_VALUE : clamp(loaded + 1);
    }
}
