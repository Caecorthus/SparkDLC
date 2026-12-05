package dev.caecorthus.sparkdlc.attack.api;

/**
 * Says whether an attack that a shield took whole lands once more at once, as if struck a second time
 * ({@link Protections#registerRepeat}). Asked only about an attack whose shield stage ended it (an immunity's block,
 * such as the dormant Fiend's, is not a shield), and never about the repeat itself, so an attack lands at most twice.
 * The repeat is an attack like any other: the immunities and the shields are asked again, a second shield takes it
 * whole again, and with none left it lands. On the pool the landing repeats the hit; in classic mode the core's outer
 * kill wrap runs the kill once more. Rules are asked in registration order; the first yes wins. A rule only reads the
 * attack; it changes nothing.
 * 说明一次被护盾整个接下的攻击是否立刻再落一次，如同第二次击中（{@link Protections#registerRepeat}）。只就护盾阶段结束的攻击
 * 询问（免疫的挡下，例如休眠魔人的，不算护盾），且从不就重复的那一次询问，因此一次攻击至多落下两次。重复的一次与其他攻击无异：
 * 免疫与护盾会被再次询问，第二层护盾会再次整个接下它，没有护盾时它就落下。血量池上由落点重复这一击；原模式下由核心最外层的
 * 击杀包装再执行一次击杀。规则按注册顺序询问，第一个答“是”者生效。规则只读取攻击，不改变任何东西。
 */
@FunctionalInterface
public interface AttackRepeat {
    /** Whether {@code attack}, just taken whole by a shield, lands once more. / 刚被护盾整个接下的 {@code attack} 是否再落一次。 */
    boolean repeats(Attack attack);
}
