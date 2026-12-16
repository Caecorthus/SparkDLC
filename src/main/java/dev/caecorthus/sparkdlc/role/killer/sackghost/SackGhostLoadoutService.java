/*
 * Derived from StarRailExpress MaChenXuRoleData (initializeRound) at commit 0b90bbf (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.sackghost;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryScope;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * The Sack Ghost's starting kit (StarRailExpress {@code initializeRound}): the balance SET to
 * {@link SackGhostRules#START_BALANCE} coins, whatever the round gave before, and one Veil and one Push. Handed out by
 * {@link SackGhostService#startRound} at the two moments a player starts as a Sack Ghost (the round start on final
 * roles, and a role assignment in a running round), never again; only the two arts come back with a ghost that stands up
 * again in a Rain-Prayer Village round ({@link #grantArts}). Server only.
 *
 * <p>The balance is a grant, not income: {@code setBalance} never reaches the killer team purse (only
 * {@code addToBalance} does), so the ghost's 50 coins are its own, as StarRailExpress has them. The coin HUD needs
 * nothing here: the ghost is a Wathe-native killer with a shop, which is what Wathe shows the coins for.</p>
 *
 * <p>"Holds none of that art" is the only guard of the two arts, so a repeated assignment never adds a second one.
 * Nothing is ever taken away, and an art works for whoever holds it (iron rule "items are never bound to a role"):
 * the role only decides who is handed one. Also the one place that puts an art into an inventory for the role
 * ({@link #deliver}, which the draw uses too).</p>
 *
 * 布袋鬼的开局物资（StarRailExpress 的 {@code initializeRound}）：把余额<b>设为</b> {@link SackGhostRules#START_BALANCE} 金币（无论对局
 * 此前给了多少），外加一件鬼遮眼与一件推走。由 {@link SackGhostService#startRound} 在玩家以布袋鬼身份开始的两个时刻发放（开局时按
 * 最终身份、对局进行中被分配为该职业），此后不再发放；只有两件诡物会随在祈雨村对局中重新站起的
 * 布袋鬼再次发放（{@link #grantArts}）。仅服务端。
 *
 * <p>余额是发放而不是收入：{@code setBalance} 不会进入杀手团队资金（只有 {@code addToBalance} 会），因此这 50 金币属于布袋鬼自己，
 * 与 StarRailExpress 一致。金币 HUD 在此无需处理：布袋鬼是带商店的 Wathe 原生杀手，Wathe 正是为这样的玩家显示金币。</p>
 *
 * <p>“身上没有该种诡物”是两件诡物唯一的判定，因此重复分配不会多给一件。从不收走任何东西，诡物对任何持有者都有效（铁令“物品永远不
 * 绑定角色”）：职业只决定发给谁。这里也是职业把诡物放进物品栏的唯一位置（{@link #deliver}，抽取同样使用它）。</p>
 */
public final class SackGhostLoadoutService {
    private SackGhostLoadoutService() {
    }

    /**
     * Hands {@code ghost} the starting kit; the caller has checked the role and the moment.
     * 向 {@code ghost} 发放开局物资；职业与时机由调用方检查。
     */
    static void grant(ServerPlayerEntity ghost) {
        PlayerShopComponent.KEY.get(ghost).setBalance(SackGhostRules.START_BALANCE);
        grantArts(ghost);
    }

    /**
     * The arts of the kit alone, each only if missing: for a ghost that comes back in a Rain-Prayer Village round,
     * whose death took them while its coins stay.
     * 仅开局物资中的诡物，各自只在缺少时发放：供祈雨村对局中归来的布袋鬼使用，它的死亡带走了诡物，而金币仍在。
     */
    public static void grantArts(ServerPlayerEntity ghost) {
        boolean changed = grantIfMissing(ghost, GhostArt.VEIL);
        changed |= grantIfMissing(ghost, GhostArt.PUSH);
        if (changed) {
            sendInventory(ghost);
        }
    }

    private static boolean grantIfMissing(ServerPlayerEntity ghost, GhostArt art) {
        Item item = SparkDlcItems.ghostArt(art);
        if (ghost.getInventory().contains(stack -> stack.isOf(item))) {
            return false;
        }
        // The kit is never lost: with every shown slot taken it goes to any free slot, even a hidden one of the
        // limited inventory (the draw, which may refuse, never does that).
        // 开局物资绝不丢失：显示栏位全满时放进任意空栏位，即使是受限物品栏的隐藏栏位（可以拒绝的抽取从不这样做）。
        ItemStack stack = new ItemStack(item);
        return deliver(ghost, stack) || ghost.getInventory().insertStack(stack);
    }

    /**
     * Puts an art where its new holder can reach it: a shown slot first (the hotbar, then the limited inventory's
     * second row). While the limited inventory applies nothing else will do, because its other main slots are hidden;
     * elsewhere any free slot is fine. False when it fits nowhere: the caller then spends nothing.
     * 把诡物放到新持有者拿得到的位置：优先显示栏位（快捷栏，再受限物品栏第二行）。受限物品栏生效时只能放在这些位置，因为其余主背包
     * 栏位是隐藏的；其他情况下任何空栏位都可以。放不下时返回 false：调用方随之不做任何消耗。
     */
    static boolean deliver(ServerPlayerEntity player, ItemStack stack) {
        if (LimitedInventoryDelivery.insertInShownSlot(player, stack)) {
            return true;
        }
        PlayerInventory inventory = player.getInventory();
        return !LimitedInventoryScope.appliesTo(player) && inventory.insertStack(stack);
    }

    /** Tells the client what {@link #deliver} changed. / 把 {@link #deliver} 造成的变化告知客户端。 */
    static void sendInventory(ServerPlayerEntity player) {
        player.getInventory().markDirty();
        player.currentScreenHandler.sendContentUpdates();
    }
}
