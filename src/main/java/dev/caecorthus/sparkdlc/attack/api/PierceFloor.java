package dev.caecorthus.sparkdlc.attack.api;

/**
 * The least number of shield layers an attack pierces because of who deals it rather than what weapon deals it
 * ({@link Protections#registerPierceFloor}): the attack's pierce budget is the largest of its own
 * {@link Attack#pierce()} and every floor, so a floor never stacks on a weapon that already pierces as much or more.
 * Asked once per attack, when its budget is set (before the immunities on the pool, when the classic attack opens);
 * never about a condition's damage, which asks no rule. A rule only reads the attack; it changes nothing, and answers
 * 0 for an attack it has no say in.
 * 一次攻击因出手者是谁（而非用什么武器）至少击穿的护盾层数（{@link Protections#registerPierceFloor}）：攻击的穿透额度取其自身的
 * {@link Attack#pierce()} 与所有下限中的最大值，因此下限从不叠加在本已穿透同样多或更多层的武器上。每次攻击在设定额度时询问一次
 * （血量池上在询问免疫之前，原模式下在攻击打开时）；伤病伤害不询问任何规则。规则只读取攻击，不改变任何东西；与之无关的攻击答 0。
 */
@FunctionalInterface
public interface PierceFloor {
    /** At least how many layers {@code attack} pierces, 0 for none. / {@code attack} 至少击穿多少层，0 表示不涉及。 */
    int floor(Attack attack);
}
