package dev.caecorthus.sparkdlc.role.killer.sackghost;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.item.ceremonialsword.CeremonialSwordProtectionPolicy;
import dev.caecorthus.sparkdlc.item.tofana.TofanaRules;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.RefugeeComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * What reaches the Sack Ghost through its untouchable forms (owner 2026-12-09), the one place that names it:
 * <ul>
 * <li>"true damage" ("因为能穿盾 + 真伤"): the Savior's pistol, the lightsaber and the Ceremonial Sword, and the Mighty
 * Force of Sherry and the Apprentice Witch ("巨力（橘雪莉 + 预备魔女）也可以击杀布袋鬼") — {@link #pierces}: these end
 * the realm ghost form, not the shade;</li>
 * <li>the Tofana elixir's retaliation ("巫女的涎液可以反噬") — {@link #isRetaliation}: no attack, it punishes the
 * ghost's own kill, so it reaches both forms;</li>
 * <li>any attack of the Lone Walker of a running Moment ("终局时刻的亡命徒可以伤害到布袋鬼（任何攻击手段。无视布袋鬼的
 * 无敌）") — {@link #fromMomentLoneWalker}: it reaches both forms.</li>
 * </ul>
 * The substitute death answers none of the three on the realm ghost form ({@link #countersRealmForm}); outside the
 * realm it answers them like any kill.
 * 能穿过布袋鬼不可触碰形态的东西（所有者 2026-12-09），唯一点名它们的地方：“真实伤害”（救世主的手枪、光剑与仪式剑，以及橘雪莉与
 * 预备魔女的巨力）能终结里世界的鬼形态，但碰不到鬼影；托法娜仙液的反噬不是攻击，而是对布袋鬼自己那次击杀的惩罚，因此两种形态都
 * 躲不掉；时刻进行中的孤行者的任何攻击同样无视两种形态。里世界鬼形态下，替死对这三类都不作答；在里世界之外则与其他击杀一样接下。
 */
public final class SackGhostTrueDamage {
    private SackGhostTrueDamage() {
    }

    /**
     * Whether an attack with this reason is true damage. It reads the attack's own reason (for a bleed-out: the
     * weapon that wounded), as the rules it joins do.
     * 带有该死因的攻击是否是真实伤害。与它合并的规则一样，读取的是攻击自身的死因（流血致死则是造成伤口的武器）。
     */
    public static boolean pierces(@Nullable Identifier reason) {
        return SaviorRules.isTerminalKill(reason) || CeremonialSwordProtectionPolicy.pierces(reason)
                || SparkDlcDeathReasons.MIGHTY_FORCE.equals(reason);
    }

    /** Whether this death is the Tofana elixir's retaliation. / 该死亡是否是托法娜仙液的反噬。 */
    public static boolean isRetaliation(@Nullable Identifier reason) {
        return TofanaRules.DEATH_REASON_ID.equals(reason);
    }

    /**
     * Whether {@code attacker} is a Lone Walker of the Moment running in its world: whatever it attacks with reaches
     * the Sack Ghost. Server only (the Moment's Lone Walkers are not synced). It does not ask whether the attacker
     * still lives: a wound that bleeds the ghost out, or a blast that goes off, after one of two Lone Walkers fell is
     * still that Lone Walker's attack for as long as the Moment runs.
     * {@code attacker} 是否是其所在世界正在进行的时刻中的孤行者：无论它用什么攻击，都能打到布袋鬼。仅服务端（时刻的孤行者名单不
     * 同步）。不询问攻击者是否仍然存活：两名孤行者之一倒下后，他留下的伤口让布袋鬼流血致死、或他的爆炸物随后引爆，只要时刻仍在
     * 进行，就仍算作他的攻击。
     */
    public static boolean fromMomentLoneWalker(@Nullable PlayerEntity attacker) {
        if (attacker == null || !RefugeeComponent.isMomentActive(attacker.getWorld())) {
            return false;
        }
        return RefugeeComponent.get(attacker.getWorld()).isLoneWalkerOfMoment(attacker.getUuid());
    }

    /**
     * Whether a death with this weapon and attacker is one the substitute death does not answer on the realm ghost
     * form. / 带有该武器与攻击者的死亡，是否是里世界鬼形态下替死不作答的那一类。
     */
    public static boolean countersRealmForm(@Nullable Identifier weapon, @Nullable PlayerEntity attacker) {
        return pierces(weapon) || isRetaliation(weapon) || fromMomentLoneWalker(attacker);
    }
}
