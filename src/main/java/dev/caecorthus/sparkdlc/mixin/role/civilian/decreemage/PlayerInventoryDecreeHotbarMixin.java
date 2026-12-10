/*
 * Derived from StarRailExpress DecreeHotbarMixin at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.mixin.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeHands;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 禁止切换物品, the mouse wheel: {@code PlayerInventory.scrollInHotbar} writes the selected slot directly, past every
 * key binding, so it is cancelled here (vanilla target, remap = true; the method is in the common class, only a
 * client ever calls it). Wathe's psycho bat lock wraps the same method and then simply sees no change.
 * “禁止切换物品”的鼠标滚轮：{@code PlayerInventory.scrollInHotbar} 绕过所有按键绑定直接写入选中槽位，因此在这里取消（原版目标，
 * remap = true；该方法位于通用类中，只有客户端会调用）。Wathe 的疯魔球棒锁包住同一方法，此时只会看到槽位没有变化。
 */
@Mixin(PlayerInventory.class)
public abstract class PlayerInventoryDecreeHotbarMixin {
    @Shadow
    @Final
    public PlayerEntity player;

    @Inject(method = "scrollInHotbar", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$refuseDecreedScroll(double scrollAmount, CallbackInfo ci) {
        if (DecreeHands.locksHands(player)) {
            ci.cancel();
        }
    }
}
