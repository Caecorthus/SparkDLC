package dev.caecorthus.sparkdlc.role.killer.serialkiller;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;

/**
 * Server lifecycle of the serial pistols outside psycho start: a per-tick sweep strips every copy from a holder who is
 * dead or not playing (death, round over or reset), the end of a Serial Killer's psycho takes back the pair that
 * psycho seated ({@link #takeBackPsychoPair}), and the pistols cannot be handed to item frames, armor stands or
 * allays. A living holder keeps every other copy, whatever the role (owner 2026-11-30: no longer taken out of someone
 * else's inventory; owner 2026-12-02: the Serial Killer outside psycho included).
 * 连环手枪在疯魔开始之外的服务端生命周期：每 tick 清扫会从已死亡或不在对局中的持有者（死亡、局终或重置）身上收走全部副本；
 * 连环杀手的疯魔结束时收回这次疯魔发放并就位的那一对（{@link #takeBackPsychoPair}）；手枪也不能交给物品展示框、盔甲架或悦灵。
 * 存活的持有者保留其余所有副本，不论身份（负责人 2026-11-30：不再从别人的背包里收走；负责人 2026-12-02：不在疯魔中的连环杀手
 * 也一样）。
 */
public final class SerialPistolGuardService {
    private static boolean registered;

    private SerialPistolGuardService() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                sweep(player);
            }
        });
        // Both sides: the client stops before sending, the server refuses a forged packet. Decorated pots are guarded
        // on the block itself (DecoratedPotBlockSerialPistolMixin) so the pistol still fires there.
        // 双端生效：客户端在发包前拦截，服务端拒绝伪造的数据包。饰纹陶罐在方块本身拦截，因此在陶罐前仍可开火。
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) ->
                SerialPistolInventoryRules.blocksEntityUse(player.getStackInHand(hand), entity)
                        ? ActionResult.FAIL : ActionResult.PASS);
    }

    /**
     * One player's turn in the per-tick sweep: every pistol copy goes unless the holder may keep it
     * ({@link #mayHold}); creative players are left alone.
     * 每 tick 清扫中一名玩家的一轮：持有者不能保留手枪（{@link #mayHold}）时收走全部副本；创造模式玩家不处理。
     */
    private static void sweep(PlayerEntity player) {
        if (SerialPistolInventoryRules.sweeps(player.isCreative(), mayHold(player))) {
            removeAll(player);
        }
    }

    /**
     * Playing and alive, and nothing else: neither the role nor psycho is read (owner 2026-12-02; until then the
     * Serial Killer also had to be in psycho). Keeping a pistol and firing it share this rule
     * ({@link SerialPistolShotService}), so the sweep and the shot never disagree.
     * 正在对局且存活，仅此而已：不读取身份，也不读取疯魔（负责人 2026-12-02；此前连环杀手还须处于疯魔）。保留手枪与开火共用这条
     * 规则（见 {@link SerialPistolShotService}），清扫与开火因此永不矛盾。
     */
    public static boolean mayHold(PlayerEntity player) {
        return GameFunctions.isPlayerPlayingAndAlive(player);
    }

    /**
     * The end of a Serial Killer's psycho: takes back the pair that psycho seated and nothing else
     * ({@link SerialPistolInventoryRules#psychoPairSlots}: the left pistol in the off hand and the main pistol in the
     * hotbar slot the psycho lock holds). The two main pistols of a Serial Killer who already carried one are the same
     * stack, so which of them leaves does not matter: one remains.
     * 连环杀手的疯魔结束：只收回这次疯魔发放并就位的那一对（{@link SerialPistolInventoryRules#psychoPairSlots}：副手里的左持枪，
     * 以及疯魔选槽锁所在快捷栏位里的主手枪），别的都不动。连环杀手原本就带着一把主手枪时，两把主手枪是相同的物品堆，收走哪一把
     * 都一样：会留下一把。
     */
    public static void takeBackPsychoPair(PlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        int[] slots = SerialPistolInventoryRules.psychoPairSlots(
                inventory.getStack(PlayerInventory.OFF_HAND_SLOT).isOf(SparkDlcItems.serialLeftPistol()),
                SerialPistolHotbar.findSerialPistolSlot(inventory));
        for (int slot : slots) {
            inventory.setStack(slot, ItemStack.EMPTY);
        }
        if (slots.length > 0) {
            inventory.markDirty();
            player.currentScreenHandler.sendContentUpdates();
        }
    }

    /**
     * Removes every pistol from inventory 0..40, the cursor and the open handler's foreign slots (crafting grid,
     * containers). Cheap when nothing is wrong: a slot scan with no writes.
     * 从背包 0..40、光标及已打开界面的外部栏位（合成格、容器）中移除所有手枪。一切正常时只扫描、不写入。
     */
    public static void removeAll(PlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        boolean changed = false;
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (SerialPistolInventoryRules.isPistol(inventory.getStack(slot))) {
                inventory.setStack(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        changed |= removeFromHandler(player.playerScreenHandler, inventory);
        // With no screen open both are the same handler: scan it once. / 没开界面时两者是同一个界面：只扫一次。
        if (player.currentScreenHandler != player.playerScreenHandler) {
            changed |= removeFromHandler(player.currentScreenHandler, inventory);
        }
        if (changed) {
            inventory.markDirty();
            player.currentScreenHandler.sendContentUpdates();
        }
    }

    private static boolean removeFromHandler(ScreenHandler handler, PlayerInventory inventory) {
        boolean changed = false;
        if (SerialPistolInventoryRules.isPistol(handler.getCursorStack())) {
            handler.setCursorStack(ItemStack.EMPTY);
            changed = true;
        }
        for (Slot slot : handler.slots) {
            if (slot.inventory != inventory && SerialPistolInventoryRules.isPistol(slot.getStack())) {
                slot.setStack(ItemStack.EMPTY);
                changed = true;
            }
        }
        return changed;
    }
}
