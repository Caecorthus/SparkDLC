package dev.caecorthus.sparkdlc.mixin.role.civilian.prophet;

import dev.caecorthus.sparkdlc.item.BoundItemRules;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetNecrologyRules;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps the Necrology from ever becoming an item entity (Q, Ctrl+Q, closing a screen with it on the cursor);
 * {@code ServerPlayerEntity} delegates here via {@code super}, so every server drop path is covered. A copy the
 * caller already took out of its slot goes straight back to a living holder of any role
 * ({@code BoundItemRules.keepRefusedDrop}); only the Prophet's own book would otherwise be restored.
 * 阻止亡者名录变成掉落物（Q、Ctrl+Q、带着光标上的书关闭界面）；{@code ServerPlayerEntity} 通过 {@code super}
 * 调用此方法，因此覆盖所有服务端丢弃路径。调用方已移出栏位的副本会立即放回任何职业的存活持有者
 * （{@code BoundItemRules.keepRefusedDrop}）；否则只有先知自己的书会被补回。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityProphetNecrologyMixin {
    @Inject(method = "dropItem(Lnet/minecraft/item/ItemStack;ZZ)Lnet/minecraft/entity/ItemEntity;", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$keepProphetNecrologyBound(
            ItemStack stack,
            boolean throwRandomly,
            boolean retainOwnership,
            CallbackInfoReturnable<ItemEntity> cir
    ) {
        if (ProphetNecrologyRules.blocksDrop(stack)) {
            BoundItemRules.keepRefusedDrop((PlayerEntity) (Object) this, stack);
            cir.setReturnValue(null);
        }
    }
}
