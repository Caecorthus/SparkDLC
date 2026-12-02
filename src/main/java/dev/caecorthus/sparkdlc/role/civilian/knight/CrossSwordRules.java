package dev.caecorthus.sparkdlc.role.civilian.knight;

/**
 * Pure decisions of the Cross Sword in whoever's hand. Two owner rules meet here: a standalone item is never bound
 * to a role (2026-12-01, "凡是单独作为物品永远不绑定角色"), and the sword works only between the two duelists of a
 * duel (2026-12-02, "只在双方决斗有效"). So the sword reads the duel, never a role and never a seat of the duel; the
 * duel itself is the Knight's skill and stays the Knight's.
 * <ul>
 *   <li>A <b>duel blow</b> is a blow between the two duelists of the active duel, in either direction
 *   ({@link #isDuelBlow}). Only a duel blow harms: the stab, and in body-health mode the plain click as a hit on the
 *   pool. It has no cooldown, no trait weapon lock and no parry, whoever of the two holds the sword, so a duel
 *   target who holds a sword strikes the Knight with it too.</li>
 *   <li>Every other blow harms nobody and costs nothing: a third player who holds a sword can do nothing with it
 *   against anyone, nor a duelist against a third party. The stab is refused; the click is what it was for a
 *   holder outside the duel before any holder could use the sword ({@link #clickLands}).</li>
 * </ul>
 * 十字剑在任何持有者手中的纯判定。所有者的两条规则在此交汇：单独作为物品永远不绑定角色（2026-12-01，“凡是单独作为物品永远
 * 不绑定角色”），以及十字剑只在决斗双方之间有效（2026-12-02，“只在双方决斗有效”）。因此十字剑读取的是决斗，从不读取职业，也不
 * 读取决斗中的席位；决斗本身是骑士的技能，仍属于骑士。
 * <ul>
 *   <li><b>决斗一击</b>指当前决斗的两名决斗者之间的一击，方向不限（{@link #isDuelBlow}）。只有决斗一击才造成伤害：刺击，以及
 *   部位血量模式下作为血量池受击的普通左键。它无冷却、不受词条武器封锁、不可被格挡，两人中谁持剑都一样，因此持剑的决斗目标同样
 *   可以用它攻击骑士。</li>
 *   <li>其余的一击不伤害任何人，也不付出任何代价：持剑的第三人对谁都无能为力，决斗者对第三人同样如此。刺击被拒绝；左键则与
 *   “任何持有者都能用剑”之前、决斗之外的持有者的左键相同（{@link #clickLands}）。</li>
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
     * Whether Wathe lets the sword's left click through as an attack. Where the body-health pool covers the victim
     * the click is a 0.5 hit, so it lands only as a duel blow. Everywhere else it is the knife's shove (knockback,
     * no damage) the sword always had, for every holder: Wathe's per-tick self-call that grants the shove's
     * knockback, and a victim the pool does not cover (health mode off, or a player outside the round).
     * Wathe 是否把十字剑的左键作为一次攻击放行。部位血量池覆盖受害者时左键是一次 0.5 的受击，因此只作为决斗一击落下。其余情况
     * 下它是十字剑一直以来的小刀推击（击退、无伤害），对每名持有者都一样：Wathe 每刻发起、决定推击击退的自询问，以及血量池不覆盖
     * 的受害者（血量模式关闭，或对局之外的玩家）。
     */
    public static boolean clickLands(boolean selfCall, boolean poolCoversVictim, boolean duelBlow) {
        return selfCall || !poolCoversVictim || duelBlow;
    }
}
