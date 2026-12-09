package dev.caecorthus.sparkdlc.mixin.item.barbarianknife;

import dev.caecorthus.sparkdlc.item.BoundItemRules;
import dev.caecorthus.sparkdlc.item.barbarianknife.BarbarianKnifeItem;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The Barbarian Blade never becomes an item entity (not droppable, as the Rival Longblade). Reads the item only: a
 * stack the caller already took out of its slot goes back to a living holder of any role
 * ({@code BoundItemRules.keepRefusedDrop}); {@code ServerPlayerEntity} delegates here, so every drop path is covered.
 * 野人利刃永远不会变成物品实体（不可丢弃，与对立长刀相同）。只看物品：调用方已移出栏位的物品堆放回任何职业的存活持有者
 * （{@code BoundItemRules.keepRefusedDrop}）；{@code ServerPlayerEntity} 委托到此处，因此覆盖所有丢弃途径。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityBarbarianKnifeDropMixin {
    @Inject(method = "dropItem(Lnet/minecraft/item/ItemStack;ZZ)Lnet/minecraft/entity/ItemEntity;", at = @At("HEAD"),
            cancellable = true)
    private void sparkdlc$keepBarbarianKnife(ItemStack stack, boolean throwRandomly, boolean retainOwnership,
                                             CallbackInfoReturnable<ItemEntity> cir) {
        if (BarbarianKnifeItem.isBlade(stack)) {
            BoundItemRules.keepRefusedDrop((PlayerEntity) (Object) this, stack);
            cir.setReturnValue(null);
        }
    }
}
