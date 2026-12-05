package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.attack.api.ProtectionDecision;
import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.attack.ProtectionDispatch;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.ProtectionRule;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionEffects;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.health.medical.MedicalBodyState;
import dev.caecorthus.sparkdlc.health.medical.MedicalCheck;
import dev.caecorthus.sparkdlc.health.medical.MedicalEffects;
import dev.caecorthus.sparkdlc.health.medical.MedicalKind;
import dev.caecorthus.sparkdlc.health.medical.MedicalRules;
import dev.caecorthus.sparkdlc.health.medical.MedicalStamina;
import dev.caecorthus.sparkdlc.health.medical.MedicalStep;
import dev.caecorthus.sparkdlc.health.medical.MedicalTreatments;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheAttributes;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.damage.DamageSources;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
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
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * The server core of the medical items ({@code health.medical}): the pure rules (target choice, checks and the
 * medkit's step plan), every kind's effect through {@link MedicalTreatments} on a health-mode player (costs, the uses
 * spent on the stack, refusals that spend nothing), vanilla Resistance scaling a landed hit, vanilla Regeneration
 * healing the pool on vanilla's timing, and the stamina of vigor and regeneration fatigue. A stack here is a vanilla stack given the durability of the kind and the kind is passed explicitly
 * (the overloads an item class, which knows its kind, also calls), so the core is tested apart from the item classes
 * ({@code MedicalItemUseGameTest}). Real server players that never join, in a faked running round, as in
 * {@code BodyConditionGameTest}.
 *
 * 医疗物品的服务端核心（{@code health.medical}）：纯规则（目标选择、判定与急救包的步骤规划），每种物品经由
 * {@link MedicalTreatments} 作用于血量模式玩家的效果（消耗、在物品堆上扣除的次数、不消耗任何东西的拒绝）、原版抗性提升对落地受击的
 * 缩放、原版生命恢复按原版节奏治疗血量池，以及活力与再生疲劳的体力部分。这里的物品堆是赋予了该种类耐久的原版物品堆，种类显式传入（已知种类的物品类同样调用这些重载），因此核心
 * 与物品类（{@code MedicalItemUseGameTest}）分开测试。与 {@code BodyConditionGameTest} 一样，在伪造的进行中对局里使用从未加入的
 * 真实服务端玩家。
 */
public final class MedicalItemsGameTest implements FabricGameTest {

    // ---- pure rules / 纯规则 ----

    /** Target choice and the checks of the one-part kinds. / 单部位种类的目标选择与判定。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRulesPickTargetsAndRefuseWithReasons(TestContext context) {
        MedicalBodyState healthy = MedicalBodyState.healthy();
        for (MedicalKind kind : MedicalKind.values()) {
            check(MedicalRules.pickTarget(kind, healthy) == null, kind + " finds nothing on a healthy body");
        }
        // Band-Aid: minor only. / 创口贴：只治小流血。
        MedicalBodyState state = healthy.withBleeding(BodyPart.HEAD, 2).withBleeding(BodyPart.LEFT_ARM, 1);
        check(MedicalRules.pickTarget(MedicalKind.BAND_AID, state) == BodyPart.LEFT_ARM, "band-aid picks minor");
        expect(MedicalRules.check(MedicalKind.BAND_AID, state, BodyPart.HEAD, 1), MedicalCheck.BLEEDING_TOO_HEAVY,
                "band-aid on moderate");
        expect(MedicalRules.check(MedicalKind.BAND_AID, state, BodyPart.CHEST, 1), MedicalCheck.NOTHING_TO_TREAT,
                "band-aid on a dry part");
        expect(MedicalRules.check(MedicalKind.BAND_AID, state, null, 1), MedicalCheck.OK, "band-aid in hand");

        // Bandage: tier ≤ 3, costs the tier, highest affordable first. / 绷带：≤3 级，消耗等于等级，先选付得起的最高等级。
        state = healthy.withBleeding(BodyPart.ABDOMEN, 3).withBleeding(BodyPart.HEAD, 1)
                .withBleeding(BodyPart.CHEST, 4);
        check(MedicalRules.pickTarget(MedicalKind.BANDAGE, state) == BodyPart.ABDOMEN, "bandage picks tier 3");
        check(MedicalRules.pickTarget(MedicalKind.BANDAGE, state, 2) == BodyPart.HEAD, "with 2 uses, the tier 1");
        expect(MedicalRules.check(MedicalKind.BANDAGE, state, BodyPart.ABDOMEN, 2), MedicalCheck.NOT_ENOUGH_USES,
                "tier 3 with 2 uses");
        expect(MedicalRules.check(MedicalKind.BANDAGE, state, BodyPart.CHEST, 5), MedicalCheck.BLEEDING_TOO_HEAVY,
                "bandage on catastrophic");
        check(MedicalRules.instantCost(MedicalKind.BANDAGE, state, BodyPart.ABDOMEN) == 3, "bandage cost 3");
        expect(MedicalRules.check(MedicalKind.BANDAGE, healthy.withBleeding(BodyPart.HEAD, 3), null, 2),
                MedicalCheck.NOT_ENOUGH_USES, "only an unaffordable bleeding");

        // Tourniquet: limbs, tier ≥ 3. / 止血带：四肢，≥3 级。
        state = healthy.withBleeding(BodyPart.CHEST, 4).withBleeding(BodyPart.LEFT_LEG, 3)
                .withBleeding(BodyPart.LEFT_ARM, 2);
        check(MedicalRules.pickTarget(MedicalKind.TOURNIQUET, state) == BodyPart.LEFT_LEG, "tourniquet picks a limb");
        expect(MedicalRules.check(MedicalKind.TOURNIQUET, state, BodyPart.CHEST, 1), MedicalCheck.LIMB_ONLY,
                "tourniquet on the chest");
        expect(MedicalRules.check(MedicalKind.TOURNIQUET, state, BodyPart.LEFT_ARM, 1),
                MedicalCheck.BLEEDING_TOO_LIGHT, "tourniquet on moderate");

        // Hemostatic: tier ≥ 3 anywhere, ties in part order. / 止血剂：任意部位 ≥3 级，同级按部位顺序。
        state = healthy.withBleeding(BodyPart.CHEST, 4).withBleeding(BodyPart.HEAD, 4)
                .withBleeding(BodyPart.ABDOMEN, 2);
        check(MedicalRules.pickTarget(MedicalKind.HEMOSTATIC, state) == BodyPart.HEAD, "hemostatic tie: head");
        expect(MedicalRules.check(MedicalKind.HEMOSTATIC, state, BodyPart.ABDOMEN, 3),
                MedicalCheck.BLEEDING_TOO_LIGHT, "hemostatic on moderate");

        // Splint: legs before arms, a working limb before a destroyed one, and a destroyed limb's fracture is set too
        // (owner 2026-12-05). / 夹板：先腿后臂，先未损毁的肢体再损毁的肢体，损毁肢体的骨折也能接好（所有者 2026-12-05）。
        state = healthy.withFractured(BodyPart.RIGHT_ARM, true).withFractured(BodyPart.LEFT_LEG, true)
                .withHealth(BodyPart.LEFT_LEG, 0);
        check(MedicalRules.pickTarget(MedicalKind.SPLINT, state) == BodyPart.RIGHT_ARM, "splint prefers a working limb");
        expect(MedicalRules.check(MedicalKind.SPLINT, state, BodyPart.LEFT_LEG, 1), MedicalCheck.OK,
                "splint on a destroyed limb");
        check(MedicalRules.pickTarget(MedicalKind.SPLINT, state.withFractured(BodyPart.RIGHT_ARM, false))
                == BodyPart.LEFT_LEG, "splint falls back to the destroyed limb");
        expect(MedicalRules.check(MedicalKind.SPLINT, state, BodyPart.HEAD, 1), MedicalCheck.LIMB_ONLY, "splint head");
        expect(MedicalRules.check(MedicalKind.SPLINT, state, BodyPart.LEFT_ARM, 1), MedicalCheck.NOTHING_TO_TREAT,
                "splint on a sound arm");
        check(MedicalRules.pickTarget(MedicalKind.SPLINT, healthy.withFractured(BodyPart.RIGHT_LEG, true)
                .withFractured(BodyPart.LEFT_ARM, true)) == BodyPart.RIGHT_LEG, "legs before arms");

        // Surgery: a destroyed abdomen or limb. / 手术：损毁的腹部或肢体。
        state = healthy.withHealth(BodyPart.RIGHT_LEG, 0).withHealth(BodyPart.ABDOMEN, 0);
        for (MedicalKind kit : List.of(MedicalKind.FIELD_SURGERY_KIT, MedicalKind.PRO_SURGERY_KIT)) {
            check(MedicalRules.pickTarget(kit, state) == BodyPart.ABDOMEN, kit + " picks the abdomen first");
            expect(MedicalRules.check(kit, state, BodyPart.HEAD, 1), MedicalCheck.ABDOMEN_OR_LIMB_ONLY, kit + " head");
            expect(MedicalRules.check(kit, state, BodyPart.LEFT_ARM, 1), MedicalCheck.NOT_DESTROYED, kit + " sound");
            expect(MedicalRules.check(kit, state, BodyPart.RIGHT_LEG, 1), MedicalCheck.OK, kit + " destroyed leg");
        }
        check(MedicalRules.fieldSurgeryMax(65) == 52 && MedicalRules.fieldSurgeryMax(52) == 42
                && MedicalRules.fieldSurgeryMax(3) == 2 && MedicalRules.fieldSurgeryMax(2) == 2
                && MedicalRules.fieldSurgeryMax(1) == 1, "field surgery max ×0.8 half up, min 1");

        // Whole-body kinds. / 作用于全身的种类。
        expect(MedicalRules.check(MedicalKind.CONCENTRATED_SEDATIVE, healthy.withSedationTicks(1800), null, 4),
                MedicalCheck.NOTHING_TO_TREAT, "sedated for 90 s already");
        expect(MedicalRules.check(MedicalKind.CONCENTRATED_SEDATIVE, healthy.withSedationTicks(1799), null, 4),
                MedicalCheck.OK, "sedated for less");
        expect(MedicalRules.check(MedicalKind.EXPERIMENTAL_HEMOSTATIC, healthy, BodyPart.HEAD, 1),
                MedicalCheck.NOTHING_TO_TREAT, "nothing bleeds");
        for (MedicalKind kind : List.of(MedicalKind.TRANQUILIZER, MedicalKind.STIMULANT, MedicalKind.REGEN_INJECTOR,
                MedicalKind.R03_SERUM)) {
            expect(MedicalRules.check(kind, healthy, BodyPart.LEFT_ARM, 1), MedicalCheck.OK, kind + " always works");
        }

        // Gates. / 门槛。
        expect(MedicalRules.check(MedicalKind.STIMULANT, healthy.withAccess(false, true), null, 1),
                MedicalCheck.HEALTH_MODE_OFF, "health mode off");
        expect(MedicalRules.check(MedicalKind.STIMULANT, healthy.withAccess(true, false), null, 1),
                MedicalCheck.NOT_ELIGIBLE, "not in a round");
        expect(MedicalRules.check(MedicalKind.STIMULANT, healthy, null, 0), MedicalCheck.NOT_ENOUGH_USES, "spent");
        check("message.sparkdlc.medical.refused.limb_only".equals(MedicalCheck.LIMB_ONLY.translationKey())
                && MedicalCheck.OK.translationKey() == null, "lang keys");
        context.complete();
    }

    /** The medkit's plan, one second at a time. / 急救包的规划，一秒一步。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theMedkitPlansDebuffsFirstThenHealth(TestContext context) {
        MedicalBodyState healthy = MedicalBodyState.healthy();
        check(MedicalRules.medkitStep(MedicalKind.AFAK, healthy, null, 400) == MedicalStep.DONE, "healthy: done");
        expect(MedicalRules.check(MedicalKind.AFAK, healthy, null, 400), MedicalCheck.NOTHING_TO_TREAT, "healthy");

        // The worst debuff first; the clicked part before it; the part in progress before a worse one.
        // 先治最严重的减益；被点击的部位优先；正在处理的部位优先于更严重的部位。
        MedicalBodyState state = healthy.withBleeding(BodyPart.CHEST, 2).withBleeding(BodyPart.LEFT_LEG, 4);
        expectStep(MedicalRules.medkitStep(MedicalKind.AFAK, state, null, 400),
                MedicalStep.Type.STOP_BLEEDING, BodyPart.LEFT_LEG, 60, "the worst bleeding, AFAK tier 4 costs 60");
        expectStep(MedicalRules.medkitStep(MedicalKind.AFAK, state, BodyPart.CHEST, 400),
                MedicalStep.Type.STOP_BLEEDING, BodyPart.CHEST, 30, "the clicked part first, tier 2 costs 30");
        expectStep(MedicalRules.medkitStep(MedicalKind.AFAK, state, BodyPart.ABDOMEN, 400),
                MedicalStep.Type.STOP_BLEEDING, BodyPart.LEFT_LEG, 60, "a clicked part with nothing: the worst");
        state = healthy.withBleeding(BodyPart.CHEST, 3).withBleeding(BodyPart.LEFT_LEG, 4);
        expectStep(MedicalRules.medkitStep(MedicalKind.AFAK, state, null, BodyPart.CHEST, 400),
                MedicalStep.Type.STOP_BLEEDING, BodyPart.CHEST, 50, "the part in progress is finished first");
        expectStep(MedicalRules.medkitStep(MedicalKind.PRO_MEDKIT, healthy.withBleeding(BodyPart.HEAD, 1), null, 600),
                MedicalStep.Type.STOP_BLEEDING, BodyPart.HEAD, 5, "pro medkit tier 1 costs 5");
        check(MedicalRules.medkitBleedCost(MedicalKind.AFAK, 1) == 20 && MedicalRules.medkitBleedCost(MedicalKind.AFAK, 3) == 50
                && MedicalRules.medkitBleedCost(MedicalKind.PRO_MEDKIT, 2) == 10
                && MedicalRules.medkitBleedCost(MedicalKind.PRO_MEDKIT, 3) == 30
                && MedicalRules.medkitBleedCost(MedicalKind.PRO_MEDKIT, 4) == 40, "the cost tables");

        // Fractures: the pro medkit only, after the part's bleeding, below any bleeding elsewhere.
        // 骨折：只有专业急救包治疗，在该部位的出血之后，且排在其他部位的任何出血之后。
        state = healthy.withFractured(BodyPart.RIGHT_ARM, true);
        check(MedicalRules.medkitStep(MedicalKind.AFAK, state, null, 400) == MedicalStep.DONE, "the AFAK leaves it");
        expectStep(MedicalRules.medkitStep(MedicalKind.PRO_MEDKIT, state, null, 600),
                MedicalStep.Type.HEAL_FRACTURE, BodyPart.RIGHT_ARM, 40, "pro medkit sets it for 40");
        state = healthy.withFractured(BodyPart.LEFT_LEG, true).withBleeding(BodyPart.LEFT_LEG, 1);
        expectStep(MedicalRules.medkitStep(MedicalKind.PRO_MEDKIT, state, null, 600),
                MedicalStep.Type.STOP_BLEEDING, BodyPart.LEFT_LEG, 5, "the part's bleeding before its fracture");
        state = healthy.withFractured(BodyPart.LEFT_LEG, true).withBleeding(BodyPart.HEAD, 1);
        expectStep(MedicalRules.medkitStep(MedicalKind.PRO_MEDKIT, state, null, 600),
                MedicalStep.Type.STOP_BLEEDING, BodyPart.HEAD, 5, "a bleeding before a fracture elsewhere");

        // Unaffordable steps are skipped. / 付不起的步骤被跳过。
        state = healthy.withBleeding(BodyPart.CHEST, 2).withHealth(BodyPart.HEAD, 25);
        MedicalStep step = MedicalRules.medkitStep(MedicalKind.AFAK, state, null, 25);
        check(step.type() == MedicalStep.Type.HEAL && step.heal(BodyPart.HEAD) == 10 && step.cost() == 10,
                "an unaffordable bleeding: the kit heals instead: " + step);
        check(MedicalRules.medkitStep(MedicalKind.AFAK, state.withHealth(BodyPart.HEAD, 35), null, 25)
                == MedicalStep.OUT_OF_USES, "then nothing it can pay for");
        expect(MedicalRules.check(MedicalKind.AFAK, state.withHealth(BodyPart.HEAD, 35), null, 25),
                MedicalCheck.NOT_ENOUGH_USES, "the check says so");

        // HP: head and chest by lower fraction, then abdomen and limbs, flowing on.
        // 血量：头部与胸部按比例低者优先，然后是腹部与四肢，余量顺延。
        state = healthy.withHealth(BodyPart.HEAD, 20).withHealth(BodyPart.CHEST, 40);
        step = MedicalRules.medkitStep(MedicalKind.AFAK, state, null, 400);
        check(step.heal(BodyPart.CHEST) == 30 && step.heal(BodyPart.HEAD) == 0, "chest 40/85 before head 20/35: " + step);
        state = healthy.withHealth(BodyPart.HEAD, 20).withHealth(BodyPart.CHEST, 70);
        step = MedicalRules.medkitStep(MedicalKind.AFAK, state, null, 400);
        check(step.heal(BodyPart.HEAD) == 15 && step.heal(BodyPart.CHEST) == 15 && step.cost() == 30,
                "head full, the rest to the chest: " + step);
        state = healthy.withHealth(BodyPart.LEFT_ARM, 30).withHealth(BodyPart.ABDOMEN, 50)
                .withHealth(BodyPart.RIGHT_LEG, 30);
        step = MedicalRules.medkitStep(MedicalKind.PRO_MEDKIT, state, null, 600);
        check(step.heal(BodyPart.RIGHT_LEG) == 15 && step.cost() == 15, "the lowest fraction among the rest: " + step);
        state = healthy.withHealth(BodyPart.LEFT_ARM, 30).withHealth(BodyPart.RIGHT_ARM, 30);
        step = MedicalRules.medkitStep(MedicalKind.PRO_MEDKIT, state, null, 600);
        check(step.heal(BodyPart.LEFT_ARM) == 15, "ties in part order: " + step);
        state = healthy.withHealth(BodyPart.ABDOMEN, 50).withHealth(BodyPart.CHEST, 70);
        step = MedicalRules.medkitStep(MedicalKind.AFAK, state, BodyPart.ABDOMEN, 400);
        check(step.heal(BodyPart.ABDOMEN) == 20 && step.heal(BodyPart.CHEST) == 10, "the clicked part first: " + step);
        state = healthy.withHealth(BodyPart.LEFT_ARM, 0).withHealth(BodyPart.LEFT_LEG, 60);
        step = MedicalRules.medkitStep(MedicalKind.AFAK, state, null, 400);
        check(step.heal(BodyPart.LEFT_ARM) == 0 && step.heal(BodyPart.LEFT_LEG) == 5 && step.cost() == 5,
                "a destroyed part is not healed: " + step);
        check(MedicalRules.medkitStep(MedicalKind.AFAK, healthy.withHealth(BodyPart.LEFT_ARM, 0), null, 400)
                == MedicalStep.DONE, "only a destroyed part left: done");
        step = MedicalRules.medkitStep(MedicalKind.AFAK, healthy.withHealth(BodyPart.CHEST, 65), null, 7);
        check(step.heal(BodyPart.CHEST) == 7 && step.cost() == 7, "no more than the uses left: " + step);
        check(MedicalRules.medkitStep(MedicalKind.AFAK, healthy.withMax(BodyPart.LEFT_LEG, 52)
                .withHealth(BodyPart.LEFT_LEG, 52), null, 400) == MedicalStep.DONE, "a lowered max is full");
        context.complete();
    }

    // ---- treatments on a player / 玩家身上的治疗 ----

    /** Band-Aid, bandage, hemostatic and their uses. / 创口贴、绷带、止血剂及其次数。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void bleedingItemsStopTheirTiersAndSpendTheirUses(TestContext context) {
        Round round = new Round(context, "bleeding");
        try {
            round.begin(true);
            round.bleed(BodyPart.LEFT_ARM, 1);
            ItemStack bandAid = stack(MedicalKind.BAND_AID);
            expect(MedicalTreatments.apply(round.player, bandAid, MedicalKind.BAND_AID, null), MedicalCheck.OK, "aid");
            check(round.condition.bleedingTier(BodyPart.LEFT_ARM) == 0, "the minor bleeding stopped");
            check(bandAid.isEmpty(), "the one use is gone");

            round.bleed(BodyPart.ABDOMEN, 3);
            round.bleed(BodyPart.HEAD, 2);
            ItemStack bandage = stack(MedicalKind.BANDAGE);
            expect(MedicalTreatments.apply(round.player, bandage, MedicalKind.BANDAGE, null), MedicalCheck.OK, "b1");
            check(round.condition.bleedingTier(BodyPart.ABDOMEN) == 0 && round.condition.bleedingTier(BodyPart.HEAD) == 2,
                    "the bandage took the tier 3 first");
            check(MedicalTreatments.usesLeft(bandage, MedicalKind.BANDAGE) == 2, "it cost 3");
            round.bleed(BodyPart.CHEST, 3);
            expect(MedicalTreatments.apply(round.player, bandage, MedicalKind.BANDAGE, BodyPart.CHEST),
                    MedicalCheck.NOT_ENOUGH_USES, "tier 3 with 2 uses");
            check(round.condition.bleedingTier(BodyPart.CHEST) == 3
                    && MedicalTreatments.usesLeft(bandage, MedicalKind.BANDAGE) == 2, "the refusal spent nothing");
            expect(MedicalTreatments.apply(round.player, bandage, MedicalKind.BANDAGE, BodyPart.HEAD), MedicalCheck.OK,
                    "tier 2 with 2 uses");
            check(bandage.isEmpty() && round.condition.bleedingTier(BodyPart.HEAD) == 0, "the last uses spent");

            ItemStack hemostatic = stack(MedicalKind.HEMOSTATIC);
            expect(MedicalTreatments.apply(round.player, hemostatic, MedicalKind.HEMOSTATIC, null), MedicalCheck.OK,
                    "hemostatic");
            check(round.condition.bleedingTier(BodyPart.CHEST) == 0
                    && MedicalTreatments.usesLeft(hemostatic, MedicalKind.HEMOSTATIC) == 2, "tier 3 stopped for 1 use");

            round.player.getAbilities().creativeMode = true;
            round.bleed(BodyPart.HEAD, 4);
            expect(MedicalTreatments.apply(round.player, hemostatic, MedicalKind.HEMOSTATIC, null), MedicalCheck.OK,
                    "creative");
            check(MedicalTreatments.usesLeft(hemostatic, MedicalKind.HEMOSTATIC) == 2, "creative spends nothing");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** The tourniquet: limbs only, the limb −10 and the mood −0.10; the splint. / 止血带与夹板。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theTourniquetCostsItsLimbAndMoodAndTheSplintSetsABone(TestContext context) {
        Round round = new Round(context, "tourniquet");
        try {
            round.begin(true);
            round.mood.setMood(0.5F);
            round.bleed(BodyPart.CHEST, 4);
            round.bleed(BodyPart.LEFT_ARM, 4);
            ItemStack tourniquet = stack(MedicalKind.TOURNIQUET);
            expect(MedicalTreatments.apply(round.player, tourniquet, MedicalKind.TOURNIQUET, BodyPart.CHEST),
                    MedicalCheck.LIMB_ONLY, "not on the chest");
            check(!tourniquet.isEmpty(), "the refusal spent nothing");
            expect(MedicalTreatments.apply(round.player, tourniquet, MedicalKind.TOURNIQUET, null), MedicalCheck.OK,
                    "on the arm");
            check(round.condition.bleedingTier(BodyPart.LEFT_ARM) == 0 && round.condition.bleedingTier(BodyPart.CHEST) == 4,
                    "the arm stopped, the chest bleeds on");
            check(round.body.health(BodyPart.LEFT_ARM) == 50, "the arm took 10: " + round.body.health(BodyPart.LEFT_ARM));
            check(Math.abs(round.mood.getMood() - 0.4F) < 1.0E-4F, "the mood fell 0.10: " + round.mood.getMood());
            check(tourniquet.isEmpty(), "used up");

            BodyConditions.fracture(round.player, BodyPart.RIGHT_ARM);
            ItemStack splint = stack(MedicalKind.SPLINT);
            expect(MedicalTreatments.apply(round.player, splint, MedicalKind.SPLINT, BodyPart.LEFT_ARM),
                    MedicalCheck.NOTHING_TO_TREAT, "no fracture there");
            expect(MedicalTreatments.apply(round.player, splint, MedicalKind.SPLINT, null), MedicalCheck.OK, "splint");
            check(!round.condition.isFractured(BodyPart.RIGHT_ARM) && splint.isEmpty(), "the arm is set");

            // A destroyed limb keeps its fracture, and a splint sets it; the limb stays destroyed (owner 2026-12-05).
            // 损毁的肢体保留骨折，夹板可以接好它；肢体仍然损毁（所有者 2026-12-05）。
            BodyConditions.fracture(round.player, BodyPart.LEFT_LEG);
            round.body.setHealth(BodyPart.LEFT_LEG, 0);
            check(round.condition.isFractured(BodyPart.LEFT_LEG), "the destroyed leg is still fractured");
            ItemStack destroyedSplint = stack(MedicalKind.SPLINT);
            expect(MedicalTreatments.apply(round.player, destroyedSplint, MedicalKind.SPLINT, BodyPart.LEFT_LEG),
                    MedicalCheck.OK, "splint on the destroyed leg");
            check(!round.condition.isFractured(BodyPart.LEFT_LEG) && destroyedSplint.isEmpty()
                    && round.body.health(BodyPart.LEFT_LEG) == 0, "the destroyed leg is set and stays destroyed");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The feet (2026-12-01) are limbs to the medical items: the splint's order is legs, feet, arms; the tourniquet, the
     * splint and the surgery kits take a foot; a medkit heals the feet with the abdomen and limbs; the injector brings a
     * destroyed foot to 10.
     * 双脚（2026-12-01）对医疗物品而言是肢体：夹板的顺序为腿、脚、手臂；止血带、夹板与手术包可用于脚；急救包与腹部、肢体一起治疗脚；
     * 再生强效剂把损毁的脚恢复到 10。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theFeetAreTreatedLikeLimbs(TestContext context) {
        MedicalBodyState healthy = MedicalBodyState.healthy();
        check(MedicalRules.pickTarget(MedicalKind.SPLINT, healthy.withFractured(BodyPart.RIGHT_FOOT, true)
                .withFractured(BodyPart.LEFT_ARM, true)) == BodyPart.RIGHT_FOOT, "feet before arms");
        check(MedicalRules.pickTarget(MedicalKind.SPLINT, healthy.withFractured(BodyPart.LEFT_FOOT, true)
                .withFractured(BodyPart.RIGHT_LEG, true)) == BodyPart.RIGHT_LEG, "legs before feet");
        expect(MedicalRules.check(MedicalKind.SPLINT, healthy.withFractured(BodyPart.LEFT_FOOT, true),
                BodyPart.LEFT_FOOT, 1), MedicalCheck.OK, "a splint on a foot");
        expect(MedicalRules.check(MedicalKind.TOURNIQUET, healthy, BodyPart.LEFT_FOOT, 1),
                MedicalCheck.NOTHING_TO_TREAT, "a foot is a limb to the tourniquet");
        MedicalBodyState feet = healthy.withHealth(BodyPart.RIGHT_FOOT, 0).withHealth(BodyPart.LEFT_FOOT, 0);
        check(MedicalRules.pickTarget(MedicalKind.FIELD_SURGERY_KIT, feet) == BodyPart.LEFT_FOOT,
                "surgery finds a destroyed foot, left first");
        check(MedicalRules.pickTarget(MedicalKind.PRO_SURGERY_KIT, feet.withHealth(BodyPart.RIGHT_LEG, 0))
                == BodyPart.RIGHT_LEG, "surgery takes a leg before a foot");
        List<BodyPart> order = MedicalRules.healOrder(healthy, null);
        check(order.size() == BodyPart.values().length && order.indexOf(BodyPart.LEFT_FOOT) > order.indexOf(BodyPart.CHEST)
                && order.indexOf(BodyPart.RIGHT_FOOT) == order.size() - 1, "the feet heal with the second group: " + order);
        check(MedicalRules.fieldSurgeryMax(BodyPart.LEFT_FOOT.maxHealth()) == 16, "a foot's 20 becomes 16");

        Round round = new Round(context, "feet");
        try {
            round.begin(true);
            BodyConditions.fracture(round.player, BodyPart.LEFT_FOOT);
            ItemStack splint = stack(MedicalKind.SPLINT);
            expect(MedicalTreatments.apply(round.player, splint, MedicalKind.SPLINT, null), MedicalCheck.OK,
                    "the splint picks the foot");
            check(!round.condition.isFractured(BodyPart.LEFT_FOOT) && splint.isEmpty(), "the foot is set");

            round.bleed(BodyPart.RIGHT_FOOT, 3);
            expect(MedicalTreatments.apply(round.player, stack(MedicalKind.TOURNIQUET), MedicalKind.TOURNIQUET,
                    BodyPart.RIGHT_FOOT), MedicalCheck.OK, "a tourniquet on the foot");
            check(round.condition.bleedingTier(BodyPart.RIGHT_FOOT) == 0
                    && round.body.health(BodyPart.RIGHT_FOOT) == 20 - MedicalRules.TOURNIQUET_LIMB_DAMAGE,
                    "the foot stopped and took 10: " + round.body.health(BodyPart.RIGHT_FOOT));

            round.body.setHealth(BodyPart.LEFT_FOOT, 0);
            expect(MedicalTreatments.apply(round.player, stack(MedicalKind.FIELD_SURGERY_KIT),
                    MedicalKind.FIELD_SURGERY_KIT, null), MedicalCheck.OK, "field surgery on the foot");
            check(round.body.health(BodyPart.LEFT_FOOT) == 1 && round.body.maxHealth(BodyPart.LEFT_FOOT) == 16,
                    "1 HP, max 20 → 16");

            round.body.setHealth(BodyPart.RIGHT_FOOT, 0);
            expect(MedicalTreatments.apply(round.player, stack(MedicalKind.REGEN_INJECTOR), MedicalKind.REGEN_INJECTOR,
                    null), MedicalCheck.OK, "injector");
            check(round.body.health(BodyPart.RIGHT_FOOT) == MedicalRules.REGEN_INJECTOR_RESTORED_HEALTH
                    && round.body.maxHealth(BodyPart.LEFT_FOOT) == 20, "the destroyed foot at 10, the foot's max back");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** Sedation takes the longer of what is left and the dose; the tranquilizer lifts the mood. / 镇静取较长者。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void sedativesKeepTheLongerSedation(TestContext context) {
        Round round = new Round(context, "sedation");
        try {
            round.begin(true);
            round.mood.setMood(0.5F);
            round.player.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.sedation(), 100));
            ItemStack concentrated = stack(MedicalKind.CONCENTRATED_SEDATIVE);
            expect(MedicalTreatments.apply(round.player, concentrated, MedicalKind.CONCENTRATED_SEDATIVE, null),
                    MedicalCheck.OK, "concentrated");
            check(sedation(round.player) == 1800, "90 s: " + sedation(round.player));
            check(MedicalTreatments.usesLeft(concentrated, MedicalKind.CONCENTRATED_SEDATIVE) == 3, "one of four used");
            expect(MedicalTreatments.apply(round.player, stack(MedicalKind.TRANQUILIZER), MedicalKind.TRANQUILIZER,
                    BodyPart.HEAD), MedicalCheck.OK, "tranquilizer");
            check(sedation(round.player) == 2400, "120 s: " + sedation(round.player));
            check(Math.abs(round.mood.getMood() - 0.7F) < 1.0E-4F, "mood +0.20: " + round.mood.getMood());
            expect(MedicalTreatments.apply(round.player, concentrated, MedicalKind.CONCENTRATED_SEDATIVE, null),
                    MedicalCheck.NOTHING_TO_TREAT, "120 s left is longer than 90 s");
            check(sedation(round.player) == 2400
                    && MedicalTreatments.usesLeft(concentrated, MedicalKind.CONCENTRATED_SEDATIVE) == 3, "unchanged");
            round.player.removeStatusEffect(BodyConditionEffects.sedation());
            round.player.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.sedation(), 3000));
            expect(MedicalTreatments.apply(round.player, stack(MedicalKind.TRANQUILIZER), MedicalKind.TRANQUILIZER,
                    null), MedicalCheck.OK, "tranquilizer on a longer sedation");
            check(sedation(round.player) == 3000, "the longer one is kept: " + sedation(round.player));

            // Last Stand's infinite last_stand already sedates: the concentrated sedative would add nothing.
            // 背水一战的无限 last_stand 已带来镇静：浓缩镇静药品不会增加任何东西。
            round.player.removeStatusEffect(BodyConditionEffects.sedation());
            round.player.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.lastStand(),
                    StatusEffectInstance.INFINITE, 0, false, false, true));
            check(MedicalBodyState.of(round.player).sedationTicks() == Integer.MAX_VALUE, "last_stand counts as sedation");
            ItemStack underLastStand = stack(MedicalKind.CONCENTRATED_SEDATIVE);
            expect(MedicalTreatments.apply(round.player, underLastStand, MedicalKind.CONCENTRATED_SEDATIVE, null),
                    MedicalCheck.NOTHING_TO_TREAT, "concentrated under last_stand");
            check(sedation(round.player) == 0
                    && MedicalTreatments.usesLeft(underLastStand, MedicalKind.CONCENTRATED_SEDATIVE) == 4,
                    "nothing added, nothing spent");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The experimental hemostatic, the stimulant (Vigor I, shown) and R-03 (vanilla Resistance II, shown), restarted by
     * a new dose; a stronger Resistance from elsewhere is kept. / 试验性止血剂、耐力增强剂（活力 I，显示）与 R-03（原版抗性提升 II，
     * 显示），再次使用会重新开始；其他来源更强的抗性提升保留。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void injectionsActOnTheWholeBody(TestContext context) {
        Round round = new Round(context, "injections");
        try {
            round.begin(true);
            round.mood.setMood(0.8F);
            round.bleed(BodyPart.HEAD, 4);
            round.bleed(BodyPart.LEFT_LEG, 1);
            expect(MedicalTreatments.apply(round.player, stack(MedicalKind.EXPERIMENTAL_HEMOSTATIC),
                    MedicalKind.EXPERIMENTAL_HEMOSTATIC, BodyPart.CHEST), MedicalCheck.OK, "experimental");
            check(round.condition.bleedingTier() == 0, "every bleeding stopped");
            check(Math.abs(round.mood.getMood() - 0.3F) < 1.0E-4F, "mood −0.50: " + round.mood.getMood());
            expect(MedicalTreatments.apply(round.player, stack(MedicalKind.EXPERIMENTAL_HEMOSTATIC),
                    MedicalKind.EXPERIMENTAL_HEMOSTATIC, null), MedicalCheck.NOTHING_TO_TREAT, "nothing bleeds");

            round.player.addStatusEffect(new StatusEffectInstance(MedicalEffects.vigor(), 100));
            expect(MedicalTreatments.apply(round.player, stack(MedicalKind.STIMULANT), MedicalKind.STIMULANT, null),
                    MedicalCheck.OK, "stimulant");
            check(duration(round.player, MedicalEffects.vigor()) == 1200 && amplifier(round.player,
                    MedicalEffects.vigor()) == 0, "Vigor I, restarted at 60 s");
            check(shown(round.player, MedicalEffects.vigor()), "vigor: icon, no particles");

            round.player.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 300, 1));
            expect(MedicalTreatments.apply(round.player, stack(MedicalKind.R03_SERUM), MedicalKind.R03_SERUM, null),
                    MedicalCheck.OK, "r03");
            check(duration(round.player, StatusEffects.RESISTANCE) == 1200
                    && amplifier(round.player, StatusEffects.RESISTANCE) == 1, "vanilla Resistance II, 60 s");
            check(shown(round.player, StatusEffects.RESISTANCE), "Resistance: icon, no particles");
            round.player.removeStatusEffect(StatusEffects.RESISTANCE);
            round.player.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 100, 3));
            expect(MedicalTreatments.apply(round.player, stack(MedicalKind.R03_SERUM), MedicalKind.R03_SERUM, null),
                    MedicalCheck.OK, "r03 under a stronger Resistance");
            check(amplifier(round.player, StatusEffects.RESISTANCE) == 3
                    && duration(round.player, StatusEffects.RESISTANCE) == 100, "the stronger Resistance IV is kept");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The regenerative injector (vanilla Regeneration III and the hidden fatigue) and the two surgery kits.
     * 再生强效剂（原版生命恢复 III 与隐藏的再生疲劳）与两种手术包。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void regenerationAndSurgeryRestoreDestroyedParts(TestContext context) {
        Round round = new Round(context, "regen");
        try {
            round.begin(true);
            round.body.setMaxHealth(BodyPart.ABDOMEN, 50);
            round.body.setHealth(BodyPart.LEFT_ARM, 0);
            round.body.setHealth(BodyPart.RIGHT_LEG, 0);
            round.body.setHealth(BodyPart.CHEST, 60);
            expect(MedicalTreatments.apply(round.player, stack(MedicalKind.REGEN_INJECTOR), MedicalKind.REGEN_INJECTOR,
                    null), MedicalCheck.OK, "injector");
            check(round.body.maxHealth(BodyPart.ABDOMEN) == 70 && round.body.health(BodyPart.ABDOMEN) == 50,
                    "the max is back, the health is not raised");
            check(round.body.health(BodyPart.LEFT_ARM) == 10 && round.body.health(BodyPart.RIGHT_LEG) == 10,
                    "destroyed limbs at 10");
            check(duration(round.player, StatusEffects.REGENERATION) == 300
                    && amplifier(round.player, StatusEffects.REGENERATION) == 2, "vanilla Regeneration III for 15 s");
            check(shown(round.player, StatusEffects.REGENERATION), "Regeneration: icon, no particles");
            check(duration(round.player, MedicalEffects.regenFatigue()) == 300
                    && amplifier(round.player, MedicalEffects.regenFatigue()) == 0, "regeneration fatigue for 15 s");
            check(hidden(round.player, MedicalEffects.regenFatigue()), "regeneration fatigue: no icon, no particles");
            round.player.removeStatusEffect(StatusEffects.REGENERATION);

            round.body.setHealth(BodyPart.LEFT_LEG, 0);
            ItemStack field = stack(MedicalKind.FIELD_SURGERY_KIT);
            expect(MedicalTreatments.apply(round.player, field, MedicalKind.FIELD_SURGERY_KIT, BodyPart.HEAD),
                    MedicalCheck.ABDOMEN_OR_LIMB_ONLY, "no surgery on the head");
            expect(MedicalTreatments.apply(round.player, field, MedicalKind.FIELD_SURGERY_KIT, BodyPart.LEFT_LEG),
                    MedicalCheck.OK, "field surgery");
            check(round.body.health(BodyPart.LEFT_LEG) == 1 && round.body.maxHealth(BodyPart.LEFT_LEG) == 52,
                    "1 HP, max 65 → 52");
            round.body.setHealth(BodyPart.LEFT_LEG, 0);
            expect(MedicalTreatments.apply(round.player, stack(MedicalKind.FIELD_SURGERY_KIT),
                    MedicalKind.FIELD_SURGERY_KIT, null), MedicalCheck.OK, "field surgery again");
            check(round.body.maxHealth(BodyPart.LEFT_LEG) == 42, "max 52 → 42: " + round.body.maxHealth(BodyPart.LEFT_LEG));

            round.body.setHealth(BodyPart.ABDOMEN, 0);
            ItemStack pro = stack(MedicalKind.PRO_SURGERY_KIT);
            expect(MedicalTreatments.apply(round.player, pro, MedicalKind.PRO_SURGERY_KIT, null), MedicalCheck.OK, "pro");
            check(round.body.health(BodyPart.ABDOMEN) == 15 && MedicalTreatments.usesLeft(pro,
                    MedicalKind.PRO_SURGERY_KIT) == 3, "the abdomen at 15, one of four uses");
            round.body.setMaxHealth(BodyPart.RIGHT_ARM, 10);
            round.body.setHealth(BodyPart.RIGHT_ARM, 0);
            expect(MedicalTreatments.apply(round.player, pro, MedicalKind.PRO_SURGERY_KIT, BodyPart.RIGHT_ARM),
                    MedicalCheck.OK, "pro on a lowered arm");
            check(round.body.health(BodyPart.RIGHT_ARM) == 10, "capped by the max");
            expect(MedicalTreatments.apply(round.player, pro, MedicalKind.PRO_SURGERY_KIT, BodyPart.RIGHT_ARM),
                    MedicalCheck.NOT_DESTROYED, "not destroyed any more");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** A medkit on a player, second by second. / 急救包作用于玩家，一秒一步。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aMedkitFinishesAPartBeforeTheNextAndThenHeals(TestContext context) {
        Round round = new Round(context, "medkit");
        try {
            round.begin(true);
            round.bleed(BodyPart.CHEST, 4);
            round.bleed(BodyPart.LEFT_LEG, 4);
            round.body.setHealth(BodyPart.HEAD, 20);
            ItemStack afak = stack(MedicalKind.AFAK);
            check(MedicalTreatments.medkitTick(round.player, afak, MedicalKind.AFAK, null), "step 1 goes on");
            check(round.condition.bleedingTier(BodyPart.CHEST) == 3 && round.condition.bleedingTier(BodyPart.LEFT_LEG) == 4,
                    "the chest first (tie in part order)");
            check(MedicalTreatments.usesLeft(afak, MedicalKind.AFAK) == 340, "60 for tier 4");
            check(MedicalTreatments.medkitTick(round.player, afak, MedicalKind.AFAK, null), "step 2 goes on");
            check(round.condition.bleedingTier(BodyPart.CHEST) == 2 && round.condition.bleedingTier(BodyPart.LEFT_LEG) == 4,
                    "the chest is finished before the worse leg");
            check(MedicalTreatments.usesLeft(afak, MedicalKind.AFAK) == 290, "50 for tier 3");
            for (int step = 0; step < 6; step++) {
                MedicalTreatments.medkitTick(round.player, afak, MedicalKind.AFAK, null);
            }
            check(round.condition.bleedingTier() == 0, "both stopped: " + round.condition.bleedingTier());
            check(MedicalTreatments.usesLeft(afak, MedicalKind.AFAK) == 290 - 30 - 20 - 60 - 50 - 30 - 20,
                    "the bleeding steps cost: " + MedicalTreatments.usesLeft(afak, MedicalKind.AFAK));
            check(!MedicalTreatments.medkitTick(round.player, afak, MedicalKind.AFAK, null),
                    "the last step: nothing left after it");
            check(round.body.health(BodyPart.HEAD) == 35, "the head healed 15");
            check(MedicalTreatments.usesLeft(afak, MedicalKind.AFAK) == 65, "one use per HP");

            ItemStack pro = stack(MedicalKind.PRO_MEDKIT);
            BodyConditions.fracture(round.player, BodyPart.LEFT_LEG);
            check(!MedicalTreatments.medkitTick(round.player, pro, MedicalKind.PRO_MEDKIT, null), "one step, done");
            check(!round.condition.isFractured(BodyPart.LEFT_LEG)
                    && MedicalTreatments.usesLeft(pro, MedicalKind.PRO_MEDKIT) == 560, "the fracture for 40");
            check(!MedicalTreatments.medkitTick(round.player, pro, MedicalKind.PRO_MEDKIT, null), "healthy: refused");
            check(MedicalTreatments.usesLeft(pro, MedicalKind.PRO_MEDKIT) == 560, "a refused tick spends nothing");

            // Unaffordable: 25 uses, a moderate bleeding (30) and 10 HP missing. / 付不起：剩 25 次。
            ItemStack low = stack(MedicalKind.AFAK);
            low.setDamage(400 - 25);
            round.bleed(BodyPart.CHEST, 2);
            round.body.setHealth(BodyPart.HEAD, 25);
            check(!MedicalTreatments.medkitTick(round.player, low, MedicalKind.AFAK, null),
                    "it heals, then nothing it can pay for");
            check(round.body.health(BodyPart.HEAD) == 35 && round.condition.bleedingTier(BodyPart.CHEST) == 2
                    && MedicalTreatments.usesLeft(low, MedicalKind.AFAK) == 15, "the bleeding was skipped");
            round.body.setHealth(BodyPart.HEAD, 20);
            check(!MedicalTreatments.medkitTick(round.player, low, MedicalKind.AFAK, null), "the last 15 uses");
            check(low.isEmpty() && round.body.health(BodyPart.HEAD) == 35, "spent to the last point and removed");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** Health mode off and outside a round, every item refuses and spends nothing. / 血量模式关闭或对局外拒绝。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void everyItemRefusesWithHealthModeOff(TestContext context) {
        Round round = new Round(context, "off");
        try {
            round.begin(false);
            for (MedicalKind kind : MedicalKind.values()) {
                ItemStack stack = stack(kind);
                MedicalCheck answer = kind.continuous()
                        ? MedicalTreatments.medkitTick(round.player, stack, kind, null) ? MedicalCheck.OK
                        : MedicalCheck.HEALTH_MODE_OFF
                        : MedicalTreatments.apply(round.player, stack, kind, null);
                expect(answer, MedicalCheck.HEALTH_MODE_OFF, kind + " with health mode off");
                check(MedicalTreatments.usesLeft(stack, kind) == kind.uses(), kind + " spent nothing");
            }
            check(!round.player.hasStatusEffect(MedicalEffects.vigor())
                    && !round.player.hasStatusEffect(StatusEffects.RESISTANCE)
                    && !round.player.hasStatusEffect(StatusEffects.REGENERATION)
                    && !round.player.hasStatusEffect(MedicalEffects.regenFatigue()), "no effect given");
            check(MedicalBodyState.of(round.player).equals(MedicalBodyState.healthy().withAccess(false, true)),
                    "the snapshot: " + MedicalBodyState.of(round.player));
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** The snapshot reads the pool, the conditions and the sedation. / 快照读取血量池、伤病与镇静。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSnapshotReadsThePlayer(TestContext context) {
        Round round = new Round(context, "snapshot");
        try {
            round.begin(true);
            round.body.setMaxHealth(BodyPart.LEFT_LEG, 40);
            round.body.setHealth(BodyPart.HEAD, 12);
            round.bleed(BodyPart.CHEST, 3);
            BodyConditions.fracture(round.player, BodyPart.RIGHT_ARM);
            round.player.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.sedation(), 500));
            MedicalBodyState expected = MedicalBodyState.healthy().withMax(BodyPart.LEFT_LEG, 40)
                    .withHealth(BodyPart.LEFT_LEG, 40).withHealth(BodyPart.HEAD, 12).withBleeding(BodyPart.CHEST, 3)
                    .withFractured(BodyPart.RIGHT_ARM, true).withSedationTicks(500);
            MedicalBodyState state = MedicalBodyState.of(round.player);
            check(state.equals(expected), "expected " + expected + " but was " + state);
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- effects / 效果 ----

    /**
     * Vanilla Resistance from any source scales a hit on every part by vanilla's factor (I ×0.8, II ×0.6, V void); a
     * source vanilla's Resistance lets through and a condition's damage are not reduced.
     * 任何来源的原版抗性提升按原版系数在每个部位上缩放受击（I ×0.8、II ×0.6、V 无效）；原版抗性放过的来源与伤病伤害不减免。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void resistanceScalesEveryHitButNotConditions(TestContext context) {
        check(MedicalRules.resistanceFactor(0) == 0.8F && MedicalRules.resistanceFactor(1) == 0.6F
                && MedicalRules.resistanceFactor(3) == 0.2F && MedicalRules.resistanceFactor(4) == 0.0F
                && MedicalRules.resistanceFactor(255) == 0.0F && MedicalRules.resistanceFactor(-1) == 1.0F,
                "vanilla's factor, max(0, 1 − 0.2 × (amplifier + 1))");
        Round round = new Round(context, "resistance");
        try {
            round.begin(true);
            check(hitChest(round) == AttackOutcome.WOUNDED && round.body.health(BodyPart.CHEST) == 45,
                    "40 without Resistance");
            round.body.restoreAll();
            // A source that is not a medical item: the command's way. / 不是医疗物品的来源：与指令相同的方式。
            round.player.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 200, 0));
            check(hitChest(round) == AttackOutcome.WOUNDED && round.body.health(BodyPart.CHEST) == 53,
                    "32 with Resistance I: " + round.body.health(BodyPart.CHEST));
            round.body.restoreAll();
            round.player.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 200, 1));
            check(hitChest(round) == AttackOutcome.WOUNDED && round.body.health(BodyPart.CHEST) == 61,
                    "24 with Resistance II: " + round.body.health(BodyPart.CHEST));
            float[] amounts = new float[BodyPart.values().length];
            amounts[BodyPart.HEAD.ordinal()] = 2.0F;
            amounts[BodyPart.LEFT_LEG.ordinal()] = 3.0F;
            AttackOutcome each = BodyDamageService.damageEachPartThroughArmor(round.player, amounts,
                    round.world.getDamageSources().generic(), round.other, GameConstants.DeathReasons.KNIFE, () -> {
                    });
            check(each == AttackOutcome.WOUNDED && round.body.health(BodyPart.HEAD) == 23
                    && round.body.health(BodyPart.LEFT_LEG) == 47, "every part ×0.6: "
                    + round.body.health(BodyPart.HEAD) + " / " + round.body.health(BodyPart.LEFT_LEG));
            BodyConditions.strain(round.player, BodyPart.LEFT_ARM, 20);
            check(round.body.health(BodyPart.LEFT_ARM) == 40, "a strain is not reduced");

            DamageSources sources = round.world.getDamageSources();
            BodyHit generic = BodyHit.of(round.player, sources.generic(), null, GameConstants.DeathReasons.VANILLA_DEATH)
                    .on(EnumSet.of(BodyPart.CHEST), 2.0F).withoutWeapon().build();
            BodyHit kill = BodyHit.of(round.player, sources.genericKill(), null, GameConstants.DeathReasons.VANILLA_DEATH)
                    .on(EnumSet.of(BodyPart.CHEST), 2.0F).withoutWeapon().build();
            check(MedicalEffects.answerResistanceHit(generic).factor(BodyPart.ABDOMEN.ordinal()) == 0.6F
                    && MedicalEffects.answerResistanceHit(kill).factor(BodyPart.ABDOMEN.ordinal()) == 1.0F,
                    "BYPASSES_RESISTANCE (/kill) is not reduced");
            BodyHit starve = BodyHit.of(round.player, sources.starve(), null, GameConstants.DeathReasons.VANILLA_DEATH)
                    .on(EnumSet.of(BodyPart.CHEST), 2.0F).withoutWeapon().build();
            check(MedicalEffects.answerResistanceHit(starve).kind() == ProtectionAnswer.Kind.PASS,
                    "BYPASSES_EFFECTS (starvation) is not reduced, as vanilla returns before any effect");

            // A small hit spread over the whole body is scaled as a whole, not rounded up to a point per part.
            // 分摊到全身的小额受击整体缩放，而不是每个部位各进位到 1 点。
            int[][] spreadLoss = {{-1, 10}, {0, 8}, {1, 6}, {3, 2}};
            for (int[] row : spreadLoss) {
                round.body.restoreAll();
                round.player.removeStatusEffect(StatusEffects.RESISTANCE);
                if (row[0] >= 0) {
                    round.player.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 200, row[0]));
                }
                BodyHit spread = BodyHit.of(round.player, sources.generic(), null,
                        GameConstants.DeathReasons.VANILLA_DEATH).on(EnumSet.allOf(BodyPart.class), 1.0F)
                        .withoutWeapon().build();
                AttackOutcome outcome = BodyDamageService.land(spread);
                int lost = round.body.totalMaxHealth() - round.body.totalHealth();
                check(outcome == AttackOutcome.WOUNDED && lost == row[1], "a 1.0 hit on the whole body at amplifier "
                        + row[0] + " takes " + row[1] + ": " + lost);
            }

            round.body.restoreAll();
            round.player.removeStatusEffect(StatusEffects.RESISTANCE);
            round.player.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 200, 4));
            check(hitChest(round) == AttackOutcome.VOIDED && round.body.health(BodyPart.CHEST) == 85,
                    "Resistance V: the hit is void");
            // Void at the immunity stage: a shield after it is never asked and spends no layer; at II it is.
            // 在免疫阶段即无效：其后的护盾不会被询问、也不消耗任何一层；抗性提升 II 时则会询问。
            int[] asked = {0};
            ProtectionRule shield = hit -> {
                asked[0]++;
                return ProtectionAnswer.absorbed();
            };
            BodyHit knife = BodyHit.of(round.player, sources.generic(), round.other, GameConstants.DeathReasons.KNIFE)
                    .on(EnumSet.of(BodyPart.CHEST), 4.0F).build();
            check(knife.offeredToShields(), "a knife hit is offered to the shields");
            ProtectionDecision immune = ProtectionDispatch.decide(List.of(MedicalEffects::answerResistanceHit),
                    List.of(shield), knife);
            check(MedicalEffects.answerResistanceHit(knife).kind() == ProtectionAnswer.Kind.VOIDED
                    && immune.verdict() == ProtectionDecision.Verdict.VOIDED && !immune.shieldsAsked() && asked[0] == 0
                    && immune.layersSpent() == 0, "Resistance V voids before the shields: " + immune);
            round.player.removeStatusEffect(StatusEffects.RESISTANCE);
            round.player.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 200, 1));
            ProtectionDecision scaled = ProtectionDispatch.decide(List.of(MedicalEffects::answerResistanceHit),
                    List.of(shield), knife);
            check(scaled.verdict() == ProtectionDecision.Verdict.ABSORBED && asked[0] == 1,
                    "Resistance II only scales: the shield is still asked");
            round.player.removeStatusEffect(StatusEffects.RESISTANCE);
            check(MedicalEffects.answerResistanceHit(generic).factor(BodyPart.CHEST.ordinal()) == 1.0F, "no Resistance: passes");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Vanilla Regeneration from any source heals the pool at vanilla's pulses (III: every 12 ticks of the remaining
     * duration, the first at once), +10 on every part, a destroyed part included, never above the part's max; nothing
     * with health mode off.
     * 任何来源的原版生命恢复在原版的脉冲时治疗血量池（III：剩余时长每 12 刻一次，第一次立即发生），每个部位 +10，损毁部位也包括在内，
     * 不超过该部位的上限；血量模式关闭时什么都不做。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void regenerationHealsThePoolOnVanillaTiming(TestContext context) {
        var regeneration = StatusEffects.REGENERATION.value();
        check(regeneration.canApplyUpdateEffect(300, 2) && regeneration.canApplyUpdateEffect(288, 2)
                && !regeneration.canApplyUpdateEffect(299, 2) && !regeneration.canApplyUpdateEffect(294, 2)
                && regeneration.canApplyUpdateEffect(50, 0) && !regeneration.canApplyUpdateEffect(49, 0)
                && regeneration.canApplyUpdateEffect(7, 6), "vanilla 1.21.1: 50 >> amplifier, every tick at 0");
        Round round = new Round(context, "regeneration");
        try {
            round.begin(true);
            round.body.setMaxHealth(BodyPart.ABDOMEN, 50);
            round.body.setHealth(BodyPart.ABDOMEN, 45);
            round.body.setHealth(BodyPart.LEFT_ARM, 0);
            round.body.setHealth(BodyPart.CHEST, 60);
            round.body.setHealth(BodyPart.HEAD, 30);
            round.body.setHealth(BodyPart.RIGHT_LEG, 1);
            // Not a medical item: the command's way. / 不是医疗物品：与指令相同的方式。
            round.player.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 300, 2));
            StatusEffectInstance instance = round.player.getStatusEffect(StatusEffects.REGENERATION);
            check(instance != null, "Regeneration III on");
            instance.update(round.player, () -> {
            });
            check(round.body.health(BodyPart.LEFT_ARM) == 10 && round.body.health(BodyPart.CHEST) == 70
                    && round.body.health(BodyPart.HEAD) == 35 && round.body.health(BodyPart.ABDOMEN) == 50
                    && round.body.health(BodyPart.RIGHT_LEG) == 11 && round.body.health(BodyPart.LEFT_LEG) == 65,
                    "the first pulse at 300: +10 on every part, destroyed included, to the max");
            for (int tick = 0; tick < 11; tick++) {
                instance.update(round.player, () -> {
                });
            }
            check(round.body.health(BodyPart.LEFT_ARM) == 10 && instance.getDuration() == 288,
                    "nothing in between: " + round.body.health(BodyPart.LEFT_ARM) + " at " + instance.getDuration());
            instance.update(round.player, () -> {
            });
            check(round.body.health(BodyPart.LEFT_ARM) == 20 && round.body.health(BodyPart.CHEST) == 80,
                    "the next pulse 12 ticks later");

            int[] points = new int[BodyPart.values().length];
            points[BodyPart.LEFT_ARM.ordinal()] = 100;
            points[BodyPart.ABDOMEN.ordinal()] = 5;
            points[BodyPart.HEAD.ordinal()] = -3;
            int added = round.body.healEach(points);
            check(added == 40 && round.body.health(BodyPart.LEFT_ARM) == 60 && round.body.health(BodyPart.ABDOMEN) == 50
                    && round.body.health(BodyPart.HEAD) == 35, "healEach: each part to its max, the sum returned: "
                    + added);

            round.mode.setEnabled(false);
            round.body.setHealth(BodyPart.LEFT_ARM, 0);
            regeneration.applyUpdateEffect(round.player, 2);
            check(round.body.health(BodyPart.LEFT_ARM) == 0, "health mode off: the pool is not healed");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Max stamina: vigor +0.5 per level, regeneration fatigue −0.5, summed; regeneration: vigor ×(1 + 0.5 per level),
     * fatigue ×0.5, multiplied. / 体力上限：活力每级 +0.5，再生疲劳 −0.5，相加；体力恢复：活力 ×(1 + 每级 0.5)，再生疲劳 ×0.5，相乘。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void vigorAndRegenerationFatigueChangeStamina(TestContext context) {
        Round round = new Round(context, "stamina");
        try {
            round.begin(true);
            ServerPlayerEntity player = round.player;
            PlayerStaminaComponent stamina = PlayerStaminaComponent.KEY.get(player);
            player.addStatusEffect(new StatusEffectInstance(MedicalEffects.vigor(), 200));
            stamina.reset();
            MedicalStamina.tick(player);
            check(stamina.isInfiniteStamina() && modifier(player) == 0.0, "infinite stamina: no modifier");
            stamina.setMaxSprintTime(100);
            MedicalStamina.tick(player);
            check(MedicalStamina.vigorLevel(player) == 1 && modifier(player) == 0.5, "Vigor I +0.5: " + modifier(player));
            player.addStatusEffect(new StatusEffectInstance(MedicalEffects.regenFatigue(), 200));
            MedicalStamina.tick(player);
            check(modifier(player) == 0.0, "Vigor I and the fatigue add up to nothing: " + modifier(player));
            player.removeStatusEffect(MedicalEffects.vigor());
            player.addStatusEffect(new StatusEffectInstance(MedicalEffects.vigor(), 200, 1));
            MedicalStamina.tick(player);
            check(MedicalStamina.vigorLevel(player) == 2 && modifier(player) == 0.5,
                    "Vigor II +1.0 with the fatigue: " + modifier(player));
            player.removeStatusEffect(MedicalEffects.regenFatigue());
            MedicalStamina.tick(player);
            check(modifier(player) == 1.0, "Vigor II +1.0: " + modifier(player));

            stamina.setSprintingTicks(12F);
            MedicalStamina.scaleRegeneration(player, 10F);
            check(stamina.getSprintingTicks() == 14F, "Vigor II: +2 becomes +4: " + stamina.getSprintingTicks());
            player.removeStatusEffect(MedicalEffects.vigor());
            player.addStatusEffect(new StatusEffectInstance(MedicalEffects.regenFatigue(), 200));
            MedicalStamina.tick(player);
            check(MedicalStamina.vigorLevel(player) == 0 && modifier(player) == -0.5, "fatigue −0.5: " + modifier(player));
            stamina.setSprintingTicks(12F);
            MedicalStamina.scaleRegeneration(player, 10F);
            check(stamina.getSprintingTicks() == 11F, "fatigue: +2 becomes +1: " + stamina.getSprintingTicks());
            player.removeStatusEffect(MedicalEffects.regenFatigue());
            MedicalStamina.tick(player);
            check(modifier(player) == 0.0, "none: removed");
            stamina.reset();

            check(MedicalRules.maxStaminaModifier(1, false) == 0.5 && MedicalRules.maxStaminaModifier(3, false) == 1.5
                    && MedicalRules.maxStaminaModifier(0, true) == -0.5 && MedicalRules.maxStaminaModifier(1, true) == 0.0
                    && MedicalRules.maxStaminaModifier(0, false) == 0.0, "max: vigor levels and the fatigue add");
            check(MedicalRules.staminaRegenMultiplier(1, false) == 1.5
                    && MedicalRules.staminaRegenMultiplier(2, false) == 2.0
                    && MedicalRules.staminaRegenMultiplier(0, true) == 0.5
                    && MedicalRules.staminaRegenMultiplier(1, true) == 0.75
                    && MedicalRules.staminaRegenMultiplier(2, true) == 1.0
                    && MedicalRules.staminaRegenMultiplier(0, false) == 1.0, "regeneration factors multiply");
            check(MedicalRules.scaledStamina(10F, 12F, 100, 1.5) == 13F, "Vigor I: +2 becomes +3");
            check(MedicalRules.scaledStamina(10F, 12F, 100, 0.5) == 11F, "fatigue: +2 becomes +1");
            check(MedicalRules.scaledStamina(99F, 100F, 100, 1.5) == 100F, "never past the max");
            check(MedicalRules.scaledStamina(12F, 10F, 100, 1.5) == 10F, "a spending tick is left alone");
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- helpers / 辅助 ----

    /**
     * A vanilla stack carrying {@code kind}'s durability, as a medical item has it. / 带有 {@code kind} 耐久的原版物品堆，
     * 与医疗物品的耐久相同。
     */
    private static ItemStack stack(MedicalKind kind) {
        ItemStack stack = new ItemStack(Items.PAPER);
        stack.set(DataComponentTypes.MAX_STACK_SIZE, 1);
        stack.set(DataComponentTypes.MAX_DAMAGE, kind.uses());
        stack.set(DataComponentTypes.DAMAGE, 0);
        return stack;
    }

    private static int sedation(ServerPlayerEntity player) {
        return duration(player, BodyConditionEffects.sedation());
    }

    /** 40 on the chest by a knife. / 刀对胸部造成 40 点。 */
    private static AttackOutcome hitChest(Round round) {
        return BodyDamageService.damage(round.player, EnumSet.of(BodyPart.CHEST), 40, round.other,
                GameConstants.DeathReasons.KNIFE);
    }

    /**
     * Whether {@code effect} is on with its HUD icon and no particles. / {@code effect} 是否生效、显示 HUD 图标且无粒子。
     */
    private static boolean shown(ServerPlayerEntity player,
                                 net.minecraft.registry.entry.RegistryEntry<net.minecraft.entity.effect.StatusEffect> effect) {
        StatusEffectInstance instance = player.getStatusEffect(effect);
        return instance != null && instance.shouldShowIcon() && !instance.shouldShowParticles();
    }

    private static int amplifier(ServerPlayerEntity player,
                                 net.minecraft.registry.entry.RegistryEntry<net.minecraft.entity.effect.StatusEffect> effect) {
        StatusEffectInstance instance = player.getStatusEffect(effect);
        return instance == null ? -1 : instance.getAmplifier();
    }

    /**
     * Whether {@code effect} is on with no HUD icon and no particles (the hidden regeneration fatigue).
     * {@code effect} 是否生效且无 HUD 图标、无粒子（隐藏的再生疲劳）。
     */
    private static boolean hidden(ServerPlayerEntity player,
                                  net.minecraft.registry.entry.RegistryEntry<net.minecraft.entity.effect.StatusEffect> effect) {
        StatusEffectInstance instance = player.getStatusEffect(effect);
        return instance != null && !instance.shouldShowIcon() && !instance.shouldShowParticles();
    }

    private static int duration(ServerPlayerEntity player,
                                net.minecraft.registry.entry.RegistryEntry<net.minecraft.entity.effect.StatusEffect> effect) {
        StatusEffectInstance instance = player.getStatusEffect(effect);
        return instance == null ? 0 : instance.getDuration();
    }

    private static double modifier(ServerPlayerEntity player) {
        EntityAttributeModifier modifier = player.getAttributeInstance(WatheAttributes.MAX_SPRINT_TIME)
                .getModifier(MedicalStamina.MAX_STAMINA_MODIFIER_ID);
        if (modifier == null) {
            return 0.0;
        }
        check(modifier.operation() == EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, "multiplies the total");
        return modifier.value();
    }

    private static void expect(MedicalCheck actual, MedicalCheck expected, String what) {
        check(actual == expected, what + ": expected " + expected + " but was " + actual);
    }

    private static void expectStep(MedicalStep step, MedicalStep.Type type, BodyPart part, int cost, String what) {
        check(step.type() == type && step.part() == part && step.cost() == cost, what + ": " + step);
    }

    private static final class Round {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        final ServerPlayerEntity other;
        final ServerPlayerEntity player;
        final BodyHealthComponent body;
        final BodyConditionComponent condition;
        final PlayerMoodComponent mood;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;

        Round(TestContext context, String name) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            other = newPlayer(context, name + "_other");
            player = newPlayer(context, name + "_patient");
            Vec3d feet = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(1, 2, 1)));
            player.setPosition(feet);
            other.setPosition(feet.add(-2.0, 0.0, 0.0));
            body = BodyHealthComponent.KEY.get(player);
            condition = BodyConditionComponent.KEY.get(player);
            mood = PlayerMoodComponent.KEY.get(player);
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
        }

        void begin(boolean healthMode) {
            mode.setEnabled(healthMode);
            game.addRole(other, WatheRoles.KILLER);
            game.addRole(player, WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the faked round counts the patient as alive");
        }

        /**
         * Sets {@code part} bleeding at {@code tier} through the component's saved form (the API only lowers).
         * 通过组件的保存格式让 {@code part} 以 {@code tier} 出血（接口只能降低）。
         */
        void bleed(BodyPart part, int tier) {
            NbtCompound tag = new NbtCompound();
            condition.writeToNbt(tag, world.getRegistryManager());
            NbtCompound bleeding = tag.getCompound("Bleeding");
            NbtCompound entry = new NbtCompound();
            entry.putInt("Tier", tier);
            bleeding.put(part.id(), entry);
            tag.put("Bleeding", bleeding);
            condition.readFromNbt(tag, world.getRegistryManager());
        }

        void restore() {
            BodyConditionService.reset(player);
            body.restoreAll();
            player.clearStatusEffects();
            MedicalStamina.tick(player);
            player.getAbilities().creativeMode = false;
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity each : List.of(other, player)) {
                game.getRoles().remove(each.getUuid());
                game.getGameProfiles().remove(each.getUuid());
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(each.getUuid());
            }
            mode.setEnabled(modeBefore);
        }
    }

    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-medical-" + name).getBytes(StandardCharsets.UTF_8));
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
