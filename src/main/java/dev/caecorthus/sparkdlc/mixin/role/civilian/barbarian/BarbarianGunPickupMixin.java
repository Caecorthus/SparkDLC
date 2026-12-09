package dev.caecorthus.sparkdlc.mixin.role.civilian.barbarian;

import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianGunRules;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The Barbarian never picks a gun up from the ground ({@link BarbarianGunRules}): the same seam as the Xia Ke's and
 * Wathe's own gun-pickup ban. Every HEAD hook of this method only cancels, so their order changes nothing.
 * 野人不能从地上捡枪（{@link BarbarianGunRules}）：与侠客以及 Wathe 自身的禁止拾枪是同一接缝。此方法上的每个 HEAD 钩子都只会
 * 取消，因此它们的先后顺序不改变任何结果。
 */
@Mixin(ItemEntity.class)
public abstract class BarbarianGunPickupMixin {
    @Shadow public abstract ItemStack getStack();

    @Inject(method = "onPlayerCollision", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$refuseBarbarianGunPickup(PlayerEntity player, CallbackInfo ci) {
        if (BarbarianGunRules.blocksPickup(player, getStack())) {
            ci.cancel();
        }
    }
}
