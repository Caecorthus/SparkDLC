package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.client.inventory.armor.LimitedInventoryArmorLayout;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryRows;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryScope;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryShopGuard;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.ShopPurchase;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.TrainWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.util.ShopEntry;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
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
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * The two-row limited inventory ({@code inventory}, {@code client.inventory.armor}): the pure shift-click plans of the
 * 装备 panel, the second row included, and the purchase that is refused while the buyer holds a stack on the cursor.
 * The refusal is asked through Wathe's own {@code ShopPurchase.BEFORE} event, as {@code PlayerShopComponent.tryBuy}
 * asks it, with every listener of the mod on it. The harness is that of {@code KnifeBladeGameTest}: a real server
 * player that never joins, a faked running round, and a {@code finally} that puts every global back.
 * 两行受限物品栏（{@code inventory}、{@code client.inventory.armor}）：“装备”面板的纯 Shift 点击规划（含第二行），以及买家光标
 * 上拿着物品堆时被拒绝的购买。拒绝经由 Wathe 自身的 {@code ShopPurchase.BEFORE} 事件询问——与
 * {@code PlayerShopComponent.tryBuy} 的询问方式相同——并带上本模组挂在其上的全部监听器。测试支架沿用
 * {@code KnifeBladeGameTest}：从未加入的真实服务端玩家、伪造的进行中对局，并在 {@code finally} 中把所有全局状态恢复原状。
 */
public final class LimitedInventoryGameTest implements FabricGameTest {
    private static final int HEAD = 5;
    private static final int CHEST = 6;
    private static final int HEADSET = LimitedInventoryArmorLayout.HEADSET_SLOT_ID;

    /**
     * Shift-click plans. Between the hotbar and the 装备 panel it is one {@code SWAP}, as before. To and from the second
     * row (27-35) it is a move by pick-up clicks: an item lying there goes into the empty slot it belongs in, a worn
     * piece goes to the first empty second-row slot only when the hotbar has no room, and nothing is planned with a
     * stack on the cursor or for any other slot. Any other second-row item goes into the first empty hotbar slot by one
     * {@code SWAP}.
     * Shift 点击规划。快捷栏与“装备”面板之间仍是一次 {@code SWAP}。进出第二行（27-35）则是以拾取点击完成的移动：放在那里的
     * 物品进入属于它的空槽；已穿戴的物品只有在快捷栏没有空位时才移到第二行第一个空格；光标上有物品堆时，或对其他任何栏位，
     * 都不作规划。其他第二行物品以一次 {@code SWAP} 移到第一个空快捷栏格。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void shiftClickPlansReachTheSecondRow(TestContext context) {
        check(new LimitedInventoryArmorLayout.Swap(CHEST, 2)
                        .equals(LimitedInventoryArmorLayout.planShiftClick(38, true, CHEST, true, 0)),
                "a hotbar vest is equipped by one SWAP");
        check(new LimitedInventoryArmorLayout.Swap(CHEST, 4)
                        .equals(LimitedInventoryArmorLayout.planShiftClick(CHEST, true, -1, false, 4)),
                "a worn vest goes to the first empty hotbar slot by one SWAP");
        check(LimitedInventoryArmorLayout.planShiftClick(30, true, CHEST, true, 0) == null
                        && LimitedInventoryArmorLayout.planShiftClick(CHEST, true, -1, false, -1) == null,
                "a SWAP reaches neither the second row nor a full hotbar");

        check(new LimitedInventoryArmorLayout.Move(30, CHEST)
                        .equals(LimitedInventoryArmorLayout.planShiftMove(30, true, true, CHEST, -1, -1)),
                "a vest in the second row is moved into its empty armor slot");
        check(new LimitedInventoryArmorLayout.Move(27, HEADSET)
                        .equals(LimitedInventoryArmorLayout.planShiftMove(27, true, true, HEADSET, 3, 28)),
                "a headset item in the second row is moved into the empty headset slot");
        check(LimitedInventoryArmorLayout.planShiftMove(30, true, true, -1, 0, 31) == null,
                "a second-row item with no empty 装备 slot of its own is left to planSecondRowToHotbar");
        check(new LimitedInventoryArmorLayout.Move(HEAD, 29)
                        .equals(LimitedInventoryArmorLayout.planShiftMove(HEAD, true, true, -1, -1, 29)),
                "a worn helmet goes to the second row when the hotbar is full");
        check(new LimitedInventoryArmorLayout.Move(HEADSET, 35)
                        .equals(LimitedInventoryArmorLayout.planShiftMove(HEADSET, true, true, -1, -1, 35)),
                "so does the worn headset item");
        check(LimitedInventoryArmorLayout.planShiftMove(HEAD, true, true, -1, 2, 29) == null,
                "with room in the hotbar the SWAP plan takes the worn piece, not this one");
        check(LimitedInventoryArmorLayout.planShiftMove(HEAD, true, true, -1, -1, -1) == null,
                "with no shown room a worn piece is not moved");
        check(LimitedInventoryArmorLayout.planShiftMove(30, false, true, CHEST, -1, -1) == null
                        && LimitedInventoryArmorLayout.planShiftMove(30, true, false, CHEST, -1, -1) == null,
                "nothing is planned for an empty slot or with a stack on the cursor");
        check(LimitedInventoryArmorLayout.planShiftMove(38, true, true, CHEST, -1, 29) == null
                        && LimitedInventoryArmorLayout.planShiftMove(12, true, true, CHEST, -1, 29) == null
                        && LimitedInventoryArmorLayout.planShiftMove(30, true, true, 36, -1, 29) == null,
                "a hotbar slot, a hidden slot and a destination outside the 装备 panel are left alone");

        check(new LimitedInventoryArmorLayout.Swap(30, 0)
                        .equals(LimitedInventoryArmorLayout.planSecondRowToHotbar(30, true, true, 0)),
                "any other second-row item goes into the first empty hotbar slot by one SWAP");
        check(LimitedInventoryArmorLayout.planSecondRowToHotbar(30, true, true, -1) == null
                        && LimitedInventoryArmorLayout.planSecondRowToHotbar(30, false, true, 0) == null
                        && LimitedInventoryArmorLayout.planSecondRowToHotbar(30, true, false, 0) == null,
                "a full hotbar, an empty slot or a stack on the cursor stays a plain pick-up");
        check(LimitedInventoryArmorLayout.planSecondRowToHotbar(38, true, true, 0) == null
                        && LimitedInventoryArmorLayout.planSecondRowToHotbar(12, true, true, 0) == null
                        && LimitedInventoryArmorLayout.planSecondRowToHotbar(CHEST, true, true, 0) == null,
                "a hotbar, hidden or armor slot is not moved to the hotbar by this plan");

        check(LimitedInventoryRows.refusesPurchase(true, true) && !LimitedInventoryRows.refusesPurchase(true, false)
                        && !LimitedInventoryRows.refusesPurchase(false, true),
                "a purchase is refused only in the limited inventory with a stack on the cursor");
        context.complete();
    }

    /**
     * A living player of a running round, in survival with the train HUD on, holds a stack on the cursor: the purchase
     * is denied with the mod's own message before any other listener is asked. With the cursor empty, or outside the
     * limited inventory (the train HUD off), this guard says nothing.
     * 进行中对局里的一名存活玩家，生存模式、列车 HUD 开启，光标上拿着物品堆：购买在询问其他任何监听器之前就被拒绝，并给出
     * 本模组自己的提示。光标为空，或不在受限物品栏中（列车 HUD 关闭）时，这道限制不作任何表示。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPurchaseWithAStackOnTheCursorIsRefused(TestContext context) {
        ServerWorld world = context.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        TrainWorldComponent train = TrainWorldComponent.KEY.get(world);
        GameWorldComponent.GameStatus statusBefore = game.getGameStatus();
        boolean hudBefore = train.hasHud();
        ServerPlayerEntity buyer = newPlayer(context, "buyer");
        ShopEntry entry = new ShopEntry(new ItemStack(Items.STICK), 10, ShopEntry.Type.TOOL);
        try {
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            game.addRole(buyer, WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            train.setHud(true);
            check(GameFunctions.isPlayerPlayingAndAlive(buyer) && LimitedInventoryScope.appliesTo(buyer),
                    "the buyer is alive in the round and uses the limited inventory");

            check(!LimitedInventoryShopGuard.refuses(buyer) && !deniedForHeldStack(buyer, entry),
                    "with an empty cursor the guard says nothing");

            buyer.currentScreenHandler.setCursorStack(new ItemStack(Items.PAPER));
            check(LimitedInventoryShopGuard.refuses(buyer), "a stack on the cursor refuses a purchase");
            ShopPurchase.PurchaseResult result = ShopPurchase.BEFORE.invoker().beforePurchase(buyer, entry, 0);
            check(result != null && !result.allowed()
                            && LimitedInventoryShopGuard.HELD_STACK_KEY.equals(result.denyReason()),
                    "the purchase is denied with the held-stack message: " + result);
            check(buyer.currentScreenHandler.getCursorStack().isOf(Items.PAPER)
                            && buyer.getInventory().isEmpty(),
                    "the refusal moves nothing");

            train.setHud(false);
            check(!LimitedInventoryScope.appliesTo(buyer) && !LimitedInventoryShopGuard.refuses(buyer)
                            && !deniedForHeldStack(buyer, entry),
                    "outside the limited inventory the guard says nothing");
        } finally {
            buyer.currentScreenHandler.setCursorStack(ItemStack.EMPTY);
            if (train.hasHud() != hudBefore) {
                train.setHud(hudBefore);
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            game.getRoles().remove(buyer.getUuid());
            game.getGameProfiles().remove(buyer.getUuid());
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(buyer.getUuid());
        }
        context.complete();
    }

    private static boolean deniedForHeldStack(ServerPlayerEntity buyer, ShopEntry entry) {
        ShopPurchase.PurchaseResult result = ShopPurchase.BEFORE.invoker().beforePurchase(buyer, entry, 0);
        return result != null && LimitedInventoryShopGuard.HELD_STACK_KEY.equals(result.denyReason());
    }

    /** See {@code BodyDamageGameTest#newPlayer}. / 见 {@code BodyDamageGameTest#newPlayer}。 */
    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-limited-inventory-" + name)
                .getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据；其父类会把它设为该玩家的处理器。 */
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
