package dev.caecorthus.sparkdlc.client.mixin.hotbar;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.hotbar.HotbarWheel;
import net.minecraft.client.Mouse;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The open hotbar wheel takes the mouse movement that would turn the camera ({@code hotbar.HotbarWheel#onLook}).
 * Priority 1100, above the default 1000 of the other wrappers of this call (scope sensitivity, Perfumer aroma drift,
 * the remote views, the drone, the Control Expert stun), so it is applied last and is the outermost: the pointer
 * follows the player's own hand, never a drift or a scope's scaling, and while the wheel is open none of them runs.
 * With the wheel shut it calls through unchanged.
 * 打开的快捷栏轮盘接管本该转动视角的鼠标位移（hotbar.HotbarWheel#onLook）。优先级 1100，高于此调用上其他包装（瞄准镜
 * 灵敏度、调香师香气漂移、各远程视角、无人机、控制专家眩晕）默认的 1000，因此最后应用、位于最外层：指针只跟随玩家自己的手，
 * 不受漂移或瞄准镜缩放影响；轮盘打开期间它们都不运行。轮盘关闭时原样调用下去。
 */
@Mixin(value = Mouse.class, priority = 1100)
public abstract class HotbarWheelLookMixin {
    @WrapOperation(method = "updateMouse", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/network/ClientPlayerEntity;changeLookDirection(DD)V"))
    private void sparkdlc$wheelPointer(ClientPlayerEntity player, double deltaX, double deltaY,
                                       Operation<Void> original) {
        if (!HotbarWheel.onLook(deltaX, deltaY)) {
            original.call(player, deltaX, deltaY);
        }
    }
}
