package dev.caecorthus.sparkdlc.mixin.role.civilian.tomatohead;

import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoForm;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player in tomato form picks nothing up from the ground (it has no hands): the pickup seam of the gun rules
 * ({@code ItemEntity#onPlayerCollision} HEAD). Every HEAD hook of this method only cancels, so their order changes
 * nothing. The state of the player is read, not the item: this is the form's lock, not an item rule.
 * 处于西红柿形态的玩家不会从地上捡起任何东西（它没有手）：与捡枪规则相同的拾取接缝（{@code ItemEntity#onPlayerCollision} HEAD）。
 * 该方法的所有 HEAD 钩子都只会取消，因此彼此顺序不影响结果。读取的是玩家的状态而非物品：这是形态的锁，不是物品规则。
 */
@Mixin(ItemEntity.class)
public abstract class ItemEntityTomatoFormPickupMixin {
    @Inject(method = "onPlayerCollision", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$tomatoFormPicksNothingUp(PlayerEntity player, CallbackInfo ci) {
        if (!player.getWorld().isClient() && TomatoForm.isInForm(player)) {
            ci.cancel();
        }
    }
}
