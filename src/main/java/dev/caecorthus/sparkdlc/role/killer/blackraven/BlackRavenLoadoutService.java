package dev.caecorthus.sparkdlc.role.killer.blackraven;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.role.killer.blackraven.disguise.BlackRavenActingRole;
import dev.caecorthus.sparkdlc.role.killer.blackraven.disguise.BlackRavenDisguiseComponent;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import java.util.UUID;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Owns assignment, cleanup, and one-copy restoration of Black Raven's starting items (blade, ledger, Raven Mask), plus
 * the police revolver it grants on assignment. Owner 2026-12-01: the ledger and the mask are bound to the holder's
 * life, never to the role; a role change takes neither ({@link #removeFeatherBlades} is all it removes), and only the
 * holder's death, the reset and the round end strip them.
 * 负责黑羽鸦开局物品（羽刃、账本、鸦羽假面）的发放、清理与单份补回，以及分配时发放的警察左轮。所有者 2026-12-01：
 * 感知册与假面只绑定持有者的生命，从不绑定职业；换职业不收走它们（只经 {@link #removeFeatherBlades} 收走羽刃），
 * 只有持有者死亡、重置与局末才清除。
 */
public final class BlackRavenLoadoutService {
    private BlackRavenLoadoutService() {
    }

    public static void assignForRole(ServerPlayerEntity player, Role role) {
        if (!BlackRavenRules.isBlackRaven(role)) {
            return;
        }
        removeOwnedItems(player);
        // The role's own copy: a re-assigned Raven starts from one blade. / 职业自己的那一份：被重新指定的黑羽鸦从一把羽刃开始。
        removeFeatherBlades(player);
        // Police kit (plan v2 §3.1): a Wathe revolver only when none is held anywhere (a forced re-assign has already
        // returned the stashed one). At round start this runs from RoleAssigned inside initializeGame, before Wathe
        // writes its per-Item 60 s revolver cooldown, so the grant shares it like every other police revolver. The
        // plain insertStack keeps the Impostor trait's free-gun refusal, which is deliberately not bypassed.
        // 警察套装（计划 v2 §3.1）：只有身上任何位置都没有左轮时才发放 Wathe 左轮（强制重新指定时暂存的左轮已先归还）。
        // 开局时本方法在 initializeGame 内的 RoleAssigned 中执行，早于 Wathe 按物品写入的 60 秒左轮冷却，因此与其他警察的
        // 左轮共享该冷却。普通 insertStack 保留内鬼词条的免费枪械拒绝，刻意不绕过。
        if (BlackRavenPoliceRules.grantsStartingRevolver(holdsRevolver(player))) {
            player.getInventory().insertStack(new ItemStack(WatheItems.REVOLVER));
        }
        player.giveItemStack(new ItemStack(SparkDlcItems.featherBlade()));
        player.getItemCooldownManager().set(SparkDlcItems.featherBlade(), BlackRavenRules.FEATHER_COOLDOWN_TICKS);
        player.giveItemStack(new ItemStack(SparkDlcItems.blackRavenLedger()));
        player.giveItemStack(new ItemStack(SparkDlcItems.blackRavenMask()));
        player.currentScreenHandler.sendContentUpdates();
    }

    /**
     * Name kept for compatibility: keeps exactly one Raven Mask for a bound, alive raw Black Raven at all times,
     * and restores the ledger only while not disguised, because a disguise keeps the ledger in the stashed Raven
     * set until the Raven reverts.
     * 保留原方法名：已绑定且存活的真实黑羽鸦始终恰好持有一个鸦羽假面；仅在未伪装时补回账本，
     * 因为伪装期间账本随黑羽鸦物品存放在存档中，恢复为黑羽鸦时才取回。
     */
    public static void restoreLedgerIfNeeded(ServerPlayerEntity player) {
        UUID currentMatch = BlackRavenMatch.currentId();
        BlackRavenPerceptionPlayerComponent component = BlackRavenPerceptionPlayerComponent.KEY.get(player);
        if (currentMatch == null || !currentMatch.equals(component.matchId())
                || !GameFunctions.isPlayerPlayingAndAlive(player)
                || !BlackRavenRules.isBlackRaven(GameWorldComponent.KEY.get(player.getServerWorld()).getRole(player))) {
            return;
        }

        boolean changed = keepExactlyOne(player, SparkDlcItems.blackRavenMask());
        if (!isDisguised(player)) {
            changed |= keepExactlyOne(player, SparkDlcItems.blackRavenLedger());
        }
        if (changed) {
            player.getInventory().markDirty();
            player.currentScreenHandler.sendContentUpdates();
        }
    }

    /**
     * Removes every Feather Blade the player carries. Called where the blade itself ends, whatever its holder's role:
     * the holder's death, the round reset and finalize, and the re-grant of a Black Raven's own copy. Never called
     * for a role change (owner 2026-12-01: nothing takes an item from a living holder because of the holder's role),
     * which is why {@link #removeOwnedItems} leaves the blade alone.
     * 移除玩家携带的所有羽刃。只在羽刃本身终结之处调用，与持有者的职业无关：持有者死亡、对局重置与结束，以及重新发放黑羽鸦
     * 自己的那一把时。职业变更时从不调用（所有者 2026-12-01：不会因持有者的职业而从存活的持有者手中收走物品），因此
     * {@link #removeOwnedItems} 不动羽刃。
     */
    public static void removeFeatherBlades(ServerPlayerEntity player) {
        boolean changed = false;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            if (player.getInventory().getStack(slot).isOf(SparkDlcItems.featherBlade())) {
                player.getInventory().setStack(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (player.currentScreenHandler.getCursorStack().isOf(SparkDlcItems.featherBlade())) {
            player.currentScreenHandler.setCursorStack(ItemStack.EMPTY);
            changed = true;
        }
        if (changed) {
            player.getInventory().markDirty();
            player.currentScreenHandler.sendContentUpdates();
        }
    }

    /** The bound items (ledger and Raven Mask), everywhere; not the Feather Blade. / 各处的绑定物品（账本与鸦羽假面）；不含羽刃。 */
    public static void removeOwnedItems(ServerPlayerEntity player) {
        boolean changed = false;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (BlackRavenInventoryRules.isBound(stack)) {
                player.getInventory().setStack(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (BlackRavenInventoryRules.isBound(player.currentScreenHandler.getCursorStack())) {
            player.currentScreenHandler.setCursorStack(ItemStack.EMPTY);
            changed = true;
        }
        for (var slot : player.currentScreenHandler.slots) {
            ItemStack stack = slot.getStack();
            if (BlackRavenInventoryRules.isBound(stack)) {
                slot.setStack(ItemStack.EMPTY);
                changed = true;
            }
        }
        if (changed) {
            player.getInventory().markDirty();
            player.currentScreenHandler.sendContentUpdates();
        }
    }

    /**
     * Role loss: removes the Feather Blade only; the ledger and the mask stay with the holder.
     * 失去职业：只移除羽刃；感知册与假面留给持有者。
     */
    public static void removeFeatherBlades(ServerPlayerEntity player) {
        boolean changed = false;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            if (player.getInventory().getStack(slot).isOf(SparkDlcItems.featherBlade())) {
                player.getInventory().setStack(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (changed) {
            player.getInventory().markDirty();
            player.currentScreenHandler.sendContentUpdates();
        }
    }

    /**
     * Name kept: removes both bound items (ledger and Raven Mask) on the death or reset of a holder who is not the
     * Black Raven. / 保留原名：在不是黑羽鸦的持有者死亡或重置时移除两件绑定物品。
     */
    public static void removeLedger(ServerPlayerEntity player) {
        boolean changed = false;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            if (BlackRavenInventoryRules.isBound(player.getInventory().getStack(slot))) {
                player.getInventory().setStack(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (BlackRavenInventoryRules.isBound(player.currentScreenHandler.getCursorStack())) {
            player.currentScreenHandler.setCursorStack(ItemStack.EMPTY);
            changed = true;
        }
        if (changed) {
            player.getInventory().markDirty();
            player.currentScreenHandler.sendContentUpdates();
        }
    }

    /** Live inventory (main, armor, offhand) and the cursor. / 当前背包（主栏、盔甲、副手）与光标。 */
    static boolean holdsRevolver(ServerPlayerEntity player) {
        return player.getInventory().contains(stack -> stack.isOf(WatheItems.REVOLVER))
                || (player.currentScreenHandler != null
                && player.currentScreenHandler.getCursorStack().isOf(WatheItems.REVOLVER));
    }

    /** Server truth for "the ledger lives in the Raven stash". / 服务端判定“账本位于黑羽鸦存档中”。 */
    private static boolean isDisguised(ServerPlayerEntity player) {
        return BlackRavenActingRole.isDisguised(player)
                || BlackRavenDisguiseComponent.KEY.get(player).state().acting() != null;
    }

    /** Keeps the first copy (inventory, then cursor), removes extras, and grants one if missing. / 保留首个副本、移除多余副本，缺失时补发一个。 */
    private static boolean keepExactlyOne(ServerPlayerEntity player, Item item) {
        boolean found = false;
        boolean changed = false;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            if (!player.getInventory().getStack(slot).isOf(item)) {
                continue;
            }
            if (!found) {
                found = true;
            } else {
                player.getInventory().setStack(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (player.currentScreenHandler.getCursorStack().isOf(item)) {
            if (found) {
                player.currentScreenHandler.setCursorStack(ItemStack.EMPTY);
                changed = true;
            } else {
                found = true;
            }
        }
        if (!found) {
            player.giveItemStack(new ItemStack(item));
            changed = true;
        }
        return changed;
    }
}
