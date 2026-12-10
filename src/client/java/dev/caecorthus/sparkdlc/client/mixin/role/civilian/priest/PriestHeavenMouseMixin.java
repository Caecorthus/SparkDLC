package dev.caecorthus.sparkdlc.client.mixin.role.civilian.priest;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.caecorthus.sparkdlc.client.role.civilian.priest.PriestHeavenClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player the Priest's sequence holds still ({@code PriestHeavenClient#locksLocalInput}) cannot look around or scroll
 * the hotbar: the mouse half of the lock whose key half is in {@code ClientKeyGate}, written like the time stop's
 * {@code TimeStopMouseMixin}. Mouse look is wrapped, not cancelled, so the cursor delta is still consumed each frame
 * and the view does not jump when the round ends; the hotbar scroll is blocked only in game, so a screen still gets
 * its wheel. Both conditions stack with the time stop's on the same call: the look turns only when neither holds it.
 * Vanilla target, remap = true.
 * 被神父流程定住的玩家（{@code PriestHeavenClient#locksLocalInput}）不能转动视角，也不能滚动快捷栏：这是输入锁的鼠标部分，按键部分在
 * {@code ClientKeyGate}，写法与时停的 {@code TimeStopMouseMixin} 相同。鼠标视角采用包装而非取消，每帧仍会消耗光标位移，对局结束时视角
 * 不会跳变；快捷栏滚轮只在游戏内被阻止，界面仍能收到滚轮。两个条件与时停的条件叠加在同一次调用上：只有两者都不定住时视角才会转动。
 * 原版目标，remap = true。
 */
@Mixin(Mouse.class)
public abstract class PriestHeavenMouseMixin {
    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$blockHeldHotbarScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (MinecraftClient.getInstance().currentScreen == null && PriestHeavenClient.locksLocalInput()) {
            ci.cancel();
        }
    }

    @WrapWithCondition(
            method = "updateMouse",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/network/ClientPlayerEntity;changeLookDirection(DD)V")
    )
    private boolean sparkdlc$lockHeldCamera(ClientPlayerEntity player, double cursorDeltaX, double cursorDeltaY) {
        return !PriestHeavenClient.locksLocalInput();
    }
}
