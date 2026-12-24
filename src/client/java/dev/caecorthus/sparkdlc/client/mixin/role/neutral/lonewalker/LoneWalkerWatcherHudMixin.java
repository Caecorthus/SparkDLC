package dev.caecorthus.sparkdlc.client.mixin.role.neutral.lonewalker;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.client.lonewalker.LoneWalkerWatcherClient;
import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Wathe hides Tab only for living players. Treat Tab as released for watchers without changing the binding or list.
 * Wathe 只对活人隐藏 Tab。观看者渲染时按松开 Tab 处理，不改按键状态和网络玩家列表。
 */
@Mixin(InGameHud.class)
public abstract class LoneWalkerWatcherHudMixin {
    @ModifyExpressionValue(method = "renderPlayerList", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/option/KeyBinding;isPressed()Z"))
    private boolean sparkdlc$hideWatcherTab(boolean pressed) {
        return pressed && !LoneWalkerWatcherClient.isLocalWatcher();
    }
}
