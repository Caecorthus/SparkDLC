package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.attack.api.ProtectionDecision;
import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.attack.ProtectionDispatch;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.ProtectionRule;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.bodyguard.BodyguardRules;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelEffects;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterSecondSkillComponent;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendParticipation;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.api.TraitRemovalReason;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandFinalMomentService;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.caecorthus.sparkdlc.trait.killer.KillerTraitService;
import dev.caecorthus.sparkdlc.trait.killer.KillerTraits;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.ModEffects;
import org.agmas.noellesroles.professor.IronManPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The Second Strike killer trait on the body-health pool (owner 2026-11-30): a hit a shield took whole lands once
 * more, through every landing step again; a second shield takes the repeat whole again, and with none left it lands
 * on the body. The outcome is the repeat's if its kill ran, otherwise ABSORBED. Never repeated: the repeat itself, a
 * hit an immunity stopped (the dormant Fiend), a hit no shield took, a hit nobody answers for, a hit of a player who
 * is not an eligible Second Strike killer. The Final Moment Loose End, who is no killer, is the one other holder
 * (owner 2026-12-04: its loadout carries the trait). With health mode off the same rule repeats the kill (2026-12-03:
 * it used to retry only after the psycho armour, Iron Man or whiskey).
 *
 * <p>Checked on real server players in a faked running round, through the real registered rules, the real trait
 * component and the real Wathe kill. The harness is that of {@code ShieldHitGameTest}.</p>
 */
public final class SecondStrikeHitGameTest implements FabricGameTest {
    /** One pixel of the player model at scale 1. */
    private static final double PX = 1.875 / 32.0;
    /** How far in front of the victim the attacker's eyes are. */
    private static final double STRIKE_DISTANCE = 2.0;
    /** The victim faces west (-X). */
    private static final float VICTIM_YAW = 90.0F;
    /** An attacker in front of that victim looks east (+X). */
    private static final float STRIKER_YAW = -90.0F;
    /** The height above the victim's soles at which a look passes the chest. */
    private static final double CHEST_UP = 20 * PX;
    /** Stamina ticks the Democracy Shield holder starts with. */
    private static final float STAMINA = 200.0F;
    /** What one blocked knife hit costs the Democracy Shield. */
    private static final float KNIFE_BLOCK_TICKS = BodyguardRules.staminaCostTicks(BodyguardRules.SHIELD_BLOCK_POINTS);

    private static final Set<BodyPart> HEAD = EnumSet.of(BodyPart.HEAD);
    private static final Set<BodyPart> CHEST = EnumSet.of(BodyPart.CHEST);
    private static final int[] WHOLE = {35, 85, 70, 60, 60, 65, 65, 20, 20};
    /** The pool after one 0.1 hit on the chest. */
    private static final int[] ONE_CLICK = {35, 84, 70, 60, 60, 65, 65, 20, 20};

    /**
     * Every consumable shield, alone, against a Second Strike killer: the shield takes the 0.1 hit whole and is spent,
     * the repeat finds no layer and lands on the body exactly once. It only wounds, so the outcome stays ABSORBED.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void oneLayerIsSpentAndTheRepeatLandsOnTheBody(TestContext context) {
        Round round = new Round(context, "one_layer");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.secondStrike(attacker);
            for (Shield shield : layers(round)) {
                round.body.restoreAll();
                shield.arm.accept(victim);
                check(shield.up.test(victim), shield.name + " is up");
                AttackOutcome outcome = click(victim, attacker);
                check(outcome == AttackOutcome.ABSORBED, shield.name + ": a repeat that only wounds is still "
                        + "ABSORBED: " + outcome);
                check(!shield.up.test(victim), shield.name + " is spent by the first strike");
                checkPool(round.body, shield.name + ": the repeat lands on the body once", ONE_CLICK);
                shield.disarm.accept(victim);
            }
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A lethal hit a single layer took: the repeat lands on the head and kills, through the real Wathe kill (the
     * spent layer's kill hook answers "not mine" in the scope); the outcome is the repeat's, LETHAL.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aLethalRepeatKillsAndIsTheOutcome(TestContext context) {
        Round round = new Round(context, "lethal");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.secondStrike(attacker);
            IronManPlayerComponent ironMan = IronManPlayerComponent.KEY.get(victim);
            ironMan.applyBuff();

            AttackOutcome outcome = BodyDamageService.land(lethal(victim, attacker));
            check(!ironMan.hasBuff(), "Iron Man took the first strike");
            check(outcome == AttackOutcome.LETHAL, "the repeat's outcome is the hit's: " + outcome);
            check(round.game.isPlayerDead(victim.getUuid()), "the repeat killed the victim");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Two layers against a Second Strike killer: the first strike spends one, the repeat the other, and nothing
     * reaches the body, even for a lethal hit; the kill never runs and the outcome is ABSORBED. Iron Man then whiskey
     * (two shields), two whiskey levels and two psycho armour points (two units of one shield). The next hit finds
     * one layer left, or none: spent and landed, or landed once without any repeat.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void twoLayersTakeBothStrikes(TestContext context) {
        Round round = new Round(context, "two_layers");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.secondStrike(attacker);
            Runnable noKill = () -> {
                throw new GameTestException("a hit two layers took runs no kill");
            };

            IronManPlayerComponent ironMan = IronManPlayerComponent.KEY.get(victim);
            ironMan.applyBuff();
            victim.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 0));
            AttackOutcome outcome = BodyDamageService.land(lethal(victim, attacker), noKill);
            check(outcome == AttackOutcome.ABSORBED, "Iron Man and whiskey absorb both strikes: " + outcome);
            check(!ironMan.hasBuff() && whiskeyLayers(victim) == 0, "both layers are spent: whiskey "
                    + whiskeyLayers(victim));
            checkPool(round.body, "two shields: the body is untouched", WHOLE);

            victim.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 1));
            outcome = BodyDamageService.land(lethal(victim, attacker), noKill);
            check(outcome == AttackOutcome.ABSORBED && whiskeyLayers(victim) == 0,
                    "two whiskey levels absorb both strikes: " + outcome + ", whiskey " + whiskeyLayers(victim));
            checkPool(round.body, "two whiskey levels: the body is untouched", WHOLE);

            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
            psycho.psychoTicks = 200;
            psycho.armour = 2;
            outcome = BodyDamageService.land(lethal(victim, attacker), noKill);
            check(outcome == AttackOutcome.ABSORBED && psycho.getArmour() == 0,
                    "two psycho armour points absorb both strikes: " + outcome + ", armour " + psycho.getArmour());
            checkPool(round.body, "two psycho points: the body is untouched", WHOLE);
            psycho.psychoTicks = 0;
            psycho.armour = 0;

            // Three layers: the next hit spends two, one is left. / 三层：一击消耗两层，剩一层。
            ironMan.applyBuff();
            victim.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 1));
            check(click(victim, attacker) == AttackOutcome.ABSORBED && !ironMan.hasBuff()
                    && whiskeyLayers(victim) == 1, "three layers: one hit spends two, whiskey " + whiskeyLayers(victim));
            checkPool(round.body, "three layers", WHOLE);
            check(click(victim, attacker) == AttackOutcome.ABSORBED && whiskeyLayers(victim) == 0,
                    "the last layer takes the next first strike");
            checkPool(round.body, "the repeat of the next hit lands", ONE_CLICK);

            // No layer: no shield took the hit, nothing repeats it. / 无层：没有护盾接下，不重复。
            round.body.restoreAll();
            check(click(victim, attacker) == AttackOutcome.WOUNDED, "with no layer the hit lands");
            checkPool(round.body, "a hit no shield took lands once", ONE_CLICK);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The same shields against a killer without the trait, and against an attacker who holds it but may not use it
     * (a civilian): one layer spent, the body untouched, ABSORBED, as before.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void withoutAnEligibleSecondStrikeOneLayerTakesTheHit(TestContext context) {
        Round round = new Round(context, "plain");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            check(!KillerTraitService.repeatsShieldedHit(lethal(victim, attacker)), "no trait, no repeat");
            for (Shield shield : layers(round)) {
                round.body.restoreAll();
                shield.arm.accept(victim);
                check(click(victim, attacker) == AttackOutcome.ABSORBED, shield.name + " absorbs the hit");
                check(!shield.up.test(victim), shield.name + " is spent");
                checkPool(round.body, shield.name + ": without the trait the body is untouched", WHOLE);
                shield.disarm.accept(victim);
            }

            round.secondStrike(attacker);
            round.game.addRole(attacker, WatheRoles.CIVILIAN);
            check(!KillerTraitService.repeatsShieldedHit(lethal(victim, attacker)),
                    "a civilian holding the trait is no eligible killer");
            IronManPlayerComponent ironMan = IronManPlayerComponent.KEY.get(victim);
            ironMan.applyBuff();
            AttackOutcome outcome = BodyDamageService.land(lethal(victim, attacker), () -> {
                throw new GameTestException("an ineligible holder's absorbed hit runs no kill");
            });
            check(outcome == AttackOutcome.ABSORBED && !ironMan.hasBuff(), "an ineligible holder: " + outcome);
            checkPool(round.body, "an ineligible holder: the body is untouched", WHOLE);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Hits that are not repeated, with a Second Strike killer in the round: one nobody answers for (a shield takes it
     * whole, nothing repeats it), the holder's hit on himself, an environment hit and a hit that ignores shields (no
     * shield is asked, so the whiskey stays and the hit lands once).
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void hitsWithoutAKillerOrNotOfferedToShieldsAreNotRepeated(TestContext context) {
        Round round = new Round(context, "unowned");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.secondStrike(attacker);
            DamageSource source = victim.getDamageSources().playerAttack(attacker);

            victim.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 0));
            BodyHit nobody = BodyHit.of(victim, source, null, GameConstants.DeathReasons.KNIFE).on(CHEST, 0.1F).build();
            check(nobody.offeredToShields() && !KillerTraitService.repeatsShieldedHit(nobody),
                    "a weapon hit nobody answers for is offered to shields and not repeated");
            check(BodyDamageService.land(nobody) == AttackOutcome.ABSORBED && whiskeyLayers(victim) == 0,
                    "the whiskey takes a hit nobody answers for");
            checkPool(round.body, "a hit nobody answers for is not repeated", WHOLE);

            BodyHit self = BodyHit.of(attacker, attacker.getDamageSources().generic(), attacker,
                    GameConstants.DeathReasons.KNIFE).on(CHEST, 0.1F).build();
            check(!KillerTraitService.repeatsShieldedHit(self), "the holder's hit on himself is not repeated");

            victim.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 0));
            BodyHit environment = BodyHit.of(victim, victim.getDamageSources().generic(), null,
                    GameConstants.DeathReasons.VANILLA_DEATH).on(CHEST, 0.1F).withoutWeapon().build();
            check(!environment.offeredToShields(), "an environment hit is offered to no shield");
            check(BodyDamageService.land(environment) == AttackOutcome.WOUNDED && whiskeyLayers(victim) == 1,
                    "an environment hit lands past the whiskey");
            checkPool(round.body, "an environment hit lands once", ONE_CLICK);

            round.body.restoreAll();
            BodyHit ignoring = BodyHit.of(victim, source, attacker, GameConstants.DeathReasons.KNIFE)
                    .on(CHEST, 0.1F).ignoringShields().build();
            check(!ignoring.offeredToShields() && KillerTraitService.repeatsShieldedHit(ignoring),
                    "a Second Strike hit that ignores shields is offered to none");
            check(BodyDamageService.land(ignoring) == AttackOutcome.WOUNDED && whiskeyLayers(victim) == 1,
                    "a hit that ignores shields lands past the whiskey");
            checkPool(round.body, "a hit that ignores shields lands once", ONE_CLICK);
            victim.removeStatusEffect(ModEffects.WHISKEY_SHIELD);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * An immunity's block is no shield: a dormant Fiend blocks a Second Strike killer's blast, the kill never runs, the
     * body is whole and the Fiend's own Iron Man is never asked, first strike or repeat. And the condition the landing
     * point repeats on: the dispatcher reports that the shield stage ran only when an immunity did not end the hit.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anImmunityBlockIsNotRepeated(TestContext context) {
        Round round = new Round(context, "fiend");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity fiend = round.victim;
            round.begin(true, WatheRoles.KILLER, SparkDlcRoles.fiend());
            round.secondStrike(attacker);
            check(FiendParticipation.isDormantFiend(fiend), "the victim is a dormant Fiend");
            IronManPlayerComponent ironMan = IronManPlayerComponent.KEY.get(fiend);
            ironMan.applyBuff();

            BodyHit blast = BodyHit.of(fiend, round.world.getDamageSources().explosion(null, null), attacker,
                    GameConstants.DeathReasons.GRENADE).onEachPart(new float[]{9, 9, 9, 9, 9, 9, 9, 9, 9}).build();
            check(blast.offeredToShields() && KillerTraitService.repeatsShieldedHit(blast),
                    "had a shield taken it, this blast would be repeated");
            AttackOutcome outcome = BodyDamageService.land(blast, () -> {
                throw new GameTestException("a blocked blast runs no kill");
            });
            check(outcome == AttackOutcome.ABSORBED, "the Fiend blocks the blast: " + outcome);
            checkPool(round.body, "a blast at a dormant Fiend", WHOLE);
            check(ironMan.hasBuff(), "no shield was asked, so Iron Man is still up");
            ironMan.removeBuff();

            // The decision the repeat is gated on. / 重复所依据的裁决。
            ProtectionRule barrier = hit -> ProtectionAnswer.blocked();
            ProtectionRule layer = hit -> ProtectionAnswer.absorbed();
            ProtectionDecision decision = ProtectionDispatch.decide(List.of(barrier), List.of(layer), blast);
            check(decision.verdict() == ProtectionDecision.Verdict.ABSORBED && !decision.shieldsAsked(),
                    "an immunity's block ends the hit before the shields: " + decision);
            decision = ProtectionDispatch.decide(List.of(), List.of(layer), blast);
            check(decision.verdict() == ProtectionDecision.Verdict.ABSORBED && decision.shieldsAsked(),
                    "a shield's absorb is the shield stage's: " + decision);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The Democracy Shield is a barrier that is not consumed: while raised it takes the Second Strike repeat whole
     * again and is charged its flat price for each strike, on the pool and on vanilla's own frontal block of the
     * knife's click (the repeat of that blow goes through the pool's shields); the body is untouched.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRaisedDemocracyShieldBlocksTheRepeatToo(TestContext context) {
        Round round = new Round(context, "democracy");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.secondStrike(attacker);
            raiseShield(victim);
            PlayerStaminaComponent stamina = PlayerStaminaComponent.KEY.get(victim);

            check(click(victim, attacker) == AttackOutcome.ABSORBED, "the raised shield blocks both strikes");
            checkPool(round.body, "a hit the shield blocked twice", WHOLE);
            near(stamina.getSprintingTicks(), STAMINA - 2 * KNIFE_BLOCK_TICKS, "each strike pays the flat price");

            // A full bar again, so the two prices below do not empty it and break the shield.
            raiseShield(victim);
            round.world.getServer().setPvpEnabled(true);
            endJoinProtection(victim);
            float before = stamina.getSprintingTicks();
            victim.timeUntilRegen = 0;
            attacker.attack(victim);
            checkPool(round.body, "a click vanilla blocked, repeated", WHOLE);
            near(stamina.getSprintingTicks(), before - 2 * KNIFE_BLOCK_TICKS,
                    "vanilla's block and the repeat each pay the flat price");
            check(attacker.getItemCooldownManager().isCoolingDown(WatheItems.KNIFE),
                    "a click the shield blocked costs the attacker a kill");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * With health mode off the pool is not involved and Second Strike is the attack core's repeat of the kill: a kill
     * one whiskey level stops is settled once more and commits.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void withHealthModeOffSecondStrikeIsTheKillRetry(TestContext context) {
        Round round = new Round(context, "off");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(false, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.secondStrike(attacker);
            check(!BodyDamageService.applies(victim), "health mode is off");
            victim.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 0));
            GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.KNIFE);
            check(whiskeyLayers(victim) == 0, "the whiskey stopped the first strike");
            check(round.game.isPlayerDead(victim.getUuid()), "the retry commits the kill");
            checkPool(round.body, "with health mode off the pool is untouched", WHOLE);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * With health mode off the owner's rule holds too (2026-12-03, mode parity): a classic kill ANY shield takes whole
     * is run once more by the attack core's repeat, the converted shields (the Ninja's parry, the Guardian Angel's and
     * the Specter's shields, the Democracy Shield) as well as the native layers (Iron Man, whiskey, psycho armour),
     * which only the latter three did before; the repeat finds the layer spent and commits the kill. The Democracy
     * Shield, still raised, takes the repeat as well and is paid twice. Without the trait the shield holds and nothing
     * is repeated.
     * 血量模式关闭时所有者的规则同样成立（2026-12-03，模式互通）：被任何护盾整个接下的原模式击杀都由攻击核心的重复规则再执行一次，
     * 已转换的护盾（忍者格挡、守护天使与幽魂的护盾、民主盾牌）与原生护盾层（铁人、威士忌、疯魔护甲）一样，而以往只有后三者如此；
     * 重复的一次发现护盾层已被消耗，击杀成立。仍举着的民主盾牌也接下重复的一次，付出两次代价。没有该词条时护盾挡下，什么都不重复。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void withHealthModeOffEveryShieldIsRepeatedToo(TestContext context) {
        Round round = new Round(context, "off_any");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(false, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            check(!BodyDamageService.applies(victim), "health mode is off");
            for (Shield shield : layers(round)) {
                shield.arm.accept(victim);
                GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.KNIFE);
                check(!round.game.isPlayerDead(victim.getUuid()) && !shield.up.test(victim),
                        "without the trait " + shield.name + " takes the kill and nothing repeats it");
                shield.disarm.accept(victim);
            }
            round.secondStrike(attacker);
            for (Shield shield : layers(round)) {
                shield.arm.accept(victim);
                GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.KNIFE);
                check(!shield.up.test(victim), shield.name + " took the first strike");
                check(round.game.isPlayerDead(victim.getUuid()), "the repeat after " + shield.name + " commits the kill");
                shield.disarm.accept(victim);
                round.revive(victim);
            }

            raiseShield(victim);
            PlayerStaminaComponent stamina = PlayerStaminaComponent.KEY.get(victim);
            GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.KNIFE);
            check(!round.game.isPlayerDead(victim.getUuid()), "the raised Democracy Shield takes the strike and the repeat");
            near(stamina.getSprintingTicks(), STAMINA - 2 * KNIFE_BLOCK_TICKS, "each block pays the flat price");
            lowerShield(victim);
            checkPool(round.body, "with health mode off the pool is untouched", WHOLE);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The Final Moment Loose End holds Second Strike (owner 2026-12-04) although it is no killer: on the pool a hit
     * Iron Man took whole is repeated for it and lands on the body, and a lethal one kills. The same Loose End holding
     * the trait outside the Final Moment (not marked) is no holder: the shield takes the hit and nothing repeats it.
     * Marked but without the trait, it is no holder either.
     * 终局时刻的亡命徒虽不是杀手，也持有二次打击（所有者 2026-12-04）：在血量池上，被铁人整个接下的一击会为它再落一次并落到
     * 身体上，致命的一击则会杀死目标。同一名亡命徒若持有该词条但不在终局时刻中（未被标记），就不是持有者：护盾接下这一击，
     * 不会重复。已被标记但没有该词条时同样不是持有者。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theFinalMomentLooseEndRepeatsAShieldedHitOnThePool(TestContext context) {
        Round round = new Round(context, "loose_end");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(true, WatheRoles.LOOSE_END, WatheRoles.CIVILIAN);
            round.secondStrike(attacker);
            IronManPlayerComponent ironMan = IronManPlayerComponent.KEY.get(victim);

            // Control: outside the Final Moment the Loose End is no eligible holder. / 对照：终局时刻之外亡命徒不是合格持有者。
            check(!LastStandFinalMomentService.isFinalMomentLooseEnd(attacker)
                            && !KillerTraitService.repeatsShieldedHit(lethal(victim, attacker)),
                    "a Loose End holding Second Strike outside the Final Moment is no holder");
            ironMan.applyBuff();
            AttackOutcome outcome = click(victim, attacker);
            check(outcome == AttackOutcome.ABSORBED && !ironMan.hasBuff(), "an unmarked Loose End: Iron Man takes the "
                    + "hit: " + outcome);
            checkPool(round.body, "an unmarked Loose End's hit a shield took is not repeated", WHOLE);

            round.finalMomentLooseEnd(attacker);
            check(KillerTraitService.repeatsShieldedHit(lethal(victim, attacker)),
                    "the Final Moment Loose End is a Second Strike holder");
            ironMan.applyBuff();
            outcome = click(victim, attacker);
            check(outcome == AttackOutcome.ABSORBED && !ironMan.hasBuff(), "the Final Moment Loose End: Iron Man takes "
                    + "the first strike: " + outcome);
            checkPool(round.body, "the Final Moment Loose End's repeat lands on the body once", ONE_CLICK);

            round.body.restoreAll();
            ironMan.applyBuff();
            outcome = BodyDamageService.land(lethal(victim, attacker));
            check(!ironMan.hasBuff(), "Iron Man took the Loose End's first strike");
            check(outcome == AttackOutcome.LETHAL && round.game.isPlayerDead(victim.getUuid()),
                    "the Loose End's lethal repeat kills the victim: " + outcome);

            TraitPlayerComponent.KEY.get(attacker).clearActiveTraits(TraitRemovalReason.INTERNAL);
            check(LastStandFinalMomentService.isFinalMomentLooseEnd(attacker)
                            && !KillerTraitService.repeatsShieldedHit(lethal(victim, attacker)),
                    "the Final Moment Loose End without Second Strike is no holder");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The same with health mode off: a classic kill any shield takes whole is run once more for the Final Moment Loose
     * End and commits; for the unmarked Loose End the shield holds and nothing is repeated.
     * 血量模式关闭时同理：被任何护盾整个接下的原模式击杀，对终局时刻的亡命徒会再执行一次并成立；对未被标记的亡命徒，护盾挡下，
     * 什么都不重复。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theFinalMomentLooseEndRepeatsAShieldedKillWithHealthModeOff(TestContext context) {
        Round round = new Round(context, "loose_end_off");
        try {
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            round.begin(false, WatheRoles.LOOSE_END, WatheRoles.CIVILIAN);
            round.secondStrike(attacker);
            check(!BodyDamageService.applies(victim), "health mode is off");
            for (Shield shield : layers(round)) {
                shield.arm.accept(victim);
                GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.KNIFE);
                check(!round.game.isPlayerDead(victim.getUuid()) && !shield.up.test(victim),
                        "an unmarked Loose End: " + shield.name + " takes the kill and nothing repeats it");
                shield.disarm.accept(victim);
            }

            round.finalMomentLooseEnd(attacker);
            for (Shield shield : layers(round)) {
                shield.arm.accept(victim);
                GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.KNIFE);
                check(!shield.up.test(victim), shield.name + " took the Loose End's first strike");
                check(round.game.isPlayerDead(victim.getUuid()),
                        "the Final Moment Loose End's repeat after " + shield.name + " commits the kill");
                shield.disarm.accept(victim);
                round.revive(victim);
            }
            checkPool(round.body, "with health mode off the pool is untouched", WHOLE);
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- Shields ----

    /** One consumable protection, armed with exactly one unit; {@code up} says whether that unit is still there. */
    private record Shield(String name, Consumer<ServerPlayerEntity> arm, Predicate<ServerPlayerEntity> up,
                          Consumer<ServerPlayerEntity> disarm) {
    }

    /** Every consumable shield of the pool (the Democracy Shield, which is not consumed, has its own test). */
    private static List<Shield> layers(Round round) {
        return List.of(
                new Shield("the Ninja's parry", player -> {
                    round.game.addRole(player, SparkDlcRoles.ninja());
                    WitchPlayerComponent.KEY.get(player).beginNinjaParryWindow(50);
                }, player -> WitchPlayerComponent.KEY.get(player).isNinjaParryActive(), player -> {
                    WitchPlayerComponent.KEY.get(player).clearNinjaParryWindow();
                    round.game.addRole(player, WatheRoles.CIVILIAN);
                }),
                new Shield("the Guardian Angel's shield",
                        player -> player.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(),
                                200)),
                        player -> player.hasStatusEffect(GuardianAngelEffects.guardianShield()),
                        player -> player.removeStatusEffect(GuardianAngelEffects.guardianShield())),
                new Shield("Iron Man", player -> IronManPlayerComponent.KEY.get(player).applyBuff(),
                        player -> IronManPlayerComponent.KEY.get(player).hasBuff(),
                        player -> IronManPlayerComponent.KEY.get(player).removeBuff()),
                new Shield("the whiskey shield",
                        player -> player.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 0)),
                        player -> player.hasStatusEffect(ModEffects.WHISKEY_SHIELD),
                        player -> player.removeStatusEffect(ModEffects.WHISKEY_SHIELD)),
                new Shield("the Otherworld shield", player -> {
                    SpecterSecondSkillComponent specter = SpecterSecondSkillComponent.KEY.get(player);
                    specter.clear();
                    check(specter.activate(1), "the Otherworld window opens");
                }, player -> SpecterSecondSkillComponent.KEY.get(player).getShieldLayers() > 0,
                        player -> SpecterSecondSkillComponent.KEY.get(player).clear()),
                new Shield("the psycho armour", player -> {
                    PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
                    psycho.psychoTicks = 200;
                    psycho.armour = 1;
                }, player -> PlayerPsychoComponent.KEY.get(player).getArmour() > 0, player -> {
                    PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
                    psycho.psychoTicks = 0;
                    psycho.armour = 0;
                })
        );
    }

    /** The Democracy Shield in the main hand, raised long enough to block, with a full bar. */
    private static void raiseShield(ServerPlayerEntity player) {
        if (player.isUsingItem()) {
            player.clearActiveItem();
        }
        player.getInventory().selectedSlot = 0;
        player.getInventory().setStack(0, new ItemStack(SparkDlcItems.democracyShield()));
        player.setCurrentHand(Hand.MAIN_HAND);
        setUseTicks(player, 10);
        PlayerStaminaComponent stamina = PlayerStaminaComponent.KEY.get(player);
        stamina.setMaxSprintTime((int) STAMINA);
        stamina.setSprintingTicks(STAMINA);
        stamina.setExhausted(false);
    }

    /** Lowers and takes away the Democracy Shield, the stamina bar reset. */
    private static void lowerShield(ServerPlayerEntity player) {
        player.clearActiveItem();
        player.getInventory().setStack(0, ItemStack.EMPTY);
        PlayerStaminaComponent.KEY.get(player).reset();
    }

    /** A 0.1 hit on the chest that {@code attacker} answers for, as the knife's click. */
    private static AttackOutcome click(ServerPlayerEntity victim, ServerPlayerEntity attacker) {
        return BodyDamageService.damageThroughArmor(victim, CHEST, BladeRules.KNIFE_PLAIN_DAMAGE,
                victim.getDamageSources().playerAttack(attacker), attacker, GameConstants.DeathReasons.KNIFE);
    }

    /** A 4-point hit on the head (40 of its 35), lethal on a whole pool. */
    private static BodyHit lethal(ServerPlayerEntity victim, ServerPlayerEntity attacker) {
        return BodyHit.of(victim, victim.getDamageSources().playerAttack(attacker), attacker,
                GameConstants.DeathReasons.KNIFE).on(HEAD, 4.0F).build();
    }

    private static int whiskeyLayers(ServerPlayerEntity player) {
        StatusEffectInstance whiskey = player.getStatusEffect(ModEffects.WHISKEY_SHIELD);
        return whiskey == null ? 0 : whiskey.getAmplifier() + 1;
    }

    // ---- Harness (see ShieldHitGameTest) ----

    /**
     * A faked running round around a fresh attacker, who holds a Wathe knife in the selected hotbar slot, and a fresh
     * victim. {@link #restore} puts back the round status, the roles, profiles, deaths and traits of both players, the
     * psycho counter, the health-mode switch, the round clock, the PvP switch and the bodies.
     */
    private static final class Round {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        final ServerPlayerEntity attacker;
        final ServerPlayerEntity victim;
        final BodyHealthComponent body;
        final Vec3d feet;
        private final GameTimeComponent clock;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final int timeBefore;
        private final int psychosBefore;
        private final boolean pvpBefore;
        /** Whether {@link #finalMomentLooseEnd} wrote the world's trait state. / 是否写过世界词条状态。 */
        private boolean finalMoment;

        Round(TestContext context, String name) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            clock = GameTimeComponent.KEY.get(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            timeBefore = clock.getTime();
            psychosBefore = game.getPsychosActive();
            pvpBefore = world.getServer().isPvpEnabled();
            attacker = newPlayer(context, name + "_attacker");
            victim = newPlayer(context, name + "_victim");
            feet = stand(context, victim);
            body = BodyHealthComponent.KEY.get(victim);
            attacker.getInventory().selectedSlot = 0;
            attacker.getInventory().setStack(0, new ItemStack(WatheItems.KNIFE));
            aim(attacker, feet, CHEST_UP);
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
        }

        void begin(boolean healthMode, Role attackerRole, Role victimRole) {
            mode.setEnabled(healthMode);
            game.addRole(attacker, attackerRole);
            game.addRole(victim, victimRole);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(game.isRunning() && GameFunctions.isPlayerPlayingAndAlive(attacker)
                    && GameFunctions.isPlayerPlayingAndAlive(victim), "the faked round counts both players as alive");
        }

        /** Brings a dead player back into the round, whole and where the victim stands. */
        void revive(ServerPlayerEntity player) {
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            bodiesOf(player).forEach(Entity::discard);
            player.changeGameMode(GameMode.SURVIVAL);
            player.setPosition(feet);
            player.setHeadYaw(VICTIM_YAW);
            BodyHealthComponent.KEY.get(player).restoreAll();
            check(GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(), "the revived player is alive");
        }

        /** Gives {@code player} the Second Strike trait, the only one, through the real trait component. */
        void secondStrike(ServerPlayerEntity player) {
            TraitPlayerComponent traits = TraitPlayerComponent.KEY.get(player);
            traits.setActiveTraits(List.of(KillerTraits.SECOND_STRIKE), TraitAssignmentReason.INTERNAL);
            check(traits.hasActiveTrait(KillerTraits.SECOND_STRIKE), "the attacker holds Second Strike");
        }

        /**
         * Makes {@code player}, who already plays the Loose End, the Final Moment Loose End as
         * {@code LastStandFinalMomentService.isFinalMomentLooseEnd} reads it: the moment active in the world's trait
         * state and the player marked as its Loose End. {@link #restore} then clears the world's trait round state,
         * as the next round's start does for a world without a running round.
         * 让已是亡命徒的 {@code player} 成为 {@code LastStandFinalMomentService.isFinalMomentLooseEnd} 所读取的终局时刻亡命徒：
         * 世界词条状态中终局时刻进行中，且该玩家被标记为终局亡命徒。之后 {@link #restore} 会像下一局开始时对没有进行中对局的
         * 世界所做的那样，清除世界的词条回合状态。
         */
        void finalMomentLooseEnd(ServerPlayerEntity player) {
            TraitWorldComponent traits = TraitWorldComponent.KEY.get(world);
            check(finalMoment || !traits.isFinalMomentActive(), "no Final Moment runs when the test starts");
            check(game.getRole(player) == WatheRoles.LOOSE_END, "the player plays the Loose End");
            finalMoment = true;
            traits.setFinalMomentActive(true);
            traits.markFinalMomentLooseEnd(player.getUuid());
            check(LastStandFinalMomentService.isFinalMomentLooseEnd(player), "the player is the Final Moment Loose End");
        }

        List<PlayerBodyEntity> bodiesOf(ServerPlayerEntity player) {
            UUID uuid = player.getUuid();
            return world.getEntitiesByClass(PlayerBodyEntity.class, new Box(feet, feet).expand(16.0),
                    corpse -> uuid.equals(corpse.getPlayerUuid()));
        }

        void restore() {
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : List.of(attacker, victim)) {
                TraitPlayerComponent.KEY.get(player).clearActiveTraits(TraitRemovalReason.INTERNAL);
                game.getRoles().remove(player.getUuid());
                game.getGameProfiles().remove(player.getUuid());
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
                bodiesOf(player).forEach(Entity::discard);
                if (player.isSpectator()) {
                    player.changeGameMode(GameMode.SURVIVAL);
                }
            }
            if (game.getPsychosActive() != psychosBefore) {
                game.setPsychosActive(psychosBefore);
            }
            if (finalMoment) {
                TraitWorldComponent.KEY.get(world).clearRoundState();
            }
            mode.setEnabled(modeBefore);
            if (clock.getTime() != timeBefore) {
                clock.setTime(timeBefore);
            }
            world.getServer().setPvpEnabled(pvpBefore);
        }
    }

    /** See {@code BodyDamageGameTest#newPlayer}. */
    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-second-strike-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing; its superclass makes it the player's handler. */
    private static final class DeafNetworkHandler extends ServerPlayNetworkHandler {
        DeafNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
        }
    }

    /** See {@code BodyDamageGameTest#endJoinProtection}. */
    private static void endJoinProtection(ServerPlayerEntity player) {
        try {
            Field ticks = ServerPlayerEntity.class.getDeclaredField("joinInvulnerabilityTicks");
            ticks.setAccessible(true);
            ticks.setInt(player, 0);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot end the join protection of the test player: " + failure);
        }
    }

    /** See {@code KnifeBladeGameTest#setUseTicks}. */
    private static void setUseTicks(ServerPlayerEntity player, int ticks) {
        check(player.isUsingItem(), "an item is in use");
        try {
            Field left = LivingEntity.class.getDeclaredField("itemUseTimeLeft");
            left.setAccessible(true);
            left.setInt(player, player.getActiveItem().getMaxUseTime(player) - ticks);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot age the item use of the test player: " + failure);
        }
        check(player.getItemUseTime() == ticks, "the item use is " + player.getItemUseTime() + " ticks old");
    }

    /** Stands the player in the test structure, facing west. */
    private static Vec3d stand(TestContext context, ServerPlayerEntity player) {
        Vec3d feet = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(1, 2, 1)));
        player.setPosition(feet);
        player.setYaw(VICTIM_YAW);
        player.setHeadYaw(VICTIM_YAW);
        player.bodyYaw = VICTIM_YAW;
        player.setPitch(0.0F);
        return feet;
    }

    /** See {@code KnifeBladeGameTest#aim}. */
    private static void aim(ServerPlayerEntity attacker, Vec3d feet, double targetUp) {
        double eyeUp = 28 * PX;
        Vec3d eyes = new Vec3d(feet.x - STRIKE_DISTANCE, feet.y + eyeUp, feet.z + 2 * PX);
        attacker.setPosition(eyes.x, eyes.y - attacker.getStandingEyeHeight(), eyes.z);
        attacker.setYaw(STRIKER_YAW);
        attacker.setHeadYaw(STRIKER_YAW);
        // A positive pitch looks down.
        attacker.setPitch((float) Math.toDegrees(Math.atan2(eyeUp - targetUp, STRIKE_DISTANCE)));
        check(attacker.getEyePos().distanceTo(eyes) < 1.0e-6, "the attacker's eyes are where the test put them");
    }

    private static void checkPool(BodyHealthComponent body, String what, int... expected) {
        int[] actual = new int[BodyPart.values().length];
        for (BodyPart part : BodyPart.values()) {
            actual[part.ordinal()] = body.health(part);
        }
        check(Arrays.equals(actual, expected), what + ": expected " + Arrays.toString(expected) + " but was "
                + Arrays.toString(actual));
    }

    private static void near(float actual, float expected, String what) {
        check(Math.abs(actual - expected) < 1.0e-3F, what + ": expected " + expected + " but was " + actual);
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
