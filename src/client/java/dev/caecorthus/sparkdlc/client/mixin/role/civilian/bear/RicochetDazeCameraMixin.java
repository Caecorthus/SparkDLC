package dev.caecorthus.sparkdlc.client.mixin.role.civilian.bear;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.role.civilian.bear.ricochet.RysTDazeClient;
import dev.caecorthus.sparkdlc.client.role.civilian.bear.ricochet.RysTDazeCurve;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Purely visual Rys-T ricochet jolt (D5): right after each of vanilla's two {@code tiltViewWhenHurt} calls
 * ({@code renderWorld}, whose view-bob stack is folded into the world projection, and {@code renderHand}) the daze's
 * roll, pitch and yaw are appended while the local player's own camera is active. The player's rotation, crosshair
 * ray and every aim the server sees never change.
 * Amplitudes already include vanilla's Distortion Effects scale ({@link RysTDazeClient#pose}).
 * <p>
 * The two calls are wrapped, instead of injecting at the method's RETURN (as until 2026-12-05), because TACZ
 * Refabricated cancels {@code tiltViewWhenHurt} at its HEAD for half a second after the local player is hit by a
 * bullet ({@code GunHurtBobTweak}), and a cancelled call never reaches a RETURN injector. The four wraps of these
 * calls (recoil kick, bolt sway, Rys-T daze, Tremor shake) nest in mixin config order, the earliest innermost, so
 * they append in the order their RETURN injectors ran.
 * 纯视觉的 Rys-T 跳弹震动（D5）：在原版两处 {@code tiltViewWhenHurt} 调用（{@code renderWorld}，其视角晃动栈并入世界投影；
 * 以及 {@code renderHand}）各自返回之后，只要本地玩家自己的镜头处于激活状态，就追加眩晕的翻滚、俯仰与偏航。玩家朝向、准星射线及服务端看到的任何瞄准都不会改变。幅度
 * 已乘以原版“视觉扭曲效果”比例（{@link RysTDazeClient#pose}）。
 * <p>
 * 之所以包装这两处调用，而不是像 2026-12-05 之前那样注入到方法的 RETURN：TACZ Refabricated 在本地玩家被子弹击中后的半秒内会在
 * {@code tiltViewWhenHurt} 的 HEAD 取消它（{@code GunHurtBobTweak}），而被取消的调用不会到达 RETURN 注入点。对这两处调用的四个
 * 包装（后坐抖动、拉栓晃动、Rys-T 眩晕、战栗抖动）按 mixin 配置顺序嵌套，最早的在最内层，因此追加顺序与原先 RETURN 注入的执行
 * 顺序相同。
 */
@Mixin(GameRenderer.class)
public abstract class RicochetDazeCameraMixin {
    @WrapOperation(
            method = {"renderWorld", "renderHand"},
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/GameRenderer;tiltViewWhenHurt(Lnet/minecraft/client/util/math/MatrixStack;F)V"
            ),
            require = 2
    )
    private void sparkdlc$applyRysTDaze(GameRenderer renderer, MatrixStack matrices, float tickDelta,
            Operation<Void> original) {
        original.call(renderer, matrices, tickDelta);
        if (!RysTDazeClient.active()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.getCameraEntity() != client.player) {
            return;
        }
        RysTDazeCurve.Pose pose = RysTDazeClient.pose(tickDelta);
        if (pose.hasJolt()) {
            // View-stack X/Y rotations by +angle tip the view down / turn it right (Minecraft pitch/yaw signs).
            // 视角栈绕 X/Y 轴正向旋转即低头/右转（与 Minecraft 俯仰/偏航符号一致）。
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(pose.roll()));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(pose.pitch()));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(pose.yaw()));
        }
    }
}
