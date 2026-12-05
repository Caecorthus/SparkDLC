package dev.caecorthus.sparkdlc.role.killer.bellringer;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.util.OffMatchUse;
import dev.caecorthus.sparkdlc.util.StaggeredSweep;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Grants, restores, and removes the bound bell. Server-authoritative: a living Bell Ringer always holds exactly one
 * bell (the reconcile of the role's own copy). Owner 2026-12-01 ("凡是单独作为物品永远不绑定角色"): the bell is bound to
 * its holder's life, never to the role, so a living participant of another role who holds one (a kept inventory after a
 * role change, a given or bought copy) keeps it, and only a participant who is not playing and alive is stripped.
 * 发放、恢复与移除绑定之钟。由服务端裁定：存活敲钟人始终恰好持有一口钟（职业自身副本的校正）。所有者 2026-12-01
 * （“凡是单独作为物品永远不绑定角色”）：钟只绑定持有者的生命，从不绑定职业，因此持有钟的其他职业存活参与者
 * （换职业后保留的背包、被给予或买到的钟）继续持有，只有不在局或已死亡的参与者会被收走。
 */
public final class BellRingerLoadoutService {
    /** Cadence of the stray-bell sweep for participants who are not alive. / 未存活参与者残留钟清理的间隔。 */
    private static final int STRAY_SWEEP_INTERVAL_TICKS = 20;

    private BellRingerLoadoutService() {
    }

    /**
     * Called on every RoleAssigned: a Bell Ringer is brought to exactly one fresh bell; any other role keeps what it
     * holds (no role-change strip).
     * 每次职业分配时调用：敲钟人被校正为恰好一口新钟；其他职业保留手中的钟（换职业不收走）。
     */
    public static void assignForRole(ServerPlayerEntity player, @Nullable Role role) {
        if (!BellRingerRules.isBellRinger(role)) {
            return;
        }
        removeBells(player);
        player.giveItemStack(new ItemStack(SparkDlcItems.tollBell()));
        player.getInventory().markDirty();
        player.currentScreenHandler.sendContentUpdates();
    }

    /**
     * Called every server tick from the component; must early-out cheaply. A living ringer is checked every
     * tick (as the Black Raven ledger is) so a bell removed before the drop guard returns on the next tick. Everyone
     * else is swept on a staggered 20-tick cadence, and the sweep takes the bells only of a match participant who is
     * not playing and alive ({@link #stripsStray}); a living participant of another role and a free holder are left
     * alone.
     * 由组件每个服务端 tick 调用，必须廉价地提前返回。存活敲钟人每 tick 检查（与黑羽鸦感知册相同），使在丢弃拦截之前已被
     * 移出的钟在下一 tick 恢复。其他玩家按错开的 20 tick 周期清扫，且只收走不在局或已死亡的对局参与者的钟
     * （{@link #stripsStray}）；其他职业的存活参与者与自由持有者不受影响。
     */
    public static void tick(ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getServerWorld());
        boolean playingAndAlive = GameFunctions.isPlayerPlayingAndAlive(player);
        if (playingAndAlive && BellRingerRules.isBellRinger(game.getRole(player))) {
            restoreIfNeeded(player);
            return;
        }
        if (StaggeredSweep.isDue(player.getServerWorld().getTime(), player.getId(), STRAY_SWEEP_INTERVAL_TICKS)
                && stripsStray(OffMatchUse.isMatchParticipant(player), playingAndAlive)) {
            removeBells(player);
        }
    }

    /**
     * Pure: the sweep strips only a participant (alive or dead) of a running match who is not playing and alive; the
     * holder's role is never read.
     * 纯函数：清扫只收走进行中对局里不在局或已死亡的参与者；从不读取持有者的职业。
     */
    static boolean stripsStray(boolean matchParticipant, boolean playingAndAlive) {
        return matchParticipant && !playingAndAlive;
    }

    /** Whether the player's own inventory holds a bell. / 玩家自身背包中是否有钟。 */
    public static boolean holdsBell(ServerPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (isTollBell(inventory.getStack(slot))) {
                return true;
            }
        }
        return false;
    }

    public static void removeBells(ServerPlayerEntity player) {
        boolean changed = false;
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (isTollBell(inventory.getStack(slot))) {
                inventory.setStack(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        ScreenHandler handler = player.currentScreenHandler;
        if (isTollBell(handler.getCursorStack())) {
            handler.setCursorStack(ItemStack.EMPTY);
            changed = true;
        }
        // Also covers the crafting grid and any open foreign container. / 同时覆盖合成格与已打开的外部容器。
        for (Slot slot : handler.slots) {
            if (isTollBell(slot.getStack())) {
                slot.setStack(ItemStack.EMPTY);
                changed = true;
            }
        }
        if (changed) {
            inventory.markDirty();
            handler.sendContentUpdates();
        }
    }

    public static boolean isTollBell(ItemStack stack) {
        return BellRingerInventoryRules.isTollBell(stack);
    }

    private static void restoreIfNeeded(ServerPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        ScreenHandler handler = player.currentScreenHandler;
        boolean found = false;
        boolean changed = false;
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (!isTollBell(inventory.getStack(slot))) {
                continue;
            }
            if (!found) {
                found = true;
            } else {
                inventory.setStack(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (isTollBell(handler.getCursorStack())) {
            if (found) {
                handler.setCursorStack(ItemStack.EMPTY);
                changed = true;
            } else {
                found = true;
            }
        }
        if (!found) {
            ItemStack bell = new ItemStack(SparkDlcItems.tollBell());
            // Prefer the emptied selected slot so a blocked hotbar drop puts the bell back where it was.
            // 优先放回已空的当前选中栏位，使被拦截的快捷栏丢弃把钟放回原位。
            if (inventory.getStack(inventory.selectedSlot).isEmpty()) {
                inventory.setStack(inventory.selectedSlot, bell);
                changed = true;
            } else if (player.giveItemStack(bell)) {
                changed = true;
            }
        }
        if (changed) {
            inventory.markDirty();
            handler.sendContentUpdates();
        }
    }
}
