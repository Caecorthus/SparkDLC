/*
 * Derived from StarRailExpress NinjaKnifeItem at commit
 * 220d03ede335fc7971fcffbc302bc68bb91b0209 (GPL-3.0-only).
 * SparkWitch adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.ninja;

import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerBreakSource;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaInteractionService;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowHits;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;

import java.util.List;

public final class NinjaKnifeItem extends Item {
    public static final double MAX_RANGE = 4.0;
    public static final int KNIFE_COOLDOWN_TICKS = 30 * 20;

    /**
     * Carries the plain click (owner's damage sheet, 2026-11-30) as its main-hand attack damage.
     * 以主手攻击伤害携带普通左键的伤害（所有者伤害表，2026-11-30）。
     */
    public NinjaKnifeItem(Settings settings) {
        super(settings.attributeModifiers(MeleeAttackDamage.attackDamage(BladeRules.KUNAI_PLAIN_DAMAGE)));
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, net.minecraft.entity.player.PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (SparkTraitsApi.blocksWeaponAction(user, stack)) {
            return TypedActionResult.fail(stack);
        }
        if (world.isClient()
                || !(user instanceof ServerPlayerEntity attacker)
                || !GameFunctions.isPlayerPlayingAndAlive(attacker)
                || !GameFunctions.isPlayerAliveAndSurvival(attacker)
                || attacker.getItemCooldownManager().isCoolingDown(this)) {
            return TypedActionResult.pass(stack);
        }

        // Targeting and death stay server-authoritative; item ownership is intentionally role-agnostic.
        // 瞄准与死亡仅由服务端裁定；物品持有者不受角色限制。
        HitResult collision = ProjectileUtil.getCollision(
                attacker,
                entity -> entity instanceof ServerPlayerEntity victim
                        && victim != attacker
                        && VendettaInteractionService.isOrdinaryAliveOrBoundKillerTarget(attacker, victim)
                        && GameFunctions.isPlayerAliveAndSurvival(victim),
                MAX_RANGE
        );
        ServerPlayerEntity picked = collision instanceof EntityHitResult entityHit
                && entityHit.getEntity() instanceof ServerPlayerEntity player ? player : null;
        // Raven Form seam: a crow strictly nearer on the look ray stands in for its owner (lag-compensated).
        // 化鸦接缝：视线上严格更近的乌鸦以其主人代入（延迟补偿）。
        ServerPlayerEntity crowOwner = BlackRavenCrowHits.nearerOnLook(attacker, picked, MAX_RANGE);
        if (crowOwner == null && SeekerDeviceHits.rayBlocks(attacker, picked, MAX_RANGE, SeekerBreakSource.KUNAI)) {
            return TypedActionResult.consume(stack);
        }
        ServerPlayerEntity victim = crowOwner != null ? crowOwner : picked;
        if (victim == null) {
            return TypedActionResult.pass(stack);
        }

        // Body-health mode (NinjaKnifeBlade): a crow stand-in keeps its outright kill; for a victim the pool covers
        // the stab is taken here, before the parry can be spent. Where the pool does not apply nothing is asked.
        // 部位血量模式（NinjaKnifeBlade）：乌鸦替身保持直接击杀；对血量池覆盖的受害者，在格挡可能被消耗之前于此占用这一刺。
        // 血量池不适用时不询问任何东西。
        boolean standIn = crowOwner != null;
        if (NinjaKnifeBlade.refusesStab(attacker, victim, hand, standIn)) {
            return TypedActionResult.pass(stack);
        }
        if (SparkTraitsApi.shouldCancelMeleeAttack(attacker, victim, stack)) {
            return TypedActionResult.fail(stack);
        }
        // The kill call is unchanged and runs only when the blow leaves the pool lethal (or the pool does not take it);
        // the 30 s cooldown follows only a blow that costs a kill (owner, 2026-11-30: lethal, or absorbed by a
        // shield), and a blow the victim survived owes it for a bleed-out of that blow (owner 2026-12-02), declared on
        // the attack. / 击杀调用保持不变，只在这一击使血量池致死（或血量池不接下它）时执行；30 秒冷却只跟随付出击杀代价的一击
        // （所有者，2026-11-30：致命，或被护盾吸收），受害者承受住的一击把它欠到因这一击流血而死之时（所有者 2026-12-02），
        // 声明在攻击上。
        NinjaKnifeBlade.stab(attacker, victim, standIn)
                .whenKillIsPaid(() -> attacker.getItemCooldownManager().set(this, KNIFE_COOLDOWN_TICKS))
                .strike(() -> GameFunctions.killPlayer(victim, true, attacker, SparkDlcDeathReasons.NINJA_KNIFE_KILL));
        return TypedActionResult.consume(stack);
    }

    @Override
    public boolean postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        return false;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.sparkdlc.ninja_knife.desc").formatted(Formatting.GRAY));
    }
}
