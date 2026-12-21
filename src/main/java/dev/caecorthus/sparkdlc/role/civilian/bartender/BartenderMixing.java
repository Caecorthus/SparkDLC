package dev.caecorthus.sparkdlc.role.civilian.bartender;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerTask;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ClickType;
import net.minecraft.util.Hand;
import org.agmas.noellesroles.item.BaseSpiritItem;

/**
 * Only a successful addition marks a glass. Older recipes and finished drinks have no marker, including on a tray.
 * 只有成功加料才标记为待调。旧配方和成品都没有标记，放到餐盘上也一样。
 */
public final class BartenderMixing {
    private static final String PENDING = "sparkdlc:unmixed";

    private BartenderMixing() {
    }

    public static boolean pending(ItemStack stack) {
        return stack.getItem() instanceof BaseSpiritItem
                && stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT).contains(PENDING);
    }

    public static void addedIngredient(ItemStack stack) {
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA, stack, nbt -> nbt.putBoolean(PENDING, true));
    }

    static void finish(ItemStack stack) {
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA, stack, nbt -> nbt.remove(PENDING));
    }

    public static void openHeld(PlayerEntity player, Hand hand) {
        if (player instanceof ServerPlayerEntity server) {
            int slot = hand == Hand.MAIN_HAND ? player.getInventory().selectedSlot : PlayerInventory.OFF_HAND_SLOT;
            ShakerScreenHandler.open(server, slot, player.getStackInHand(hand));
        }
    }

    /**
     * Finish vanilla's click and slot sync before replacing the inventory handler. Creative inventory clicks are
     * client-only; use the held glass there.
     * 等原版点击和栏位同步结束再切换界面。创造背包的点击只在客户端结算，需手持酒杯使用。
     */
    public static boolean click(ItemStack stack, ItemStack cursor, Slot slot, ClickType click, PlayerEntity player) {
        if (click != ClickType.RIGHT || !cursor.isEmpty() || !pending(stack) || player.isCreative()
                || slot.inventory != player.getInventory() || player.currentScreenHandler != player.playerScreenHandler) {
            return false;
        }
        if (player instanceof ServerPlayerEntity holder) {
            MinecraftServer server = holder.getServerWorld().getServer();
            server.send(new ServerTask(server.getTicks(), () -> ShakerScreenHandler.open(holder, slot.getIndex(), stack)));
        }
        return true;
    }
}
