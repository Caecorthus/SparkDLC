package dev.caecorthus.sparkdlc.mixin.role.neutral.dualfaced;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedRoles;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Covers Wathe's movement HEAD stamina handler on both sides: Wathe reads the role's sprint cap there, so the whole
 * {@code tickMovement} of a sworn-pair member in the curtain or harvest runs with the unlimited cap of
 * {@code DualFacedMomentSprintCapMixin}. The server decides from its round state, the member's own client from the
 * synced flag, so its sprint prediction agrees.
 * 在双端包住 Wathe 的移动 HEAD 体力逻辑：Wathe 在那里读取职业冲刺上限，因此谢幕或收割中影誓成员的整个
 * {@code tickMovement} 都以 {@code DualFacedMomentSprintCapMixin} 的无限上限运行。服务端按本局状态判定，成员自己的客户端按
 * 同步标记判定，使其冲刺预测一致。
 */
@Mixin(PlayerEntity.class)
public abstract class DualFacedMomentMovementMixin {
    @WrapMethod(method = "tickMovement")
    private void sparkdlc$useMomentStamina(Operation<Void> original) {
        DualFacedRoles.tickWithMomentStamina((PlayerEntity) (Object) this, original::call);
    }
}
