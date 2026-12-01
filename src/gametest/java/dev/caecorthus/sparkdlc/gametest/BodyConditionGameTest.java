package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyHitOutcome;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionEffects;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionRules;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionWounds;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.health.condition.BodyWoundKind;
import dev.caecorthus.sparkdlc.health.condition.BodyWoundKinds;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverTomahawkService;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartyAnimalRules;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The body conditions ({@code health.condition}): the wound kinds, the bleed and fracture rolls (on an instance of
 * {@link BodyConditionWounds} each test builds with a {@link Random} of its own, so the numbers are fixed), the bleed
 * ticks per tier on the parts that are not destroyed, escalation, one roll per (part, kind) per tick whatever the
 * number of hits, fractures and the mirror effects, pain and tremor, sedation, the contained strain, bleeding out, the
 * sync format, and health mode off. Real server players that never join, in a faked running round, as in
 * {@code BodyHitGameTest}; the per-player step and the end-of-tick roll of {@link BodyConditionService} are called by
 * the test where the server would call them.
 *
 * 伤病状态（{@code health.condition}）：伤口类别、出血与骨折掷骰（在每个测试用自己的 {@link Random} 构造的
 * {@link BodyConditionWounds} 实例上进行，因此数值固定）、各等级在未损毁部位上的出血跳伤、加重、无论受击多少次每刻每（部位、
 * 类别）只掷一次、骨折与镜像效果、疼痛与战栗、镇静、受限劳损、失血而死、同步格式，以及血量模式关闭。与 {@code BodyHitGameTest}
 * 一样，在伪造的进行中对局里使用从未加入的真实服务端玩家；{@link BodyConditionService} 的逐玩家步骤与刻末掷骰由测试在服务器本会
 * 调用它们的地方调用。
 */
public final class BodyConditionGameTest implements FabricGameTest {
    private static final Map<UUID, Death> DEATHS = new ConcurrentHashMap<>();
    private static boolean listening;

    /** Every reason the table names maps to the owner's kind; the role reasons written as ids equal their constants. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theWoundKindTableNamesEveryReason(TestContext context) {
        check(BodyWoundKinds.kindOf(GameConstants.DeathReasons.KNIFE) == BodyWoundKind.SHARP, "knife");
        check(BodyWoundKinds.kindOf(UndercoverTomahawkService.DEATH_REASON) == BodyWoundKind.SHARP, "tomahawk");
        check(BodyWoundKinds.kindOf(SaviorRules.LIGHTSABER_DEATH_REASON) == BodyWoundKind.SHARP, "lightsaber");
        check(BodyWoundKinds.kindOf(PartyAnimalRules.DEATH_REASON_EATEN) == BodyWoundKind.SHARP, "bite");
        check(BodyWoundKinds.kindOf(SaviorRules.PISTOL_DEATH_REASON) == BodyWoundKind.BALLISTIC, "savior pistol");
        check(BodyWoundKinds.kindOf(GameConstants.DeathReasons.GUN) == BodyWoundKind.BALLISTIC, "gun");
        check(BodyWoundKinds.kindOf(GameConstants.DeathReasons.GRENADE) == BodyWoundKind.BLAST, "grenade");
        check(BodyWoundKinds.kindOf(SparkDlcDeathReasons.POTION_SHELL) == BodyWoundKind.BLAST, "shell");
        check(BodyWoundKinds.kindOf(GameConstants.DeathReasons.BAT) == BodyWoundKind.BLUNT, "bat");
        check(BodyWoundKinds.kindOf(SparkDlcDeathReasons.STRANGLED) == BodyWoundKind.OTHER, "rope");
        check(BodyWoundKinds.kindOf(Identifier.of("sparkdlc", "no_such_reason")) == BodyWoundKind.OTHER, "unknown");
        ServerWorld world = context.getWorld();
        check(BodyWoundKinds.kindOf(world.getDamageSources().fall()) == BodyWoundKind.FALL, "fall");
        check(BodyWoundKinds.kindOf(world.getDamageSources().fallingAnvil(null)) == BodyWoundKind.BLUNT, "anvil");
        check(BodyWoundKinds.kindOf(world.getDamageSources().onFire()) == BodyWoundKind.OTHER, "fire");
        context.complete();
    }

    /**
     * A sharp wound rolls with the given random: 22 points with u = 0.5 is minor bleeding, credited to the attacker;
     * 22 more on the same bleeding part with u = 0.6 adds 2; a fresh part never lowers the tier.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSharpWoundRollsAndASecondOneOnABleedingPartWorsensIt(TestContext context) {
        Round round = new Round(context, "roll");
        try {
            round.begin(true);
            FixedRandom random = new FixedRandom(0.5);
            BodyConditionWounds wounds = new BodyConditionWounds(random);
            wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, 22));
            check(round.condition.bleedingTier() == 0, "nothing happens before the end of the tick");
            wounds.settle();
            check(round.condition.bleedingTier() == 1 && round.condition.isBleeding(BodyPart.CHEST),
                    "22 sharp points at u = 0.5 are minor bleeding: " + round.condition.bleedingTier());
            check(round.attacker.getUuid().equals(round.condition.credit()), "the attacker is credited");
            check(random.draws == 1, "one bleed roll and no fracture roll on the chest: " + random.draws);

            random.value = 0.6;
            wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, 22));
            wounds.settle();
            check(round.condition.bleedingTier() == 3, "the bleeding part worsens by 2: " + round.condition.bleedingTier());

            random.value = 0.0;
            wounds.onWound(round.stab(BodyPart.HEAD), lost(BodyPart.HEAD, 15));
            wounds.settle();
            check(round.condition.bleedingTier() == 3 && round.condition.isBleeding(BodyPart.HEAD),
                    "a fresh bleeding part does not lower the tier");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Through the landing point: a 6-point stab (60 body points) on the chest is rolled at the end of the tick by
     * the service, catastrophic for any u; a condition's damage is no wound.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aLandedStabIsRolledAtTheEndOfTheTick(TestContext context) {
        Round round = new Round(context, "landed");
        try {
            round.begin(true);
            BodyConditionService.settleWounds();
            BodyHitOutcome outcome = BodyDamageService.damage(round.victim, EnumSet.of(BodyPart.CHEST), 60,
                    round.attacker, GameConstants.DeathReasons.KNIFE);
            check(outcome == BodyHitOutcome.WOUNDED, "the stab wounds: " + outcome);
            BodyConditionService.settleWounds();
            check(round.condition.bleedingTier() == 4 && round.condition.isBleeding(BodyPart.CHEST),
                    "60 sharp points are catastrophic: " + round.condition.bleedingTier());

            BodyConditionService.reset(round.victim);
            int[] points = new int[BodyPart.values().length];
            Arrays.fill(points, 15);
            BodyDamageService.damageByCondition(round.victim, points, round.attacker, SparkDlcDeathReasons.BLEED_OUT);
            BodyConditionService.settleWounds();
            check(round.condition.bleedingTier() == 0, "a condition's damage rolls nothing");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** A blast's thousand rays in one tick are one roll per (part, kind). */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aThousandRaysInOneTickRollOnce(TestContext context) {
        Round round = new Round(context, "rays");
        try {
            round.begin(true);
            FixedRandom random = new FixedRandom(0.99);
            BodyConditionWounds wounds = new BodyConditionWounds(random);
            for (int ray = 0; ray < 1000; ray++) {
                BodyHit hit = BodyHit.of(round.victim, round.world.getDamageSources().explosion(null, null),
                        round.attacker, GameConstants.DeathReasons.GRENADE).on(EnumSet.of(BodyPart.CHEST), 0.1F).build();
                wounds.onWound(hit, lost(BodyPart.CHEST, 1));
                BodyHit leg = BodyHit.of(round.victim, round.world.getDamageSources().explosion(null, null),
                        round.attacker, GameConstants.DeathReasons.GRENADE).on(EnumSet.of(BodyPart.LEFT_LEG), 0.1F)
                        .build();
                wounds.onWound(leg, lost(BodyPart.LEFT_LEG, 1));
            }
            wounds.settle();
            check(random.draws == 3, "a bleed roll for the chest, a bleed and a fracture roll for the leg: "
                    + random.draws);
            check(round.condition.bleedingTier() == 4, "1000 blast points: " + round.condition.bleedingTier());
            check(round.condition.isFractured(BodyPart.LEFT_LEG), "the leg broke");
            check(!wounds.hasPending(), "the tick's wounds are forgotten");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** Each tier ticks at its interval for its points, on every part that is not destroyed, and never overflows. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void bleedingTicksPerTierOnPartsThatAreNotDestroyed(TestContext context) {
        Round round = new Round(context, "ticks");
        try {
            round.begin(true);
            BodyConditionWounds wounds = new BodyConditionWounds(new FixedRandom(0.0));
            round.body.setHealth(BodyPart.LEFT_ARM, 0);
            round.body.setHealth(BodyPart.RIGHT_ARM, 1);
            int[] expected = round.pool();
            for (int tier = 1; tier <= BodyConditionRules.MAX_BLEEDING_TIER; tier++) {
                // 15 sharp points on the bleeding chest at u = 0 add one tier. / 每次加重一级。
                wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, 15));
                wounds.settle();
                check(round.condition.bleedingTier() == tier, "tier " + tier + ": " + round.condition.bleedingTier());
                int interval = BodyConditionRules.bleedInterval(tier);
                int already = round.condition.bleedTimer();
                for (int tick = already + 1; tick < interval; tick++) {
                    BodyConditionService.tick(round.victim);
                }
                check(Arrays.equals(round.pool(), expected), "tier " + tier + " waits its interval");
                check(round.victim.hasStatusEffect(BodyConditionEffects.bleeding(tier)),
                        "the tier's effect shows: " + tier);
                BodyConditionService.tick(round.victim);
                for (BodyPart part : BodyPart.values()) {
                    int left = expected[part.ordinal()];
                    expected[part.ordinal()] = Math.max(0, left - BodyConditionRules.bleedPoints(tier));
                }
                check(Arrays.equals(round.pool(), expected), "tier " + tier + " bled " + Arrays.toString(round.pool())
                        + ", expected " + Arrays.toString(expected));
            }
            check(round.body.health(BodyPart.LEFT_ARM) == 0 && round.body.health(BodyPart.RIGHT_ARM) == 0,
                    "destroyed parts stay at 0 and nothing overflowed");
            for (int tier = 1; tier < BodyConditionRules.MAX_BLEEDING_TIER; tier++) {
                check(!round.victim.hasStatusEffect(BodyConditionEffects.bleeding(tier)), "only one tier shows");
            }
            check(GameFunctions.isPlayerPlayingAndAlive(round.victim), "the victim lives");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Minor bleeding stops by itself 15 s after its last bleeding wound and moderate after 60 s (owner 2026-12-01);
     * a new bleeding wound restarts the count; heavy bleeding never stops; fractures stay.
     * 小流血在最近一次出血伤口 15 秒后自行止住，中等出血 60 秒后；新的出血伤口重新计时；大出血不会止住；骨折保留。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void minorAndModerateBleedingStopByThemselves(TestContext context) {
        Round round = new Round(context, "self_stop");
        try {
            round.begin(true);
            BodyConditionWounds wounds = new BodyConditionWounds(new FixedRandom(0.0));
            // 15 sharp points at u = 0: minor. / 15 点利器伤，u = 0：小流血。
            wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, 15));
            wounds.settle();
            check(round.condition.bleedingTier() == 1, "minor: " + round.condition.bleedingTier());
            BodyConditions.fracture(round.victim, BodyPart.LEFT_LEG);
            int minorStop = BodyConditionRules.bleedSelfStopTicks(1);
            for (int tick = 1; tick < minorStop; tick++) {
                BodyConditionService.tick(round.victim);
            }
            check(round.condition.bleedingTier() == 1, "minor still bleeds one tick before " + minorStop);
            BodyConditionService.tick(round.victim);
            check(round.condition.bleedingTier() == 0 && !round.condition.isBleeding(BodyPart.CHEST)
                    && round.condition.credit() == null, "minor stopped after " + minorStop + " ticks");
            check(!round.victim.hasStatusEffect(BodyConditionEffects.minorBleeding()), "its effect is gone");
            check(round.condition.isFractured(BodyPart.LEFT_LEG), "the fracture stays");

            // Moderate: 30 points; a new bleeding wound halfway restarts its 60 s. / 中等出血；中途的新伤口重新计时。
            wounds.onWound(round.stab(BodyPart.ABDOMEN), lost(BodyPart.ABDOMEN, 30));
            wounds.settle();
            check(round.condition.bleedingTier() == 2, "moderate: " + round.condition.bleedingTier());
            int moderateStop = BodyConditionRules.bleedSelfStopTicks(2);
            for (int tick = 0; tick < moderateStop / 2; tick++) {
                BodyConditionService.tick(round.victim);
            }
            round.body.restoreAll();
            wounds.onWound(round.stab(BodyPart.HEAD), lost(BodyPart.HEAD, 15));
            wounds.settle();
            check(round.condition.bleedingTier() == 2 && round.condition.bleedAge() == 0,
                    "a fresh minor wound keeps moderate and restarts the count");
            for (int tick = 1; tick < moderateStop; tick++) {
                BodyConditionService.tick(round.victim);
                if (round.body.health(BodyPart.HEAD) < 10) {
                    round.body.restoreAll();
                }
            }
            check(round.condition.bleedingTier() == 2, "moderate still bleeds one tick before " + moderateStop);
            BodyConditionService.tick(round.victim);
            check(round.condition.bleedingTier() == 0, "moderate stopped " + moderateStop + " ticks after its last wound");

            // Heavy never stops. / 大出血不会止住。
            round.body.restoreAll();
            wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, 45));
            wounds.settle();
            check(round.condition.bleedingTier() == 3, "heavy: " + round.condition.bleedingTier());
            check(BodyConditionRules.bleedSelfStopTicks(3) == 0 && BodyConditionRules.bleedSelfStopTicks(4) == 0,
                    "heavy and catastrophic have no self-stop");
            for (int tick = 0; tick < moderateStop + 20; tick++) {
                BodyConditionService.tick(round.victim);
                if (round.body.health(BodyPart.HEAD) < 10) {
                    round.body.restoreAll();
                }
            }
            check(round.condition.bleedingTier() == 3, "heavy still bleeds");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A bleed tick that leaves the head at 0 kills with sparkdlc:bleed_out. The attacker is stored as the credit, but
     * a test player never joins, so it is not online and nobody is credited, as for a player who left.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void bleedingOutKillsWithTheCredit(TestContext context) {
        Round round = new Round(context, "bleed_out");
        listen();
        try {
            round.begin(true);
            BodyConditionWounds wounds = new BodyConditionWounds(new FixedRandom(0.0));
            wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, 60));
            wounds.settle();
            check(round.attacker.getUuid().equals(round.condition.credit()), "the attacker is stored as the credit");
            round.body.setHealth(BodyPart.HEAD, 3);
            for (int tick = 0; tick < BodyConditionRules.bleedInterval(4); tick++) {
                BodyConditionService.tick(round.victim);
            }
            check(!GameFunctions.isPlayerPlayingAndAlive(round.victim), "the victim bled out");
            Death death = DEATHS.get(round.victim.getUuid());
            check(death != null && SparkDlcDeathReasons.BLEED_OUT.equals(death.reason()) && death.killer() == null,
                    "bleed_out, nobody online to credit: " + death);
            check(round.condition.isClear(), "a death clears the conditions");
            check(!round.victim.hasStatusEffect(BodyConditionEffects.catastrophicBleeding()), "and their effects");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** A fracture gives broken_leg and pain; amplifier = impaired legs - 1; a destroyed arm counts; healing. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aFractureShowsBrokenLegAndPain(TestContext context) {
        Round round = new Round(context, "fracture");
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            check(BodyConditions.fracture(victim, BodyPart.LEFT_LEG), "the leg breaks");
            check(!BodyConditions.fracture(victim, BodyPart.LEFT_LEG), "a broken leg does not break again");
            check(!BodyConditions.fracture(victim, BodyPart.CHEST), "the chest is no limb");
            BodyConditionService.tick(victim);
            check(amplifier(victim, BodyConditionEffects.brokenLeg()) == 0, "broken_leg 0");
            check(victim.hasStatusEffect(BodyConditionEffects.pain()), "pain");
            check(!victim.hasStatusEffect(BodyConditionEffects.tremor()), "no tremor yet");
            StatusEffectInstance shown = victim.getStatusEffect(BodyConditionEffects.brokenLeg());
            check(shown.isInfinite() && !shown.shouldShowParticles() && shown.shouldShowIcon(), "a quiet mirror");
            BodyConditionService.tick(victim);
            check(victim.getStatusEffect(BodyConditionEffects.brokenLeg()) == shown, "not re-added every tick");

            check(BodyConditions.fracture(victim, BodyPart.RIGHT_LEG), "the other leg breaks");
            round.body.setHealth(BodyPart.RIGHT_ARM, 0);
            BodyConditionService.tick(victim);
            check(amplifier(victim, BodyConditionEffects.brokenLeg()) == 1, "two legs: broken_leg 1");
            check(amplifier(victim, BodyConditionEffects.brokenArm()) == 0, "a destroyed arm is impaired");
            check(BodyConditions.impairedLegCount(victim) == 2 && BodyConditions.impairedArms(victim)
                    .equals(EnumSet.of(BodyPart.RIGHT_ARM)), "the API counts them");

            check(BodyConditions.healOneFracture(victim) == BodyPart.LEFT_LEG, "legs heal first");
            check(!BodyConditions.healFracture(victim, BodyPart.RIGHT_ARM), "a destroyed limb does not heal");
            BodyConditionService.tick(victim);
            check(amplifier(victim, BodyConditionEffects.brokenLeg()) == 0, "one leg left: broken_leg 0");

            round.body.setHealth(BodyPart.ABDOMEN, 0);
            BodyConditions.healOneFracture(victim);
            round.body.setHealth(BodyPart.RIGHT_ARM, 5);
            BodyConditionService.tick(victim);
            check(!victim.hasStatusEffect(BodyConditionEffects.brokenLeg())
                    && !victim.hasStatusEffect(BodyConditionEffects.brokenArm()), "nothing broken any more");
            check(BodyConditions.isStomachDestroyed(victim) && victim.hasStatusEffect(BodyConditionEffects.pain()),
                    "a destroyed stomach hurts too");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** 200 ticks of pain bring tremor; sedation or Last Stand take both away; Fear brings tremor alone. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void painBringsTremorAndSedationTakesThemAway(TestContext context) {
        Round round = new Round(context, "tremor");
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            BodyConditions.fracture(victim, BodyPart.LEFT_ARM);
            for (int tick = 1; tick < BodyConditionRules.PAIN_TICKS_FOR_TREMOR; tick++) {
                BodyConditionService.tick(victim);
            }
            check(!victim.hasStatusEffect(BodyConditionEffects.tremor()), "199 ticks of pain");
            BodyConditionService.tick(victim);
            check(victim.hasStatusEffect(BodyConditionEffects.tremor()), "200 ticks of pain tremble");

            victim.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.sedation(), 100));
            BodyConditionService.tick(victim);
            check(BodyConditions.isSedated(victim) && !victim.hasStatusEffect(BodyConditionEffects.pain())
                    && !victim.hasStatusEffect(BodyConditionEffects.tremor()), "sedation takes both away");
            victim.removeStatusEffect(BodyConditionEffects.sedation());
            BodyConditionService.tick(victim);
            check(victim.hasStatusEffect(BodyConditionEffects.pain())
                    && !victim.hasStatusEffect(BodyConditionEffects.tremor()), "pain is back, its count starts over");

            victim.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.lastStand(), 100));
            BodyConditionService.tick(victim);
            check(!victim.hasStatusEffect(BodyConditionEffects.pain()), "Last Stand sedates");
            victim.removeStatusEffect(BodyConditionEffects.lastStand());

            BodyConditions.healOneFracture(victim);
            victim.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.fear(), 100));
            BodyConditionService.tick(victim);
            check(!victim.hasStatusEffect(BodyConditionEffects.pain())
                    && victim.hasStatusEffect(BodyConditionEffects.tremor()), "fear trembles without pain");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** The strain lands on the one limb, down to 0, and never overflows. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theStrainOfABrokenLimbIsContained(TestContext context) {
        Round round = new Round(context, "strain");
        try {
            round.begin(true);
            round.body.setHealth(BodyPart.LEFT_ARM, 2);
            BodyHitOutcome outcome = BodyConditions.strain(round.victim, BodyPart.LEFT_ARM, 3);
            check(outcome == BodyHitOutcome.WOUNDED, "the strain lands: " + outcome);
            round.checkPool("down to 0", 35, 85, 70, 0, 60, 65, 65);
            BodyConditions.strain(round.victim, BodyPart.LEFT_ARM, 6);
            round.checkPool("nothing overflows", 35, 85, 70, 0, 60, 65, 65);
            check(BodyConditions.strain(round.victim, BodyPart.HEAD, 6) == BodyHitOutcome.VOIDED, "limbs only");
            BodyConditionService.settleWounds();
            check(round.condition.bleedingTier() == 0, "a strain is no wound");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** The owner gets everything a client sees; anyone else the tier alone. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSyncPacketDependsOnTheRecipient(TestContext context) {
        Round round = new Round(context, "sync");
        try {
            round.begin(true);
            BodyConditionWounds wounds = new BodyConditionWounds(new FixedRandom(0.0));
            wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, 30));
            wounds.settle();
            BodyConditions.fracture(round.victim, BodyPart.RIGHT_LEG);

            RegistryByteBuf owner = new RegistryByteBuf(Unpooled.buffer(), round.world.getRegistryManager());
            round.condition.writeSyncPacket(owner, round.victim);
            check(owner.getByte(0) == BodyConditionComponent.FORMAT_FULL, "the owner's packet is full");
            BodyConditionComponent mine = new BodyConditionComponent(round.victim);
            mine.applySyncPacket(owner);
            check(mine.bleedingTier() == 2 && mine.isBleeding(BodyPart.CHEST) && mine.isFractured(BodyPart.RIGHT_LEG),
                    "the owner sees tier, parts and fractures");

            RegistryByteBuf other = new RegistryByteBuf(Unpooled.buffer(), round.world.getRegistryManager());
            round.condition.writeSyncPacket(other, round.attacker);
            check(other.getByte(0) == BodyConditionComponent.FORMAT_TIER && other.readableBytes() == 2,
                    "anyone else gets two bytes");
            BodyConditionComponent theirs = new BodyConditionComponent(round.victim);
            theirs.applySyncPacket(other);
            check(theirs.bleedingTier() == 2 && !theirs.isBleeding(BodyPart.CHEST)
                    && !theirs.isFractured(BodyPart.RIGHT_LEG), "anyone else sees the tier alone");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** With health mode off nothing happens, and switching it off takes the mirror effects away. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void withHealthModeOffNothingChanges(TestContext context) {
        Round round = new Round(context, "off");
        try {
            round.begin(false);
            ServerPlayerEntity victim = round.victim;
            check(!BodyConditions.fracture(victim, BodyPart.LEFT_LEG), "no fracture");
            BodyConditionWounds wounds = new BodyConditionWounds(new FixedRandom(0.0));
            wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, 60));
            wounds.settle();
            check(round.condition.isClear(), "no roll");
            check(BodyConditions.strain(victim, BodyPart.LEFT_ARM, 3) == BodyHitOutcome.VOIDED, "no strain");
            BodyConditionService.tick(victim);
            check(victim.getStatusEffects().isEmpty(), "no effect");

            round.mode.setEnabled(true);
            BodyConditions.fracture(victim, BodyPart.LEFT_LEG);
            BodyConditionService.tick(victim);
            check(victim.hasStatusEffect(BodyConditionEffects.brokenLeg()), "on: the leg shows");
            round.mode.setEnabled(false);
            check(BodyConditions.impairedLegCount(victim) == 0, "off: the API answers nothing");
            BodyConditionService.tick(victim);
            check(!victim.hasStatusEffect(BodyConditionEffects.brokenLeg())
                    && !victim.hasStatusEffect(BodyConditionEffects.pain()), "off: the mirrors are gone");
            check(round.condition.isFractured(BodyPart.LEFT_LEG), "the state is kept, like the pool");
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- Harness / 测试支架 ----

    private static int[] lost(BodyPart part, int points) {
        int[] lost = new int[BodyPart.values().length];
        lost[part.ordinal()] = points;
        return lost;
    }

    private static int amplifier(ServerPlayerEntity player, RegistryEntry<StatusEffect> effect) {
        StatusEffectInstance instance = player.getStatusEffect(effect);
        return instance == null ? -1 : instance.getAmplifier();
    }

    private static synchronized void listen() {
        if (listening) {
            return;
        }
        listening = true;
        KillPlayer.AFTER.register((victim, killer, reason) -> DEATHS.put(victim.getUuid(),
                new Death(killer == null ? null : killer.getUuid(), reason)));
    }

    private record Death(@Nullable UUID killer, Identifier reason) {
    }

    /** A {@link Random} whose every double is {@link #value}, counting the draws. / 每个 double 都是 value 的随机数，并计数。 */
    private static final class FixedRandom extends Random {
        double value;
        int draws;

        FixedRandom(double value) {
            this.value = value;
        }

        @Override
        public double nextDouble() {
            draws++;
            return value;
        }
    }

    /** A faked running round with a fresh attacker and victim; see {@code BodyHitGameTest.Round}. / 伪造的进行中对局。 */
    private static final class Round {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        final ServerPlayerEntity attacker;
        final ServerPlayerEntity victim;
        final BodyHealthComponent body;
        final BodyConditionComponent condition;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;

        Round(TestContext context, String name) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            attacker = newPlayer(context, name + "_attacker");
            victim = newPlayer(context, name + "_victim");
            Vec3d feet = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(1, 2, 1)));
            victim.setPosition(feet);
            attacker.setPosition(feet.add(-2.0, 0.0, 0.0));
            body = BodyHealthComponent.KEY.get(victim);
            condition = BodyConditionComponent.KEY.get(victim);
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
        }

        void begin(boolean healthMode) {
            mode.setEnabled(healthMode);
            game.addRole(attacker, WatheRoles.KILLER);
            game.addRole(victim, WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(GameFunctions.isPlayerPlayingAndAlive(victim), "the faked round counts the victim as alive");
        }

        /** A knife stab by the attacker on {@code part}, as a hit; never landed. / 攻击者对 {@code part} 的一次小刀刺击。 */
        BodyHit stab(BodyPart part) {
            DamageSource source = world.getDamageSources().playerAttack(attacker);
            return BodyHit.of(victim, source, attacker, GameConstants.DeathReasons.KNIFE)
                    .on(EnumSet.of(part), 1.0F).build();
        }

        int[] pool() {
            int[] values = new int[BodyPart.values().length];
            for (BodyPart part : BodyPart.values()) {
                values[part.ordinal()] = body.health(part);
            }
            return values;
        }

        void checkPool(String what, int... expected) {
            check(Arrays.equals(pool(), expected), what + ": expected " + Arrays.toString(expected) + " but was "
                    + Arrays.toString(pool()));
        }

        void restore() {
            BodyConditionService.reset(victim);
            body.restoreAll();
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : List.of(attacker, victim)) {
                game.getRoles().remove(player.getUuid());
                game.getGameProfiles().remove(player.getUuid());
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
                UUID uuid = player.getUuid();
                world.getEntitiesByClass(PlayerBodyEntity.class, new Box(player.getPos(), player.getPos()).expand(16.0),
                        corpse -> uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
                DEATHS.remove(uuid);
            }
            mode.setEnabled(modeBefore);
        }
    }

    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-body-condition-" + name)
                .getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
        return player;
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据。 */
    private static final class DeafNetworkHandler extends ServerPlayNetworkHandler {
        DeafNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
