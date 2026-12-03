package dev.caecorthus.sparkdlc.health;

/**
 * Says whether a hit that a shield took whole lands once more at once, as if struck a second time
 * ({@link BodyDamageService#registerRepeat}). Asked only about a hit whose shield stage ended it (an immunity's
 * block, such as the dormant Fiend's, is not a shield), and never about the repeat itself, so a hit lands at most
 * twice. The repeat is a hit like any other: the immunities and the shields are asked again, a second shield takes
 * it whole again, and with none left it goes on to the body. Rules are asked in registration order; the first yes
 * wins. A rule only reads the hit; it changes nothing.
 * 说明一次被护盾整个接下的受击是否立刻再落一次，如同第二次击中（{@link BodyDamageService#registerRepeat}）。只就护盾阶段结束
 * 的受击询问（免疫的挡下，例如休眠魔人的，不算护盾），且从不就重复的那一次询问，因此一击至多落下两次。重复的一击与其他受击
 * 无异：免疫与护盾会被再次询问，第二层护盾会再次整个接下它，没有护盾时它就落到身上。规则按注册顺序询问，第一个答“是”者生效。
 * 规则只读取这一击，不改变任何东西。
 */
@FunctionalInterface
public interface BodyHitRepeat {
    /** Whether {@code hit}, just taken whole by a shield, lands once more. / 刚被护盾整个接下的 {@code hit} 是否再落一次。 */
    boolean repeats(BodyHit hit);
}
