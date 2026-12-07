package dev.caecorthus.sparkdlc.client.mixin.hotbar;

import dev.caecorthus.sparkdlc.client.hotbar.HotbarWheel;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Clicks and scrolling for the open hotbar wheel ({@code hotbar.HotbarWheel}); with the wheel shut or a screen open
 * both hooks pass through. Priority 500, below the default 1000 of the other {@code Mouse} hooks, so these HEAD hooks
 * run first: a click or scroll the wheel takes never reaches the M67 intent, the scope zoom or the hotbar.
 * 打开的快捷栏轮盘的点击与滚动（hotbar.HotbarWheel）；轮盘关闭或界面打开时两个钩子都原样放行。优先级 500，低于其他
 * Mouse 钩子默认的 1000，因此这些 HEAD 钩子最先运行：被轮盘接管的点击或滚动不会到达 M67 意图、瞄准镜缩放或快捷栏。
 */
@Mixin(value = Mouse.class, priority = 500)
public abstract class HotbarWheelMouseMixin {
    @Inject(method = "onMouseButton", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$wheelClick(long window, int button, int action, int mods, CallbackInfo ci) {
        if (window == MinecraftClient.getInstance().getWindow().getHandle()
                && HotbarWheel.onMouseButton(button, action)) {
            ci.cancel();
        }
    }

    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$wheelScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (window == MinecraftClient.getInstance().getWindow().getHandle() && HotbarWheel.onMouseScroll(vertical)) {
            ci.cancel();
        }
    }
}
