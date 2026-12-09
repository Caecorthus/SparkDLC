package dev.caecorthus.sparkdlc.mixin.role.killer.sackghost;

import dev.caecorthus.sparkdlc.role.killer.sackghost.art.GhostArtGuards;
import dev.caecorthus.sparkdlc.util.GiveCommandDropScope;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Dropping a ghost art destroys it: it never becomes an item entity. {@code ServerPlayerEntity} reaches this through
 * {@code super}, so every drop path is covered (the drop key, a throw out of the inventory, a closing screen that
 * cannot put its cursor stack back, a vanilla death). Reads the item only, never who holds it. The stack is emptied so
 * a caller that still holds it keeps nothing; vanilla {@code /give}'s cosmetic copy is only refused.
 * 丢弃诡物即销毁：它永远不会变成物品实体。{@code ServerPlayerEntity} 经 {@code super} 调用此方法，因此覆盖所有丢弃途径（丢弃键、
 * 从背包抛出、关闭界面时放不回的光标物品、原版死亡）。只看物品，从不看谁持有。物品堆被清空，使仍持有它的调用方什么都留不下；原版
 * {@code /give} 的装饰性副本只是被拒绝。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityGhostArtDropMixin {
    @Inject(method = "dropItem(Lnet/minecraft/item/ItemStack;ZZ)Lnet/minecraft/entity/ItemEntity;", at = @At("HEAD"),
            cancellable = true)
    private void sparkdlc$destroyDroppedGhostArt(ItemStack stack, boolean throwRandomly, boolean retainOwnership,
                                                 CallbackInfoReturnable<ItemEntity> cir) {
        if (GhostArtGuards.isArt(stack)) {
            if (!GiveCommandDropScope.isCosmeticCopy(stack)) {
                stack.setCount(0);
            }
            cir.setReturnValue(null);
        }
    }
}
