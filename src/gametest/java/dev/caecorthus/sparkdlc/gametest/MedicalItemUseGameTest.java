package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionEffects;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.health.medical.InstantMedicalItem;
import dev.caecorthus.sparkdlc.health.medical.MedicalItem;
import dev.caecorthus.sparkdlc.health.medical.MedicalKind;
import dev.caecorthus.sparkdlc.health.medical.MedicalRules;
import dev.caecorthus.sparkdlc.health.medical.MedicalSessions;
import dev.caecorthus.sparkdlc.health.medical.MedicalStamina;
import dev.caecorthus.sparkdlc.health.medical.MedicalTreatments;
import dev.caecorthus.sparkdlc.health.medical.MedicalUse;
import dev.caecorthus.sparkdlc.health.medical.MedicalUseComponent;
import dev.caecorthus.sparkdlc.health.medical.MedkitItem;
import dev.caecorthus.sparkdlc.health.medical.TimedMedicalItem;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.SelfMovementRoot;
import dev.caecorthus.sparkdlc.role.civilian.athlete.AthleteComponent;
import dev.caecorthus.sparkdlc.role.civilian.athlete.AthleteDashService;
import dev.caecorthus.sparkdlc.role.civilian.engineer.EngineerStunnedPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaGrappleService;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadDaze;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.stat.Stats;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The fifteen medical items in hand (owner 2026-12-01): each kind is registered under its id with its uses as
 * durability, and each family's use path works on a health-mode player: an instant item treats on the click, a timed
 * item only when the hold is full (an early release spends nothing), a medkit steps once a second and ends its own
 * hold, the durability bar shows what is spent and the last use removes the item, a refused use leaves the stack and
 * the hand untouched, and a click on the inventory portrait uses the cursor's item. A hold shows as a bow being drawn,
 * an inventory use syncs its kind for the same pose, and a surgery kit roots its user by either route for exactly as
 * long as it is being applied. Real server players that never
 * join, in a faked running round, as in {@code MedicalItemsGameTest}; the vanilla hold is driven by calling the item's
 * own hooks in the order vanilla calls them.
 *
 * 手持的十五种医疗物品（所有者 2026-12-01）：每种都以其 id 注册、次数即耐久；每类的使用路径在血量模式玩家身上都正常：即时物品
 * 点击即治疗，计时物品只在按满时生效（提前松开不消耗），急救包每秒一步并自行结束按住，耐久条显示已用的次数，最后一次使用移除
 * 物品，被拒绝的使用不动物品堆与手，背包肖像上的点击使用光标上的物品。按住显示为拉弓，背包中的使用会同步其种类以显示同样的
 * 姿势，手术包无论以哪种方式使用都恰好在使用期间禁锢使用者。与 {@code MedicalItemsGameTest} 一样，在伪造的进行中对局里
 * 使用从未加入的真实服务端玩家；原版的按住按原版调用的顺序直接调用物品自身的钩子来驱动。
 */
public final class MedicalItemUseGameTest implements FabricGameTest {

    /** Every kind has its item, id, family and durability. / 每个种类都有其物品、id、类别与耐久。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void everyKindIsRegisteredAsItsItem(TestContext context) {
        for (MedicalKind kind : MedicalKind.values()) {
            Item item = SparkDlcItems.medicalItem(kind);
            check(item instanceof MedicalItem medical && medical.medicalKind() == kind, kind + " is its kind");
            check(Registries.ITEM.getId(item).equals(SparkDLC.id(kind.id())), kind + " id " + Registries.ITEM.getId(item));
            ItemStack stack = new ItemStack(item);
            check(MedicalTreatments.kindOf(stack) == kind, kind + " is recognised");
            check(stack.getMaxDamage() == kind.uses() && stack.getMaxCount() == 1 && !stack.isItemBarVisible(),
                    kind + " has its uses as durability, one per stack, a fresh one shows no bar");
            Class<?> family = kind.instant() ? InstantMedicalItem.class
                    : kind.continuous() ? MedkitItem.class : TimedMedicalItem.class;
            check(family.isInstance(item), kind + " is a " + family.getSimpleName());
            if (!kind.instant()) {
                int useTime = item.getMaxUseTime(stack, null);
                check(useTime == (kind.continuous() ? MedkitItem.MAX_USE_TICKS : kind.useTicks()),
                        kind + " use time " + useTime);
            }
        }
        check(SparkDlcItems.bandAid() == SparkDlcItems.medicalItem(MedicalKind.BAND_AID)
                && SparkDlcItems.proSurgeryKit() == SparkDlcItems.medicalItem(MedicalKind.PRO_SURGERY_KIT), "getters");
        context.complete();
    }

    /** A click treats at once; refusals touch nothing. / 点击立即治疗；拒绝不动任何东西。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void instantItemsTreatOnTheClick(TestContext context) {
        Round round = new Round(context, "instant");
        try {
            round.begin(true);
            round.bleed(BodyPart.LEFT_ARM, 1);
            ItemStack bandAid = round.hold(SparkDlcItems.bandAid());
            TypedActionResult<ItemStack> result = bandAid.use(round.world, round.player, Hand.MAIN_HAND);
            check(result.getResult() == ActionResult.SUCCESS && result.getValue().isEmpty(),
                    "the band-aid is used up: " + result.getResult());
            check(round.condition.bleedingTier(BodyPart.LEFT_ARM) == 0, "the minor bleeding stopped");

            round.bleed(BodyPart.HEAD, 2);
            ItemStack bandage = round.hold(SparkDlcItems.bandage());
            result = bandage.use(round.world, round.player, Hand.MAIN_HAND);
            check(result.getResult().isAccepted() && result.getValue() == bandage, "the bandage stays in hand");
            check(round.condition.bleedingTier(BodyPart.HEAD) == 0, "the moderate bleeding stopped");
            check(bandage.getDamage() == 2 && bandage.isItemBarVisible()
                    && MedicalTreatments.usesLeft(bandage, MedicalKind.BANDAGE) == 3, "it cost 2, the bar shows it");

            // Nothing bleeds: refused, nothing spent. / 没有出血：被拒绝，不消耗。
            result = bandage.use(round.world, round.player, Hand.MAIN_HAND);
            check(result.getResult() == ActionResult.FAIL && bandage.getDamage() == 2
                    && round.player.getMainHandStack() == bandage, "a use with nothing to treat spends nothing");

            // Health mode off: every item refuses. / 血量模式关闭：所有物品都拒绝。
            round.mode.setEnabled(false);
            ItemStack splint = round.hold(SparkDlcItems.splint());
            result = splint.use(round.world, round.player, Hand.MAIN_HAND);
            check(result.getResult() == ActionResult.FAIL && splint.getDamage() == 0 && !splint.isEmpty(),
                    "health mode off refuses");
            round.mode.setEnabled(true);

            // Creative: treated, nothing spent. / 创造模式：治疗，但不消耗。
            round.player.getAbilities().creativeMode = true;
            round.bleed(BodyPart.CHEST, 3);
            ItemStack hemostatic = round.hold(SparkDlcItems.hemostatic());
            result = hemostatic.use(round.world, round.player, Hand.MAIN_HAND);
            check(result.getResult().isAccepted() && hemostatic.getDamage() == 0
                    && round.condition.bleedingTier(BodyPart.CHEST) == 0, "creative spends nothing");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** A timed item applies at the end of the hold only. / 计时物品只在按满时生效。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void timedItemsApplyOnlyWhenTheHoldIsFull(TestContext context) {
        Round round = new Round(context, "timed");
        try {
            round.begin(true);
            ItemStack tranquilizer = round.hold(SparkDlcItems.tranquilizer());
            TypedActionResult<ItemStack> result = tranquilizer.use(round.world, round.player, Hand.MAIN_HAND);
            check(result.getResult() == ActionResult.CONSUME && round.player.isUsingItem()
                    && round.player.getItemUseTimeLeft() == MedicalKind.TRANQUILIZER.useTicks(), "the hold started");
            // An early release spends nothing. / 提前松开不消耗。
            round.player.stopUsingItem();
            check(!round.player.isUsingItem() && sedation(round.player) == 0 && !tranquilizer.isEmpty()
                    && tranquilizer.getDamage() == 0, "released early: nothing happened");
            // A full hold applies and uses it up. / 按满则生效并用尽。
            tranquilizer.use(round.world, round.player, Hand.MAIN_HAND);
            ItemStack left = round.finishHold(tranquilizer);
            check(left.isEmpty(), "the tranquilizer is used up");
            check(sedation(round.player) == MedicalRules.TRANQUILIZER_SEDATION_TICKS, "sedated 120 s");

            // Already sedated 90 s or more: the concentrated sedative refuses before the hold. / 已镇静 ≥90 秒：按住前拒绝。
            ItemStack sedative = round.hold(SparkDlcItems.concentratedSedative());
            result = sedative.use(round.world, round.player, Hand.MAIN_HAND);
            check(result.getResult() == ActionResult.FAIL && !round.player.isUsingItem() && sedative.getDamage() == 0,
                    "a refused hold never starts");

            // Professional surgery kit: four uses, a destroyed limb to 15. / 专业手术包：四次，损毁肢体恢复到 15。
            ItemStack kit = round.hold(SparkDlcItems.proSurgeryKit());
            result = kit.use(round.world, round.player, Hand.MAIN_HAND);
            check(result.getResult() == ActionResult.FAIL && !round.player.isUsingItem(), "nothing destroyed");
            round.body.setHealth(BodyPart.LEFT_LEG, 0);
            result = kit.use(round.world, round.player, Hand.MAIN_HAND);
            check(result.getResult() == ActionResult.CONSUME && round.player.getItemUseTimeLeft() == 300,
                    "a 15 s hold");
            left = round.finishHold(kit);
            check(left == kit && kit.getDamage() == 1 && kit.isItemBarVisible(), "one of four uses spent");
            check(round.body.health(BodyPart.LEFT_LEG) == MedicalRules.PRO_SURGERY_HEALTH, "the leg is back to 15");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** A medkit steps once a second and ends its own hold. / 急救包每秒一步，并自行结束按住。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void medkitsStepEverySecondAndStopWhenDone(TestContext context) {
        Round round = new Round(context, "medkit");
        try {
            round.begin(true);
            ItemStack afak = round.hold(SparkDlcItems.afak());
            check(afak.use(round.world, round.player, Hand.MAIN_HAND).getResult() == ActionResult.FAIL
                    && !round.player.isUsingItem(), "a healthy body: refused up front");

            round.bleed(BodyPart.CHEST, 2);
            int legMax = round.body.maxHealth(BodyPart.LEFT_LEG);
            round.body.setHealth(BodyPart.LEFT_LEG, legMax - 20);
            check(afak.use(round.world, round.player, Hand.MAIN_HAND).getResult() == ActionResult.CONSUME
                    && round.player.isUsingItem(), "the hold started");
            round.holdFor(afak, 0);
            round.holdFor(afak, 19);
            check(round.condition.bleedingTier(BodyPart.CHEST) == 2 && afak.getDamage() == 0, "nothing before 1 s");
            round.holdFor(afak, 20);
            check(round.condition.bleedingTier(BodyPart.CHEST) == 1 && afak.getDamage() == 30,
                    "1 s: moderate to minor for 30");
            round.holdFor(afak, 40);
            check(round.condition.bleedingTier(BodyPart.CHEST) == 0 && afak.getDamage() == 50,
                    "2 s: minor stopped for 20");
            check(round.player.isUsingItem(), "HP is still missing: the hold goes on");
            round.holdFor(afak, 60);
            check(round.body.health(BodyPart.LEFT_LEG) == legMax && afak.getDamage() == 70, "3 s: 20 HP for 20");
            check(!round.player.isUsingItem() && round.player.getMainHandStack() == afak, "healthy: the hold ended");

            // A release mid-treatment keeps what was spent. / 治疗中途松开，已扣除的不退还。
            round.body.setHealth(BodyPart.CHEST, round.body.maxHealth(BodyPart.CHEST) - 40);
            afak.use(round.world, round.player, Hand.MAIN_HAND);
            round.holdFor(afak, 20);
            round.player.stopUsingItem();
            check(afak.getDamage() == 100 && !round.player.isUsingItem(), "30 HP for 30, then released");

            // The last uses: the kit leaves the hand. / 最后的次数：急救包离开手中。
            afak.setDamage(afak.getMaxDamage() - 5);
            afak.use(round.world, round.player, Hand.MAIN_HAND);
            round.holdFor(afak, 20);
            check(round.player.getMainHandStack().isEmpty() && !round.player.isUsingItem(), "used up and gone");
            check(round.body.health(BodyPart.CHEST) == round.body.maxHealth(BodyPart.CHEST) - 5, "its last 5 HP");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** A click on the portrait uses the cursor's item. / 肖像上的点击使用光标上的物品。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anInventoryClickUsesTheCursorItem(TestContext context) {
        Round round = new Round(context, "cursor");
        try {
            round.begin(true);
            var handler = round.player.currentScreenHandler;
            round.bleed(BodyPart.RIGHT_LEG, 1);
            handler.setCursorStack(new ItemStack(SparkDlcItems.bandAid()));
            MedicalSessions.start(round.player, BodyPart.RIGHT_LEG);
            check(handler.getCursorStack().isEmpty() && round.condition.bleedingTier(BodyPart.RIGHT_LEG) == 0,
                    "the band-aid on the cursor treated the clicked leg and is gone");

            ItemStack splint = new ItemStack(SparkDlcItems.splint());
            handler.setCursorStack(splint);
            MedicalSessions.start(round.player, BodyPart.HEAD);
            check(handler.getCursorStack() == splint && splint.getDamage() == 0
                    && !MedicalSessions.isRunning(round.player), "a splint on the head: refused, nothing spent");

            round.body.setHealth(BodyPart.ABDOMEN, 0);
            ItemStack kit = new ItemStack(SparkDlcItems.fieldSurgeryKit());
            handler.setCursorStack(kit);
            MedicalSessions.start(round.player, BodyPart.ABDOMEN);
            check(MedicalSessions.isRunning(round.player) && kit.getDamage() == 0 && !kit.isEmpty(),
                    "a timed kit starts a session and spends nothing yet");
            MedicalSessions.cancel(round.player);
            check(!MedicalSessions.isRunning(round.player), "cancelled");
            handler.setCursorStack(ItemStack.EMPTY);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A lock that cancels an item use also ends an inventory use (owner: a stun interrupts a use): the Taotie daze and
     * the Engineer lock, which clear a use only while one runs, and a bare {@code clearActiveItem} (the Control Expert
     * stun, feigns, sessions); vanilla's ordinary end of a use is no lock.
     * 取消物品使用的锁定同样结束背包中的使用（所有者：眩晕会打断使用）：只在使用进行时才清除使用的饕餮眩晕与工程师定身，以及直接
     * 调用的 {@code clearActiveItem}（控场专家眩晕、假死、会话）；原版正常结束使用不是锁定。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aLockInterruptsAnInventoryUse(TestContext context) {
        Round round = new Round(context, "lock");
        try {
            round.begin(true);
            var handler = round.player.currentScreenHandler;
            round.body.setHealth(BodyPart.ABDOMEN, 0);
            ItemStack kit = new ItemStack(SparkDlcItems.proSurgeryKit());
            handler.setCursorStack(kit);

            MedicalSessions.start(round.player, BodyPart.ABDOMEN);
            check(MedicalSessions.isRunning(round.player), "the session started");
            round.player.stopUsingItem();
            check(MedicalSessions.isRunning(round.player), "an ordinary end of a use is no lock");

            round.overlays.clear();
            TaotieHeadDaze.apply(round.player, 40);
            check(!MedicalSessions.isRunning(round.player), "the Taotie daze interrupts it");
            check(round.saidLast("message.sparkdlc.medical.interrupted"), "and says so");
            TaotieHeadDaze.clear(round.player);

            MedicalSessions.start(round.player, BodyPart.ABDOMEN);
            check(MedicalSessions.isRunning(round.player), "started again");
            EngineerStunnedPlayerComponent.KEY.get(round.player).freeze(40);
            check(!MedicalSessions.isRunning(round.player), "the Engineer lock (and Jester freeze) interrupts it");
            EngineerStunnedPlayerComponent.KEY.get(round.player).clear();

            MedicalSessions.start(round.player, BodyPart.ABDOMEN);
            check(MedicalSessions.isRunning(round.player), "started a third time");
            round.player.clearActiveItem();
            check(!MedicalSessions.isRunning(round.player), "a bare clearActiveItem (a stun) interrupts it");
            check(kit.getDamage() == 0 && handler.getCursorStack() == kit, "nothing was spent");
            handler.setCursorStack(ItemStack.EMPTY);
        } finally {
            TaotieHeadDaze.clear(round.player);
            EngineerStunnedPlayerComponent.KEY.get(round.player).clear();
            round.restore();
        }
        context.complete();
    }

    /**
     * A hold shows as a bow being drawn (owner: a treatment must be that visible): every timed item and medkit reports
     * the BOW use action, an instant item none; a use from the inventory, which is no item use, syncs its kind
     * instead and clears it when it ends.
     * 按住显示为拉弓（所有者：治疗要有这么明显）：所有计时物品与急救包返回 BOW 使用动作，即时物品没有使用动作；背包中的使用并不是
     * 物品使用，因此改为同步其种类，并在结束时清除。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aTreatmentInProgressShowsAsABowBeingDrawn(TestContext context) {
        for (MedicalKind kind : MedicalKind.values()) {
            ItemStack stack = new ItemStack(SparkDlcItems.medicalItem(kind));
            check(stack.getUseAction() == (kind.instant() ? UseAction.NONE : UseAction.BOW),
                    kind + " use action " + stack.getUseAction());
        }
        Round round = new Round(context, "pose");
        try {
            round.begin(true);
            MedicalUseComponent shown = MedicalUseComponent.KEY.get(round.player);
            var handler = round.player.currentScreenHandler;
            check(shown.sessionKind() == null && MedicalUse.heldKind(round.player) == null, "nothing runs at first");

            // In the hand the vanilla item use is the pose; nothing is synced. / 手持时原版的物品使用就是姿势；不同步任何东西。
            ItemStack tranquilizer = round.hold(SparkDlcItems.tranquilizer());
            tranquilizer.use(round.world, round.player, Hand.MAIN_HAND);
            check(MedicalUse.heldKind(round.player) == MedicalKind.TRANQUILIZER && shown.sessionKind() == null,
                    "a hold is the item use itself");
            round.player.stopUsingItem();
            check(MedicalUse.heldKind(round.player) == null, "released: no hold");

            // From the inventory the session's kind is synced, and cleared by every end. / 背包中的使用同步会话种类，任何结束都会清除。
            handler.setCursorStack(new ItemStack(SparkDlcItems.tranquilizer()));
            MedicalSessions.start(round.player, BodyPart.HEAD);
            check(MedicalSessions.isRunning(round.player) && shown.sessionKind() == MedicalKind.TRANQUILIZER
                    && MedicalUse.sessionKind(round.player) == MedicalKind.TRANQUILIZER, "the session shows its kind");
            MedicalSessions.cancel(round.player);
            check(shown.sessionKind() == null, "cancelled: cleared");

            round.bleed(BodyPart.CHEST, 2);
            handler.setCursorStack(new ItemStack(SparkDlcItems.afak()));
            MedicalSessions.start(round.player, BodyPart.CHEST);
            check(shown.sessionKind() == MedicalKind.AFAK, "a medkit session shows its kind");
            round.player.clearActiveItem();
            check(!MedicalSessions.isRunning(round.player) && shown.sessionKind() == null, "interrupted: cleared");

            // A second click replaces the session and its kind; a refused click leaves none.
            // 第二次点击替换会话及其种类；被拒绝的点击不留下任何会话。
            MedicalSessions.start(round.player, BodyPart.CHEST);
            handler.setCursorStack(new ItemStack(SparkDlcItems.stimulant()));
            MedicalSessions.start(round.player, BodyPart.HEAD);
            check(shown.sessionKind() == MedicalKind.STIMULANT, "replaced by the new click's kind");
            handler.setCursorStack(new ItemStack(SparkDlcItems.proSurgeryKit()));
            MedicalSessions.start(round.player, BodyPart.LEFT_ARM);
            check(!MedicalSessions.isRunning(round.player) && shown.sessionKind() == null,
                    "a refused click (nothing destroyed) ended the old session and shows nothing");
            handler.setCursorStack(ItemStack.EMPTY);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A surgery kit in the hand roots its user for as long as it is applied (owner: no walking during a surgery): no
     * travel input, the momentum stopped once, no jump; a push from outside still moves them. The root is gone the
     * moment the hold is released, completes, is interrupted by a lock or health mode goes off. No other hold roots.
     * 手持使用手术包期间禁锢使用者（所有者：手术时不能走动）：不接受移动输入、原有惯性被止住一次、不能跳跃；外力仍会推动他。松开、
     * 完成、被锁定打断或血量模式关闭的那一刻禁锢即消失。其他按住都不禁锢。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSurgeryInTheHandRootsItsUser(TestContext context) {
        Round round = new Round(context, "root_hand");
        try {
            round.begin(true);
            check(!MedicalUse.rooted(round.player) && round.walked(Vec3d.ZERO) > 0.01 && round.jumped(),
                    "free before any use");

            // Not a surgery: a timed item and a medkit leave movement alone. / 不是手术：计时物品与急救包不影响移动。
            ItemStack tranquilizer = round.hold(SparkDlcItems.tranquilizer());
            tranquilizer.use(round.world, round.player, Hand.MAIN_HAND);
            check(round.player.isUsingItem() && !MedicalUse.rooted(round.player)
                    && round.walked(Vec3d.ZERO) > 0.01 && round.jumped(), "a tranquilizer does not root");
            round.player.stopUsingItem();
            round.bleed(BodyPart.CHEST, 1);
            ItemStack afak = round.hold(SparkDlcItems.afak());
            afak.use(round.world, round.player, Hand.MAIN_HAND);
            check(round.player.isUsingItem() && !MedicalUse.rooted(round.player)
                    && round.walked(Vec3d.ZERO) > 0.01 && round.jumped(), "a medkit does not root");
            round.player.stopUsingItem();

            // The surgery kit roots. / 手术包禁锢。
            round.body.setHealth(BodyPart.LEFT_LEG, 0);
            ItemStack kit = round.hold(SparkDlcItems.proSurgeryKit());
            check(kit.use(round.world, round.player, Hand.MAIN_HAND).getResult() == ActionResult.CONSUME
                    && MedicalUse.heldKind(round.player) == MedicalKind.PRO_SURGERY_KIT, "the surgery started");
            check(MedicalUse.rooted(round.player), "a surgery in the hand roots");
            check(round.walked(new Vec3d(0.3, 0.0, 0.3)) < 1.0E-6,
                    "no walking, and the momentum the player had is stopped");
            check(round.walked(Vec3d.ZERO) < 1.0E-6, "still no walking on the next tick");
            check(round.walked(new Vec3d(0.3, 0.0, 0.0)) > 0.2, "a push from outside still moves a rooted player");
            check(!round.jumped(), "no jumping");

            // Health mode off: no longer covered, no root; back on, the running surgery roots again.
            // 血量模式关闭：不再被覆盖，没有禁锢；重新开启后，进行中的手术再次禁锢。
            round.mode.setEnabled(false);
            check(!MedicalUse.rooted(round.player) && round.walked(Vec3d.ZERO) > 0.01, "health mode off: free");
            round.mode.setEnabled(true);
            check(MedicalUse.rooted(round.player), "health mode on again: rooted");

            // Released: free at once. / 松开：立即自由。
            round.player.stopUsingItem();
            check(!MedicalUse.rooted(round.player) && round.walked(Vec3d.ZERO) > 0.01 && round.jumped(),
                    "released: free");

            // Completed: free at once. / 完成：立即自由。
            kit.use(round.world, round.player, Hand.MAIN_HAND);
            check(MedicalUse.rooted(round.player), "rooted again");
            round.finishHold(kit);
            check(round.body.health(BodyPart.LEFT_LEG) == MedicalRules.PRO_SURGERY_HEALTH
                    && !MedicalUse.rooted(round.player) && round.walked(Vec3d.ZERO) > 0.01, "completed: free");

            // Interrupted by a lock (a stun clears the use): free at once. / 被锁定打断（眩晕清除使用）：立即自由。
            round.body.setHealth(BodyPart.RIGHT_ARM, 0);
            ItemStack field = round.hold(SparkDlcItems.fieldSurgeryKit());
            field.use(round.world, round.player, Hand.MAIN_HAND);
            check(MedicalUse.rooted(round.player), "the field kit roots too");
            round.player.clearActiveItem();
            check(!MedicalUse.rooted(round.player) && field.getDamage() == 0, "interrupted: free, nothing spent");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A surgery kit used from the inventory roots its user while its session runs, and no longer once the session is
     * cancelled, interrupted, replaced by another item's or no longer covered; no other session roots.
     * 在背包中使用手术包时，会话进行期间禁锢使用者；会话被取消、被打断、被其他物品的会话替换或不再被覆盖后即不再禁锢。其他会话都不
     * 禁锢。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSurgeryFromTheInventoryRootsItsUser(TestContext context) {
        Round round = new Round(context, "root_cursor");
        try {
            round.begin(true);
            var handler = round.player.currentScreenHandler;

            // Not a surgery: no root. / 不是手术：不禁锢。
            round.bleed(BodyPart.CHEST, 2);
            handler.setCursorStack(new ItemStack(SparkDlcItems.proMedkit()));
            MedicalSessions.start(round.player, BodyPart.CHEST);
            check(MedicalSessions.isRunning(round.player) && !MedicalUse.rooted(round.player)
                    && round.walked(Vec3d.ZERO) > 0.01 && round.jumped(), "a medkit session does not root");
            MedicalSessions.cancel(round.player);

            round.body.setHealth(BodyPart.ABDOMEN, 0);
            ItemStack kit = new ItemStack(SparkDlcItems.fieldSurgeryKit());
            handler.setCursorStack(kit);
            MedicalSessions.start(round.player, BodyPart.ABDOMEN);
            check(MedicalSessions.isRunning(round.player) && !round.player.isUsingItem()
                    && MedicalUse.rooted(round.player), "a surgery session roots with no item use");
            check(round.walked(new Vec3d(0.3, 0.0, 0.3)) < 1.0E-6 && round.walked(Vec3d.ZERO) < 1.0E-6
                    && !round.jumped(), "no walking, no gliding, no jumping");
            check(round.walked(new Vec3d(0.3, 0.0, 0.0)) > 0.2, "a push from outside still moves them");

            round.mode.setEnabled(false);
            check(!MedicalUse.rooted(round.player), "health mode off: free");
            round.mode.setEnabled(true);

            MedicalSessions.cancel(round.player);
            check(!MedicalUse.rooted(round.player) && round.walked(Vec3d.ZERO) > 0.01 && round.jumped(),
                    "cancelled: free at once");

            MedicalSessions.start(round.player, BodyPart.ABDOMEN);
            check(MedicalUse.rooted(round.player), "rooted again");
            round.player.clearActiveItem();
            check(!MedicalUse.rooted(round.player) && kit.getDamage() == 0, "interrupted by a lock: free");

            MedicalSessions.start(round.player, BodyPart.ABDOMEN);
            check(MedicalUse.rooted(round.player), "rooted a third time");
            handler.setCursorStack(new ItemStack(SparkDlcItems.stimulant()));
            MedicalSessions.start(round.player, BodyPart.HEAD);
            check(MedicalSessions.isRunning(round.player) && !MedicalUse.rooted(round.player),
                    "replaced by a stimulant session: free");
            MedicalSessions.cancel(round.player);
            handler.setCursorStack(ItemStack.EMPTY);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The held use key's repeat right after an outcome is refused silently, so "treatment complete" stays readable;
     * a press after the repeat window is answered again.
     * 紧接在结果之后、按住使用键产生的重复被静默拒绝，使“治疗完成”保持可读；重复窗口之后的按下会再次得到回答。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aHeldRepeatAfterAnOutcomeIsNotSaid(TestContext context) {
        Round round = new Round(context, "repeat");
        try {
            round.begin(true);
            ItemStack afak = round.hold(SparkDlcItems.afak());
            round.bleed(BodyPart.CHEST, 1);
            check(afak.use(round.world, round.player, Hand.MAIN_HAND).getResult() == ActionResult.CONSUME,
                    "the hold started");
            round.holdFor(afak, 20);
            check(!round.player.isUsingItem() && round.saidLast("message.sparkdlc.medical.complete"),
                    "complete: the hold ended");
            int said = round.overlays.size();
            check(afak.use(round.world, round.player, Hand.MAIN_HAND).getResult() == ActionResult.FAIL,
                    "the repeat is refused");
            check(round.overlays.size() == said, "silently: complete stays on the action bar");
        } finally {
            // The fake round ends now: tests of the same batch start theirs while this one waits.
            // 伪造的对局现在就结束：本测试等待期间，同批次的测试会开始它们自己的对局。
            round.restore();
        }
        context.waitAndRun(MedicalTreatments.HELD_REPEAT_TICKS + 2, () -> {
            try {
                round.overlays.clear();
                ItemStack again = round.hold(SparkDlcItems.afak());
                check(again.use(round.world, round.player, Hand.MAIN_HAND).getResult() == ActionResult.FAIL,
                        "a new press after the window is refused (no round now)");
                check(round.overlays.size() == 1 && round.overlays.get(0).getContent()
                        instanceof TranslatableTextContent content
                        && content.getKey().startsWith("message.sparkdlc.medical.refused."), "and says why");
            } finally {
                round.player.getInventory().clear();
            }
            context.complete();
        });
    }

    /**
     * The held use key's repeat of an instant item right after it treated is refused silently, so "used on X" is not
     * overwritten by "nothing to treat".
     * 即时物品治疗之后紧接着的、按住使用键产生的重复被静默拒绝，使“已对某部位使用”不会被“无可治疗”覆盖。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anInstantItemsHeldRepeatKeepsTheOutcome(TestContext context) {
        Round round = new Round(context, "instant_repeat");
        try {
            round.begin(true);
            round.bleed(BodyPart.LEFT_ARM, 1);
            ItemStack bandage = round.hold(SparkDlcItems.bandage());
            check(bandage.use(round.world, round.player, Hand.MAIN_HAND).getResult().isAccepted()
                    && round.saidLast("message.sparkdlc.medical.used_on"), "used on the left arm");
            int said = round.overlays.size();
            check(bandage.use(round.world, round.player, Hand.MAIN_HAND).getResult() == ActionResult.FAIL
                    && bandage.getDamage() == 1, "the repeat is refused and spends nothing");
            check(round.overlays.size() == said && round.saidLast("message.sparkdlc.medical.used_on"),
                    "silently: the outcome stays on the action bar");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * One treatment per player (owner 2026-12-01). Vanilla keeps an item use running under an open screen, so a
     * medkit held in the hand and a second one clicked on the portrait used to step together, at twice the rate. A
     * click with a medical item on the cursor ends the medical use in the hand, silently, as it replaces a session;
     * a hand use of a medical item that passes its check ends the session the same way; a refused hand use and a use
     * of any other item change nothing.
     * 每名玩家同时只有一次治疗（所有者 2026-12-01）。原版在界面打开时不会结束物品使用，因此手中按住的急救包与在肖像上点击的第二个
     * 急救包曾经同时各走各的步，速度翻倍。光标上有医疗物品的点击会静默结束手中的医疗使用，与替换会话一致；通过判定的手持医疗
     * 使用同样会结束会话；被拒绝的手持使用以及其他物品的使用不改变任何东西。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSessionAndAHandUseNeverRunTogether(TestContext context) {
        Round round = new Round(context, "one_use");
        try {
            round.begin(true);
            ServerPlayerEntity player = round.player;
            var handler = player.currentScreenHandler;
            round.body.setHealth(BodyPart.CHEST, round.body.maxHealth(BodyPart.CHEST) - 40);

            // A medkit in the hand, then a second one from the cursor. / 手中的急救包，然后是光标上的第二个。
            ItemStack inHand = round.hold(SparkDlcItems.afak());
            check(inHand.use(round.world, player, Hand.MAIN_HAND).getResult() == ActionResult.CONSUME
                    && MedicalUse.heldKind(player) == MedicalKind.AFAK, "the medkit in the hand runs");
            ItemStack onCursor = new ItemStack(SparkDlcItems.afak());
            handler.setCursorStack(onCursor);
            round.overlays.clear();
            MedicalSessions.start(player, BodyPart.CHEST);
            check(MedicalSessions.isRunning(player) && MedicalUse.sessionKind(player) == MedicalKind.AFAK,
                    "the click started its session");
            check(!player.isUsingItem() && MedicalUse.heldKind(player) == null, "and ended the use in the hand");
            check(round.overlays.isEmpty(), "silently, as a click replaces a session: " + round.overlays);
            check(inHand.getDamage() == 0 && player.getMainHandStack() == inHand, "the hand's kit is untouched");

            // The hand again: the session ends. / 再次手持使用：会话结束。
            check(inHand.use(round.world, player, Hand.MAIN_HAND).getResult() == ActionResult.CONSUME
                    && player.isUsingItem(), "the hand use started again");
            check(!MedicalSessions.isRunning(player) && MedicalUse.sessionKind(player) == null,
                    "and ended the session");
            check(round.overlays.isEmpty(), "silently too: " + round.overlays);
            check(onCursor.getDamage() == 0 && handler.getCursorStack() == onCursor, "the cursor's kit is untouched");
            player.stopUsingItem();

            // A surgery in the hand and a medkit from the cursor. / 手中的手术与光标上的急救包。
            round.body.setHealth(BodyPart.LEFT_LEG, 0);
            ItemStack kit = round.hold(SparkDlcItems.proSurgeryKit());
            check(kit.use(round.world, player, Hand.MAIN_HAND).getResult() == ActionResult.CONSUME
                    && MedicalUse.rooted(player), "the surgery in the hand runs and roots");
            MedicalSessions.start(player, BodyPart.CHEST);
            check(MedicalSessions.isRunning(player) && !player.isUsingItem() && !MedicalUse.rooted(player)
                    && kit.getDamage() == 0, "the medkit's click ended the surgery, which spent nothing");

            // An instant item replaces a running use by either route as well. / 即时物品同样替换任一方式进行中的使用。
            round.bleed(BodyPart.HEAD, 1);
            ItemStack bandAid = round.hold(SparkDlcItems.bandAid());
            check(bandAid.use(round.world, player, Hand.MAIN_HAND).getResult() == ActionResult.SUCCESS
                    && !MedicalSessions.isRunning(player), "an instant item in the hand ended the session");
            kit = round.hold(SparkDlcItems.proSurgeryKit());
            kit.use(round.world, player, Hand.MAIN_HAND);
            round.bleed(BodyPart.HEAD, 1);
            handler.setCursorStack(new ItemStack(SparkDlcItems.bandAid()));
            MedicalSessions.start(player, BodyPart.HEAD);
            check(!player.isUsingItem() && round.condition.bleedingTier(BodyPart.HEAD) == 0,
                    "an instant item from the cursor ended the surgery in the hand");

            // A refused hand use leaves the session alone. / 被拒绝的手持使用不影响会话。
            handler.setCursorStack(onCursor);
            MedicalSessions.start(player, BodyPart.CHEST);
            ItemStack bandage = round.hold(SparkDlcItems.bandage());
            check(bandage.use(round.world, player, Hand.MAIN_HAND).getResult() == ActionResult.FAIL
                    && MedicalSessions.isRunning(player), "a refused hand use (nothing bleeds) keeps the session");
            MedicalSessions.cancel(player);

            // A use of another item is no treatment: the click leaves it alone. / 其他物品的使用不是治疗：点击不影响它。
            player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.SHIELD));
            player.setCurrentHand(Hand.MAIN_HAND);
            check(player.isUsingItem(), "the shield is raised");
            MedicalSessions.start(player, BodyPart.CHEST);
            check(MedicalSessions.isRunning(player) && player.isUsingItem()
                    && player.getActiveItem().isOf(Items.SHIELD), "a use of another item goes on beside the session");
            handler.setCursorStack(ItemStack.EMPTY);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A surgery roots its user against their own movement skills too ({@link SelfMovementRoot}): the Athlete's dash
     * is refused and costs nothing, the Grappling Hook can be neither thrown nor kept, by either route, for exactly
     * as long as the surgery runs. A surgery is no lock on acting: {@code NinjaGrappleService#isHeld}, which the
     * caster gates of other skills ask, stays false.
     * 手术同样禁止使用者用自己的位移技能移动（{@link SelfMovementRoot}）：无论以哪种方式使用，在手术进行期间，运动员的冲刺被拒绝且
     * 不消耗冷却，钩爪既不能投出也不能保持。手术不是行动锁：其他技能的施放者门槛所询问的 {@code NinjaGrappleService#isHeld}
     * 仍为 false。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSurgeryRootsItsUserAgainstMovementSkills(TestContext context) {
        Round round = new Round(context, "root_skills");
        // A floor to dash along: the patient stands on it at (1, 2, 1) and looks along +Z.
        // 供冲刺用的地面：病人站在 (1, 2, 1) 处，面朝 +Z。
        for (int x = 0; x < 4; x++) {
            for (int z = 0; z < 8; z++) {
                context.setBlockState(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        ServerPlayerEntity player = round.player;
        AthleteComponent athlete = AthleteComponent.KEY.get(player);
        try {
            round.begin(true);
            round.game.addRole(player, SparkDlcRoles.athlete());
            player.setYaw(0.0F);
            player.setPitch(0.0F);
            athlete.clear();
            Vec3d start = player.getPos();
            round.body.setHealth(BodyPart.LEFT_LEG, 0);
            check(!SelfMovementRoot.isRooted(player) && NinjaGrappleService.mayGrapple(player)
                    && !NinjaGrappleService.isHeldOrRooted(player), "free before the surgery");

            // In the hand. / 手持。
            ItemStack kit = round.hold(SparkDlcItems.proSurgeryKit());
            check(kit.use(round.world, player, Hand.MAIN_HAND).getResult() == ActionResult.CONSUME
                    && MedicalUse.rooted(player) && SelfMovementRoot.isRooted(player), "the surgery roots");
            AthleteDashService.tryUse(player);
            check(player.getPos().equals(start) && athlete.dashReadyTick() == 0L,
                    "a dash during a surgery in the hand moves nobody and costs nothing");
            check(NinjaGrappleService.isHeldOrRooted(player) && !NinjaGrappleService.use(player)
                    && NinjaGrappleService.activeHook(player) == null, "no hook is thrown during the surgery");
            check(!NinjaGrappleService.isHeld(player), "a surgery holds nobody: other skills' gates are untouched");
            player.stopUsingItem();
            check(!SelfMovementRoot.isRooted(player) && !NinjaGrappleService.isHeldOrRooted(player),
                    "released: free at once");

            // From the inventory. / 背包中。
            var handler = player.currentScreenHandler;
            handler.setCursorStack(new ItemStack(SparkDlcItems.proSurgeryKit()));
            MedicalSessions.start(player, BodyPart.LEFT_LEG);
            check(MedicalSessions.isRunning(player) && SelfMovementRoot.isRooted(player),
                    "the surgery from the inventory roots");
            AthleteDashService.tryUse(player);
            check(player.getPos().equals(start) && athlete.dashReadyTick() == 0L,
                    "a dash during a surgery from the inventory moves nobody and costs nothing");
            check(NinjaGrappleService.isHeldOrRooted(player) && !NinjaGrappleService.isHeld(player),
                    "the hook is refused, nobody is held");
            MedicalSessions.cancel(player);
            handler.setCursorStack(ItemStack.EMPTY);

            // Free again: the same dash goes through. / 恢复自由：同样的冲刺成功。
            AthleteDashService.tryUse(player);
            check(athlete.dashReadyTick() > 0L && player.getPos().z - start.z > 1.0,
                    "the dash works once the surgery is over: moved " + (player.getPos().z - start.z));
        } finally {
            athlete.clear();
            NinjaGrappleService.discardHook(player);
            round.restore();
        }
        context.complete();
    }

    // ---- helpers / 辅助 ----

    private static int sedation(ServerPlayerEntity player) {
        StatusEffectInstance instance = player.getStatusEffect(BodyConditionEffects.sedation());
        return instance == null ? 0 : instance.getDuration();
    }

    private static final class Round {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        final ServerPlayerEntity other;
        final ServerPlayerEntity player;
        final BodyHealthComponent body;
        final BodyConditionComponent condition;
        /** The patient's action-bar messages, in order. / 病人的动作栏消息，按顺序。 */
        final List<Text> overlays;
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
            overlays = ((DeafNetworkHandler) player.networkHandler).overlays;
            Vec3d feet = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(1, 2, 1)));
            player.setPosition(feet);
            other.setPosition(feet.add(-2.0, 0.0, 0.0));
            body = BodyHealthComponent.KEY.get(player);
            condition = BodyConditionComponent.KEY.get(player);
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

        /** A fresh stack of {@code item} in the main hand. / 主手中的一个全新 {@code item} 物品堆。 */
        ItemStack hold(Item item) {
            ItemStack stack = new ItemStack(item);
            player.setStackInHand(Hand.MAIN_HAND, stack);
            return stack;
        }

        /**
         * What vanilla does when a hold is full ({@code LivingEntity.consumeItem}): finishUsing, the returned stack in
         * the hand, the hold cleared. / 按满时原版所做的（{@code LivingEntity.consumeItem}）：finishUsing、把返回的物品堆放回
         * 手中、清除按住。
         */
        ItemStack finishHold(ItemStack stack) {
            check(player.isUsingItem() && player.getActiveItem() == stack, "holding " + stack);
            ItemStack left = stack.finishUsing(world, player);
            if (left != stack) {
                player.setStackInHand(Hand.MAIN_HAND, left);
            }
            player.clearActiveItem();
            return left;
        }

        /**
         * Vanilla's {@code usageTick} of a held medkit {@code held} ticks into the hold, if it is still held.
         * 若仍在按住，则模拟原版在按住 {@code held} 刻时对急救包调用的 {@code usageTick}。
         */
        void holdFor(ItemStack stack, int held) {
            if (player.isUsingItem() && player.getActiveItem() == stack) {
                stack.usageTick(world, player, MedkitItem.MAX_USE_TICKS - held);
            }
        }

        /**
         * How far one {@code travel} call with full forward input moves the patient horizontally, starting with
         * {@code velocity}; the patient is put back afterwards. / 以 {@code velocity} 为初速度、满前进输入的一次 {@code travel}
         * 让病人水平移动的距离；之后把病人放回原处。
         */
        double walked(Vec3d velocity) {
            Vec3d before = player.getPos();
            player.setVelocity(velocity);
            player.travel(new Vec3d(0.0, 0.0, 1.0));
            Vec3d after = player.getPos();
            player.setPosition(before);
            player.setVelocity(Vec3d.ZERO);
            player.fallDistance = 0.0F;
            return Math.hypot(after.x - before.x, after.z - before.z);
        }

        /**
         * Whether a {@code jump} call got past the root: vanilla counts the jump right after the part Wathe's own jump
         * rule may cancel, so the statistic tells the root apart from that rule. / {@code jump} 调用是否越过了禁锢：原版在
         * Wathe 自己的跳跃规则可能取消的那一段之后立即计数，因此该统计能把禁锢与那条规则区分开。
         */
        boolean jumped() {
            int before = player.getStatHandler().getStat(Stats.CUSTOM.getOrCreateStat(Stats.JUMP));
            player.jump();
            player.setVelocity(Vec3d.ZERO);
            return player.getStatHandler().getStat(Stats.CUSTOM.getOrCreateStat(Stats.JUMP)) > before;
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

        /** Whether the last action-bar message has {@code key}. / 最后一条动作栏消息是否为 {@code key}。 */
        boolean saidLast(String key) {
            return !overlays.isEmpty() && overlays.get(overlays.size() - 1).getContent()
                    instanceof TranslatableTextContent content && content.getKey().equals(key);
        }

        void restore() {
            MedicalSessions.cancel(player);
            player.clearActiveItem();
            player.getInventory().clear();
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
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-medical-use-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
        return player;
    }

    /**
     * Sends nothing, but keeps the action-bar messages; its superclass makes it the player's handler.
     * 不发送任何数据，但记下动作栏消息；其父类使它成为玩家的处理器。
     */
    private static final class DeafNetworkHandler extends ServerPlayNetworkHandler {
        final List<Text> overlays = new ArrayList<>();

        DeafNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (packet instanceof GameMessageS2CPacket message && message.overlay()) {
                overlays.add(message.content());
            }
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
