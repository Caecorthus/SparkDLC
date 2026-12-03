package dev.caecorthus.sparkdlc.client.mixin.item;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.doctor4t.wathe.client.gui.CrosshairRenderer;
import dev.doctor4t.wathe.index.WatheItems;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Reuses Wathe's melee charge bar, showing an active kill cooldown before the regular attack recharge.
 * 复用 Wathe 的近战蓄力条，击杀冷却期间优先显示该冷却进度。 */
@Mixin(value = CrosshairRenderer.class, remap = false)
public abstract class ChargedWeaponCrosshairMixin {
    @WrapOperation(method = "renderCrosshair", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/item/ItemStack;isOf(Lnet/minecraft/item/Item;)Z"))
    private static boolean sparkdlc$showMeleeBar(ItemStack stack, Item item, Operation<Boolean> original) {
        return original.call(stack, item) || item == WatheItems.BAT && hasChargeBar(stack);
    }

    @WrapOperation(method = "renderCrosshair", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/client/network/ClientPlayerEntity;getAttackCooldownProgress(F)F"))
    private static float sparkdlc$showWeaponCooldown(ClientPlayerEntity player, float tickDelta, Operation<Float> original) {
        ItemStack stack = player.getMainHandStack();
        if (hasChargeBar(stack) && player.getItemCooldownManager().isCoolingDown(stack.getItem())) {
            return 1.0F - player.getItemCooldownManager().getCooldownProgress(stack.getItem(), tickDelta);
        }
        return original.call(player, tickDelta);
    }

    private static boolean hasChargeBar(ItemStack stack) {
        return stack.isOf(SparkDlcItems.dreamAxe()) || stack.isOf(SparkDlcItems.bladeOfJustice());
    }
}
