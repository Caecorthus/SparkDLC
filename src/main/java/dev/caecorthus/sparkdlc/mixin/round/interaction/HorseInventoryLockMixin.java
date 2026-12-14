package dev.caecorthus.sparkdlc.mixin.round.interaction;

import dev.caecorthus.sparkdlc.round.interaction.MapInteractionLock;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A horse's inventory stays closed during a round (see {@link MapInteractionLock}). Both ways in, a sneaking
 * right-click and the inventory key while riding, end here; riding itself is untouched.
 * 对局中马匹物品栏保持关闭（见 {@link MapInteractionLock}）。两种打开方式（潜行右键、骑乘时按物品栏键）都汇聚于此；骑乘本身不受影响。
 */
@Mixin(AbstractHorseEntity.class)
abstract class HorseInventoryLockMixin {
    @Inject(method = "openInventory", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$keepClosedInRound(PlayerEntity player, CallbackInfo ci) {
        if (MapInteractionLock.applies(player)) {
            ci.cancel();
        }
    }
}
