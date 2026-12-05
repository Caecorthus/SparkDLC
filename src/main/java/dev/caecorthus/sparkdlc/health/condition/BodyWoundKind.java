package dev.caecorthus.sparkdlc.health.condition;

/**
 * What kind of wound a landed hit is, for the bleeding and fracture rolls ({@link BodyConditionRules}). Which hit is
 * which is the table of {@link BodyWoundKinds}. Pure. The declaration order is the order in which one tick's wounds
 * of a part are rolled.
 * 一次落下的受击属于哪一类伤口，用于出血与骨折的掷骰（{@link BodyConditionRules}）。哪一击属于哪一类见
 * {@link BodyWoundKinds} 的表。纯数据。声明顺序就是同一部位在同一刻的各类伤口的掷骰顺序。
 */
public enum BodyWoundKind {
    /** Knives, blades, swords, kunai, bites, thrown blades. / 刀、刃、剑、苦无、咬伤、投掷利刃。 */
    SHARP,
    /** Guns, bullets, pellets, projectiles, piercing rays. / 枪械、子弹、弹丸、投射物、穿透射线。 */
    BALLISTIC,
    /** Grenades, bombs, a blast's rays, shells, a backblast. / 手雷、炸弹、爆炸射线、炮弹、尾焰。 */
    BLAST,
    /** Bat, fists, hammers, thrown blunt things, falling blocks, anvils. / 球棒、拳头、锤、投掷钝器、下落方块、铁砧。 */
    BLUNT,
    /** Vanilla fall damage. / 原版摔落伤害。 */
    FALL,
    /** Everything else (choking, fire, an unknown reason). / 其余一切（窒息、火焰、未知死因）。 */
    OTHER
}
