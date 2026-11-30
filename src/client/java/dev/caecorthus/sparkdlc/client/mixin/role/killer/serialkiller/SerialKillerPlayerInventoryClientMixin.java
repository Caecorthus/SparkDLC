package dev.caecorthus.sparkdlc.client.mixin.role.killer.serialkiller;

import dev.caecorthus.sparkdlc.role.killer.serialkiller.SerialPistolHotbar;
import net.minecraft.entity.player.PlayerInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 客户端滚轮选槽锁定。
 *
 * <p>滚轮切槽由 PlayerInventory.scrollInHotbar 直接修改 selectedSlot，
 * 不经过 MinecraftClient.handleInputEvents 的字段写入点，因此必须在这里
 * 立即取消滚轮切换，避免出现一帧切到其它物品的视觉闪烁。</p>
 *
 * <p>Only the Serial Killer in psycho is locked, as on the server ({@link SerialPistolHotbar#locksHotbar}); another
 * role holding a pistol (owner 2026-11-30) scrolls freely.</p>
 * <p>与服务端一致，只锁定处于疯魔的连环杀手（{@link SerialPistolHotbar#locksHotbar}）；持有手枪的其他身份
 * （负责人 2026-11-30）可以自由滚动。</p>
 */
@Mixin(PlayerInventory.class)
public abstract class SerialKillerPlayerInventoryClientMixin {
    @Inject(method = "scrollInHotbar", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$lockSerialPistolScroll(double scrollAmount, CallbackInfo ci) {
        PlayerInventory inventory = (PlayerInventory) (Object) this;
        if (!SerialPistolHotbar.locksHotbar(inventory.player)) {
            return;
        }

        int pistolSlot = SerialPistolHotbar.findSerialPistolSlot(inventory);
        if (pistolSlot < 0) return;

        // 立即保持主手连环手枪槽，不等待 MinecraftClient.tick 的兜底恢复。
        inventory.selectedSlot = pistolSlot;
        ci.cancel();
    }
}
