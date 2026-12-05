package dev.caecorthus.sparkdlc.client.mixin.settings;

import dev.caecorthus.sparkdlc.client.settings.screen.KeyCaptureScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.option.ControlsListWidget;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The key button of a row in the Controls screen opens {@link KeyCaptureScreen} instead of highlighting the row:
 * vanilla's own capture takes the first key event, so a combination ("Alt + V") could never be entered there, Alt
 * alone would already be bound.
 *
 * <p>{@code method_19871} is the press action of that button, the lambda in the row's constructor that sets
 * {@code KeybindsScreen.selectedKeyBinding}; a lambda has no Yarn name, its intermediary name is the same in
 * development and in the released game. The row's reset button and "Reset All" stay vanilla: they bind the default
 * key, which brings the default modifiers with it ({@code KeyCombos.onRebound}).</p>
 *
 * “按键设置”界面中每一行的按键按钮改为打开 {@link KeyCaptureScreen}，而不是高亮该行：原版自己的捕获会接受第一个按键事件，
 * 在那里永远输入不了组合键（“Alt + V”），单是 Alt 就已经被绑定了。
 *
 * <p>{@code method_19871} 是该按钮的按下动作，即行的构造函数里设置 {@code KeybindsScreen.selectedKeyBinding} 的 lambda；lambda
 * 没有 Yarn 名称，它的中介名在开发环境与正式游戏里相同。行内的重置按钮和“重置全部”保持原版：它们绑定默认按键，默认修饰键随之
 * 恢复（{@code KeyCombos.onRebound}）。</p>
 */
@Mixin(ControlsListWidget.KeyBindingEntry.class)
public abstract class ControlsKeyBindingEntryMixin {
    @Inject(
            method = "method_19871(Lnet/minecraft/client/option/KeyBinding;Lnet/minecraft/client/gui/widget/ButtonWidget;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void sparkdlc$openKeyCapture(KeyBinding binding, ButtonWidget button, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.currentScreen == null) {
            return;
        }
        client.setScreen(new KeyCaptureScreen(client.currentScreen, binding));
        ci.cancel();
    }
}
