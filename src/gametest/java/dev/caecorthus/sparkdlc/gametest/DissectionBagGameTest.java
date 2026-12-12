package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.component.WraithPlayerComponent;
import dev.caecorthus.sparkdlc.component.WraithRoundComponent;
import dev.caecorthus.sparkdlc.item.dissectionbag.DissectionBagService;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.net.OpenDissectionBagS2CPacket;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decree;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeDomainService;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decrees;
import dev.caecorthus.sparkdlc.role.civilian.junker.JunkerLoot;
import dev.caecorthus.sparkdlc.role.civilian.junker.JunkerLootWorldComponent;
import dev.caecorthus.sparkdlc.role.civilian.junker.JunkerService;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithSettings;
import dev.caecorthus.sparkdlc.role.special.wraith.conversion.WraithConversion;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.common.CustomPayloadS2CPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import dev.caecorthus.sparkdlc.role.SparkDlcRoleRegistry;
import dev.caecorthus.sparkdlc.role.civilian.junker.JunkerPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.junker.JunkerRules;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.util.ShopEntry;
import dev.doctor4t.wathe.util.ShopUtils;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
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
 * The 解剖袋 Dissection Bag works for whoever holds it (owner 2026-12-01: a standalone item is never bound to a role):
 * a plain Civilian, never a Ragpicker, uses it through its real server entries in a faked running round. The
 * right-click on a corpse sends the corpse's stacks and spends nothing; the pick moves exactly the chosen stack out of
 * the dead player's inventory into the holder's hotbar, marked as loot, and spends the bag, without touching the
 * corpse's "already searched" flag. Gates that stay: a dead holder, a bag that is not in the main hand, a corpse out
 * of reach, a stack the corpse no longer has, a full hotbar (unless the last bag frees its own slot), an empty corpse.
 *
 * <p>The harness is that of {@code AnyHolderFiveItemsGameTest}: real server players that never join, put into the
 * world and listed as online for the test's span (the corpse ledger asks the player manager for the dead owner); one
 * server task per test and a {@code finally} that puts every global back.</p>
 *
 * 解剖袋谁持有谁能用（所有者 2026-12-01：单独作为物品的东西永远不绑定角色）：在伪造的进行中对局里，由一名普通平民（绝不是
 * 拾荒者）经其真实的服务端入口使用。对尸体右键会发来尸体上的物品且不消耗任何东西；拿取则把选中的那一组物品从死者背包移到
 * 持有者的快捷栏、标记为战利品并消耗袋子，且不碰尸体的“已搜刮”标记。保留下来的门槛：已死亡的持有者、不在主手的袋子、超出
 * 距离的尸体、尸体上已不存在的物品、已满的快捷栏（除非最后一个袋子让出自己的格子）、空尸体。
 *
 * <p>测试支架沿用 {@code AnyHolderFiveItemsGameTest}：从未加入的真实服务端玩家，被放入世界并在测试期间列为在线（尸体记录会向
 * 玩家管理器询问死者）；每个测试一个服务器任务，并在 {@code finally} 中把所有全局状态恢复原状。</p>
 */
public final class DissectionBagGameTest implements FabricGameTest {
    private static final String FOUND = "tip.sparkdlc.ragpicker.found";
    private static final String EMPTY = "tip.sparkdlc.ragpicker.empty";
    private static final String HOTBAR_FULL = "tip.sparkdlc.ragpicker.hotbar_full";

    /**
     * A Civilian opens a corpse with the bag and takes the stack they chose; every refusal before it costs nothing.
     * 平民用解剖袋打开尸体并拿走自己选的那组物品；此前的每次拒绝都不消耗任何东西。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianTakesTheChosenStackFromACorpse(TestContext context) {
        Stage stage = new Stage(context);
        try {
            Listener ears = new Listener();
            ServerPlayerEntity user = stage.join("db_user", WatheRoles.CIVILIAN, -1.0, 0.0, ears);
            ServerPlayerEntity dead = stage.join("db_dead", WatheRoles.CIVILIAN, 1.0, 0.0, null);
            GameFunctions.killPlayer(dead, true, null, GameConstants.DeathReasons.GUN);
            PlayerBodyEntity body = stage.bodyOf(dead);
            check(stage.game.isPlayerDead(dead.getUuid()) && dead.isSpectator(), "the victim is dead and spectating");
            // What the corpse holds is the dead player's live inventory. / 尸体持有的就是死者的实时背包。
            dead.getInventory().clear();
            dead.getInventory().setStack(0, new ItemStack(Items.APPLE, 2));
            dead.getInventory().setStack(4, new ItemStack(Items.BREAD));
            JunkerLootWorldComponent ledger = JunkerLootWorldComponent.KEY.get(stage.world);
            check(!ledger.wasSearched(dead.getUuid()), "the corpse starts unsearched");

            Item bagItem = SparkDlcItems.dissectionBag();
            ItemStack bag = new ItemStack(bagItem);
            hold(user, bag);

            // A dead holder opens nothing. / 已死亡的持有者打不开任何东西。
            stage.game.markPlayerDead(user.getUuid());
            ActionResult refused = bagItem.useOnEntity(bag, user, body, Hand.MAIN_HAND);
            check(refused == ActionResult.PASS && ears.views.isEmpty() && ears.heard.isEmpty() && bag.getCount() == 1,
                    "a dead holder opens nothing: " + refused + " " + ears.heard);
            DissectionBagService.pick(user, body.getUuid(), new ItemStack(Items.APPLE, 2));
            check(countOf(dead, Items.APPLE) == 2 && bag.getCount() == 1, "and takes nothing");
            stage.alive(user);

            // 禁止使用物品 (Decree Mage, 2026-12-09): a bound holder may not use the bag, and a pick from a screen opened
            // earlier takes nothing and keeps the bag. / “禁止使用物品”（律令法师，2026-12-09）：被约束的持有者不能使用解剖袋，
            // 此前打开的界面里的拿取什么也拿不到，袋子保留。
            DecreeDomainService.cast(user, Decree.ITEM_USE);
            check(Decrees.isRestricted(user, Decree.ITEM_USE) && !DissectionBagService.mayUse(user),
                    "a holder bound by 禁止使用物品 may not use the bag");
            check(bagItem.useOnEntity(bag, user, body, Hand.MAIN_HAND) == ActionResult.PASS && ears.views.isEmpty(),
                    "and opens nothing");
            DissectionBagService.pick(user, body.getUuid(), new ItemStack(Items.APPLE, 2));
            check(countOf(dead, Items.APPLE) == 2 && bag.getCount() == 1, "the bound holder's pick takes nothing");
            check(ears.heard.contains(Decrees.BLOCKED_KEY), "and the holder is told: " + ears.heard);
            DecreeDomainService.end(user.getUuid());
            DecreeDomainService.tick(stage.world);
            check(DissectionBagService.mayUse(user), "free again once the domain is gone");
            ears.heard.clear();

            // The off hand never opens it. / 副手永远打不开。
            check(bagItem.useOnEntity(bag, user, body, Hand.OFF_HAND) == ActionResult.PASS && ears.views.isEmpty(),
                    "the off hand opens nothing");

            // The open: the corpse's stacks, nothing spent. / 打开：收到尸体上的物品，不消耗任何东西。
            ActionResult opened = bagItem.useOnEntity(bag, user, body, Hand.MAIN_HAND);
            check(opened == ActionResult.SUCCESS && ears.views.size() == 1 && bag.getCount() == 1,
                    "a Civilian's bag opens the corpse and is kept: " + opened + " " + ears.views.size());
            OpenDissectionBagS2CPacket view = ears.views.get(0);
            check(view.bodyUuid().equals(body.getUuid()) && view.stacks().size() == 2
                            && ItemStack.areEqual(view.stacks().get(0), new ItemStack(Items.APPLE, 2))
                            && ItemStack.areEqual(view.stacks().get(1), new ItemStack(Items.BREAD)),
                    "the view names the corpse and lists both stacks: " + view.stacks());
            check(countOf(dead, Items.APPLE) == 2 && countOf(dead, Items.BREAD) == 1, "looking takes nothing");

            // A stack the corpse does not hold: nothing taken, the corpse is shown again. / 尸体上没有的物品：不拿走任何东西，重新展示尸体。
            DissectionBagService.pick(user, body.getUuid(), new ItemStack(Items.APPLE, 1));
            check(bag.getCount() == 1 && countOf(dead, Items.APPLE) == 2 && ears.views.size() == 2
                    && ears.heard.isEmpty(), "a stale pick costs nothing and refreshes the view: " + ears.heard);

            // Out of reach: silence. / 超出距离：没有任何反应。
            Vec3d near = user.getPos();
            user.setPosition(near.add(-DissectionBagService.REACH - 1.0, 0.0, 0.0));
            DissectionBagService.pick(user, body.getUuid(), new ItemStack(Items.BREAD));
            check(bag.getCount() == 1 && countOf(dead, Items.BREAD) == 1 && ears.heard.isEmpty(),
                    "a corpse out of reach gives nothing");
            user.setPosition(near);

            // The bag put away: silence. / 袋子不在主手：没有任何反应。
            user.getInventory().selectedSlot = 5;
            DissectionBagService.pick(user, body.getUuid(), new ItemStack(Items.BREAD));
            check(bag.getCount() == 1 && countOf(dead, Items.BREAD) == 1 && ears.heard.isEmpty(),
                    "a bag that is not in the main hand takes nothing");
            user.getInventory().selectedSlot = 0;

            // The pick: exactly the chosen stack, marked, and the bag is spent. / 拿取：正是选中的那组物品，带标记，袋子被消耗。
            DissectionBagService.pick(user, body.getUuid(), new ItemStack(Items.BREAD));
            ItemStack got = user.getInventory().getStack(1);
            check(got.isOf(Items.BREAD) && got.getCount() == 1 && JunkerLoot.isLoot(got),
                    "the chosen stack is in the first empty hotbar slot, marked as loot: " + got);
            check(bag.isEmpty() && user.getInventory().getStack(0).isEmpty(), "the bag is spent");
            check(countOf(dead, Items.BREAD) == 0 && countOf(dead, Items.APPLE) == 2,
                    "the dead player lost that stack and only that stack");
            check(ears.heard.equals(List.of(FOUND)), "the holder is told what was found: " + ears.heard);
            check(!ledger.wasSearched(dead.getUuid()), "the bag never marks the corpse as searched");
            check(stage.game.getRole(user) == WatheRoles.CIVILIAN, "the user's role is untouched");

            // A full hotbar refuses while the bag would stay in its slot... / 快捷栏已满且袋子仍会留在格子里时拒绝……
            ears.heard.clear();
            for (int slot = 1; slot < 9; slot++) {
                user.getInventory().setStack(slot, new ItemStack(Items.STICK));
            }
            ItemStack twoBags = new ItemStack(bagItem, 2);
            hold(user, twoBags);
            DissectionBagService.pick(user, body.getUuid(), new ItemStack(Items.APPLE, 2));
            check(ears.heard.equals(List.of(HOTBAR_FULL)) && twoBags.getCount() == 2 && countOf(dead, Items.APPLE) == 2,
                    "a full hotbar keeps the bag and the corpse's stack: " + ears.heard);

            // ...and the last bag hands its own slot to the loot. / ……而最后一个袋子把自己的格子让给战利品。
            ears.heard.clear();
            ItemStack lastBag = new ItemStack(bagItem);
            hold(user, lastBag);
            DissectionBagService.pick(user, body.getUuid(), new ItemStack(Items.APPLE, 2));
            ItemStack inBagSlot = user.getInventory().getStack(0);
            check(lastBag.isEmpty() && inBagSlot.isOf(Items.APPLE) && inBagSlot.getCount() == 2
                            && JunkerLoot.isLoot(inBagSlot) && countOf(dead, Items.APPLE) == 0
                            && ears.heard.equals(List.of(FOUND)),
                    "the last bag's slot takes the loot: " + inBagSlot + " " + ears.heard);

            // An empty corpse: a line on the action bar, no screen, the bag is kept. / 空尸体：动作栏提示，不开界面，袋子保留。
            ears.heard.clear();
            int viewsBefore = ears.views.size();
            ItemStack spare = new ItemStack(bagItem);
            hold(user, spare);
            ActionResult empty = bagItem.useOnEntity(spare, user, body, Hand.MAIN_HAND);
            check(empty == ActionResult.SUCCESS && ears.heard.equals(List.of(EMPTY)) && ears.views.size() == viewsBefore
                    && spare.getCount() == 1, "an empty corpse opens no screen and keeps the bag: " + ears.heard);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * The Ragpicker's own half of the 2026-12-09 buff, on a real server player: one carried loot stack does not block
     * the search and two do; sneak + right-click at air trades the whole held loot stack for 50 coins once (another
     * role's same click passes and pays nothing); the shop holds the cooldown cut and the bag, the cut takes 30 s off
     * for 50 coins, and with no cooldown left it is refused for free.
     * 2026-12-09 加强中属于拾荒者自己的部分，用真实的服务端玩家检验：带 1 组战利品不挡搜刮，带 2 组才挡；潜行对空气右键把
     * 手上整组战利品一次换成 50 金币（其他职业同样的点击原样放行、不给钱）；商店里有冷却缩减与解剖袋，缩减花 50 金币减 30 秒，
     * 已无冷却时免费拒绝。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRagpickerCarriesTwoTradesLootInAndCutsTheCooldown(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity picker = stage.join("db_picker", SparkDlcRoleRegistry.ragpicker(), -1.0, 0.0, null);
            ServerPlayerEntity other = stage.join("db_other", WatheRoles.CIVILIAN, 1.0, 0.0, null);

            // Carry limit. / 携带上限。
            ItemStack first = new ItemStack(Items.STICK, 3);
            JunkerLoot.mark(first);
            hold(picker, first);
            check(JunkerLoot.findBlockingLoot(picker) == null, "one carried loot stack does not block the search");
            ItemStack second = new ItemStack(Items.BREAD);
            JunkerLoot.mark(second);
            picker.getInventory().setStack(5, second);
            check(JunkerLoot.findBlockingLoot(picker) == first, "two carried loot stacks block it");

            // Trade-in. / 换金币。
            PlayerShopComponent purse = PlayerShopComponent.KEY.get(picker);
            purse.setBalance(0);
            picker.setPitch(-90.0F);
            picker.setSneaking(true);
            UseItemCallback.EVENT.invoker().interact(picker, stage.world, Hand.MAIN_HAND);
            check(first.isEmpty() && picker.getMainHandStack().isEmpty(), "the whole held stack is gone: " + first);
            check(purse.getBalance() == JunkerRules.LOOT_TRADE_IN_COINS && purse.getBalance() == 50,
                    "one trade-in pays 50 once, whatever the count: " + purse.getBalance());
            check(JunkerLoot.findBlockingLoot(picker) == null, "and frees a carry slot");
            picker.setSneaking(false);

            ItemStack held = new ItemStack(Items.STICK, 3);
            JunkerLoot.mark(held);
            hold(other, held);
            PlayerShopComponent otherPurse = PlayerShopComponent.KEY.get(other);
            otherPurse.setBalance(0);
            other.setPitch(-90.0F);
            other.setSneaking(true);
            UseItemCallback.EVENT.invoker().interact(other, stage.world, Hand.MAIN_HAND);
            check(held.getCount() == 3 && otherPurse.getBalance() == 0,
                    "another role's click trades nothing: " + held + " " + otherPurse.getBalance());

            // Shop. / 商店。
            List<String> ids = ShopUtils.getShopEntriesForPlayer(picker).stream().map(ShopEntry::id).toList();
            check(ids.equals(List.of(JunkerRules.COOLDOWN_CUT_ENTRY_ID, JunkerRules.DISSECTION_BAG_ENTRY_ID)),
                    "the Ragpicker's shop: " + ids);
            check(ShopUtils.getShopEntriesForPlayer(other).stream().map(ShopEntry::id)
                    .noneMatch(id -> id.equals(JunkerRules.COOLDOWN_CUT_ENTRY_ID)
                            || id.equals(JunkerRules.DISSECTION_BAG_ENTRY_ID)), "a Civilian's shop has neither row");
            JunkerPlayerComponent skill = JunkerPlayerComponent.KEY.get(picker);
            long now = stage.world.getTime();
            skill.setSearchReadyTick(now + JunkerRules.SEARCH_COOLDOWN_TICKS);
            check(skill.searchCooldownRemainingTicks(now) == 70 * 20, "a search cools down for 70 s");
            purse.setBalance(100);
            purse.tryBuy(0);
            check(skill.searchCooldownRemainingTicks(now) == 40 * 20 && purse.getBalance() == 50,
                    "the cut takes 30 s off for 50 coins: " + skill.searchCooldownRemainingTicks(now) + " "
                            + purse.getBalance());
            skill.setSearchReadyTick(now);
            purse.tryBuy(0);
            check(purse.getBalance() == 50 && skill.getSearchReadyTick() == now,
                    "with no cooldown left the cut is refused for free: " + purse.getBalance());
        } finally {
            stage.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void ragpickerSearchesTheOriginalBodyAfterWraithConversion(TestContext context) {
        for (boolean convert : new boolean[]{false, true}) {
            Stage stage = new Stage(context);
            WraithRoundComponent round = WraithRoundComponent.KEY.get(stage.world);
            JunkerLootWorldComponent ledger = JunkerLootWorldComponent.KEY.get(stage.world);
            try {
                round.beginRound(20, new WraithSettings(convert ? 100 : 0, 1, 2));
                String tag = convert ? "w" : "d";
                ServerPlayerEntity killer = stage.join("loot_k" + tag, WatheRoles.KILLER, 0, 2, null);
                ServerPlayerEntity picker = stage.join("loot_p" + tag, SparkDlcRoleRegistry.ragpicker(), -1.6, 0, null);
                ServerPlayerEntity owner = stage.join("loot_v" + tag, WatheRoles.CIVILIAN, 0, 0, null);
                UUID uuid = owner.getUuid();
                JunkerPlayerComponent skill = JunkerPlayerComponent.KEY.get(picker);
                skill.reset(0);
                owner.getInventory().setStack(2, new ItemStack(Items.DIAMOND));
                owner.getInventory().setStack(3, new ItemStack(Items.APPLE, 2));
                GameFunctions.killPlayer(owner, true, killer, GameConstants.DeathReasons.KNIFE);
                // Drain the two actual end-of-tick listeners in registration order. / 按注册顺序执行两个真实刻末监听。
                var activate = WraithConversion.class.getDeclaredMethod("finishActivations", MinecraftServer.class);
                activate.setAccessible(true);
                activate.invoke(null, stage.world.getServer());
                var snapshots = JunkerService.class.getDeclaredMethod("takePendingSnapshots");
                snapshots.setAccessible(true);
                snapshots.invoke(null);
                check(WraithPlayerComponent.KEY.get(owner).isActive() == convert, "expected Wraith conversion");
                PlayerBodyEntity body = stage.bodyOf(owner);
                if (convert) {
                    check(countOf(owner, Items.DIAMOND) == 0, "the Wraith does not keep the original items");
                    owner.getInventory().setStack(0, new ItemStack(Items.DIAMOND));
                    owner.getInventory().setStack(1, new ItemStack(Items.EMERALD));
                    ledger.refreshSnapshot(owner);
                    stage.online.remove(uuid);
                    NbtCompound saved = new NbtCompound();
                    ledger.writeToNbt(saved, stage.world.getRegistryManager());
                    ledger.readFromNbt(saved, stage.world.getRegistryManager());
                }
                check(ledger.listLoot(uuid).size() == 2 && ledger.hasLoot(uuid), "two original stacks on the corpse");
                ItemStack apples = new ItemStack(Items.APPLE, 2);
                check(ItemStack.areEqual(ledger.takeLoot(uuid, apples), apples)
                                && ledger.takeLoot(uuid, apples).isEmpty(),
                        "the bag can take the original apples once, including while the Wraith is offline");
                stage.online.put(uuid, owner);
                picker.setPosition(body.getPos().add(0, 0, -1.5));
                Vec3d delta = body.getBoundingBox().getCenter().subtract(picker.getEyePos());
                picker.setYaw((float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90));
                picker.setPitch((float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalLength())));
                picker.prevYaw = picker.getYaw();
                picker.prevPitch = picker.getPitch();
                JunkerService.handleSearchRequest(picker, body.getUuid());
                check(skill.isSearching(), "a real search starts on the corpse");
                for (int i = 0; i < JunkerRules.SEARCH_TICKS_REQUIRED; i++) skill.serverTick();
                check(ledger.wasSearched(uuid) && !ledger.hasLoot(uuid) && countOf(picker, Items.DIAMOND) == 1,
                        "one search transfers the last item and exhausts the corpse");
                ledger.applyPendingRemovals(owner);
                check(countOf(owner, Items.DIAMOND) == (convert ? 1 : 0)
                                && countOf(owner, Items.EMERALD) == (convert ? 1 : 0),
                        "a Wraith's new inventory never pays for the original items");
            } catch (ReflectiveOperationException failure) {
                throw new AssertionError(failure);
            } finally {
                round.clearRound();
                ledger.reset();
                stage.restore();
            }
        }
        context.complete();
    }

    private static int countOf(ServerPlayerEntity player, Item item) {
        return player.getInventory().count(item);
    }

    private static void hold(ServerPlayerEntity player, ItemStack stack) {
        player.getInventory().selectedSlot = 0;
        player.getInventory().setStack(0, stack);
    }

    /** What the server sent one player: action-bar / chat keys and bag views. / 服务端发给某位玩家的内容：动作栏 / 聊天的翻译键与解剖袋视图。 */
    private static final class Listener {
        final List<String> heard = new ArrayList<>();
        final List<OpenDissectionBagS2CPacket> views = new ArrayList<>();
    }

    /**
     * One faked running round and its cast. Everything it changes is put back in {@link #restore}.
     * 一场伪造的进行中对局及其参与者。它改动的一切都在 {@link #restore} 中恢复。
     */
    private static final class Stage {
        final ServerWorld world;
        final GameWorldComponent game;
        /** Feet of a player at the middle of the test structure. / 位于测试结构中央的玩家脚底位置。 */
        final Vec3d centre;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;

        Stage(TestContext context) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            online = onlinePlayers(world);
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

        /**
         * A living participant standing {@code east} / {@code south} of the centre, in the world and listed as online.
         * 一名存活的参与者，站在中央以东 {@code east}、以南 {@code south} 处，位于世界中并被列为在线。
         */
        ServerPlayerEntity join(String name, Role role, double east, double south, @Nullable Listener ears) {
            ServerPlayerEntity player = newPlayer(world, name, ears);
            player.setPosition(centre.add(east, 0.0, south));
            game.addRole(player, role);
            cast.add(player);
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the faked round counts " + name + " as alive");
            check(world.spawnEntity(player) && world.getPlayers().contains(player), name + " is in the world");
            online.put(player.getUuid(), player);
            return player;
        }

        /** Takes a player off Wathe's dead list. / 把玩家移出 Wathe 的死亡名单。 */
        void alive(ServerPlayerEntity player) {
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the player is alive again");
        }

        PlayerBodyEntity bodyOf(ServerPlayerEntity player) {
            List<PlayerBodyEntity> bodies = bodiesOf(player);
            check(bodies.size() == 1, "one corpse of " + player.getGameProfile().getName() + ": " + bodies.size());
            return bodies.get(0);
        }

        List<PlayerBodyEntity> bodiesOf(ServerPlayerEntity player) {
            UUID uuid = player.getUuid();
            return world.getEntitiesByClass(PlayerBodyEntity.class, new Box(centre, centre).expand(24.0),
                    corpse -> !corpse.isRemoved() && uuid.equals(corpse.getPlayerUuid()));
        }

        void restore() {
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                bodiesOf(player).forEach(Entity::discard);
                player.getInventory().clear();
                online.remove(uuid, player);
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

    /**
     * Vanilla's map of online players by UUID ({@code PlayerManager.getPlayer} reads it); see
     * {@code ProjectileBodyHitGameTest#onlinePlayers}. Read by its dev-runtime name; this source set never ships.
     * 原版按 UUID 索引的在线玩家表（{@code PlayerManager.getPlayer} 读取它）；见 {@code ProjectileBodyHitGameTest#onlinePlayers}。
     * 按开发运行时的名称读取；本源码集从不发布。
     */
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

    /**
     * A new server player, connected through a handler that sends nothing; with {@code ears} it keeps what it is sent.
     * See {@code BodyDamageGameTest#newPlayer}.
     * 一名新的服务端玩家，经由不发送任何数据的处理器连接；给出 {@code ears} 时记下发给它的内容。见
     * {@code BodyDamageGameTest#newPlayer}。
     */
    private static ServerPlayerEntity newPlayer(ServerWorld world, String name, @Nullable Listener ears) {
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-dissection-bag-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new ListeningNetworkHandler(player, ears);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据；其父类会把它设为该玩家的处理器。 */
    private static final class ListeningNetworkHandler extends ServerPlayNetworkHandler {
        private final @Nullable Listener ears;

        ListeningNetworkHandler(ServerPlayerEntity player, @Nullable Listener ears) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
            this.ears = ears;
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (ears == null) {
                return;
            }
            if (packet instanceof GameMessageS2CPacket message
                    && message.content().getContent() instanceof TranslatableTextContent text) {
                ears.heard.add(text.getKey());
            } else if (packet instanceof CustomPayloadS2CPacket custom
                    && custom.payload() instanceof OpenDissectionBagS2CPacket view) {
                ears.views.add(view);
            }
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
