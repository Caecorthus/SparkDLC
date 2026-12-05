package dev.caecorthus.sparkdlc.mixin.inventory;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A default shop purchase whose hotbar is full lands in the visible second row. Only the default {@code onBuy} path is
 * widened: the static {@code insertStackInFreeSlot} stays hotbar-only because the psycho bat and other callers need the
 * hotbar. Uses {@code setStack} like Wathe, so insertStack guards (e.g. the Impostor trait) keep their scope. The
 * second-row half is {@link LimitedInventoryDelivery#insertInSecondRow}, the same one SparkDLC's own shop deliveries
 * use through {@link LimitedInventoryDelivery#insertInShownSlot}.
 * 快捷栏已满时，默认商店购买放进可见的第二行。只放宽默认 {@code onBuy} 路径：静态 {@code insertStackInFreeSlot}
 * 仍只用快捷栏，因为狂暴球棒等调用方必须进快捷栏。与 Wathe 一样使用 {@code setStack}，不改变 insertStack 拦截的范围。
 * 第二行部分即 {@link LimitedInventoryDelivery#insertInSecondRow}，与 SparkDLC 自己的商店交付经由
 * {@link LimitedInventoryDelivery#insertInShownSlot} 使用的相同。
 */
@Mixin(ShopEntry.class)
public abstract class ShopEntrySecondRowMixin {
    @WrapOperation(
            method = "onBuy",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/util/ShopEntry;insertStackInFreeSlot(Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/item/ItemStack;)Z"
            )
    )
    private boolean sparkdlc$fallBackToSecondRow(
            PlayerEntity player,
            ItemStack stack,
            Operation<Boolean> original
    ) {
        // The hotbar attempt stays original.call, so any other wrapper of this call still runs; only its failure falls
        // back. 快捷栏尝试仍是 original.call，因此此调用上的其他包装照常执行；只有它失败时才回退。
        return original.call(player, stack) || LimitedInventoryDelivery.insertInSecondRow(player, stack);
    }
}
