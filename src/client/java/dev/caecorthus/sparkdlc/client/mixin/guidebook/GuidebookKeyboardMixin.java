package dev.caecorthus.sparkdlc.client.mixin.guidebook;

import dev.caecorthus.sparkdlc.client.guidebook.GuidebookKeybind;
import net.minecraft.client.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observe the guide key before vanilla's shared-key map. / 在原版同键映射前观察指南按键。 */
@Mixin(Keyboard.class)
public abstract class GuidebookKeyboardMixin {
    @Inject(method = "onKey", at = @At("HEAD"))
    private void sparkdlc$guideKey(long window, int key, int scanCode, int action, int modifiers, CallbackInfo ci) {
        GuidebookKeybind.onKey(window, key, scanCode, action);
    }
}
