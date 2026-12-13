package dev.caecorthus.sparkdlc.mixin.inventory;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.block.entity.CrafterBlockEntity;
import net.minecraft.block.entity.LootableContainerBlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.DoubleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Round storage is take-only; player inventories, workstations and editors keep their normal behavior. */
@Mixin(ScreenHandler.class)
abstract class MapContainerDepositMixin {
    @Unique private boolean sparkdlc$takeOnly;

    @WrapMethod(method = "internalOnSlotClick")
    private void sparkdlc$withMapContainerPolicy(int slot, int button, SlotActionType type,
                                                PlayerEntity player, Operation<Void> original) {
        boolean previous = sparkdlc$takeOnly;
        try {
            sparkdlc$takeOnly = player instanceof ServerPlayerEntity serverPlayer
                    && !player.isCreative() && !player.isSpectator()
                    && GameWorldComponent.KEY.get(serverPlayer.getServerWorld()).isRunning()
                    && !sparkdlc$isEditorCopy(serverPlayer);
            original.call(slot, button, type, player);
        } finally {
            sparkdlc$takeOnly = previous;
        }
    }

    @Unique
    private static boolean sparkdlc$isEditorCopy(ServerPlayerEntity player) {
        var copy = NativeSlimeWorld.find(player.getServerWorld());
        return copy != null && copy.editor();
    }

    @Unique
    private boolean sparkdlc$isProtected(Slot slot) {
        return sparkdlc$takeOnly && (slot.inventory instanceof DoubleInventory
                || slot.inventory instanceof LootableContainerBlockEntity && !(slot.inventory instanceof CrafterBlockEntity));
    }

    @WrapOperation(method = {"internalOnSlotClick", "insertItem"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/screen/slot/Slot;canInsert(Lnet/minecraft/item/ItemStack;)Z"))
    private boolean sparkdlc$denyDeposit(Slot slot, ItemStack stack, Operation<Boolean> original) {
        return !sparkdlc$isProtected(slot) && original.call(slot, stack);
    }

    @WrapOperation(method = "internalOnSlotClick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/screen/slot/Slot;insertStack(Lnet/minecraft/item/ItemStack;I)Lnet/minecraft/item/ItemStack;"))
    private ItemStack sparkdlc$denyCursorDeposit(Slot slot, ItemStack stack, int count, Operation<ItemStack> original) {
        return sparkdlc$isProtected(slot) ? stack : original.call(slot, stack, count);
    }

    @WrapOperation(method = "insertItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/screen/slot/Slot;getMaxItemCount(Lnet/minecraft/item/ItemStack;)I"))
    private int sparkdlc$denyShiftClickMerge(Slot slot, ItemStack stack, Operation<Integer> original) {
        // Vanilla merges matching stacks before checking whether empty slots accept the item.
        return sparkdlc$isProtected(slot) ? 0 : original.call(slot, stack);
    }
}
