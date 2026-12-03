package dev.caecorthus.sparkdlc.mixin.role.neutral.dualfaced;

import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedRoles;
import dev.doctor4t.wathe.api.Role;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Wathe seam (common, {@code remap = false}): during the curtain or the harvest the sworn pair's sprint cap reads -1,
 * Wathe's "unlimited", but only inside the movement tick that {@code DualFacedMomentMovementMixin} scopes for a member
 * of that pair ({@link DualFacedRoles#tickWithMomentStamina}). Every other read of the Shadow Gunner's or Shadow
 * Blade's cap, and every other role, keeps the registered value.
 * Wathe 接缝（通用，{@code remap = false}）：谢幕或收割时刻中，影誓双方的冲刺上限读作 -1（Wathe 的“无限”），但仅限于
 * {@code DualFacedMomentMovementMixin} 为这对搭档成员划定的移动 tick 之内（{@link DualFacedRoles#tickWithMomentStamina}）。
 * 影铳、影刃在其他任何地方读取的上限以及其他所有职业都保持注册值。
 */
@Mixin(value = Role.class, remap = false)
public abstract class DualFacedMomentSprintCapMixin {
    @Inject(method = "getMaxSprintTime", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$allowUnlimitedMomentSprint(CallbackInfoReturnable<Integer> cir) {
        if (DualFacedRoles.hasMomentSprintCap((Role) (Object) this)) cir.setReturnValue(-1);
    }
}
