package dev.caecorthus.sparkdlc.client.mixin.role.killer.serialkiller;

import dev.caecorthus.sparkdlc.role.killer.serialkiller.SerialPistolHotbar;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;

/** 客户端快捷栏锁定：每 tick 恢复连环手枪槽；数字键写槽见 SerialKillerClientSlotWriteMixin。 */
@Mixin(MinecraftClient.class)
public abstract class SerialKillerClientSlotLockMixin {
    /**
     * 客户端快捷栏切换存在本地预测：即使服务端拒绝 UpdateSelectedSlotC2SPacket，
     * 客户端仍可能已经把 selectedSlot 改掉。因此每 tick 强制恢复到连环手枪槽，
     * 作为数字键、滚轮和其它客户端输入路径之外的最终兜底。
     *
     * <p>Only the Serial Killer in psycho is locked, as on the server ({@link SerialPistolHotbar#locksHotbar}).</p>
     * <p>与服务端一致，只锁定处于疯魔的连环杀手（{@link SerialPistolHotbar#locksHotbar}）。</p>
     */
    @org.spongepowered.asm.mixin.injection.Inject(method = "tick", at = @org.spongepowered.asm.mixin.injection.At("HEAD"))
    private void sparkdlc$restoreSerialKillerSlot(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        MinecraftClient client = (MinecraftClient) (Object) this;
        PlayerEntity player = client.player;
        if (!SerialPistolHotbar.locksHotbar(player)) return;
        PlayerInventory inventory = player.getInventory();
        int pistolSlot = SerialPistolHotbar.findSerialPistolSlot(inventory);
        if (pistolSlot >= 0 && inventory.selectedSlot != pistolSlot) {
            inventory.selectedSlot = pistolSlot;
        }
    }
}
