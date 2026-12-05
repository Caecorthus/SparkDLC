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
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverRoleRules;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterInjuryState;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterRules;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterTrapLegInjury;
import dev.caecorthus.sparkdlc.trait.civilian.depression.DepressionRageEffects;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent;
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
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * The consumers of the body conditions (owner 2026-12-01): the leg and foot penalties (speed, jump, sprint, the sedated
 * sprint and jump strains),
 * the arm strain of a hand action, the destroyed stomach's stamina, the Hunter's trap in health mode, the
 * Orthopedist's heal, Last Stand's sedation and Depression's Bloodlust and Fear. Real server players that never join,
 * in a faked running round, as in {@code BodyConditionGameTest}; the per-player step of
 * {@link BodyConditionService} is called by the test where the server would call it.
 *
 * 伤病状态的使用方（所有者 2026-12-01）：腿部与脚部惩罚（速度、跳跃、疾跑、镇静疾跑与跳跃劳损）、手部动作的手臂劳损、胃部损毁的体力、血量模式下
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

    /** Sedated, 60 ticks of sprinting cost each fractured leg 2 points; a sound leg takes nothing. */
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
     * Sedated, 60 ticks of sprinting on a destroyed (not fractured) leg cost the body the same 2 points as a fractured
     * leg: the leg stays at 0 and the points overflow to the parts that still have health (owner 2026-12-05); not
     * sedated, a destroyed leg cannot sprint at all.
     * 镇静时以损毁（未骨折）的腿疾跑 60 刻，身体与骨折的腿一样失去 2 点：腿保持为 0，点数溢出到仍有血量的部位（所有者
     * 2026-12-05）；未镇静时损毁的腿根本不能疾跑。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void sedatedSprintingOnADestroyedLegOverflows(TestContext context) {
        Round round = new Round(context, "sprint_destroyed");
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            victim.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.sedation(), StatusEffectInstance.INFINITE));
            round.body.setHealth(BodyPart.LEFT_LEG, 0);
            check(!BodyConditionComponent.KEY.get(victim).isFractured(BodyPart.LEFT_LEG), "the leg is not fractured");
            int before = total(round.body);
            victim.setSprinting(true);
            for (int tick = 1; tick < BodyConditionRules.SEDATED_SPRINT_LEG_STRAIN_INTERVAL_TICKS; tick++) {
                BodyConditionService.tick(victim);
            }
            check(total(round.body) == before, "nothing before 60 sprint ticks: " + total(round.body));
            BodyConditionService.tick(victim);
            check(round.body.health(BodyPart.LEFT_LEG) == 0, "the destroyed leg stays at 0");
            check(total(round.body) == before - BodyConditionRules.SEDATED_SPRINT_LEG_STRAIN_POINTS,
                    "the 60th sprint tick overflows the strain: " + (before - total(round.body)));
            check(GameFunctions.isPlayerPlayingAndAlive(victim), "two points do not kill");
        } finally {
            round.restore();
        }
        context.complete();
    }

    private static int total(BodyHealthComponent body) {
        int sum = 0;
        for (BodyPart part : BodyPart.values()) {
            sum += body.health(part);
        }
        return sum;
    }

    /**
     * Impaired feet: ×0.6 with one, ×0.4 with two, on a modifier of their own that multiplies with the legs' (a leg
     * and a foot 0.4 × 0.6, everything 0.15 × 0.4); a foot alone grounds the player (no jump, no sprint, the sprint
     * mixin clears it); sedation lifts all of it.
     * 受损的脚：一只 ×0.6，两只 ×0.4，用自己的修饰符，与腿的相乘（一条腿加一只脚 0.4 × 0.6，全部受损 0.15 × 0.4）；只有一只脚受损
     * 也不能跳跃、不能疾跑（疾跑 mixin 清除疾跑）；镇静解除这一切。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void impairedFeetSlowWithTheLegsAndGroundThePlayer(TestContext context) {
        Round round = new Round(context, "feet");
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            BodyConditionService.tick(victim);
            double sound = victim.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED);
            check(sound > 0.0 && !BodyConditions.isGrounded(victim), "sound feet: " + sound);

            BodyConditions.fracture(victim, BodyPart.LEFT_FOOT);
            BodyConditionService.tick(victim);
            checkModifier(victim, EntityAttributes.GENERIC_MOVEMENT_SPEED, BodyConditionPenalties.FOOT_SPEED_MODIFIER_ID,
                    BodyConditionRules.ONE_FOOT_SPEED_MULTIPLIER - 1.0, "one foot");
            check(modifier(victim, EntityAttributes.GENERIC_MOVEMENT_SPEED, BodyConditionPenalties.LEG_SPEED_MODIFIER_ID)
                    == null, "no leg modifier for a foot");
            checkSpeed(victim, sound, 0.6, "one foot");
            checkModifier(victim, EntityAttributes.GENERIC_JUMP_STRENGTH, BodyConditionPenalties.LEG_JUMP_MODIFIER_ID,
                    -1.0, "a foot alone: no jump");
            check(BodyConditions.isGrounded(victim), "a foot alone grounds");
            victim.setSprinting(true);
            victim.tickMovement();
            check(!victim.isSprinting(), "the sprint mixin clears the sprint for a foot");

            BodyConditions.fracture(victim, BodyPart.LEFT_LEG);
            BodyConditionService.tick(victim);
            check(Math.abs(BodyConditionRules.speedMultiplier(1, 1) - 0.4 * 0.6) < EPSILON, "rule: 0.4 x 0.6");
            checkSpeed(victim, sound, 0.4 * 0.6, "a leg and a foot");

            round.body.setHealth(BodyPart.RIGHT_FOOT, 0);
            BodyConditions.healFracture(victim, BodyPart.LEFT_LEG);
            BodyConditionService.tick(victim);
            checkModifier(victim, EntityAttributes.GENERIC_MOVEMENT_SPEED, BodyConditionPenalties.FOOT_SPEED_MODIFIER_ID,
                    BodyConditionRules.TWO_FEET_SPEED_MULTIPLIER - 1.0, "a destroyed foot counts: two feet");
            checkSpeed(victim, sound, 0.4, "two feet");

            BodyConditions.fracture(victim, BodyPart.LEFT_LEG);
            BodyConditions.fracture(victim, BodyPart.RIGHT_LEG);
            BodyConditionService.tick(victim);
            check(Math.abs(BodyConditionRules.speedMultiplier(2, 2) - 0.15 * 0.4) < EPSILON, "rule: 0.15 x 0.4");
            checkSpeed(victim, sound, 0.15 * 0.4, "two legs and two feet");

            victim.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.sedation(), 100));
            BodyConditionService.tick(victim);
            check(modifier(victim, EntityAttributes.GENERIC_MOVEMENT_SPEED, BodyConditionPenalties.FOOT_SPEED_MODIFIER_ID)
                    == null && modifier(victim, EntityAttributes.GENERIC_JUMP_STRENGTH,
                    BodyConditionPenalties.LEG_JUMP_MODIFIER_ID) == null && !BodyConditions.isGrounded(victim),
                    "sedation lifts the feet's penalties");
            checkSpeed(victim, sound, 1.0, "sedated");

            BodyConditionService.reset(victim);
            check(modifier(victim, EntityAttributes.GENERIC_MOVEMENT_SPEED, BodyConditionPenalties.FOOT_SPEED_MODIFIER_ID)
                    == null, "a reset takes it off");
        } finally {
            round.victim.setSprinting(false);
            round.restore();
        }
        context.complete();
    }

    /**
     * Sedated, 60 ticks of sprinting cost each fractured foot 1, on a count apart from the legs' (a fractured leg
     * takes its 2 on its own 60th tick); a destroyed foot takes nothing.
     * 镇静时每疾跑 60 刻每只骨折的脚失去 1 点，与腿分开计数（骨折的腿在自己的第 60 刻失去 2 点）；损毁的脚不再失去。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void sedatedSprintingStrainsTheFracturedFeet(TestContext context) {
        Round round = new Round(context, "footsprint");
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            BodyConditions.fracture(victim, BodyPart.LEFT_FOOT);
            victim.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.sedation(), StatusEffectInstance.INFINITE));
            victim.setSprinting(true);
            for (int tick = 1; tick < BodyConditionRules.SEDATED_SPRINT_FOOT_STRAIN_INTERVAL_TICKS; tick++) {
                BodyConditionService.tick(victim);
            }
            check(round.body.health(BodyPart.LEFT_FOOT) == 20, "nothing before 60 sprint ticks");
            BodyConditionService.tick(victim);
            check(round.body.health(BodyPart.LEFT_FOOT) == 20 - BodyConditionRules.SEDATED_SPRINT_FOOT_STRAIN_POINTS,
                    "the 60th sprint tick strains the fractured foot: " + round.body.health(BodyPart.LEFT_FOOT));
            check(round.body.health(BodyPart.RIGHT_FOOT) == 20 && round.body.health(BodyPart.LEFT_LEG) == 65,
                    "nothing else");

            BodyConditions.fracture(victim, BodyPart.LEFT_LEG);
            for (int tick = 1; tick < BodyConditionRules.SEDATED_SPRINT_LEG_STRAIN_INTERVAL_TICKS; tick++) {
                BodyConditionService.tick(victim);
            }
            check(round.body.health(BodyPart.LEFT_FOOT) == 19 && round.body.health(BodyPart.LEFT_LEG) == 65,
                    "59 more ticks: neither count is full");
            BodyConditionService.tick(victim);
            check(round.body.health(BodyPart.LEFT_FOOT) == 18
                    && round.body.health(BodyPart.LEFT_LEG) == 65 - BodyConditionRules.SEDATED_SPRINT_LEG_STRAIN_POINTS,
                    "both strain at their 60th tick: " + round.body.health(BodyPart.LEFT_FOOT) + "/"
                            + round.body.health(BodyPart.LEFT_LEG));

            round.body.setHealth(BodyPart.LEFT_FOOT, 0);
            for (int tick = 0; tick < BodyConditionRules.SEDATED_SPRINT_FOOT_STRAIN_INTERVAL_TICKS; tick++) {
                BodyConditionService.tick(victim);
            }
            check(round.body.health(BodyPart.LEFT_FOOT) == 0
                    && round.body.health(BodyPart.LEFT_LEG) == 65 - 2 * BodyConditionRules.SEDATED_SPRINT_LEG_STRAIN_POINTS,
                    "a destroyed foot loses nothing, nothing overflows");
        } finally {
            round.victim.setSprinting(false);
            round.restore();
        }
        context.complete();
    }

    /**
     * Sedated, each jump costs each fractured leg and each fractured foot 3, contained, through the real
     * {@code jump()}; unsedated nothing is due; a jump Wathe's map gate refuses costs nothing.
     * 镇静时每次跳跃让每条骨折的腿与每只骨折的脚失去 3 点（受限写入），经由真正的 {@code jump()}；未镇静时不扣；被 Wathe 地图门槛
     * 拒绝的跳跃不扣。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void sedatedJumpingStrainsTheFracturedLegsAndFeet(TestContext context) {
        Round round = new Round(context, "jump");
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            check(!BodyConditionPenalties.onJump(victim), "nothing fractured: nothing due");
            BodyConditions.fracture(victim, BodyPart.LEFT_LEG);
            BodyConditions.fracture(victim, BodyPart.RIGHT_FOOT);
            check(!BodyConditionPenalties.onJump(victim), "unsedated: nothing due");

            victim.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.sedation(), StatusEffectInstance.INFINITE));
            BodyConditionService.tick(victim);
            check(modifier(victim, EntityAttributes.GENERIC_JUMP_STRENGTH, BodyConditionPenalties.LEG_JUMP_MODIFIER_ID)
                    == null, "sedated, the jump is back");
            // Creative: Wathe's map gate (survival players only) leaves the jump alone. / 创造模式：Wathe 的地图门槛只管生存玩家。
            victim.changeGameMode(GameMode.CREATIVE);
            victim.jump();
            int strain = BodyConditionRules.SEDATED_JUMP_STRAIN_POINTS;
            check(round.body.health(BodyPart.LEFT_LEG) == 65 - strain
                    && round.body.health(BodyPart.RIGHT_FOOT) == 20 - strain
                    && round.body.health(BodyPart.RIGHT_LEG) == 65 && round.body.health(BodyPart.LEFT_FOOT) == 20,
                    "a jump strains the fractured leg and foot: " + round.body.health(BodyPart.LEFT_LEG) + "/"
                            + round.body.health(BodyPart.RIGHT_FOOT));

            round.body.setHealth(BodyPart.RIGHT_FOOT, 2);
            check(BodyConditionPenalties.onJump(victim), "a second jump");
            check(round.body.health(BodyPart.RIGHT_FOOT) == 0 && round.body.health(BodyPart.LEFT_LEG) == 65 - 2 * strain,
                    "contained at 0");
            BodyConditionPenalties.onJump(victim);
            check(round.body.health(BodyPart.RIGHT_FOOT) == 0 && round.body.health(BodyPart.LEFT_LEG) == 65 - 3 * strain
                    && round.body.health(BodyPart.CHEST) == 85, "a destroyed foot loses nothing, nothing overflows");

            victim.changeGameMode(GameMode.SURVIVAL);
            int leg = round.body.health(BodyPart.LEFT_LEG);
            victim.jump();
            boolean allowed = MapEnhancementsWorldComponent.KEY.get(round.world).getJumpConfig().allowed();
            check(round.body.health(BodyPart.LEFT_LEG) == (allowed ? leg - strain : leg),
                    "a survival jump costs only when Wathe's map lets it through (allowed: " + allowed + ")");
        } finally {
            round.victim.changeGameMode(GameMode.SURVIVAL);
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
     * In health mode a trap fractures a leg that can still fracture and deals it 40, and the foot on its side, 10;
     * with both legs fractured either leg; Bone Setting absorbs both fractures but not the damage; no fracture layer.
     * Health mode off adds a layer.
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
            check(HunterTrapLegInjury.footOf(BodyPart.LEFT_LEG) == BodyPart.LEFT_FOOT
                    && HunterTrapLegInjury.footOf(BodyPart.RIGHT_LEG) == BodyPart.RIGHT_FOOT, "the foot on the leg's side");

            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            int damaged = 65 - HunterRules.TRAP_LEG_DAMAGE_POINTS;
            int footDamaged = 20 - HunterRules.TRAP_FOOT_DAMAGE_POINTS;
            BodyConditions.fracture(victim, BodyPart.LEFT_LEG);
            check(hunter.applyTrapInjury() == HunterInjuryState.FractureApplication.ADDED, "a fracture");
            check(BodyConditions.isFractured(victim, BodyPart.RIGHT_LEG)
                    && round.body.health(BodyPart.RIGHT_LEG) == damaged
                    && round.body.health(BodyPart.LEFT_LEG) == 65, "the unfractured right leg breaks and takes 40");
            check(BodyConditions.isFractured(victim, BodyPart.RIGHT_FOOT)
                    && round.body.health(BodyPart.RIGHT_FOOT) == footDamaged
                    && !BodyConditions.isFractured(victim, BodyPart.LEFT_FOOT)
                    && round.body.health(BodyPart.LEFT_FOOT) == 20, "the right foot breaks too and takes 10");
            check(hunter.getFractureLayers() == 0 && hunter.isRooted(), "rooted, but no fracture layer");

            hunter.applyTrapInjury();
            int left = round.body.health(BodyPart.LEFT_LEG);
            int right = round.body.health(BodyPart.RIGHT_LEG);
            int leftFoot = round.body.health(BodyPart.LEFT_FOOT);
            int rightFoot = round.body.health(BodyPart.RIGHT_FOOT);
            check(left == damaged && right == damaged && leftFoot == footDamaged && rightFoot == footDamaged
                            && BodyConditions.isFractured(victim, BodyPart.LEFT_FOOT)
                            || left == 65 && right == 0 && leftFoot == 20 && rightFoot == 0,
                    "both fractured: one leg at random takes 40, its foot 10: " + left + "/" + right + " "
                            + leftFoot + "/" + rightFoot);

            BodyConditionService.reset(victim);
            round.body.restoreAll();
            victim.addStatusEffect(new StatusEffectInstance(OrthopedistEffects.boneSetting(), 200));
            check(hunter.applyTrapInjury() == HunterInjuryState.FractureApplication.CONSUMED_BONE_SETTING,
                    "Bone Setting absorbs the fracture");
            check(!victim.hasStatusEffect(OrthopedistEffects.boneSetting()), "and is spent");
            check(BodyConditions.impairedLegCount(victim) == 0 && BodyConditions.impairedFootCount(victim) == 0,
                    "no leg and no foot fractured: one catch, one decision");
            check(round.body.health(BodyPart.LEFT_LEG) + round.body.health(BodyPart.RIGHT_LEG) == 65 + damaged,
                    "the 40 still land on one leg");
            check(round.body.health(BodyPart.LEFT_LEG) == damaged
                    ? round.body.health(BodyPart.LEFT_FOOT) == footDamaged && round.body.health(BodyPart.RIGHT_FOOT) == 20
                    : round.body.health(BodyPart.RIGHT_FOOT) == footDamaged && round.body.health(BodyPart.LEFT_FOOT) == 20,
                    "and the 10 on the foot on its side");

            hunter.reset();
            BodyConditionService.reset(victim);
            round.body.restoreAll();
            round.mode.setEnabled(false);
            check(hunter.applyTrapInjury() == HunterInjuryState.FractureApplication.ADDED, "a layer");
            check(hunter.getFractureLayers() == 1, "health mode off adds the old fracture layer");
            round.mode.setEnabled(true);
            check(BodyConditions.impairedLegCount(victim) == 0 && BodyConditions.impairedFootCount(victim) == 0
                    && round.body.health(BodyPart.LEFT_LEG) == 65 && round.body.health(BodyPart.RIGHT_LEG) == 65
                    && round.body.health(BodyPart.LEFT_FOOT) == 20 && round.body.health(BodyPart.RIGHT_FOOT) == 20,
                    "and touches no leg or foot");
        } finally {
            hunter.reset();
            round.restore();
        }
        context.complete();
    }

    /** In health mode the Orthopedist counts and heals fractured limbs, legs, then feet, then arms; off, the layers. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theOrthopedistHealsAFracturedLimbInHealthMode(TestContext context) {
        Round round = new Round(context, "ortho");
        HunterPlayerComponent hunter = HunterPlayerComponent.KEY.get(round.victim);
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            check(OrthopedistFractures.count(victim) == 0 && !OrthopedistFractures.healOne(victim), "nothing to heal");
            BodyConditions.fracture(victim, BodyPart.RIGHT_ARM);
            BodyConditions.fracture(victim, BodyPart.LEFT_FOOT);
            BodyConditions.fracture(victim, BodyPart.RIGHT_LEG);
            check(OrthopedistFractures.count(victim) == 3, "three fractured limbs, a foot among them");
            check(OrthopedistFractures.healOne(victim) && !BodyConditions.isFractured(victim, BodyPart.RIGHT_LEG)
                    && BodyConditions.isFractured(victim, BodyPart.LEFT_FOOT)
                    && BodyConditions.isFractured(victim, BodyPart.RIGHT_ARM), "the leg heals first");
            check(OrthopedistFractures.healOne(victim) && !BodyConditions.isFractured(victim, BodyPart.LEFT_FOOT)
                    && BodyConditions.isFractured(victim, BodyPart.RIGHT_ARM), "then the foot");
            check(OrthopedistFractures.healOne(victim) && OrthopedistFractures.count(victim) == 0, "then the arm");
            BodyConditions.fracture(victim, BodyPart.RIGHT_ARM);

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

    /**
     * The killers' side and the Undercover are always sedated while the pool covers them (owner 2026-12-04): an
     * infinite sedation that lifts the leg penalties and that a shorter one cannot replace; it goes when the side does,
     * when health mode is off and at a reset, while a civilian's own sedation is never taken.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void killersAndTheUndercoverAreAlwaysSedated(TestContext context) {
        Round round = new Round(context, "sidesedation");
        try {
            round.begin(true);
            ServerPlayerEntity killer = round.attacker;
            ServerPlayerEntity civilian = round.victim;
            BodyConditionService.tick(killer);
            BodyConditionService.tick(civilian);
            StatusEffectInstance sedation = killer.getStatusEffect(BodyConditionEffects.sedation());
            check(sedation != null && sedation.isInfinite() && sedation.shouldShowIcon()
                    && !sedation.shouldShowParticles(), "a killer is sedated for good, icon and no particles");
            check(!BodyConditions.isSedated(civilian), "a civilian is not");

            BodyConditions.fracture(killer, BodyPart.LEFT_LEG);
            BodyConditionService.tick(killer);
            check(modifier(killer, EntityAttributes.GENERIC_MOVEMENT_SPEED, BodyConditionPenalties.LEG_SPEED_MODIFIER_ID)
                    == null && !killer.hasStatusEffect(BodyConditionEffects.pain()),
                    "a killer's fractured leg neither slows nor hurts");

            killer.removeStatusEffect(BodyConditionEffects.sedation());
            killer.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.sedation(), 100));
            BodyConditionService.tick(killer);
            sedation = killer.getStatusEffect(BodyConditionEffects.sedation());
            check(sedation != null && sedation.isInfinite(), "a shorter sedation is made infinite again");

            round.game.addRole(killer, WatheRoles.CIVILIAN);
            BodyConditionService.tick(killer);
            check(!BodyConditions.isSedated(killer), "no longer a killer: the side sedation goes");

            civilian.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.sedation(),
                    StatusEffectInstance.INFINITE));
            BodyConditionService.tick(civilian);
            check(BodyConditions.isSedated(civilian), "a civilian's own infinite sedation stays");
            civilian.removeStatusEffect(BodyConditionEffects.sedation());

            round.game.addRole(civilian, undercover());
            BodyConditionService.tick(civilian);
            check(BodyConditions.isSedated(civilian), "the Undercover is sedated for good");
            round.mode.setEnabled(false);
            BodyConditionService.tick(civilian);
            check(!BodyConditions.isSedated(civilian), "health mode off takes it off");
            round.mode.setEnabled(true);
            BodyConditionService.tick(civilian);
            BodyConditionService.reset(civilian);
            check(!BodyConditions.isSedated(civilian), "a reset takes it off");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * During the rage the depressed player has Bloodlust and the hunted killer Fear; both end with it. A killer's side
     * sedation beats Fear (owner 2026-12-04), so Fear brings Tremor only once the hunted player is no killer.
     */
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
            check(BodyConditions.isSedated(killer) && !killer.hasStatusEffect(BodyConditionEffects.tremor()),
                    "a killer's side sedation beats Fear");
            round.game.addRole(killer, WatheRoles.CIVILIAN);
            BodyConditionService.tick(killer);
            check(!BodyConditions.isSedated(killer) && killer.hasStatusEffect(BodyConditionEffects.tremor()),
                    "no longer a killer: Fear brings Tremor");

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

    private static Role undercover() {
        return WatheRoles.ROLES.stream().filter(role -> UndercoverRoleRules.UNDERCOVER_ID.equals(role.identifier()))
                .findFirst().orElseThrow(() -> new GameTestException("the Undercover role is registered"));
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

    /** The movement speed is {@code factor} of what it was on sound legs and feet. / 移动速度为健全时的 {@code factor} 倍。 */
    private static void checkSpeed(ServerPlayerEntity player, double sound, double factor, String what) {
        double speed = player.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        check(Math.abs(speed - sound * factor) < 1.0E-7, what + ": speed " + speed + ", expected " + sound * factor);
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
