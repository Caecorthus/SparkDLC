package dev.caecorthus.sparkdlc.role.killer.serialkiller;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;

/**
 * Hotbar slot the psycho slot locks hold on, shared by both sides (client tick restore, number-key write and mouse
 * wheel; server slot packet and the psycho component ticks). Only the registered main pistol counts, never the left
 * one; slots 0..8, first match wins, -1 when there is none.
 * 疯魔选槽锁要保持的快捷栏槽位，双端共用（客户端 tick 恢复、数字键写槽与滚轮；服务端选槽包与疯魔组件 tick）。
 * 只认已注册的主手连环手枪，不含左手枪；检查 0..8 槽，取第一个匹配，没有则返回 -1。
 */
public final class SerialPistolHotbar {
    private SerialPistolHotbar() {
    }

    /**
     * Whose hotbar the psycho slot lock holds: the Serial Killer in psycho mode, the same condition on both sides. The
     * lock is the Serial Killer's psycho, not the pistol's: a holder of another role (owner 2026-11-30: whoever holds
     * a pistol keeps and fires it) switches slots freely, and Wathe's own bat lock is left alone for them.
     * 疯魔选槽锁约束谁的快捷栏：处于疯魔的连环杀手，双端条件相同。这把锁属于连环杀手的疯魔而不是手枪：其他身份的持有者
     * （负责人 2026-11-30：谁持有手枪谁就能保留并开火）可以自由切槽，Wathe 自己的球棒锁对他们照常生效。
     */
    public static boolean locksHotbar(@Nullable PlayerEntity player) {
        return player != null
                && PlayerPsychoComponent.KEY.get(player).getPsychoTicks() > 0
                && GameWorldComponent.KEY.get(player.getWorld()).isRole(player, Noellesroles.SERIAL_KILLER);
    }

    public static int findSerialPistolSlot(PlayerInventory inventory) {
        for (int slot = 0; slot < 9; slot++) {
            if (inventory.getStack(slot).isOf(SparkDlcItems.serialPistol())) return slot;
        }
        return -1;
    }
}
