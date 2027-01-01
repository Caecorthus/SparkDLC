package dev.caecorthus.sparkdlc.mixin.role.neutral.newyearpig;

import dev.caecorthus.sparkdlc.role.neutral.newyearpig.NewYearPigRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.ScoreboardRoleSelectorComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

/**
 * Direct locks bypass forceRole's special-role filter. Refuse before Wathe removes the player's existing lock.
 * 直接锁定会绕过 forceRole 的特殊职业过滤，须在 Wathe 移除玩家原有锁定前拒绝。
 */
@Mixin(value = ScoreboardRoleSelectorComponent.class, remap = false)
public abstract class NewYearPigLockMixin {
    @Inject(method = "addForcedRole", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$rejectPigLock(Role role, UUID player, CallbackInfo ci) {
        if (NewYearPigRules.isNewYearPig(role)) {
            ci.cancel();
        }
    }
}
