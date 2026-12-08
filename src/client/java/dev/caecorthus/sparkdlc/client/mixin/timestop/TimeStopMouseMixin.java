/*
 * Derived from StarRailExpress MouseHandleSuppressMixin at commit 398b503c46e278a11b310343c47264121cebacea
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.timestop;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.caecorthus.sparkdlc.client.timestop.TimeStopClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player frozen by a time stop cannot look around or scroll the hotbar (StarRailExpress
 * {@code MouseHandleSuppressMixin}). Mouse look is wrapped, not cancelled, so the cursor delta is still consumed each
 * frame and the view does not jump when time resumes; the hotbar scroll bypasses KeyBinding, so it is blocked here,
 * but only in game: with a screen open (pause menu) scrolling still reaches the screen. Buttons and cursor movement
 * are never touched, so screens stay clickable (the Control Expert stun's precedent). Attack and use come from key
 * bindings, which {@code ClientKeyGate} already reads as released.
 * 被时停冻结的玩家不能转动视角，也不能滚动快捷栏（StarRailExpress {@code MouseHandleSuppressMixin}）。鼠标视角采用包装而非取消，
 * 每帧仍会消耗光标位移，时间恢复时视角不会跳变；快捷栏滚轮绕过 KeyBinding，因此在此阻止，但仅限游戏内：打开界面（暂停菜单）时
 * 滚轮仍会传给界面。从不改动鼠标按键与光标移动，界面始终可以点击（沿用控场专家眩晕的先例）。攻击与使用来自按键绑定，
 * {@code ClientKeyGate} 已把它们读作未按下。
 */
@Mixin(Mouse.class)
public abstract class TimeStopMouseMixin {
    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$blockFrozenHotbarScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (MinecraftClient.getInstance().currentScreen == null && TimeStopClient.isLocalPlayerFrozen()) {
            ci.cancel();
        }
    }

    @WrapWithCondition(
            method = "updateMouse",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/network/ClientPlayerEntity;changeLookDirection(DD)V")
    )
    private boolean sparkdlc$lockFrozenCamera(ClientPlayerEntity player, double cursorDeltaX, double cursorDeltaY) {
        return !TimeStopClient.isLocalPlayerFrozen();
    }
}
