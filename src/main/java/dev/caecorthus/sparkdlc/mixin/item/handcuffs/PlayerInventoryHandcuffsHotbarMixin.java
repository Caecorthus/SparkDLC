package dev.caecorthus.sparkdlc.mixin.item.handcuffs;

import dev.caecorthus.sparkdlc.item.handcuffs.Handcuffs;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The Handcuffs and the mouse wheel: {@code PlayerInventory.scrollInHotbar} writes the selected slot directly, past
 * every key binding, so a cuffed player's scroll is cancelled here (vanilla target, remap = true; the method is in the
 * common class, only a client ever calls it, and the wearer's client has the cuffed flag synced). Wathe's psycho bat
 * lock wraps the same method and then simply sees no change; the Decree Mage's hook
 * ({@code mixin.role.civilian.decreemage.PlayerInventoryDecreeHotbarMixin}) sits at the same HEAD and either one
 * cancelling is enough.
 * 手铐与鼠标滚轮：{@code PlayerInventory.scrollInHotbar} 绕过所有按键绑定直接写入选中槽位，因此被铐玩家的滚动在这里取消（原版
 * 目标，remap = true；该方法位于通用类中，只有客户端会调用，而佩戴者的客户端已同步被铐标记）。Wathe 的疯魔球棒锁包住同一方法，此时
 * 只会看到槽位没有变化；律令法师的钩子（{@code mixin.role.civilian.decreemage.PlayerInventoryDecreeHotbarMixin}）位于同一个 HEAD，
 * 任意一个取消即可。
 */
@Mixin(PlayerInventory.class)
public abstract class PlayerInventoryHandcuffsHotbarMixin {
    @Shadow
    @Final
    public PlayerEntity player;

    @Inject(method = "scrollInHotbar", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$refuseCuffedScroll(double scrollAmount, CallbackInfo ci) {
        if (Handcuffs.isCuffed(player)) {
            ci.cancel();
        }
    }
}
