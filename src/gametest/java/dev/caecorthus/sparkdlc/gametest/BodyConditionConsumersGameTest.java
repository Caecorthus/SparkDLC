package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionArmStrain;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionEffects;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionPenalties;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionRules;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.orthopedist.OrthopedistEffects;
import dev.caecorthus.sparkdlc.role.civilian.orthopedist.OrthopedistFractures;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterInjuryState;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterRules;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterTrapLegInjury;
import dev.caecorthus.sparkdlc.trait.civilian.depression.DepressionRageEffects;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandService;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheAttributes;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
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
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * The consumers of the body conditions (owner 2026-12-01): the leg penalties (speed, jump, the sedated sprint strain),
 * the arm strain of a hand action, the destroyed stomach's stamina, the Hunter's trap in health mode, the
 * Orthopedist's heal, Last Stand's sedation and Depression's Bloodlust and Fear. Real server players that never join,
 * in a faked running round, as in {@code BodyConditionGameTest}; the per-player step of
 * {@link BodyConditionService} is called by the test where the server would call it.
 *
 * 伤病状态的使用方（所有者 2026-12-01）：腿部惩罚（速度、跳跃、镇静疾跑劳损）、手部动作的手臂劳损、胃部损毁的体力、血量模式下
 * 猎人的捕兽夹、骨科大夫的治疗、背水一战的镇静以及抑郁症的嗜血与恐惧。与 {@code BodyConditionGameTest} 一样，在伪造的进行中
 * 对局里使用从未加入的真实服务端玩家；{@link BodyConditionService} 的逐玩家步骤由测试在服务器本会调用的地方调用。
 */
public final class BodyConditionConsumersGameTest implements FabricGameTest {
    private static final double EPSILON = 1.0E-9;

    /** One impaired leg is ×0.4 and no jump, two ×0.15; sedation, the end of health mode and a reset take them off. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void impairedLegsSlowAndGroundThePlayerUnlessSedated(TestContext context) {
        Round round = new Round(context, "legs");
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            BodyConditionService.tick(victim);
            check(modifier(victim, EntityAttributes.GENERIC_MOVEMENT_SPEED, BodyConditionPenalties.LEG_SPEED_MODIFIER_ID)
                    == null, "no modifier on sound legs");
            BodyConditions.fracture(victim, BodyPart.LEFT_LEG);
            BodyConditionService.tick(victim);
            checkModifier(victim, EntityAttributes.GENERIC_MOVEMENT_SPEED, BodyConditionPenalties.LEG_SPEED_MODIFIER_ID,
                    BodyConditionRules.ONE_LEG_SPEED_MULTIPLIER - 1.0, "one leg");
            checkModifier(victim, EntityAttributes.GENERIC_JUMP_STRENGTH, BodyConditionPenalties.LEG_JUMP_MODIFIER_ID,
                    -1.0, "no jump");
            check(Math.abs(victim.getAttributeValue(EntityAttributes.GENERIC_JUMP_STRENGTH)) < EPSILON,
                    "jump strength is 0");

            round.body.damage(EnumSet.of(BodyPart.RIGHT_LEG), BodyPart.RIGHT_LEG.maxHealth());
            BodyConditionService.tick(victim);
            checkModifier(victim, EntityAttributes.GENERIC_MOVEMENT_SPEED, BodyConditionPenalties.LEG_SPEED_MODIFIER_ID,
                    BodyConditionRules.TWO_LEGS_SPEED_MULTIPLIER - 1.0, "a destroyed leg counts: two legs");

            victim.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.sedation(), 100));
            BodyConditionService.tick(victim);
            check(modifier(victim, EntityAttributes.GENERIC_MOVEMENT_SPEED, BodyConditionPenalties.LEG_SPEED_MODIFIER_ID)
                    == null && modifier(victim, EntityAttributes.GENERIC_JUMP_STRENGTH,
                    BodyConditionPenalties.LEG_JUMP_MODIFIER_ID) == null, "sedation lifts both");
            victim.removeStatusEffect(BodyConditionEffects.sedation());
            BodyConditionService.tick(victim);
            check(modifier(victim, EntityAttributes.GENERIC_JUMP_STRENGTH, BodyConditionPenalties.LEG_JUMP_MODIFIER_ID)
                    != null, "back once the sedation ends");

            round.mode.setEnabled(false);
            BodyConditionService.tick(victim);
            check(modifier(victim, EntityAttributes.GENERIC_MOVEMENT_SPEED, BodyConditionPenalties.LEG_SPEED_MODIFIER_ID)
                    == null && modifier(victim, EntityAttributes.GENERIC_JUMP_STRENGTH,
                    BodyConditionPenalties.LEG_JUMP_MODIFIER_ID) == null, "health mode off takes both off");
            round.mode.setEnabled(true);
            BodyConditionService.tick(victim);
            BodyConditionService.reset(victim);
            check(modifier(victim, EntityAttributes.GENERIC_MOVEMENT_SPEED, BodyConditionPenalties.LEG_SPEED_MODIFIER_ID)
                    == null, "a reset takes them off");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** Sedated, 60 ticks of sprinting cost each fractured leg 2 points; a destroyed leg and a sound one take nothing. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void sedatedSprintingStrainsTheFracturedLegs(TestContext context) {
        Round round = new Round(context, "sprint");
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            BodyConditions.fracture(victim, BodyPart.LEFT_LEG);
            victim.setSprinting(true);
            for (int tick = 0; tick < 80; tick++) {
                BodyConditionService.tick(victim);
            }
            check(round.body.health(BodyPart.LEFT_LEG) == 65, "no strain while not sedated");

            victim.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.sedation(), StatusEffectInstance.INFINITE));
            for (int tick = 1; tick < BodyConditionRules.SEDATED_SPRINT_LEG_STRAIN_INTERVAL_TICKS; tick++) {
                BodyConditionService.tick(victim);
            }
            check(round.body.health(BodyPart.LEFT_LEG) == 65, "nothing before 60 sprint ticks");
            victim.setSprinting(false);
            BodyConditionService.tick(victim);
            check(round.body.health(BodyPart.LEFT_LEG) == 65, "walking does not count");
            victim.setSprinting(true);
            BodyConditionService.tick(victim);
            check(round.body.health(BodyPart.LEFT_LEG) == 65 - BodyConditionRules.SEDATED_SPRINT_LEG_STRAIN_POINTS,
                    "the 60th sprint tick strains the fractured leg: " + round.body.health(BodyPart.LEFT_LEG));
            check(round.body.health(BodyPart.RIGHT_LEG) == 65, "the sound leg takes nothing");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * One impaired arm: a roll under 0.4 costs it 3, at most one roll per tick; two arms: under 0.8, 6 each; health
     * mode off never rolls.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aHandActionStrainsTheImpairedArmsOncePerTick(TestContext context) {
        Round round = new Round(context, "arm");
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            FixedRandom random = new FixedRandom(0.39);
            BodyConditionArmStrain strain = new BodyConditionArmStrain(random);
            check(!strain.onHandAction(victim) && random.draws == 0, "sound arms never roll");
            BodyConditions.fracture(victim, BodyPart.LEFT_ARM);
            check(strain.onHandAction(victim), "0.39 < 0.4 strains");
            check(round.body.health(BodyPart.LEFT_ARM) == 60 - BodyConditionRules.ONE_ARM_STRAIN_POINTS
                    && round.body.health(BodyPart.RIGHT_ARM) == 60, "3 on the fractured arm alone");
            check(!strain.onHandAction(victim) && random.draws == 1, "a second action in the same tick does not roll");

            ServerPlayerEntity other = round.attacker;
            round.game.addRole(other, WatheRoles.CIVILIAN);
            BodyConditions.fracture(other, BodyPart.LEFT_ARM);
            BodyConditions.fracture(other, BodyPart.RIGHT_ARM);
            BodyHealthComponent otherBody = BodyHealthComponent.KEY.get(other);
            random.value = 0.4;
            BodyConditionArmStrain twoArms = new BodyConditionArmStrain(random);
            check(twoArms.onHandAction(other), "0.4 < 0.8 strains with two arms");
            check(otherBody.health(BodyPart.LEFT_ARM) == 60 - BodyConditionRules.TWO_ARMS_STRAIN_POINTS
                    && otherBody.health(BodyPart.RIGHT_ARM) == 60 - BodyConditionRules.TWO_ARMS_STRAIN_POINTS,
                    "6 on each fractured arm");

            ServerPlayerEntity third = newPlayer(context, "arm_third");
            round.extra.add(third);
            round.game.addRole(third, WatheRoles.CIVILIAN);
            BodyConditions.fracture(third, BodyPart.RIGHT_ARM);
            random.value = 0.4;
            int draws = random.draws;
            check(!new BodyConditionArmStrain(random).onHandAction(third) && random.draws == draws + 1,
                    "0.4 is no strain with one arm");

            round.mode.setEnabled(false);
            ServerPlayerEntity fourth = newPlayer(context, "arm_fourth");
            round.extra.add(fourth);
            round.game.addRole(fourth, WatheRoles.CIVILIAN);
            random.value = 0.0;
            draws = random.draws;
            check(!new BodyConditionArmStrain(random).onHandAction(fourth) && random.draws == draws,
                    "health mode off never rolls");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** A destroyed stomach takes 40 % off max stamina (stacking) and off regeneration; sedation lifts it. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDestroyedStomachCostsStamina(TestContext context) {
        Round round = new Round(context, "stomach");
        PlayerStaminaComponent stamina = PlayerStaminaComponent.KEY.get(round.victim);
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            stamina.setMaxSprintTime(200);
            stamina.setSprintingTicks(100.0F);
            round.body.damage(EnumSet.of(BodyPart.ABDOMEN), BodyPart.ABDOMEN.maxHealth());
            BodyConditionService.tick(victim);
            checkModifier(victim, WatheAttributes.MAX_SPRINT_TIME, BodyConditionPenalties.STOMACH_STAMINA_MODIFIER_ID,
                    BodyConditionRules.DESTROYED_STOMACH_MAX_STAMINA_MULTIPLIER - 1.0, "max stamina");
            check(Math.abs(BodyConditionRules.regeneratedStamina(10.0F, 20.0F) - 16.0F) < 1.0E-4,
                    "a gain of 10 becomes 6");
            check(BodyConditionRules.regeneratedStamina(10.0F, 9.0F) == 9.0F, "a loss is left alone");
            BodyConditionPenalties.slowStaminaRegeneration(victim, 90.0F);
            check(Math.abs(stamina.getSprintingTicks() - 96.0F) < 1.0E-4,
                    "the tick's gain of 10 is slowed to 6: " + stamina.getSprintingTicks());

            victim.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.lastStand(), 100));
            BodyConditionService.tick(victim);
            check(modifier(victim, WatheAttributes.MAX_SPRINT_TIME, BodyConditionPenalties.STOMACH_STAMINA_MODIFIER_ID)
                    == null, "sedation lifts it");
            stamina.setSprintingTicks(100.0F);
            BodyConditionPenalties.slowStaminaRegeneration(victim, 90.0F);
            check(stamina.getSprintingTicks() == 100.0F, "no slower regeneration while sedated");
        } finally {
            stamina.reset();
            round.restore();
        }
        context.complete();
    }

    /**
     * In health mode a trap fractures a leg that can still fracture and deals it 40; with both fractured either leg;
     * Bone Setting absorbs the fracture but not the damage; no fracture layer. Health mode off adds a layer.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aTrapBreaksOneLegInHealthMode(TestContext context) {
        Round round = new Round(context, "trap");
        HunterPlayerComponent hunter = HunterPlayerComponent.KEY.get(round.victim);
        try {
            check(HunterTrapLegInjury.pickLeg(false, true, false) == BodyPart.RIGHT_LEG, "the one leg that can break");
            check(HunterTrapLegInjury.pickLeg(true, false, true) == BodyPart.LEFT_LEG, "the one leg that can break");
            check(HunterTrapLegInjury.pickLeg(true, true, true) == BodyPart.RIGHT_LEG, "the coin between both");
            check(HunterTrapLegInjury.pickLeg(false, false, false) == BodyPart.LEFT_LEG, "the coin between both");

            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            int damaged = 65 - HunterRules.TRAP_LEG_DAMAGE_POINTS;
            BodyConditions.fracture(victim, BodyPart.LEFT_LEG);
            check(hunter.applyTrapInjury() == HunterInjuryState.FractureApplication.ADDED, "a fracture");
            check(BodyConditions.isFractured(victim, BodyPart.RIGHT_LEG)
                    && round.body.health(BodyPart.RIGHT_LEG) == damaged
                    && round.body.health(BodyPart.LEFT_LEG) == 65, "the unfractured right leg breaks and takes 40");
            check(hunter.getFractureLayers() == 0 && hunter.isRooted(), "rooted, but no fracture layer");

            hunter.applyTrapInjury();
            int left = round.body.health(BodyPart.LEFT_LEG);
            int right = round.body.health(BodyPart.RIGHT_LEG);
            check(left == damaged && right == damaged || left == 65 && right == 0,
                    "both fractured: one leg at random takes 40: " + left + "/" + right);

            BodyConditionService.reset(victim);
            round.body.restoreAll();
            victim.addStatusEffect(new StatusEffectInstance(OrthopedistEffects.boneSetting(), 200));
            check(hunter.applyTrapInjury() == HunterInjuryState.FractureApplication.CONSUMED_BONE_SETTING,
                    "Bone Setting absorbs the fracture");
            check(!victim.hasStatusEffect(OrthopedistEffects.boneSetting()), "and is spent");
            check(BodyConditions.impairedLegCount(victim) == 0, "no leg fractured");
            check(round.body.health(BodyPart.LEFT_LEG) + round.body.health(BodyPart.RIGHT_LEG) == 65 + damaged,
                    "the 40 still land on one leg");

            hunter.reset();
            BodyConditionService.reset(victim);
            round.body.restoreAll();
            round.mode.setEnabled(false);
            check(hunter.applyTrapInjury() == HunterInjuryState.FractureApplication.ADDED, "a layer");
            check(hunter.getFractureLayers() == 1, "health mode off adds the old fracture layer");
            round.mode.setEnabled(true);
            check(BodyConditions.impairedLegCount(victim) == 0
                    && round.body.health(BodyPart.LEFT_LEG) == 65 && round.body.health(BodyPart.RIGHT_LEG) == 65,
                    "and touches no leg");
        } finally {
            hunter.reset();
            round.restore();
        }
        context.complete();
    }

    /** In health mode the Orthopedist counts and heals fractured limbs, legs first; off, the Hunter layers. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theOrthopedistHealsAFracturedLimbInHealthMode(TestContext context) {
        Round round = new Round(context, "ortho");
        HunterPlayerComponent hunter = HunterPlayerComponent.KEY.get(round.victim);
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            check(OrthopedistFractures.count(victim) == 0 && !OrthopedistFractures.healOne(victim), "nothing to heal");
            BodyConditions.fracture(victim, BodyPart.RIGHT_ARM);
            BodyConditions.fracture(victim, BodyPart.RIGHT_LEG);
            check(OrthopedistFractures.count(victim) == 2, "two fractured limbs");
            check(OrthopedistFractures.healOne(victim) && !BodyConditions.isFractured(victim, BodyPart.RIGHT_LEG)
                    && BodyConditions.isFractured(victim, BodyPart.RIGHT_ARM), "the leg heals first");

            round.mode.setEnabled(false);
            check(OrthopedistFractures.count(victim) == 0, "off: the arm fracture is not seen");
            hunter.applyTrapInjury();
            check(OrthopedistFractures.count(victim) == 1 && OrthopedistFractures.healOne(victim)
                    && hunter.getFractureLayers() == 0, "off: one Hunter layer counted and healed");
        } finally {
            hunter.reset();
            round.restore();
        }
        context.complete();
    }

    /** A Last Stand revive in health mode sedates for good; a real death takes it off; health mode off gives nothing. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void lastStandSedatesInHealthMode(TestContext context) {
        Round round = new Round(context, "laststand");
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            LastStandService.grantLastStandSedation(victim);
            StatusEffectInstance effect = victim.getStatusEffect(BodyConditionEffects.lastStand());
            check(effect != null && effect.isInfinite() && BodyConditions.isSedated(victim), "infinite last_stand");
            BodyConditions.fracture(victim, BodyPart.LEFT_LEG);
            BodyConditionService.tick(victim);
            check(!victim.hasStatusEffect(BodyConditionEffects.pain()), "no pain while sedated");
            LastStandService.endLastStandSedation(victim);
            check(!victim.hasStatusEffect(BodyConditionEffects.lastStand()), "a real death takes it off");

            round.mode.setEnabled(false);
            LastStandService.grantLastStandSedation(victim);
            check(!victim.hasStatusEffect(BodyConditionEffects.lastStand()), "health mode off gives nothing");
        } finally {
            round.victim.removeStatusEffect(BodyConditionEffects.lastStand());
            round.restore();
        }
        context.complete();
    }

    /** During the rage the depressed player has Bloodlust and the hunted killer Fear (and so Tremor); both end with it. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void depressionRageGivesBloodlustAndFear(TestContext context) {
        Round round = new Round(context, "depression");
        try {
            round.begin(true);
            ServerPlayerEntity depressed = round.victim;
            ServerPlayerEntity killer = round.attacker;
            DepressionRageEffects.hold(depressed, killer);
            check(depressed.hasStatusEffect(BodyConditionEffects.bloodlust()), "the depressed player has Bloodlust");
            check(killer.hasStatusEffect(BodyConditionEffects.fear()), "the hunted killer has Fear");
            BodyConditionService.tick(killer);
            check(killer.hasStatusEffect(BodyConditionEffects.tremor()), "Fear brings Tremor");

            DepressionRageEffects.release(depressed, killer, true);
            check(!depressed.hasStatusEffect(BodyConditionEffects.bloodlust())
                    && killer.hasStatusEffect(BodyConditionEffects.fear()), "another rage still hunts the killer");
            DepressionRageEffects.release(depressed, killer, false);
            check(!killer.hasStatusEffect(BodyConditionEffects.fear()), "the end of the rage takes Fear off");
            BodyConditionService.tick(killer);
            check(!killer.hasStatusEffect(BodyConditionEffects.tremor()), "and Tremor with it");

            round.mode.setEnabled(false);
            DepressionRageEffects.hold(depressed, killer);
            check(!depressed.hasStatusEffect(BodyConditionEffects.bloodlust())
                    && !killer.hasStatusEffect(BodyConditionEffects.fear()), "health mode off gives nothing");
        } finally {
            round.victim.removeStatusEffect(BodyConditionEffects.bloodlust());
            round.attacker.removeStatusEffect(BodyConditionEffects.fear());
            BodyConditionService.reset(round.attacker);
            round.restore();
        }
        context.complete();
    }

    private static @Nullable EntityAttributeModifier modifier(ServerPlayerEntity player,
                                                              RegistryEntry<EntityAttribute> attribute, Identifier id) {
        var instance = player.getAttributeInstance(attribute);
        return instance == null ? null : instance.getModifier(id);
    }

    private static void checkModifier(ServerPlayerEntity player, RegistryEntry<EntityAttribute> attribute, Identifier id,
                                      double value, String what) {
        EntityAttributeModifier modifier = modifier(player, attribute, id);
        check(modifier != null && Math.abs(modifier.value() - value) < EPSILON
                        && modifier.operation() == EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL,
                what + ": " + (modifier == null ? "none" : modifier.value() + " " + modifier.operation()));
    }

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

    /** A faked running round with a fresh attacker and victim; see {@code BodyConditionGameTest.Round}. / 伪造的进行中对局。 */
    private static final class Round {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        final ServerPlayerEntity attacker;
        final ServerPlayerEntity victim;
        final BodyHealthComponent body;
        final BodyConditionComponent condition;
        final List<ServerPlayerEntity> extra = new java.util.ArrayList<>();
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

        void restore() {
            List<ServerPlayerEntity> everyone = new java.util.ArrayList<>(List.of(attacker, victim));
            everyone.addAll(extra);
            for (ServerPlayerEntity player : everyone) {
                BodyConditionService.reset(player);
                BodyHealthComponent.KEY.get(player).restoreAll();
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : everyone) {
                game.getRoles().remove(player.getUuid());
                game.getGameProfiles().remove(player.getUuid());
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            }
            mode.setEnabled(modeBefore);
        }
    }

    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-body-condition-consumers-" + name)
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
