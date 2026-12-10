package dev.caecorthus.sparkdlc.economy;

/**
 * Coins the killer side earns for sabotage work and tablet links (owner, 2026-12-04). Pure.
 * 杀手阵营因破坏行动与平板互认获得的金币（所有者，2026-12-04）。纯函数。
 *
 * <p>The three sabotage rewards are 25 each since 2026-12-10 (owner: "破坏经济全部砍成 25"; they were 75 / 75 / 150).
 * The link pool is not sabotage income and kept its 150.
 * 三项破坏奖励自 2026-12-10 起都是 25（所有者：「破坏经济全部砍成 25」；原为 75 / 75 / 150）。互认奖池不属于破坏收入，
 * 仍是 150。</p>
 */
public final class KillerActionRewardRules {
    /** Prying a junction box open (lockpick, pry tool or a weapon hit). / 撬开一个接线箱（开锁器、撬锁工具或武器命中）。 */
    public static final int BOX_PRIED = 25;
    /** Hacking a pried junction box with the tablet. / 用平板入侵一个已撬开的接线箱。 */
    public static final int BOX_HACKED = 25;
    /** Triggering a sabotage from the tablet. / 在平板上触发一次破坏。 */
    public static final int SABOTAGE_TRIGGERED = 25;
    /** Split over the opening killer-faction size for each completed link. / 每完成一次互认，按开局杀手阵营人数均分。 */
    public static final int LINK_POOL = 150;

    private KillerActionRewardRules() {
    }

    /**
     * Coins each side of a completed link gets: {@link #LINK_POOL} / opening killer-faction size, rounded up. A size
     * below 1 (an older save resumed mid-round) counts as 1.
     * 完成互认后双方各得的金币：LINK_POOL / 开局杀手阵营人数，向上取整。人数小于 1（回合中途载入的旧存档）按 1 计。
     */
    public static int linkReward(int killerFactionSize) {
        int size = Math.max(1, killerFactionSize);
        return (LINK_POOL + size - 1) / size;
    }
}
