package dev.caecorthus.sparkdlc.mixin.role.civilian.vendetta;

import dev.caecorthus.sparkdlc.item.BoundItemRules;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaKnifeInventoryRules;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prevents the bound Vendetta knife from becoming a transferable item entity. Some callers have already taken the
 * stack out of its slot (the drop key, a closing screen's cursor), and only a Vendetta's loadout would restore her own
 * knife, so the refused stack goes straight back to a living holder of any role
 * ({@link BoundItemRules#keepRefusedDrop}; owner 2026-12-01: an item is never bound to a role).
 * 阻止绑定的复仇刀变成可转移的掉落物。有些调用方已先把物品堆移出栏位（丢弃键、关闭界面时的光标），而只有复仇者的装备服务
 * 会补回她自己的那一把，因此被拒绝的物品堆直接放回任何职业的存活持有者手中（{@link BoundItemRules#keepRefusedDrop}；
 * 所有者 2026-12-01：物品永远不绑定角色）。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityVendettaKnifeMixin {
    @Inject(method = "dropItem(Lnet/minecraft/item/ItemStack;ZZ)Lnet/minecraft/entity/ItemEntity;", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$keepVendettaKnifeBound(
            ItemStack stack,
            boolean throwRandomly,
            boolean retainOwnership,
            CallbackInfoReturnable<ItemEntity> cir
    ) {
        if (VendettaKnifeInventoryRules.blocksDrop(stack)) {
            BoundItemRules.keepRefusedDrop((PlayerEntity) (Object) this, stack);
            cir.setReturnValue(null);
        }
    }
}
