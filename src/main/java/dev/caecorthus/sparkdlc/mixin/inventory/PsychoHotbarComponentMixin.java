package dev.caecorthus.sparkdlc.mixin.inventory;

import dev.caecorthus.sparkdlc.inventory.PsychoHotbarSelection;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PlayerPsychoComponent.class, remap = false)
public abstract class PsychoHotbarComponentMixin {
    @Inject(method = "getPsychoTicks", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$skipOnlyTheBatSlotCheck(CallbackInfoReturnable<Integer> cir) {
        if (PsychoHotbarSelection.skipBatLock((PlayerPsychoComponent) (Object) this)) cir.setReturnValue(0);
    }
}
