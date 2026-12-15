package dev.caecorthus.sparkdlc.role.killer.sackghost;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.item.tofana.TofanaRules;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterOtherworldService;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.Set;

/**
 * The Sack Ghost's two untouchable forms (owner 2026-12-09), one immunity in both damage modes:
 * <ul>
 * <li>the realm ghost ({@link SackGhostFormComponent#REALM}): every attack on the ghost itself is voided, except
 * true damage (the Savior Pistol, the Savior Lightsaber and the Ceremonial Sword, {@link SackGhostTrueDamage}: "因为能
 * 穿盾 + 真伤") and an attack that came through its lying body ({@link SackGhostBodyHits#striking});</li>
 * <li>the shade of the substitute death ({@link SackGhostFormComponent#SHADE}): every attack is voided, true damage
 * included.</li>
 * </ul>
 * True damage also counts the Mighty Force, and a Loose End of the Final Moment ignores BOTH forms with whatever it
 * attacks with: any weapon, that is any way Wathe counts as able to kill — an attack through the kill protocol. A bare
 * fist is no weapon and stays refused like all vanilla damage (owner 2026-12-09: "空手不算"; {@link SackGhostTrueDamage}
 * names all of it).
 * The weapon is judged by {@link DeathCause}, so a bleed-out is the attack of the weapon that wounded. Deaths that are
 * no attack on the ghost (the Specter's list: a fall from the train, an escape, drowning, a breakdown, the Bodyguard
 * substitution, the Tofana retaliation) always pass, and so does a forced kill (Wathe ignores a cancel anyway). It
 * never passes because nobody answers for the attack. Every player who is in neither form passes at once, so no other
 * role is touched. Registered after the Devil's Sister's rule (immunity 20); its classic hook is the last line of
 * {@code SackGhostFeatureService}.
 * 布袋鬼的两种不可触碰形态（所有者 2026-12-09），两种伤害模式下是同一项免疫：里世界鬼形态下，对鬼本身的攻击一律无效，真实伤害
 * （救世主手枪、救世主光剑与仪式剑：“因为能穿盾 + 真伤”）与经由其躺卧本体而来的攻击除外；替死的鬼影形态下，任何攻击都无效，包括那
 * 三件武器。武器按 {@link DeathCause} 判定，因此流血致死算作造成伤口的武器的攻击。并非攻击布袋鬼的死亡（沿用幽魂的清单：坠车、逃离、
 * 溺水、精神崩溃、保镖替死、托法娜反噬）一律放行，强制击杀同样放行（Wathe 本就忽略取消）。绝不因为无人为攻击负责而放行。
 * 真实伤害还包括巨力；终局时刻的亡命徒无论用什么武器（凡是 Wathe 判定能造成击杀的方式，即经击杀协议的攻击）都无视这两种形态；空手不算武器，与其他原版伤害一样被拒绝（所有者 2026-12-09；全部由
 * {@link SackGhostTrueDamage} 点名）。不处于
 * 这两种形态的玩家立即放行，因此不触及任何其他职业。注册在恶魔之妹的规则之后（第 20 项免疫）；其原模式钩子是
 * {@code SackGhostFeatureService} 的最后一行。
 */
public final class SackGhostProtection {
    /** The protection id; not saved, not on the wire. / 保护 id；不保存，也不上线路。 */
    public static final Identifier PROTECTION = SackGhostRules.FORM_PROTECTION_ID;

    /** Deaths that are no attack on the victim; the Specter's list. / 并非攻击受害者的死亡；沿用幽魂的清单。 */
    private static final Set<Identifier> NON_ATTACK_REASONS = Set.of(
            GameConstants.DeathReasons.FELL_OUT_OF_TRAIN,
            GameConstants.DeathReasons.ESCAPED,
            GameConstants.DeathReasons.DROWNED,
            GameConstants.DeathReasons.MENTAL_BREAKDOWN,
            Identifier.of("noellesroles", "bodyguard_sacrifice"),
            TofanaRules.DEATH_REASON_ID
    );

    private SackGhostProtection() {
    }

    /** The rule (see the class comment). / 规则（见类注释）。 */
    public static ProtectionAnswer answer(Attack attack) {
        ServerPlayerEntity victim = attack.victim();
        if (!SackGhostForms.intangible(victim) || attack.forced()) {
            return ProtectionAnswer.pass();
        }
        Identifier reason = attack.deathReason();
        if (reason != null && NON_ATTACK_REASONS.contains(reason)) {
            return ProtectionAnswer.pass();
        }
        // A Loose End of the Final Moment ignores both forms, whatever it attacks with (owner 2026-12-09).
        // 终局时刻的亡命徒无论用什么攻击，都无视两种形态（所有者 2026-12-09）。
        DeathCause cause = reason == null ? null : DeathCause.of(victim, reason);
        ServerPlayerEntity attacker = cause != null && cause.attacker() != null ? cause.attacker() : attack.killer();
        if (SackGhostTrueDamage.fromFinalMomentLooseEnd(attacker)) {
            return ProtectionAnswer.pass();
        }
        if (SackGhostForms.has(victim, SackGhostFormComponent.SHADE)) {
            return ProtectionAnswer.voided();
        }
        return SackGhostTrueDamage.isAssassination(reason) || SackGhostBodyHits.striking(victim)
                || SackGhostTrueDamage.pierces(cause == null ? null : cause.weapon())
                || SpecterOtherworldService.mayKillAnyone(attacker)
                ? ProtectionAnswer.pass() : ProtectionAnswer.voided();
    }

    /**
     * Vanilla damage ({@code ALLOW_DAMAGE}): refused for a player in one of the two forms, so nothing knocks the ghost
     * back, sets it on fire or flashes it red; the void and {@code /kill} still pass. That includes a Final Moment Loose
     * End's bare fist (owner 2026-12-09: "空手不算"). The three weapons and a body hit
     * never deal vanilla damage (each is an attack through {@code Attacks.strike}), so this refuses none of them.
     * 原版伤害（{@code ALLOW_DAMAGE}）：处于两种形态之一的玩家一律拒绝，因此没有什么能击退、点燃布袋鬼或让它闪红；虚空与
     * {@code /kill} 仍然放行。那三件武器与本体受击从不造成原版伤害（各自都是经 {@code Attacks.strike} 的攻击），因此不会被它拒绝。
     */
    static boolean allowDamage(LivingEntity entity, DamageSource source, float amount) {
        return !(entity instanceof ServerPlayerEntity player) || !SackGhostForms.intangible(player)
                || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }
}
