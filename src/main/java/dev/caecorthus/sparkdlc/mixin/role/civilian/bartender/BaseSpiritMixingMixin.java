package dev.caecorthus.sparkdlc.mixin.role.civilian.bartender;

import dev.caecorthus.sparkdlc.role.civilian.bartender.BartenderMixing;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.StackReference;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;
import net.minecraft.util.ClickType;
import net.minecraft.util.Formatting;
import org.agmas.noellesroles.item.BaseSpiritItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * NoellesRoles owns the recipe, costs and replay. Only empty-cursor clicks on a pending glass open the shaker.
 * 配方、消耗和回放由 NoellesRoles 处理。只有空光标右键待调酒杯才打开摇酒壶。
 */
@Mixin(BaseSpiritItem.class)
public abstract class BaseSpiritMixingMixin {
    @Inject(method = "addIngredient", remap = false, at = @At("RETURN"))
    private static void sparkdlc$markRecipe(ItemStack stack, String id, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            BartenderMixing.addedIngredient(stack);
        }
    }

    @Inject(method = "onClicked", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$openShaker(ItemStack stack, ItemStack cursor, Slot slot, ClickType click,
            PlayerEntity player, StackReference reference, CallbackInfoReturnable<Boolean> cir) {
        if (BartenderMixing.click(stack, cursor, slot, click, player)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "appendTooltip", at = @At("TAIL"))
    private void sparkdlc$mixingHint(ItemStack stack, Item.TooltipContext context, List<Text> tooltip, TooltipType type,
            CallbackInfo ci) {
        if (BartenderMixing.pending(stack)) {
            tooltip.add(Text.translatable("item.sparkdlc.bartender.unmixed").formatted(Formatting.GOLD));
        }
    }
}
