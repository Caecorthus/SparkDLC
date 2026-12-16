/*
 * Derived from StarRailExpress RivalLongbladeItem (blank blade strike) at commit
 * 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see
 * THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.rivallongblade;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaInteractionService;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesFactions;
import dev.caecorthus.sparkdlc.sabotage.SabotageActionLocks;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

/**
 * The blank longblade's strike (白板长刀, spec §2.11), for whoever holds it: a fully charged (0.9) main-hand blow on a
 * playing, living player lands {@value RivalBladesRules#BLANK_DAMAGE} vanilla points on the part the look strikes,
 * through its armour, as one attack of the attack core (classic: the ordinary kill), death reason
 * {@code sparkdlc:rival_longblade}. Only a strike the victim dies of puts the blade on its 30 s item cooldown; a blow a
 * shield or a death-saver took starts none, and a wound pays when its own bleed-out kills. Gates, all of the item and
 * the situation, never the holder's role: alive in the round, no sabotage stun, the item cooldown, the charge, an
 * ordinary living target, the faction veto, the trait weapon gate and the Close Quarters parry.
 * 白板长刀的一击（规格 §2.11），谁持有谁能用：主手蓄满（0.9）对在局存活玩家的一击，以攻击核心的一次攻击落在视线所击部位上、
 * 经过其护甲，伤害 {@value RivalBladesRules#BLANK_DAMAGE} 原版点（原模式下即普通击杀），死因 {@code sparkdlc:rival_longblade}。
 * 只有受害者确实死于这一击时，这把刀才进入 30 秒物品冷却；被护盾或免死效果接下的一击不进入冷却，伤口则在它自己流血致死时支付。
 * 门槛全部只看物品与情境，从不读持有者职业：在局存活、未被破坏眩晕、物品冷却、蓄力、普通存活目标、阵营否决、词条武器门槛与
 * 近身格斗格挡。
 */
public final class RivalLongbladeBlankStrike {
    private RivalLongbladeBlankStrike() {
    }

    /**
     * Server: {@code attacker}'s vanilla attack on {@code victim} with a blank longblade in the main hand; true when it
     * struck. The vanilla attack is cancelled by the caller either way.
     * 服务端：{@code attacker} 以主手白板长刀对 {@code victim} 的原版攻击；出手时为 true。无论如何原版攻击都由调用方取消。
     */
    public static boolean strike(ServerPlayerEntity attacker, ServerPlayerEntity victim, ItemStack stack) {
        if (victim == attacker || !GameFunctions.isPlayerPlayingAndAlive(attacker)
                || SabotageActionLocks.isLocked(attacker)) {
            return false;
        }
        Item item = stack.getItem();
        if (attacker.getItemCooldownManager().isCoolingDown(item)) {
            return false;
        }
        float charge = attacker.getAttackCooldownProgress(0.5F);
        attacker.resetLastAttackedTicks();
        if (charge < RivalBladesRules.BLANK_MIN_CHARGE
                || !VendettaInteractionService.isOrdinaryAliveOrBoundKillerTarget(attacker, victim)
                || !GameFunctions.isPlayerAliveAndSurvival(victim)
                || !SparkFactionApi.canAffectPlayer(attacker, victim, SparkDlcDeathReasons.RIVAL_LONGBLADE)
                || SparkTraitsApi.blocksOrCancelsMeleeAttack(attacker, victim, stack)) {
            return false;
        }
        Vec3d at = victim.getPos();
        attacker.getServerWorld().playSound(null, at.x, at.y + 1.0, at.z, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP,
                SoundCategory.PLAYERS, 0.9F, 1.1F);
        BodyHit.Builder hit = BodyHit
                .of(victim, attacker.getServerWorld().getDamageSources().playerAttack(attacker), attacker,
                        SparkDlcDeathReasons.RIVAL_LONGBLADE)
                .onLook(attacker, RivalBladesRules.BLANK_DAMAGE)
                .onLanding(() -> push(attacker, victim))
                // Owner 2026-12-16 "击杀才进入冷却，破盾不会进入冷却": this blade alone waits for a real death, where
                // other weapons pay for an absorbed blow too (AttackOutcome.costsAKill, owner 2026-11-30).
                // 所有者 2026-12-16「击杀才进入冷却，破盾不会进入冷却」：只有这把刀等到真正的死亡才冷却，其他武器被吸收的一击
                // 同样付出代价（AttackOutcome.costsAKill，所有者 2026-11-30）。
                .whenVictimDies(() -> attacker.getItemCooldownManager().set(item,
                        RivalBladesRules.BLANK_KILL_COOLDOWN_TICKS))
                // 小脑 for a good player (a civilian-pick winner included) who kills an innocent, read before the blow.
                // 好人（含选择平民的胜者）杀死无辜者时的小脑，在出手前读取。
                .whenVictimDies(RivalBladesFactions.innocentKillPunishment(attacker, victim));
        Attacks.strike(hit.build(), () -> GameFunctions.killPlayer(victim, true, attacker,
                SparkDlcDeathReasons.RIVAL_LONGBLADE));
        return true;
    }

    /** StarRailExpress's plain melee knockback (0.4 away from the attacker). / StarRailExpress 的普通近战击退。 */
    private static void push(ServerPlayerEntity attacker, ServerPlayerEntity victim) {
        double dx = attacker.getX() - victim.getX();
        double dz = attacker.getZ() - victim.getZ();
        if (dx * dx + dz * dz < 1.0E-6) {
            return;
        }
        victim.takeKnockback(0.4, dx, dz);
        victim.velocityModified = true;
    }
}
