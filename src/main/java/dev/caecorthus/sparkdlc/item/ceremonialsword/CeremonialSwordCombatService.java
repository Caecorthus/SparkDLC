package dev.caecorthus.sparkdlc.item.ceremonialsword;

import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.item.blade.BladeStrike;
import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.item.CustomMeleeAffect;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowHits;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchRules;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchRuntimeComponent;
import net.minecraft.item.ItemStack;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaInteractionService;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPuppetHits;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public final class CeremonialSwordCombatService {
    private static boolean registered;

    private CeremonialSwordCombatService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) ->
                tryHandleAttack(player, world, hand, entity));
        KillPlayer.AFTER.register((victim, killer, reason) -> {
            if (killer == null) {
                return;
            }
            if (SparkDlcDeathReasons.CEREMONIAL_BLADE.equals(reason)) {
                if (GrandWitchRuntimeComponent.KEY.get(killer).isSwordStrikeInProgress()) {
                    completeSwordKill(killer, victim);
                }
            } else if (SparkDlcDeathReasons.CEREMONIAL_BLADE.equals(DeathCause.of(victim, reason).weapon())) {
                // Judged by the weapon of the death cause: a victim who bleeds out of the sword's wound is the sword's
                // kill, and costs its kill cooldown then (owner 2026-12-02); no strike is in progress at that moment.
                // 按死因的武器评判：因仪礼剑的伤口流血而死的受害者算作这把剑的击杀，并在那时付出其击杀冷却（所有者
                // 2026-12-02）；那一刻并没有进行中的挥砍。
                completeSwordKill(killer, victim);
            }
        });
    }

    public static ActionResult tryHandleAttack(Entity attacker, World world, Hand hand, Entity target) {
        // Guards the custom melee effect before its attack path runs (CustomMeleeAffect).
        // 在自定义近战攻击路径运行前拦截其效果（CustomMeleeAffect）。
        if (CustomMeleeAffect.refuses(attacker, target)) {
            return ActionResult.SUCCESS;
        }
        boolean holdingCeremonialSword = attacker instanceof PlayerEntity player
                && player.getStackInHand(hand).isOf(SparkDlcItems.ceremonialSword());
        if (!holdingCeremonialSword) {
            return ActionResult.PASS;
        }
        if (attacker instanceof PlayerEntity player
                && SparkTraitsApi.blocksWeaponAction(player, player.getStackInHand(hand))) {
            return ActionResult.FAIL;
        }
        if (world.isClient) {
            if (attacker instanceof PlayerEntity player && player.getAttackCooldownProgress(0.0f) >= 1.0f) {
                player.resetLastAttackedTicks();
            }
            return clientAttackResult(true, target instanceof PlayerEntity);
        }
        if (!(attacker instanceof ServerPlayerEntity serverAttacker)) {
            return ActionResult.PASS;
        }
        // Raven Form seam: a crow in reach stands in for its owner, so a charged strike is a sword kill on the Raven.
        // 化鸦接缝：近战距离内的乌鸦以其主人代入，因此蓄满的一击即是对黑羽鸦的剑杀。
        Entity struck = target;
        target = BlackRavenCrowHits.meleeStandIn(serverAttacker, target);
        boolean standIn = target != struck;
        AttackDecision decision = decideAttack(
                canStrike(serverAttacker, target),
                serverAttacker.getAttackCooldownProgress(0.0f) >= 1.0f
        );

        // Sword attacks never fall through to vanilla damage, including cooldown/invalid targets.
        // 仪礼剑攻击不会回退原版伤害，包括冷却中攻击和无效目标。
        if (decision.resetVanillaCooldown()) {
            serverAttacker.resetLastAttackedTicks();
        }
        if (!decision.kill()) {
            // Magician seam: a fully charged strike on a puppet ends it like a sword kill.
            // 魔术师接缝：蓄满的一击打在皮套上时，按一次剑杀将其结束。
            if (decision.resetVanillaCooldown()) {
                MagicianPuppetHits.onCeremonialSwordStrike(serverAttacker, target);
            }
            return ActionResult.SUCCESS;
        }

        if (target instanceof ServerPlayerEntity serverTarget) {
            killWithCeremonialSword(serverAttacker, serverTarget, standIn ? Blow.STAND_IN : Blow.SLASH);
        }
        return ActionResult.SUCCESS;
    }

    public static ActionResult clientAttackResult(boolean holdingCeremonialSword, boolean targetPlayer) {
        // SUCCESS sends the packet; only the server decides whether vanilla charge is ready.
        // SUCCESS 发送攻击包；仅服务端决定原版蓄力是否完成。
        return holdingCeremonialSword ? ActionResult.SUCCESS : ActionResult.PASS;
    }

    public static AttackDecision decideAttack(boolean canStrike, boolean fullyCooledAttack) {
        return new AttackDecision(true, fullyCooledAttack, canStrike && fullyCooledAttack);
    }

    public static boolean canStrike(ServerPlayerEntity attacker, Entity target) {
        if (!(target instanceof ServerPlayerEntity serverTarget)) {
            return false;
        }
        return canStrikeTarget(
                attacker.getUuid().equals(serverTarget.getUuid()),
                VendettaInteractionService.isOrdinaryAliveOrBoundKillerTarget(attacker, serverTarget),
                GameFunctions.isPlayerAliveAndSurvival(serverTarget)
        );
    }

    /**
     * Ceremonial sword kills are item-bound: the holder may be outside the round or creative,
     * but the victim must be an ordinary in-round target or the holder's exact bound Vendetta.
     * 仪礼剑击杀只绑定物品：持有者可以不在局内或处于创造，但目标必须是局内玩家或其精确绑定的仇杀客。
     */
    public static boolean canStrikeTarget(
            boolean samePlayer,
            boolean targetPlayingAndAlive,
            boolean targetAliveAndSurvival
    ) {
        return !samePlayer
                && targetPlayingAndAlive
                && targetAliveAndSurvival;
    }

    /**
     * Direct and dash contacts share this gate: the player-affect guard is asked first, with the blade's death reason
     * as the action, so a refused kill ends before the sword's own cooldown and strike state are looked at.
     * 左键与冲刺接触共用此门槛：最先以仪礼剑死因作为行为询问玩家影响守卫，因此被拒绝的击杀在查看剑自身的冷却与斩击状态之前结束。
     *
     * <p>Where the body-health pool applies to {@code target} and no stand-in was struck (owner 2026-11-30), the blow
     * is one hit of the {@link Blow}'s damage on the part it strikes, through the armour over it, piercing every
     * absorbing layer ({@code piercing(Integer.MAX_VALUE)}) with the blade's death reason, whose protections answer it
     * as at kill time (each in its own {@code answerHit}; the Democracy Shield stops it whole), and the very kill call
     * below for a lethal pool. The 30 s sword cooldown still follows only a real kill (the {@code KillPlayer.AFTER}
     * listener above, the non-final kill and the bound Vendetta below), so a wound costs nothing.
     * 血量池适用于 {@code target} 且击中的不是替身时（所有者 2026-11-30），这一击是一次 {@link Blow} 伤害的受击，落在其击中的
     * 部位并经过其上的护甲，以仪礼剑死因击穿所有吸收层（{@code piercing(Integer.MAX_VALUE)}），各项保护与击杀时一样作答（各自在
     * {@code answerHit} 中；民主盾牌整个挡下它），血量池致死时以下方同一个击杀调用击杀。30 秒剑杀冷却仍只跟随真正的击杀（上方的
     * {@code KillPlayer.AFTER} 监听、下方的非最终击杀与绑定仇杀客），因此伤势不付出任何代价。</p>
     */
    public static void killWithCeremonialSword(ServerPlayerEntity attacker, ServerPlayerEntity target, Blow blow) {
        if (!SparkFactionApi.allowsPlayerAction(attacker, target, SparkDlcDeathReasons.CEREMONIAL_BLADE)) {
            return;
        }
        GrandWitchRuntimeComponent runtime = GrandWitchRuntimeComponent.KEY.get(attacker);
        if (!GrandWitchRules.canAttemptCeremonialSwordKill(
                runtime.getSwordKillCooldownTicks(), runtime.isSwordStrikeInProgress())) {
            return;
        }
        // Both direct strikes and delayed dash contacts are immediate melee, never the dash skill cooldown.
        // 左键与延迟冲刺接触都是即时近战，不能把冲刺技能冷却当成左键禁用。
        ItemStack weapon = new ItemStack(SparkDlcItems.ceremonialSword());
        if (!canStrike(attacker, target)
                || SparkTraitsApi.blocksWeaponAction(attacker, weapon)) {
            return;
        }
        runtime.setSwordStrikeInProgress(true);
        try {
            if (SparkTraitsApi.shouldCancelMeleeAttack(attacker, target, weapon)) {
                return;
            }
            GameRecordManager.recordItemUse(
                    attacker,
                    Registries.ITEM.getId(SparkDlcItems.ceremonialSword()),
                    target,
                    null
            );
            boolean boundVendetta = VendettaInteractionService.isActiveVendetta(target)
                    && VendettaInteractionService.isExactPair(attacker, target);
            boolean alreadyNonFinal = SparkTraitsApi.isNonFinalKillPending(target, attacker);
            // One attack in both modes (2026-12-03), with the blade's pierce through every absorbing layer declared on
            // it, so a converted protection meets the same budget in classic mode as on the pool; a stand-in's owner
            // is killed outright (BladeStrike). / 两种模式下同一次攻击（2026-12-03），其上声明了击穿所有吸收层的穿透，因此已转换的
            // 保护在原模式下与在血量池上遇到同一份额度；替身的主人被直接击杀（BladeStrike）。
            BladeStrike.strike(blow.aim(BodyHit.of(target,
                                    attacker.getServerWorld().getDamageSources().playerAttack(attacker), attacker,
                                    SparkDlcDeathReasons.CEREMONIAL_BLADE), attacker, target)
                    .piercing(Integer.MAX_VALUE)
                    .onLanding(() -> attacker.getServerWorld().sendEntityDamage(target,
                            attacker.getServerWorld().getDamageSources().generic()))
                    .build(), blow.outright(), () -> GameFunctions.killPlayer(target, true, attacker,
                    SparkDlcDeathReasons.CEREMONIAL_BLADE));
            // A non-final kill (e.g. a Depression fake death) never reaches AFTER, which would leave the sword
            // with no kill cooldown; it keeps Traits' reduced share of the kill cooldown instead.
            // 非最终击杀（如抑郁假死）不会派发 AFTER，否则仪礼剑不会进入击杀冷却；改为保留 Traits 规定的缩短冷却。
            if (!alreadyNonFinal && SparkTraitsApi.isNonFinalKillPending(target, attacker)) {
                runtime.setSwordKillCooldownTicks(SparkTraitsApi.getNonFinalKillCooldownTicks(
                        GrandWitchRules.CEREMONIAL_SWORD_KILL_COOLDOWN_TICKS));
            }
            // Vendetta terminal removal has no ordinary AFTER event; its cleared bond confirms that outcome.
            // 仇杀客的终止移除不派发普通 AFTER；其他旁观切换不能作为确认击杀的依据。
            if (boundVendetta && !VendettaInteractionService.isActiveVendetta(target) && target.isSpectator()) {
                completeSwordKill(attacker, target);
            }
        } finally {
            runtime.setSwordStrikeInProgress(false);
        }
    }

    private static void completeSwordKill(ServerPlayerEntity attacker, ServerPlayerEntity target) {
        GrandWitchRuntimeComponent.KEY.get(attacker)
                .setSwordKillCooldownTicks(GrandWitchRules.CEREMONIAL_SWORD_KILL_COOLDOWN_TICKS);
        target.playSound(SoundEvents.ITEM_TRIDENT_HIT, 1.0f, 0.8f);
    }

    public record AttackDecision(boolean handled, boolean resetVanillaCooldown, boolean kill) {
    }

    /**
     * How one blow of the sword meets a body on the pool. {@link #SLASH}: the fully charged left click, along the
     * attacker's look, rewound for the attacker's ping ({@code BodyHit.Builder.onLook}), dealing the attack damage of
     * the sword in the attacker's main hand ({@code MeleeAttackDamage.of}: the sword's attribute is the slash,
     * {@link GrandWitchRules#CEREMONIAL_SWORD_SLASH_DAMAGE}). {@link #DASH}: a contact of
     * the server's dash sweep, along the attacker's look from its eyes against the victim's current pose (nothing a
     * client aimed, so nothing rewound). {@link #STAND_IN}: a Raven Form crow struck in its owner's place, whose owner
     * is killed outright as before.
     * 仪礼剑的一击在血量池上如何与身体相遇。{@link #SLASH}：满蓄力左键，沿攻击者视线，按攻击者延迟回溯
     * （{@code BodyHit.Builder.onLook}），造成攻击者主手中剑的攻击伤害（{@code MeleeAttackDamage.of}：剑的属性即这一斩，
     * {@link GrandWitchRules#CEREMONIAL_SWORD_SLASH_DAMAGE}）。{@link #DASH}：服务端冲刺扫掠的接触，自攻击者眼睛沿其
     * 视线、对受害者当前姿态求解（并非客户端瞄准，因此不回溯）。{@link #STAND_IN}：代替其主人被击中的化鸦乌鸦，其主人
     * 与以往一样被直接击杀。
     */
    public enum Blow {
        SLASH,
        DASH,
        STAND_IN;

        /**
         * The vanilla damage of this blow, struck by {@code attacker}: a slash deals the attack damage of the
         * attacker's main-hand stack, the sword it slashes with; a dash contact
         * {@link GrandWitchRules#CEREMONIAL_SWORD_DASH_DAMAGE}, a move of its own. / 由 {@code attacker} 打出的这一击的
         * 原版伤害：一斩造成攻击者主手物品堆（即挥出的剑）的攻击伤害；冲刺接触是另一种招式，造成
         * {@link GrandWitchRules#CEREMONIAL_SWORD_DASH_DAMAGE}。
         */
        public float damage(ServerPlayerEntity attacker) {
            return switch (this) {
                case SLASH -> MeleeAttackDamage.of(attacker.getMainHandStack());
                case DASH -> GrandWitchRules.CEREMONIAL_SWORD_DASH_DAMAGE;
                case STAND_IN -> 0.0F;
            };
        }

        /** Whether the victim is killed outright, off the pool. / 受害者是否不经血量池、被直接击杀。 */
        public boolean outright() {
            return this == STAND_IN;
        }

        BodyHit.Builder aim(BodyHit.Builder hit, ServerPlayerEntity attacker, ServerPlayerEntity target) {
            if (this == SLASH) {
                return hit.onLook(attacker, damage(attacker));
            }
            Vec3d eyes = attacker.getEyePos();
            Box box = target.getBoundingBox();
            double reach = eyes.distanceTo(box.getCenter()) + Math.sqrt(box.getLengthX() * box.getLengthX()
                    + box.getLengthY() * box.getLengthY() + box.getLengthZ() * box.getLengthZ());
            return hit.onRay(null, eyes, eyes.add(attacker.getRotationVec(1.0F).multiply(reach)), damage(attacker));
        }
    }
}
