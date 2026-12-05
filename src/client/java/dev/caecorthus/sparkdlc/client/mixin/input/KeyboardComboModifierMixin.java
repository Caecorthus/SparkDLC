package dev.caecorthus.sparkdlc.client.mixin.input;

import dev.caecorthus.sparkdlc.client.input.combo.KeyCombos;
import net.minecraft.client.Keyboard;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Feeds every key event of the game window to {@link KeyCombos#onRawKey}, which follows Ctrl, Alt and Shift. At the
 * HEAD of {@code onKey}, because a screen can take an event before any key binding hears of it, and the modifiers
 * must be known by then: the key capture screen and {@code matchesKey} read them.
 * 把游戏窗口的每次按键事件送给 {@link KeyCombos#onRawKey}，由它记录 Ctrl、Alt 与 Shift 的状态。挂在 {@code onKey} 的 HEAD，
 * 因为界面可能在任何按键绑定得知之前就吃掉事件，而那时修饰键状态必须已经更新：按键捕获界面和 {@code matchesKey} 都要读取。
 */
@Mixin(Keyboard.class)
public abstract class KeyboardComboModifierMixin {
    @Shadow
    @Final
    private MinecraftClient client;

    @Inject(method = "onKey", at = @At("HEAD"))
    private void sparkdlc$followModifierKeys(long window, int key, int scanCode, int action, int modifiers,
                                             CallbackInfo ci) {
        if (window == this.client.getWindow().getHandle()) {
            KeyCombos.onRawKey(key, action);
        }
    }
}
