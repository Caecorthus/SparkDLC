/*
 * Derived from StarRailExpress RivalBladeCombat (applyRivalVirtualDamage) and SpecialWeaponHitFeedback at commit
 * 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.rivalblades.combat;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesPresentation;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.MathHelper;

/**
 * Lands one duel blow of the awakened longblade (a combo step, the lunge, the heavy strike, a lost clash) as one attack
 * of the attack core: a {@code BodyHit} of {@code amount} vanilla points on the part the attacker's look strikes
 * (×10 body points, through the armour over it; lead's call: one StarRailExpress virtual point = one vanilla point),
 * struck through {@code Attacks.strike} with the ordinary kill {@code killPlayer(victim, true, attacker,
 * sparkdlc:rival_longblade)}. It never branches on the damage mode: a DUELING duellist is covered by the body pool (the
 * duel's coverage rule), so the blow lands there, and the shields that save a duellist are the duel's death-saver,
 * which answers the kill a lethal hit runs. Only this class kills for the duel blows.
 *
 * 把觉醒长刀的一次决斗攻击（连招一段、突进、破阵重击、拼刀落败）作为攻击核心的一次攻击落下：落在攻击者视线所击部位上的
 * {@code amount} 原版点数的 {@code BodyHit}（×10 部位点，经过其上的护甲；负责人决定：StarRailExpress 的一点虚拟伤害 = 一点原版
 * 伤害），经 {@code Attacks.strike} 打出，击杀为普通的 {@code killPlayer(victim, true, attacker, sparkdlc:rival_longblade)}。
 * 它从不按伤害模式分支：决斗中的决斗者由部位血量池覆盖（决斗的覆盖规则），因此攻击落在池上；救下决斗者的护盾是决斗的
 * 死亡挽救，回应致命受击所执行的击杀。只有本类为决斗攻击执行击杀。
 */
public final class RivalBladeHits {
    /** StarRailExpress's base melee knockback (SpecialWeaponHitFeedback.melee). / StarRailExpress 的基础近战击退。 */
    static final double BASE_KNOCKBACK = 0.4;
    /** The sprint-hit push along the attacker's yaw. / 冲刺一击沿攻击者朝向的推力。 */
    static final double SPRINT_KNOCKBACK = 0.5;

    private RivalBladeHits() {
    }

    /**
     * One duel blow of {@code attacker} on {@code victim}.
     *
     * @param amount        vanilla points on the struck part / 落在被击部位上的原版点数
     * @param knockback     the blow's extra knockback, or a negative value for none at all (a clash pushes the pair
     *                      itself) / 这一击的额外击退；为负数时完全不击退（拼刀自行推开双方）
     * @param sprintHit     the heavier push of steps 3 and 4, the lunge and the heavy strike / 第 3、4 段、突进与重击的
     *                      更重推力
     * @param fxStrength    the hit / hurt screen feedback's strength / 命中 / 受击画面反馈的强度
     */
    public static AttackOutcome strike(ServerPlayerEntity attacker, ServerPlayerEntity victim, float amount,
                                       double knockback, boolean sprintHit, float fxStrength) {
        BodyHit hit = BodyHit
                .of(victim, attacker.getServerWorld().getDamageSources().playerAttack(attacker), attacker,
                        SparkDlcDeathReasons.RIVAL_LONGBLADE)
                .onLook(attacker, amount)
                .onLanding(() -> {
                    if (knockback >= 0.0) {
                        push(attacker, victim, knockback, sprintHit);
                    }
                })
                .onOutcome(outcome -> afterOutcome(attacker, victim, outcome, fxStrength))
                .build();
        return Attacks.strike(hit, () -> GameFunctions.killPlayer(victim, true, attacker,
                SparkDlcDeathReasons.RIVAL_LONGBLADE));
    }

    /**
     * Every blow that was not voided keeps the pair in combat; a wound shows the hit / hurt feedback (a lethal hit a
     * shield saved shows the duel's shield break instead, sent by the shield's own code).
     * 未被判无效的每一击都让双方保持交战；造成伤势时显示命中 / 受击反馈（被护盾救下的致命一击改由护盾自己的代码显示破盾）。
     */
    private static void afterOutcome(ServerPlayerEntity attacker, ServerPlayerEntity victim, AttackOutcome outcome,
                                     float fxStrength) {
        if (outcome == AttackOutcome.VOIDED) {
            return;
        }
        RivalBladeCombat.markCombat(attacker, victim, attacker.getServerWorld().getTime());
        if (outcome == AttackOutcome.WOUNDED || outcome == AttackOutcome.ABSORBED) {
            RivalBladesPresentation.hit(attacker, victim, fxStrength, false);
        }
    }

    /**
     * StarRailExpress's melee feedback with vanilla knockback: 0.4 away from the attacker, the sprint-hit push along
     * the attacker's yaw, then the blow's own extra knockback. / StarRailExpress 的近战反馈，使用原版击退：远离攻击者 0.4、
     * 沿攻击者朝向的冲刺推力，然后是这一击自身的额外击退。
     */
    static void push(ServerPlayerEntity attacker, ServerPlayerEntity victim, double extra, boolean sprintHit) {
        double dx = attacker.getX() - victim.getX();
        double dz = attacker.getZ() - victim.getZ();
        victim.takeKnockback(BASE_KNOCKBACK, dx, dz);
        if (sprintHit) {
            float yaw = attacker.getYaw() * MathHelper.RADIANS_PER_DEGREE;
            victim.takeKnockback(SPRINT_KNOCKBACK, MathHelper.sin(yaw), -MathHelper.cos(yaw));
        }
        if (extra > 0.0) {
            victim.takeKnockback(extra, dx, dz);
        }
        // A server player's own client hears of the push only through this flag. / 服务端玩家自己的客户端只通过此标记得知被推动。
        victim.velocityModified = true;
    }

    /** The hit / hurt strength StarRailExpress gives a blow of {@code damage}. / StarRailExpress 按伤害给出的反馈强度。 */
    static float strengthOf(int damage) {
        return Math.min(1.0F, 0.30F + damage / 40.0F);
    }
}
