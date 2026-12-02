package dev.caecorthus.sparkdlc.mixin.role.killer.blackraven;

import dev.caecorthus.sparkdlc.item.BoundItemRules;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenInventoryRules;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prevents the Black Raven ledger and mask from becoming an item entity. A copy the caller already took out of its
 * slot goes straight back to a living holder of any role ({@code BoundItemRules.keepRefusedDrop}); the Raven's own
 * loadout would restore it anyway.
 * 阻止黑羽鸦的感知册与假面变成物品实体。调用方已移出栏位的副本会立即放回任何职业的存活持有者
 * （{@code BoundItemRules.keepRefusedDrop}）；黑羽鸦自己的装备服务本来也会补回。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityBlackRavenLedgerMixin {
    @Inject(method = "dropItem(Lnet/minecraft/item/ItemStack;ZZ)Lnet/minecraft/entity/ItemEntity;", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$keepBlackRavenLedgerBound(
            ItemStack stack,
            boolean throwRandomly,
            boolean retainOwnership,
            CallbackInfoReturnable<ItemEntity> cir
    ) {
        if (BlackRavenInventoryRules.blocksDrop(stack)) {
            BoundItemRules.keepRefusedDrop((PlayerEntity) (Object) this, stack);
            cir.setReturnValue(null);
        }
    }
}
