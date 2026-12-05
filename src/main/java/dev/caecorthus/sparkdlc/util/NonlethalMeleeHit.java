package dev.caecorthus.sparkdlc.util;

import dev.caecorthus.sparkdlc.health.BodyHurt;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * The feedback of a melee hit that a weapon's own rules accepted and settle themselves (the Blade of Justice, the Dream
 * axe; PR #44): vanilla's hurt ({@link BodyHurt#showSwing}: the red flash, the camera shake towards the attacker, the
 * hurt sound) and vanilla's knockback ({@link ChargedMeleeKnockback}), on every accepted hit and in both damage modes,
 * a mark, a protected victim and a victim the hit then kills included. It deals no damage: no {@code LivingEntity.damage}
 * call, so no invulnerability frames, no vanilla shield block (an axe would disable a raised shield, the Democracy
 * Shield's included, before the axe's own kill is judged), no second attack on the body-health pool and no protection
 * asked; the damage, the marks and the kill stay the weapon's.
 * 由武器自身规则受理并自行结算的近战命中的反馈（正义之刃、巨幕之斧；PR #44）：原版受击表现（{@link BodyHurt#showSwing}：红闪、
 * 朝向攻击者的镜头晃动、受击音）与原版击退（{@link ChargedMeleeKnockback}），每次被受理的命中、两种伤害模式下都有，标记、受保护的
 * 受害者以及随后被这一击杀死的受害者也不例外。它不造成伤害：不调用 {@code LivingEntity.damage}，因此没有无敌帧、没有原版盾牌格挡
 * （斧会在斧自身的击杀被判定之前禁用举起的盾牌，民主盾牌也不例外）、不会在部位血量池上再落一次攻击，也不询问任何保护；伤害、
 * 标记与击杀仍归武器。
 */
public final class NonlethalMeleeHit {
    private NonlethalMeleeHit() {}

    public static void apply(ServerPlayerEntity attacker, ServerPlayerEntity target) {
        BodyHurt.showSwing(target, attacker);
        ChargedMeleeKnockback.apply(attacker, target);
    }
}
