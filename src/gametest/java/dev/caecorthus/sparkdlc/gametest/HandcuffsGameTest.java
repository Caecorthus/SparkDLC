package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockRules;
import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockpickC2SPacket;
import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockpickS2CPacket;
import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockpickService;
import dev.caecorthus.sparkdlc.item.handcuffs.Handcuffs;
import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffsRules;
import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffsService;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.professor.ProfessorSerumRules;
import dev.caecorthus.sparkdlc.role.civilian.professor.ProfessorSerumService;
import dev.caecorthus.sparkdlc.role.civilian.professor.ProfessorSerumType;
import dev.caecorthus.sparkdlc.role.killer.dream.DreamRole;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandService;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandTrait;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.util.ShopEntry;
import dev.doctor4t.wathe.util.ShopUtils;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.network.packet.s2c.common.CustomPayloadS2CPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.UpdateSelectedSlotS2CPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Handcuffs (手铐, owner 2026-12-16): an item of no role that locks the hands of the player it is used on, the
 * empty-hand take-off of Team Jiahao and the police roles, the wearer's lock-picking game, the shop row and the
 * cleanup. The server's real packet handlers, callbacks and the lock-pick receiver are driven; the lock's clock is
 * run by hand ({@code HandcuffLockpickService.tick}), so a whole attempt fits in one server task.
 *
 * <p>The harness is that of {@code DecreeHandsGameTest}: real server players that never join, one server task per
 * test and a {@code finally} that puts every global back.</p>
 *
 * 手铐（所有者 2026-12-16）：不属于任何职业、锁住被使用者双手的物品，嘉豪阵营与警职的空手取下，佩戴者的开锁小游戏，商店条目与清理。
 * 测试驱动服务端真实的数据包处理方法、回调与开锁接收器；锁的计时由手动调用（{@code HandcuffLockpickService.tick}），因此一整次尝试
 * 可以放进一个服务器任务。
 *
 * <p>测试支架沿用 {@code DecreeHandsGameTest}：从未加入的真实服务端玩家，每个测试一个服务器任务，并在 {@code finally} 中恢复所有全局
 * 状态。</p>
 */
public final class HandcuffsGameTest implements FabricGameTest {
    /** Slot id of the first hotbar slot in the player's own screen handler. / 玩家自身界面处理器中第一个快捷栏槽位的编号。 */
    private static final int HANDLER_HOTBAR_FIRST = 36;

    /** Iron rule: a Civilian cuffs a player; one pair is spent, and only when it went on. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianCuffsAPlayer(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            List<String> heardByTarget = new ArrayList<>();
            ServerPlayerEntity user = stage.join("hc_user", WatheRoles.CIVILIAN, 0.0, 0.0, heard);
            ServerPlayerEntity target = stage.join("hc_target", WatheRoles.KILLER, 2.0, 0.0, heardByTarget);
            hold(user, new ItemStack(SparkDlcItems.handcuffs()));
            hold(target, new ItemStack(Items.BOW));
            target.setCurrentHand(Hand.MAIN_HAND);
            check(target.isUsingItem(), "the target draws a bow");

            // The cast picks PlayerEntity.interact(Entity, Hand), the use of the held item on an entity.
            // 强制转换选中 PlayerEntity.interact(Entity, Hand)，即对实体使用手持物品。
            ActionResult result = user.interact((Entity) target, Hand.MAIN_HAND);
            check(result.isAccepted() && Handcuffs.isCuffed(target), "a Civilian's cuffs go on: " + result + heard);
            check(user.getMainHandStack().isEmpty(), "and the pair is spent: " + user.getMainHandStack());
            check(!target.isUsingItem(), "the wearer's running use ends");
            check(heard.contains(HandcuffsService.CUFFED_USER_KEY)
                    && heardByTarget.contains(HandcuffsService.CUFFED_TARGET_KEY), "both are told: " + heard);
            check(!Handcuffs.isCuffed(user), "the user is not cuffed");

            hold(user, new ItemStack(SparkDlcItems.handcuffs()));
            waitForCuffs(user);
            check(!user.interact((Entity) target, Hand.MAIN_HAND).isAccepted()
                    && user.getMainHandStack().getCount() == 1
                    && heard.contains(HandcuffsService.ALREADY_CUFFED_KEY), "a cuffed player takes no second pair, "
                    + "and a refusal spends nothing: " + heard);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void missesCuffingAndRecoveryShareTwoSeconds(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity officer = stage.join("hc_officer", WatheRoles.VIGILANTE, 0.0, 0.0, null);
            ServerPlayerEntity target = stage.join("hc_wearer", WatheRoles.KILLER, 2.0, 0.0, null);
            hold(officer, new ItemStack(SparkDlcItems.handcuffs()));
            officer.interactionManager.interactItem(officer, stage.world, officer.getMainHandStack(), Hand.MAIN_HAND);
            check(!officer.interact((Entity) target, Hand.MAIN_HAND).isAccepted() && !Handcuffs.isCuffed(target)
                    && officer.getMainHandStack().getCount() == 1, "a miss keeps the pair but blocks cuffing");
            waitForCuffs(officer);
            check(officer.interact((Entity) target, Hand.MAIN_HAND).isAccepted() && officer.getMainHandStack().isEmpty(),
                    "the pair goes on after two seconds");
            check(clicks(officer, target) != ActionResult.SUCCESS && Handcuffs.isCuffed(target),
                    "spending the pair does not allow an immediate take-off");
            waitForCuffs(officer);
            check(clicks(officer, target) == ActionResult.SUCCESS && !Handcuffs.isCuffed(target)
                    && officer.getMainHandStack().isOf(SparkDlcItems.handcuffs()), "the officer recovers the pair");
            check(!officer.interact((Entity) target, Hand.MAIN_HAND).isAccepted() && !Handcuffs.isCuffed(target),
                    "the recovered pair cannot go straight back on");
            waitForCuffs(officer);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    private static void waitForCuffs(ServerPlayerEntity player) {
        for (int tick = 1; tick < 2 * 20; tick++) {
            player.getItemCooldownManager().update();
        }
        check(player.getItemCooldownManager().isCoolingDown(SparkDlcItems.handcuffs()), "still cooling at tick 39");
        player.getItemCooldownManager().update();
        check(!player.getItemCooldownManager().isCoolingDown(SparkDlcItems.handcuffs()), "ready at tick 40");
    }

    /** Owner 2026-12-16: within 3 blocks, from the user's eye to the target's body. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theReachIsThreeBlocks(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity user = stage.join("hr_user", WatheRoles.CIVILIAN, 0.0, 0.0, heard);
            // A player is 0.6 wide, so the body starts 0.3 before the feet. / 玩家宽 0.6，因此身体比脚的位置近 0.3。
            ServerPlayerEntity far = stage.join("hr_far", WatheRoles.CIVILIAN, 3.35, 0.0, null);
            ServerPlayerEntity near = stage.join("hr_near", WatheRoles.CIVILIAN, 0.0, 3.25, null);

            check(!HandcuffsService.cuff(user, far) && !Handcuffs.isCuffed(far)
                    && heard.contains(HandcuffsService.OUT_OF_RANGE_KEY), "3.05 blocks is out of reach: " + heard);
            waitForCuffs(user);
            check(HandcuffsService.cuff(user, near) && Handcuffs.isCuffed(near), "2.95 blocks is in reach: " + heard);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aLoneWalkerCanUseButNotWearHandcuffs(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity civilian = stage.join("hw_civilian", WatheRoles.CIVILIAN, 0.0, 0.0, heard);
            ServerPlayerEntity walker = stage.join("hw_walker", SparkDlcRoles.loneWalker(), 2.0, 0.0, null);
            hold(civilian, new ItemStack(SparkDlcItems.handcuffs()));
            check(!civilian.interact((Entity) walker, Hand.MAIN_HAND).isAccepted() && !Handcuffs.isCuffed(walker)
                    && civilian.getMainHandStack().getCount() == 1 && heard.contains(HandcuffsService.UNAVAILABLE_KEY),
                    "the refusal spends nothing and does not name the Lone Walker: " + heard);

            hold(walker, new ItemStack(SparkDlcItems.handcuffs()));
            check(walker.interact((Entity) civilian, Hand.MAIN_HAND).isAccepted() && Handcuffs.isCuffed(civilian),
                    "the Lone Walker can still cuff a Civilian");
            stage.game.addRole(civilian, SparkDlcRoles.loneWalker());
            HandcuffsService.tick(stage.world.getServer());
            check(!Handcuffs.isCuffed(civilian) && heard.contains(HandcuffsService.SNAPPED_KEY),
                    "becoming a Lone Walker snaps existing cuffs: " + heard);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** Owner 2026-12-16: never a player in psycho mode, never a Dream wearing the mask. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void psychoAndMaskedDreamAreRefused(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity user = stage.join("hp_user", WatheRoles.CIVILIAN, 0.0, 0.0, heard);
            ServerPlayerEntity psycho = stage.join("hp_psycho", WatheRoles.KILLER, 2.0, 0.0, null);
            ServerPlayerEntity dream = stage.join("hp_dream", WatheRoles.getRole(DreamRole.ID), 0.0, 2.0, null);

            PlayerPsychoComponent.KEY.get(psycho).setPsychoTicks(200);
            check(!HandcuffsService.cuff(user, psycho) && !Handcuffs.isCuffed(psycho)
                    && heard.contains(HandcuffsService.PSYCHO_KEY), "a player in psycho mode is not cuffed: " + heard);
            PlayerPsychoComponent.KEY.get(psycho).setPsychoTicks(0);
            waitForCuffs(user);
            check(HandcuffsService.cuff(user, psycho), "and is cuffed once it is over: " + heard);

            waitForCuffs(user);
            buy(dream, "sparkdlc:dream_mask", 350);
            check(DreamRole.masked(dream), "the Dream wears the mask");
            check(!HandcuffsService.cuff(user, dream) && !Handcuffs.isCuffed(dream)
                    && heard.contains(HandcuffsService.MASKED_KEY), "a masked Dream is not cuffed: " + heard);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * Owner 2026-12-16 ("手铐崩断"): a wearer who goes psycho, and a Dream who puts the mask on, burst the cuffs, and
     * nobody gets the pair back.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void psychoAndTheMaskSnapTheCuffs(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity user = stage.join("hs_user", WatheRoles.CIVILIAN, 0.0, 0.0, null);
            ServerPlayerEntity psycho = stage.join("hs_psycho", WatheRoles.KILLER, 2.0, 0.0, heard);
            ServerPlayerEntity dream = stage.join("hs_dream", WatheRoles.getRole(DreamRole.ID), 0.0, 2.0, null);
            check(HandcuffsService.cuff(user, psycho), "the killer is cuffed");
            waitForCuffs(user);
            check(HandcuffsService.cuff(user, dream), "the Dream is cuffed too");
            HandcuffsService.tick(context.getWorld().getServer());
            check(Handcuffs.isCuffed(psycho) && Handcuffs.isCuffed(dream), "and stay cuffed while nothing changes");

            PlayerPsychoComponent.KEY.get(psycho).setPsychoTicks(200);
            buy(dream, "sparkdlc:dream_mask", 350);
            check(DreamRole.masked(dream), "the cuffed Dream buys the mask and wears it");
            HandcuffsService.tick(context.getWorld().getServer());
            check(!Handcuffs.isCuffed(psycho) && heard.contains(HandcuffsService.SNAPPED_KEY),
                    "going psycho bursts the cuffs: " + heard);
            check(!Handcuffs.isCuffed(dream), "the mask bursts the cuffs");
            check(count(psycho, SparkDlcItems.handcuffs()) + count(dream, SparkDlcItems.handcuffs())
                    + count(user, SparkDlcItems.handcuffs()) == 0, "and the pair is gone");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** Cuffed hands: no item use, no attack, no weapon, no other hotbar slot, no slot click; free again afterwards. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void cuffedHandsAreLocked(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity user = stage.join("hl_user", WatheRoles.CIVILIAN, 0.0, 0.0, null);
            ServerPlayerEntity wearer = stage.join("hl_wearer", WatheRoles.KILLER, 2.0, 0.0, heard);
            wearer.getInventory().selectedSlot = 0;
            wearer.getInventory().setStack(0, new ItemStack(Items.STONE, 3));
            wearer.getInventory().setStack(1, new ItemStack(Items.STICK));

            check(usesItem(wearer) != ActionResult.FAIL && attacks(wearer, user) != ActionResult.FAIL,
                    "free hands use and attack");
            select(wearer, 1);
            check(wearer.getInventory().selectedSlot == 1, "free hands switch slots");
            select(wearer, 0);

            check(HandcuffsService.cuff(user, wearer), "the cuffs go on");
            check(usesItem(wearer) == ActionResult.FAIL, "a cuffed player uses no item");
            check(attacks(wearer, user) == ActionResult.FAIL, "and attacks nobody");
            check(SparkTraitsApi.blocksWeaponAction(wearer, wearer.getMainHandStack()), "and no weapon path answers");

            sent(wearer).clear();
            heard.clear();
            select(wearer, 1);
            check(wearer.getInventory().selectedSlot == 0, "a cuffed player's slot switch is refused");
            check(sent(wearer).stream().anyMatch(packet -> packet instanceof UpdateSelectedSlotS2CPacket back
                    && back.getSlot() == 0), "and the selected slot is sent back");
            check(heard.contains(HandcuffsService.LOCKED_KEY), "and the player is told: " + heard);
            sent(wearer).clear();
            select(wearer, 0);
            check(sent(wearer).stream().noneMatch(packet -> packet instanceof UpdateSelectedSlotS2CPacket),
                    "a request for the slot already selected is no switch");
            click(wearer, HANDLER_HOTBAR_FIRST, 0, SlotActionType.PICKUP);
            check(wearer.currentScreenHandler.getCursorStack().isEmpty() && wearer.getMainHandStack().getCount() == 3,
                    "a slot click is refused");

            HandcuffsService.clear(wearer);
            check(usesItem(wearer) != ActionResult.FAIL, "free hands use items again");
            select(wearer, 1);
            check(wearer.getInventory().selectedSlot == 1, "and switch slots again");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** The empty-hand take-off is a role action: a police role frees the wearer and keeps the cuffs, a Civilian not. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aLawRoleTakesTheCuffsOff(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity civilian = stage.join("ht_civilian", WatheRoles.CIVILIAN, 0.0, 0.0, null);
            ServerPlayerEntity officer = stage.join("ht_officer", WatheRoles.VIGILANTE, 0.0, 2.0, null);
            ServerPlayerEntity wearer = stage.join("ht_wearer", WatheRoles.KILLER, 2.0, 0.0, null);
            check(HandcuffsService.cuff(civilian, wearer), "the cuffs go on");

            check(clicks(civilian, wearer) != ActionResult.SUCCESS && Handcuffs.isCuffed(wearer),
                    "a Civilian's empty hand takes nothing off");
            hold(officer, new ItemStack(Items.STICK));
            check(clicks(officer, wearer) != ActionResult.SUCCESS && Handcuffs.isCuffed(wearer),
                    "the hand must be empty");
            hold(officer, ItemStack.EMPTY);
            check(clicks(officer, wearer) == ActionResult.SUCCESS && !Handcuffs.isCuffed(wearer),
                    "a police role's empty hand takes the cuffs off");
            check(count(officer, SparkDlcItems.handcuffs()) == 1 && count(civilian, SparkDlcItems.handcuffs()) == 0,
                    "and keeps them");
            check(clicks(officer, wearer) != ActionResult.SUCCESS && count(officer, SparkDlcItems.handcuffs()) == 1,
                    "a second click finds nothing to take");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** Five set pins break the cuffs; no item comes back. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void fiveSetPinsBreakTheCuffs(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity user = stage.join("hb_user", WatheRoles.CIVILIAN, 0.0, 0.0, null);
            ServerPlayerEntity wearer = stage.join("hb_wearer", WatheRoles.CIVILIAN, 2.0, 0.0, heard);

            HandcuffLockpickService.receive(wearer, HandcuffLockpickC2SPacket.open());
            check(lockStates(wearer).isEmpty(), "free hands have no lock to pick");

            check(HandcuffsService.cuff(user, wearer), "the cuffs go on");
            HandcuffLockpickService.receive(wearer, HandcuffLockpickC2SPacket.open());
            HandcuffLockpickS2CPacket state = lockState(wearer);
            check(state.status() == HandcuffLockpickS2CPacket.PLAYING && state.pin() == 0 && state.strikes() == 0,
                    "the attempt opens on the first pin: " + state);
            for (int pin = 0; pin < HandcuffLockRules.PINS; pin++) {
                check(state.status() == HandcuffLockpickS2CPacket.PLAYING && state.pin() == pin
                        && Handcuffs.isCuffed(wearer), "pin " + pin + " is being picked: " + state);
                int tick = stage.runLockUntil(state, true);
                HandcuffLockpickService.receive(wearer, HandcuffLockpickC2SPacket.pick(state.session(), tick));
                state = lockState(wearer);
                check(state.lastPickSet(), "a click inside the notch sets pin " + pin + ": " + state);
            }
            check(state.status() == HandcuffLockpickS2CPacket.SOLVED && !Handcuffs.isCuffed(wearer),
                    "the fifth pin breaks the cuffs: " + state);
            check(count(wearer, SparkDlcItems.handcuffs()) == 0 && count(user, SparkDlcItems.handcuffs()) == 0
                    && heard.contains(HandcuffsService.BROKEN_KEY), "and the cuffs are gone: " + heard);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** Three misses in a row fail the attempt; the cuffs stay and a new attempt may follow at once. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void threeMissesFailTheAttempt(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity user = stage.join("hm_user", WatheRoles.CIVILIAN, 0.0, 0.0, null);
            ServerPlayerEntity wearer = stage.join("hm_wearer", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            check(HandcuffsService.cuff(user, wearer), "the cuffs go on");
            HandcuffLockpickService.receive(wearer, HandcuffLockpickC2SPacket.open());
            HandcuffLockpickS2CPacket state = lockState(wearer);
            int session = state.session();
            for (int miss = 1; miss <= HandcuffLockRules.MAX_STRIKES; miss++) {
                int tick = stage.runLockUntil(state, false);
                HandcuffLockpickService.receive(wearer, HandcuffLockpickC2SPacket.pick(session, tick));
                state = lockState(wearer);
                check(state.strikes() == miss && state.pin() == 0 && !state.lastPickSet(),
                        "miss " + miss + " is a strike: " + state);
                check((state.status() == HandcuffLockpickS2CPacket.FAILED) == (miss == HandcuffLockRules.MAX_STRIKES),
                        "only the third miss fails the attempt: " + state);
            }
            check(Handcuffs.isCuffed(wearer), "the cuffs stay on");

            int answers = lockStates(wearer).size();
            HandcuffLockpickService.receive(wearer, HandcuffLockpickC2SPacket.pick(session, 0));
            check(lockStates(wearer).size() == answers, "the failed attempt judges no more clicks");
            HandcuffLockpickService.receive(wearer, HandcuffLockpickC2SPacket.open());
            state = lockState(wearer);
            check(state.status() == HandcuffLockpickS2CPacket.PLAYING && state.session() != session
                    && state.strikes() == 0, "a new attempt may follow at once: " + state);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** A click is judged where the wearer saw the pick, at most ten ticks behind the server's clock. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aClickIsJudgedAtMostTenTicksBack(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity user = stage.join("hj_user", WatheRoles.CIVILIAN, 0.0, 0.0, null);
            ServerPlayerEntity wearer = stage.join("hj_wearer", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            check(HandcuffsService.cuff(user, wearer), "the cuffs go on");
            HandcuffLockpickService.receive(wearer, HandcuffLockpickC2SPacket.open());

            HandcuffLockpickS2CPacket state = lockState(wearer);
            int lastInNotch = stage.runLockToLastTickInNotch(state);
            stage.runLock(HandcuffLockRules.MAX_CLAIMED_LAG_TICKS);
            HandcuffLockpickService.receive(wearer, HandcuffLockpickC2SPacket.pick(state.session(), lastInNotch));
            state = lockState(wearer);
            check(state.lastPickSet() && state.pin() == 1, "a click ten ticks old is judged where it was made: " + state);

            lastInNotch = stage.runLockToLastTickInNotch(state);
            stage.runLock(HandcuffLockRules.MAX_CLAIMED_LAG_TICKS + 1);
            HandcuffLockpickService.receive(wearer, HandcuffLockpickC2SPacket.pick(state.session(), lastInNotch));
            state = lockState(wearer);
            check(!state.lastPickSet() && state.pin() == 1 && state.strikes() == 1,
                    "a click eleven ticks old is judged ten ticks back, past the notch: " + state);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * A stale click or close never touches the running attempt, a second click in one tick is answered unjudged, and a
     * claimed tick far in the past is judged ten ticks back.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void staleAndRepeatedLockClicksAreHeldOff(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity user = stage.join("hr2_user", WatheRoles.CIVILIAN, 0.0, 0.0, null);
            ServerPlayerEntity wearer = stage.join("hr2_wearer", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            check(HandcuffsService.cuff(user, wearer), "the cuffs go on");
            HandcuffLockpickService.receive(wearer, HandcuffLockpickC2SPacket.open());
            int old = lockState(wearer).session();
            HandcuffLockpickService.receive(wearer, HandcuffLockpickC2SPacket.open());
            HandcuffLockpickS2CPacket state = lockState(wearer);
            check(state.session() != old, "a second open starts a new attempt: " + state);
            HandcuffLockpickService.receive(wearer, HandcuffLockpickC2SPacket.close(old));

            int answers = lockStates(wearer).size();
            HandcuffLockpickService.receive(wearer, HandcuffLockpickC2SPacket.pick(old, 0));
            check(lockStates(wearer).size() == answers, "a click on the old attempt is dropped");
            int tick = stage.runLockUntil(state, false);
            HandcuffLockpickService.receive(wearer, HandcuffLockpickC2SPacket.pick(state.session(), tick));
            state = lockState(wearer);
            check(state.status() == HandcuffLockpickS2CPacket.PLAYING && state.strikes() == 1,
                    "the closing of the old screen left the new attempt running: " + state);

            HandcuffLockpickService.receive(wearer, HandcuffLockpickC2SPacket.pick(state.session(), tick));
            HandcuffLockpickS2CPacket again = lockState(wearer);
            check(lockStates(wearer).size() == answers + 2 && again.status() == HandcuffLockpickS2CPacket.PLAYING
                    && again.pin() == state.pin() && again.strikes() == state.strikes() && !again.lastPickSet(),
                    "a second click in the same tick is answered and not judged: " + again);

            stage.runLock(1);
            HandcuffLockpickService.receive(wearer, HandcuffLockpickC2SPacket.pick(state.session(), Integer.MIN_VALUE));
            HandcuffLockpickS2CPacket judged = lockState(wearer);
            boolean expected = inNotch(again, judged.elapsed() - HandcuffLockRules.MAX_CLAIMED_LAG_TICKS);
            check(judged.lastPickSet() == expected && (expected ? judged.pin() == 1 : judged.strikes() == 2),
                    "a claim from long ago is judged ten ticks back: " + judged);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** A pair put on in the tick the last one came off ends the attempt on the old pair; its pins open nothing. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aNewPairEndsTheAttemptOnTheOldOne(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity user = stage.join("hn_user", WatheRoles.CIVILIAN, 0.0, 0.0, null);
            ServerPlayerEntity officer = stage.join("hn_officer", WatheRoles.VIGILANTE, 0.0, 2.0, null);
            ServerPlayerEntity wearer = stage.join("hn_wearer", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            check(HandcuffsService.cuff(user, wearer), "the cuffs go on");
            waitForCuffs(user);
            HandcuffLockpickService.receive(wearer, HandcuffLockpickC2SPacket.open());
            HandcuffLockpickS2CPacket state = lockState(wearer);

            check(clicks(officer, wearer) == ActionResult.SUCCESS && !Handcuffs.isCuffed(wearer),
                    "the police role takes the cuffs off");
            check(HandcuffsService.cuff(user, wearer), "and a second pair goes on in the same tick");
            check(lockState(wearer).status() == HandcuffLockpickS2CPacket.CLOSED,
                    "the attempt on the old pair ends: " + lockState(wearer));
            int tick = stage.runLockUntil(state, true);
            HandcuffLockpickService.receive(wearer, HandcuffLockpickC2SPacket.pick(state.session(), tick));
            check(Handcuffs.isCuffed(wearer)
                    && lockState(wearer).status() == HandcuffLockpickS2CPacket.CLOSED, "its clicks open nothing");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** Owner 2026-12-16 ("手铐崩断"): a take-off before the tick that bursts the cuffs finds them burst. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aTakeOffAfterGoingPsychoFindsTheCuffsBurst(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity user = stage.join("hk_user", WatheRoles.CIVILIAN, 0.0, 0.0, null);
            ServerPlayerEntity officer = stage.join("hk_officer", WatheRoles.VIGILANTE, 0.0, 2.0, null);
            ServerPlayerEntity wearer = stage.join("hk_wearer", WatheRoles.KILLER, 2.0, 0.0, heard);
            check(HandcuffsService.cuff(user, wearer), "the cuffs go on");
            PlayerPsychoComponent.KEY.get(wearer).setPsychoTicks(200);

            check(clicks(officer, wearer) == ActionResult.SUCCESS && !Handcuffs.isCuffed(wearer)
                    && heard.contains(HandcuffsService.SNAPPED_KEY), "the click finds the cuffs burst: " + heard);
            check(count(officer, SparkDlcItems.handcuffs()) == 0, "and nobody gets them");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** Cuffed hands spend no serum through the Professor's backpack buttons; free hands do. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCuffedProfessorFeedsNoSerum(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity user = stage.join("hf_user", WatheRoles.CIVILIAN, 0.0, 0.0, null);
            ServerPlayerEntity professor = stage.join("hf_professor",
                    WatheRoles.getRole(ProfessorSerumRules.PROFESSOR_ID), 2.0, 0.0, heard);
            ServerPlayerEntity target = stage.join("hf_target", WatheRoles.CIVILIAN, 0.0, 2.0, null);
            Item serum = ProfessorSerumType.SEDATIVE.item();
            professor.getInventory().setStack(3, new ItemStack(serum));
            check(HandcuffsService.cuff(user, professor), "the cuffs go on");

            ProfessorSerumService.tryRemoteFeed(professor, target.getUuid(), ProfessorSerumType.SEDATIVE);
            check(count(professor, serum) == 1 && heard.contains(HandcuffsService.LOCKED_KEY),
                    "a cuffed Professor spends no serum: " + heard);
            HandcuffsService.clear(professor);
            ProfessorSerumService.tryRemoteFeed(professor, target.getUuid(), ProfessorSerumType.SEDATIVE);
            check(count(professor, serum) == 0, "free hands feed it");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** 125 coins in the shops of Team Jiahao and the police roles, and in nobody else's. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void lawRolesAreSoldTheCuffs(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity insider = stage.join("hs_insider", SparkDlcRoles.insider(), 0.0, 0.0, null);
            ServerPlayerEntity vigilante = stage.join("hs_vigilante", WatheRoles.VIGILANTE, 2.0, 0.0, null);
            ServerPlayerEntity civilian = stage.join("hs_civilian", WatheRoles.CIVILIAN, 0.0, 2.0, null);
            ServerPlayerEntity killer = stage.join("hs_killer", WatheRoles.KILLER, 2.0, 2.0, null);

            for (ServerPlayerEntity lawful : List.of(insider, vigilante)) {
                List<ShopEntry> entries = ShopUtils.getShopEntriesForPlayer(lawful);
                ShopEntry last = entries.isEmpty() ? null : entries.get(entries.size() - 1);
                check(last != null && HandcuffsRules.SHOP_ENTRY_ID.equals(last.id()) && last.price() == 125
                        && last.stack().isOf(SparkDlcItems.handcuffs()), "the cuffs for 125, last in the shop of "
                        + lawful.getGameProfile().getName() + ": " + ids(entries));
            }
            for (ServerPlayerEntity other : List.of(civilian, killer)) {
                check(!ids(ShopUtils.getShopEntriesForPlayer(other)).contains(HandcuffsRules.SHOP_ENTRY_ID),
                        other.getGameProfile().getName() + " is not sold the cuffs");
            }

            PlayerShopComponent shop = buy(insider, HandcuffsRules.SHOP_ENTRY_ID, 250);
            check(shop.getBalance() == 250 && count(insider, SparkDlcItems.handcuffs()) == 0,
                    "the shop refuses the cuffs at round start");
            int row = ids(ShopUtils.getShopEntriesForPlayer(insider)).indexOf(HandcuffsRules.SHOP_ENTRY_ID);
            buyCuffsAfter(shop, row, 45 * 20);
            check(shop.getBalance() == 125 && count(insider, SparkDlcItems.handcuffs()) == 1,
                    "buying charges 125 and hands over one pair: " + shop.getBalance());
            buyCuffsAfter(shop, row, 30 * 20);
            check(shop.getBalance() == 0 && count(insider, SparkDlcItems.handcuffs()) == 2,
                    "a second pair is available after 30 s");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    private static void buyCuffsAfter(PlayerShopComponent shop, int row, int ticks) {
        int balance = shop.getBalance();
        for (int tick = 1; tick < ticks; tick++) {
            shop.serverTick();
        }
        shop.tryBuy(row);
        check(shop.getBalance() == balance, "one tick before " + ticks + " the shop still refuses the cuffs");
        shop.serverTick();
        shop.tryBuy(row);
    }

    /** A wearer who really dies is no longer cuffed. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void deathClearsTheCuffs(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity user = stage.join("hd_user", WatheRoles.CIVILIAN, 0.0, 0.0, null);
            ServerPlayerEntity wearer = stage.join("hd_wearer", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            stage.join("hd_killer", WatheRoles.KILLER, 0.0, 2.0, null);
            check(HandcuffsService.cuff(user, wearer), "the cuffs go on");
            GameFunctions.killPlayer(wearer, true, null, GameConstants.DeathReasons.GUN);
            check(stage.game.isPlayerDead(wearer.getUuid()), "the wearer is dead");
            check(!Handcuffs.isCuffed(wearer), "and no longer cuffed");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** Owner 2026-12-16: a death Last Stand intercepts clears the cuffs too; the wearer stands up uncuffed. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aLastStandInterceptedDeathClearsTheCuffs(TestContext context) {
        Stage stage = new Stage(context);
        ServerPlayerEntity wearer = null;
        try {
            // The only civilian of the round, at full mood, killed by a killer: Last Stand always answers.
            // 本局唯一的平民，满理智，被杀手击杀：背水一战必定触发。
            wearer = stage.join("hl_wearer", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            ServerPlayerEntity killer = stage.join("hl_killer", WatheRoles.KILLER, 0.0, 0.0, null);
            SparkTraitsApi.restoreActiveTraitsForRuntime(wearer, List.of(LastStandTrait.ID), List.of());
            PlayerMoodComponent.KEY.get(wearer).setMood(1.0F);
            check(HandcuffsService.cuff(killer, wearer), "the cuffs go on");

            GameFunctions.killPlayer(wearer, true, killer, GameConstants.DeathReasons.KNIFE);
            check(SparkTraitsApi.isLastStandPending(wearer), "Last Stand intercepted the death");
            check(!Handcuffs.isCuffed(wearer) && count(killer, SparkDlcItems.handcuffs()) == 0,
                    "the cuffs are gone, and no pair came back");
        } finally {
            if (wearer != null) {
                LastStandService.clearPlayer(wearer);
                TraitWorldComponent.KEY.get(stage.world).clearRoundState();
            }
            stage.restore();
        }
        context.complete();
    }

    private static void hold(ServerPlayerEntity player, ItemStack stack) {
        player.getInventory().selectedSlot = 0;
        player.getInventory().setStack(0, stack);
    }

    private static int count(ServerPlayerEntity player, Item item) {
        return player.getInventory().count(item);
    }

    private static List<String> ids(List<ShopEntry> entries) {
        return entries.stream().map(ShopEntry::id).toList();
    }

    /** Buys the row {@code entryId} of the player's own shop with {@code coins} in the purse. / 用 {@code coins} 金币购买玩家自己商店中的 {@code entryId} 条目。 */
    private static PlayerShopComponent buy(ServerPlayerEntity buyer, String entryId, int coins) {
        List<ShopEntry> entries = ShopUtils.getShopEntriesForPlayer(buyer);
        int row = ids(entries).indexOf(entryId);
        check(row >= 0, "the shop has the row " + entryId + ": " + ids(entries));
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(buyer);
        shop.initializeShop(entries);
        shop.setBalance(coins);
        shop.tryBuy(row);
        return shop;
    }

    private static ActionResult usesItem(ServerPlayerEntity player) {
        return UseItemCallback.EVENT.invoker().interact(player, player.getWorld(), Hand.MAIN_HAND).getResult();
    }

    private static ActionResult attacks(ServerPlayerEntity player, ServerPlayerEntity victim) {
        return AttackEntityCallback.EVENT.invoker().interact(player, player.getWorld(), Hand.MAIN_HAND, victim, null);
    }

    /** A right-click on a player as the server receives it, with the hit. / 服务端收到的对玩家的右键，带命中结果。 */
    private static ActionResult clicks(ServerPlayerEntity player, ServerPlayerEntity target) {
        return UseEntityCallback.EVENT.invoker().interact(player, player.getWorld(), Hand.MAIN_HAND, target,
                new EntityHitResult(target));
    }

    private static void select(ServerPlayerEntity player, int slot) {
        player.networkHandler.onUpdateSelectedSlot(new UpdateSelectedSlotC2SPacket(slot));
    }

    /** A slot click as the client sends it, with the handler's current revision. / 客户端发送的槽位点击，带界面处理器当前的修订号。 */
    private static void click(ServerPlayerEntity player, int slot, int button, SlotActionType action) {
        player.networkHandler.onClickSlot(new ClickSlotC2SPacket(player.currentScreenHandler.syncId,
                player.currentScreenHandler.getRevision(), slot, button, action, ItemStack.EMPTY,
                new Int2ObjectOpenHashMap<>()));
    }

    private static List<Packet<?>> sent(ServerPlayerEntity player) {
        return ((ListeningNetworkHandler) player.networkHandler).sent;
    }

    /** Every lock state the player was sent but the clock, oldest first. / 除时钟外发给该玩家的所有开锁状态，按时间顺序。 */
    private static List<HandcuffLockpickS2CPacket> lockStates(ServerPlayerEntity player) {
        List<HandcuffLockpickS2CPacket> states = new ArrayList<>();
        for (Packet<?> packet : sent(player)) {
            if (packet instanceof CustomPayloadS2CPacket custom
                    && custom.payload() instanceof HandcuffLockpickS2CPacket state
                    && state.status() != HandcuffLockpickS2CPacket.CLOCK) {
                states.add(state);
            }
        }
        return states;
    }

    private static HandcuffLockpickS2CPacket lockState(ServerPlayerEntity player) {
        List<HandcuffLockpickS2CPacket> states = lockStates(player);
        check(!states.isEmpty(), "the player was sent a lock state");
        return states.get(states.size() - 1);
    }

    private static boolean inNotch(HandcuffLockpickS2CPacket pin, int tick) {
        return HandcuffLockRules.sets(HandcuffLockRules.position(tick, pin.speed()), pin.target(), pin.width());
    }

    /**
     * One faked running round and its cast. Everything it changes is put back in {@link #restore}.
     * 一场伪造的进行中对局及其参与者。它改动的一切都在 {@link #restore} 中恢复。
     */
    private static final class Stage {
        final ServerWorld world;
        final GameWorldComponent game;
        final Vec3d centre;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> playerList;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;

        Stage(TestContext context) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            online = onlinePlayers(world);
            playerList = playerList(world);
            statusBefore = game.getGameStatus();
            centre = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(4, 2, 4)));
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        ServerPlayerEntity join(String name, Role role, double east, double south, @Nullable List<String> heard) {
            ServerPlayerEntity player = newPlayer(world, name, heard);
            player.setPosition(centre.add(east, 0.0, south));
            game.addRole(player, role);
            cast.add(player);
            check(world.spawnEntity(player) && world.getPlayers().contains(player), name + " is in the world");
            online.put(player.getUuid(), player);
            playerList.add(player);
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the faked round counts " + name + " as alive");
            return player;
        }

        /** Runs the lock's clock, as the end of {@code ticks} server ticks does. / 像 {@code ticks} 个服务端刻末那样推进锁的计时。 */
        void runLock(int ticks) {
            for (int i = 0; i < ticks; i++) {
                HandcuffLockpickService.tick(world.getServer());
            }
        }

        /**
         * Runs the clock, at least one tick, until the pick of the pin in {@code state} is inside its notch (or
         * outside it); returns the attempt's tick then.
         * 推进计时（至少一刻），直到 {@code state} 中那个弹子的拨片位于缺口之内（或之外）；返回此时尝试所处的刻。
         */
        int runLockUntil(HandcuffLockpickS2CPacket state, boolean inside) {
            int tick = state.elapsed();
            do {
                runLock(1);
                tick++;
                check(tick - state.elapsed() < 2 * HandcuffLockRules.CYCLE_TICKS_PER_SPEED * HandcuffLockRules.MAX_SPEED,
                        "the pick passes the notch within two cycles: " + state);
            } while (inNotch(state, tick) != inside);
            return tick;
        }

        /** As {@link #runLockUntil}, to the last tick of a pass through the notch. / 同 {@link #runLockUntil}，停在一次经过缺口的最后一刻。 */
        int runLockToLastTickInNotch(HandcuffLockpickS2CPacket state) {
            int tick = runLockUntil(state, true);
            while (inNotch(state, tick + 1)) {
                runLock(1);
                tick++;
            }
            return tick;
        }

        Box area() {
            return new Box(centre, centre).expand(24.0);
        }

        void restore() {
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                for (HandcuffLockpickS2CPacket state : lockStates(player)) {
                    HandcuffLockpickService.receive(player, HandcuffLockpickC2SPacket.close(state.session()));
                }
                HandcuffsService.clear(player);
                PlayerPsychoComponent.KEY.get(player).setPsychoTicks(0);
                world.getEntitiesByClass(PlayerBodyEntity.class, area(),
                        corpse -> !corpse.isRemoved() && uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
                online.remove(uuid, player);
                playerList.remove(player);
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static List<ServerPlayerEntity> playerList(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("players");
            field.setAccessible(true);
            return (List<ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("the player manager has no player list: " + e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> onlinePlayers(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("the player manager has no player map: " + e);
        }
    }

    private static ServerPlayerEntity newPlayer(ServerWorld world, String name, @Nullable List<String> heard) {
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-handcuffs-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new ListeningNetworkHandler(player, heard);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing; keeps every packet and the translation key of every chat or action-bar line. / 不发送；记下每个数据包以及每条文本的翻译键。 */
    private static final class ListeningNetworkHandler extends ServerPlayNetworkHandler {
        private final @Nullable List<String> heard;
        final List<Packet<?>> sent = new ArrayList<>();

        ListeningNetworkHandler(ServerPlayerEntity player, @Nullable List<String> heard) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
            this.heard = heard;
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            sent.add(packet);
            if (heard != null && packet instanceof GameMessageS2CPacket message
                    && message.content().getContent() instanceof TranslatableTextContent text) {
                heard.add(text.getKey());
            }
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
