package dev.caecorthus.sparkdlc.role.killer.sackghost;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.item.ceremonialsword.CeremonialSwordProtectionPolicy;
import dev.caecorthus.sparkdlc.item.tofana.TofanaRules;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterOtherworldService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;

/**
 * What reaches the Sack Ghost through its untouchable forms (owner 2026-12-09), the one place that names it:
 * <ul>
 * <li>"true damage" ("因为能穿盾 + 真伤"): the Savior's pistol, the lightsaber and the Ceremonial Sword, and the Mighty
 * Force of Sherry and the Apprentice Witch ("巨力（橘雪莉 + 预备魔女）也可以击杀布袋鬼") — {@link #pierces}: these end
 * the realm ghost form, not the shade;</li>
 * <li>the Tofana elixir's retaliation ("巫女的涎液可以反噬") — {@link #isRetaliation}: no attack, it punishes the
 * ghost's own kill, so it reaches both forms;</li>
 * <li>any weapon of a Loose End of the Final Moment, the outlaw Last Stand turns its holder into ("终局时刻的亡命徒可以
 * 伤害到布袋鬼（任何攻击手段。无视布袋鬼的无敌）", then "空手不算。我的意思是如果有武器（wathe 判定能造成击杀的方式）就可以";
 * not the Lone Walker, which is another role) — {@link #fromFinalMomentLooseEnd}: an attack through the kill protocol
 * reaches both forms; a bare fist (vanilla damage) does not.</li>
 * <li>any attack of a Specter in its own kind Otherworld ("幽魂现在可以在里世界击杀所有玩家（包括开启里世界的布袋鬼）", owner
 * 2026-12-15) — {@link SpecterOtherworldService#mayKillAnyone}: the realm ghost form, not the shade.</li>
 * </ul>
 * The substitute death answers none of the four on the realm ghost form ({@link #countersRealmForm}); outside the
 * realm it answers them like any kill.
 * 能穿过布袋鬼不可触碰形态的东西（所有者 2026-12-09），唯一点名它们的地方：“真实伤害”（救世主的手枪、光剑与仪式剑，以及橘雪莉与
 * 预备魔女的巨力）能终结里世界的鬼形态，但碰不到鬼影；托法娜仙液的反噬不是攻击，而是对布袋鬼自己那次击杀的惩罚，因此两种形态都
 * 躲不掉；终局时刻的亡命徒（背水一战化成的亡命徒，不是孤行者，那是另一个职业）的任何武器（Wathe 判定能造成击杀的方式；空手不算）同样无视两种形态。善良里世界中的幽魂（所有者 2026-12-15）的任何攻击能终结里世界的
 * 鬼形态，但碰不到鬼影。里世界鬼形态下，替死对这四类都不作答；在里世界之外则与其他击杀一样接下。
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

    /** A correct guess bypasses both the realm and substitute death, without changing weapon pierce.
     * 刺客猜中穿过里世界和替死，不改变武器的穿透规则。 */
    static boolean isAssassination(@Nullable Identifier reason) {
        return Noellesroles.DEATH_REASON_ASSASSINATED.equals(reason);
    }

    /** Whether this death is the Tofana elixir's retaliation. / 该死亡是否是托法娜仙液的反噬。 */
    public static boolean isRetaliation(@Nullable Identifier reason) {
        return TofanaRules.DEATH_REASON_ID.equals(reason);
    }

    /**
     * Whether {@code attacker} is a Loose End of the Final Moment running in its world: whatever weapon it attacks
     * with reaches the Sack Ghost (asked by the protection and the substitute death only, never for vanilla damage).
     * {@code attacker} 是否是其所在世界正在进行的终局时刻中的亡命徒：无论它用什么武器攻击，都能打到布袋鬼（只由保护规则与替死
     * 询问，绝不用于原版伤害）。
     */
    public static boolean fromFinalMomentLooseEnd(@Nullable PlayerEntity attacker) {
        return attacker != null && SparkTraitsApi.isFinalMomentActive(attacker.getWorld())
                && SparkTraitsApi.isFinalMomentLooseEnd(attacker);
    }

    /**
     * Whether a death with this weapon and attacker is one the substitute death does not answer on the realm ghost
     * form. / 带有该武器与攻击者的死亡，是否是里世界鬼形态下替死不作答的那一类。
     */
    public static boolean countersRealmForm(@Nullable Identifier weapon, @Nullable PlayerEntity attacker) {
        return pierces(weapon) || isRetaliation(weapon) || fromFinalMomentLooseEnd(attacker)
                || SpecterOtherworldService.mayKillAnyone(attacker);
    }
}
