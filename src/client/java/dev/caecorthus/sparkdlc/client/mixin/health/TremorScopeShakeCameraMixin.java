package dev.caecorthus.sparkdlc.client.mixin.health;

import dev.caecorthus.sparkdlc.client.health.condition.TremorScopeShake;
import dev.caecorthus.sparkdlc.client.health.condition.TremorShakeRules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Purely visual Tremor scope shake, on the seam of the USEC bolt sway: at every return of {@code tiltViewWhenHurt}
 * (the view stack vanilla folds into the world projection and the hand pass) the current shake is appended as a view
 * rotation while the local player's own camera is active. The picture-in-picture lens reuses the main projection
 * captured at {@code WorldRenderer#render} HEAD, so the lens shows the same shake, magnified. It adds on top of the
 * hurt tilt, the USEC recoil and bolt sway (applied before it, by mixin config order) and bobbing. The player's
 * rotation, the crosshair ray and every server-side aim stay untouched.
 * 纯视觉的战栗开镜抖动，沿用 USEC 拉栓晃动的接缝：在 {@code tiltViewWhenHurt} 的每个返回点（原版将该视角栈并入世界投影与手部
 * 绘制），只要本地玩家自己的镜头处于激活状态，就把当前抖动作为视角旋转追加上去。画中画镜内渲染复用在 {@code WorldRenderer#render}
 * HEAD 捕获的主投影，因此镜内显示同一抖动并被放大。它叠加在受伤倾斜、USEC 后坐与拉栓晃动（按 mixin 配置顺序先于它应用）以及视角
 * 摇晃之上。玩家朝向、准星射线与服务端的一切瞄准都不受影响。
 */
@Mixin(GameRenderer.class)
public abstract class TremorScopeShakeCameraMixin {
    @Inject(method = "tiltViewWhenHurt", at = @At("RETURN"))
    private void sparkdlc$applyTremorScopeShake(MatrixStack matrices, float tickDelta, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.getCameraEntity() != client.player) {
            return;
        }
        TremorShakeRules.Angles shake = TremorScopeShake.currentAngles(tickDelta);
        if (shake.isZero()) {
            return;
        }
        // View-space rotations: +Y turns the view right, -X tilts it up, +Z rolls the camera clockwise.
        // 视角空间旋转：绕 +Y 视角右转，绕 -X 视角上抬，绕 +Z 镜头顺时针滚转。
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(shake.yaw()));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-shake.pitch()));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(shake.roll()));
    }
}
