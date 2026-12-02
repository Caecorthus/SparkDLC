package dev.caecorthus.sparkdlc.role.civilian.knight;

/**
 * Pure decisions of the Cross Sword in whoever's hand (owner 2026-12-01: "凡是单独作为物品永远不绑定角色", a
 * standalone item is never bound to a role). The duel is the Knight's skill and stays the Knight's; the sword is a
 * weapon for every living holder, and nothing here or in {@code CrossSwordStabService} reads the holder's role.
 * <ul>
 *   <li>Any living holder stabs any living player in reach, under the target rules the sword always had (faction
 *   protection asked with Wathe's KNIFE reason, Last Escape, 3 blocks).</li>
 *   <li>A <b>duel blow</b> is a blow between the two duelists of the active duel, in either direction
 *   ({@link #isDuelBlow}). It is what the sword always was: no cooldown, no trait lock, no parry. No seat is read, so
 *   a duel target who holds a sword strikes the Knight with it too.</li>
 *   <li>Every other blow is that of an ordinary blade: the trait weapon lock and the trait parry answer it, and one
 *   that costs what a kill costs puts the sword on Wathe's knife cooldown ({@link #coolsDown}), which is what keeps
 *   "no cooldown" a bonus of the duel.</li>
 * </ul>
 * 十字剑在任何持有者手中的纯判定（所有者 2026-12-01：“凡是单独作为物品永远不绑定角色”）。决斗是骑士的技能，仍属于骑士；
 * 而剑对每一名存活的持有者都是一把武器，这里与 {@code CrossSwordStabService} 都不读取持有者的职业。
 * <ul>
 *   <li>任何存活的持有者都能刺向距离内任意存活玩家，目标规则与十字剑一直以来的相同（以 Wathe 的 KNIFE 死因询问的阵营保护、
 *   脱险、3 格）。</li>
 *   <li><b>决斗一击</b>指当前决斗的两名决斗者之间的一击，方向不限（{@link #isDuelBlow}）。它与十字剑一直以来的表现相同：
 *   无冷却、不受词条武器封锁、不可被格挡。不读取席位，因此持剑的决斗目标同样可以用它攻击骑士。</li>
 *   <li>其余的一击与普通刀刃相同：词条的武器封锁与格挡会作答，付出击杀代价的一击让十字剑进入 Wathe 的小刀冷却
 *   （{@link #coolsDown}），“无冷却”因此仍是决斗独有的加成。</li>
 * </ul>
 */
public final class CrossSwordRules {
    private CrossSwordRules() {
    }

    /**
     * Whether a blow of a striker on a victim is a duel blow: both are duelists of the active duel and they are not
     * the same player. / 一击是否为决斗一击：出手者与受害者都是当前决斗的决斗者，且不是同一名玩家。
     */
    public static boolean isDuelBlow(boolean strikerIsDuelist, boolean victimIsDuelist, boolean samePlayer) {
        return strikerIsDuelist && victimIsDuelist && !samePlayer;
    }

    /**
     * Whether a blow puts the sword on cooldown: one outside the duel that costs what a kill costs (it killed, a
     * shield absorbed it whole, or it was parried). A duel blow never cools the sword (spec 无cd).
     * 一击是否让十字剑进入冷却：决斗之外、付出击杀代价的一击（击杀、被护盾整个吸收，或被格挡）。决斗一击永不让剑冷却
     * （规格“无cd”）。
     */
    public static boolean coolsDown(boolean duelBlow, boolean costsAKill) {
        return !duelBlow && costsAKill;
    }
}
