package dev.caecorthus.sparkdlc.role.killer.serialkiller;

import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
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
import org.agmas.noellesroles.Noellesroles;

/**
 * Server lifecycle of the serial pistols outside psycho start: a per-tick sweep strips every copy from a holder who is
 * dead or not playing (death, round over or reset) and from a Serial Killer who is not in psycho (reconnected after
 * psycho), and the pistols cannot be handed to item frames, armor stands or allays. A living holder of any other role
 * keeps them (owner 2026-11-30: no longer taken out of someone else's inventory).
 * 连环手枪在疯魔开始之外的服务端生命周期：每 tick 清扫会从已死亡或不在对局中的持有者（死亡、局终或重置）以及不在疯魔中的
 * 连环杀手（疯魔结束后重连）身上收走全部副本；手枪也不能交给物品展示框、盔甲架或悦灵。存活的其他身份持有者保留手枪
 * （负责人 2026-11-30：不再从别人的背包里收走）。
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
     * Playing and alive; the Serial Killer must also be in psycho. Keeping a pistol and firing it share this rule
     * ({@link SerialPistolShotService}).
     * 正在对局且存活；连环杀手还须处于疯魔。保留手枪与开火共用这条规则（见 {@link SerialPistolShotService}）。
     */
    public static boolean mayHold(PlayerEntity player) {
        return SerialPistolInventoryRules.isEntitled(
                GameFunctions.isPlayerPlayingAndAlive(player),
                GameWorldComponent.KEY.get(player.getWorld()).isRole(player, Noellesroles.SERIAL_KILLER),
                PlayerPsychoComponent.KEY.get(player).getPsychoTicks());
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
