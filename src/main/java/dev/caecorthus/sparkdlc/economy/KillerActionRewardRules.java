package dev.caecorthus.sparkdlc.economy;

/**
 * Coins the killer side earns for sabotage work (owner, 2026-12-04). Pure.
 * 杀手阵营因破坏行动获得的金币（所有者，2026-12-04）。纯函数。
 *
 * <p>The three sabotage rewards are 25 each since 2026-12-10 (owner: "破坏经济全部砍成 25"; they were 75 / 75 / 150).
 * A completed tablet link pays nothing since the same day (owner: "互认的经济可以删了"; it was a pool of 150 split
 * over the opening killer-faction size).
 * 三项破坏奖励自 2026-12-10 起都是 25（所有者：「破坏经济全部砍成 25」；原为 75 / 75 / 150）。同日起完成平板互认不再发放
 * 金币（所有者：「互认的经济可以删了」；原为 150 奖池按开局杀手阵营人数均分）。</p>
 */
public final class KillerActionRewardRules {
    /** Prying a junction box open (lockpick, pry tool or a weapon hit). / 撬开一个接线箱（开锁器、撬锁工具或武器命中）。 */
    public static final int BOX_PRIED = 25;
    /** Hacking a pried junction box with the tablet. / 用平板入侵一个已撬开的接线箱。 */
    public static final int BOX_HACKED = 25;
    /** Triggering a sabotage from the tablet. / 在平板上触发一次破坏。 */
    public static final int SABOTAGE_TRIGGERED = 25;

    private KillerActionRewardRules() {
    }
}
