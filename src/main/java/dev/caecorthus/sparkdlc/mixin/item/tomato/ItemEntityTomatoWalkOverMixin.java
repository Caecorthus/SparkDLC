package dev.caecorthus.sparkdlc.mixin.item.tomato;

import dev.caecorthus.sparkdlc.item.tomato.TomatoThrows;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A ground Tomato is not picked up by a round participant, it trips them ({@link TomatoThrows#walkOver}): the pickup
 * seam of Wathe's and the roles' gun rules ({@code ItemEntity#onPlayerCollision} HEAD, vanilla target). Every HEAD
 * hook of this method only cancels, so their order changes nothing. Reads the item and the round, never a role.
 * 地上的西红柿不会被对局参与者直接捡起，而是把他们绊倒（{@link TomatoThrows#walkOver}）：与 Wathe 及各职业捡枪规则相同的拾取接缝
 * （{@code ItemEntity#onPlayerCollision} HEAD，原版目标）。该方法的所有 HEAD 钩子都只会取消，因此彼此顺序不影响结果。只读物品与回合，
 * 从不读职业。
 */
@Mixin(ItemEntity.class)
public abstract class ItemEntityTomatoWalkOverMixin {
    @Inject(method = "onPlayerCollision", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$tripOverTomato(PlayerEntity player, CallbackInfo ci) {
        if (player instanceof ServerPlayerEntity walker
                && TomatoThrows.walkOver(walker, (ItemEntity) (Object) this)) {
            ci.cancel();
        }
    }
}
