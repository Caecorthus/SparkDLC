package dev.caecorthus.sparkdlc.mixin.round.interaction;

import dev.caecorthus.sparkdlc.round.interaction.MapInteractionLock;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A mount's inventory stays closed during a round (see {@link MapInteractionLock}). Every way in ends here: a sneaking
 * right-click and the inventory key while riding, for horses, donkeys, llamas and for camels, whose own
 * {@code openInventory} never reaches {@code AbstractHorseEntity}'s. Riding itself is untouched.
 * 对局中坐骑物品栏保持关闭（见 {@link MapInteractionLock}）。所有打开方式都汇聚于此：潜行右键与骑乘时按物品栏键，涵盖马、驴、
 * 羊驼以及骆驼（骆驼自己的 {@code openInventory} 不经过 {@code AbstractHorseEntity} 的实现）。骑乘本身不受影响。
 */
@Mixin(ServerPlayerEntity.class)
abstract class HorseInventoryLockMixin {
    @Inject(method = "openHorseInventory", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$keepClosedInRound(AbstractHorseEntity horse, Inventory inventory, CallbackInfo ci) {
        if (MapInteractionLock.applies((ServerPlayerEntity) (Object) this)) {
            ci.cancel();
        }
    }
}
