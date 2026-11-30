package dev.caecorthus.sparkdlc.mixin.role.witch.abysslistener;

import dev.caecorthus.sparkdlc.role.witch.abysslistener.loadout.AbyssListenerInventoryRules;
import dev.caecorthus.sparkdlc.role.witch.abysslistener.loadout.AbyssListenerLoadout;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps the Shriek Gun from ever becoming an item entity. {@code ServerPlayerEntity} delegates here via {@code super},
 * so every server drop path is covered. A caller that already removed the stack (a cursor drop on close, a full
 * inventory offer) would lose it: the loadout sweep restores the living Abyss Listener's single gun without touching
 * its cooldown; a living holder whose copy no sweep decides (a free holder, or since the owner's 2026-11-30 rule a
 * participant who is not the Abyss Listener) gets a gun returned from a closing screen's cursor straight back through
 * {@code AbyssListenerLoadout.keepRefusedDrop} (server-only, see {@code util/OffMatchUse}).
 * 阻止啸音铳变成物品实体。{@code ServerPlayerEntity} 通过 {@code super} 调用此方法，因此覆盖所有服务端丢弃路径。
 * 已先把物品堆移出的调用方（关闭界面时丢弃光标、背包已满时的放入）会失去它：装备清理为存活的聆渊者补回唯一的枪且
 * 不改动冷却；其枪不由清扫决定的存活持有者（自由持有者，以及按所有者 2026-11-30 规则不是聆渊者的参与者），其关闭界面时
 * 从光标退回的枪会通过 {@code AbyssListenerLoadout.keepRefusedDrop} 立即还给他（仅服务端，见 {@code util/OffMatchUse}）。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityAbyssListenerGunMixin {
    @Inject(method = "dropItem(Lnet/minecraft/item/ItemStack;ZZ)Lnet/minecraft/entity/ItemEntity;", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$keepShriekGunBound(
            ItemStack stack,
            boolean throwRandomly,
            boolean retainOwnership,
            CallbackInfoReturnable<ItemEntity> cir
    ) {
        if (AbyssListenerInventoryRules.blocksDrop(stack)) {
            AbyssListenerLoadout.keepRefusedDrop((PlayerEntity) (Object) this, stack);
            cir.setReturnValue(null);
        }
    }
}
