package dev.caecorthus.sparkdlc.client.mixin.settings;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.client.input.InstinctKeyController;
import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyBinding.class)
public abstract class KeyBindingMixin {
    // A stun can cancel isPressed before the field is read. Observe both edges here even during a lock.
    // 眩晕可在读取字段前取消 isPressed，因此在写入时记录按下与松开，封锁期间也不漏掉。
    @Inject(method = "setPressed", at = @At("TAIL"))
    private void sparkdlc$trackWatheInstinctKey(boolean pressed, CallbackInfo ci) {
        KeyBinding key = (KeyBinding) (Object) this;
        if (InstinctKeyController.shouldHandle(key.getTranslationKey())) {
            InstinctKeyController.keyChanged(pressed);
        }
    }

    // Replace only the raw value, leaving every HEAD and RETURN input lock in force.
    // 仅替换原始按键值，保留 HEAD 和 RETURN 的全部输入限制。
    @ModifyExpressionValue(method = "isPressed", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/option/KeyBinding;pressed:Z"))
    private boolean sparkdlc$toggleWatheInstinctKey(boolean physicalDown) {
        KeyBinding key = (KeyBinding) (Object) this;
        return InstinctKeyController.shouldHandle(key.getTranslationKey())
                ? InstinctKeyController.effectivePressed(physicalDown) : physicalDown;
    }
}
