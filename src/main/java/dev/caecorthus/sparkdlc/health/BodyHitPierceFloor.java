package dev.caecorthus.sparkdlc.health;

/**
 * The least number of shield layers a hit pierces because of who deals it rather than what weapon deals it
 * ({@link BodyDamageService#registerPierceFloor}): the hit's pierce budget at the shield stage is the largest of its
 * own {@link BodyHit#pierce()} and every floor, so a floor never stacks on a weapon that already pierces as much or
 * more. Asked once per hit, before the immunities; never about a condition's damage, which asks no rule. A rule only
 * reads the hit; it changes nothing, and answers 0 for a hit it has no say in.
 * 一次受击因出手者是谁（而非用什么武器）至少击穿的护盾层数（{@link BodyDamageService#registerPierceFloor}）：护盾阶段这一击的
 * 穿透额度取其自身的 {@link BodyHit#pierce()} 与所有下限中的最大值，因此下限从不叠加在本已穿透同样多或更多层的武器上。每次
 * 受击在询问免疫之前询问一次；伤病伤害不询问任何规则，因此也不询问它。规则只读取这一击，不改变任何东西；与之无关的受击答 0。
 */
@FunctionalInterface
public interface BodyHitPierceFloor {
    /** At least how many layers {@code hit} pierces, 0 for none. / {@code hit} 至少击穿多少层，0 表示不涉及。 */
    int floor(BodyHit hit);
}
