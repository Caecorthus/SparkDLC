package dev.caecorthus.sparkdlc.client.mixin.health;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.health.condition.TremorScopeShake;
import dev.caecorthus.sparkdlc.client.health.condition.TremorShakeRules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Purely visual Tremor scope shake, beside the seam of the USEC bolt sway: right after each of vanilla's two
 * {@code tiltViewWhenHurt} calls ({@code renderWorld}, whose view stack is folded into the world projection, and
 * {@code renderHand}) the current shake is appended as a view rotation while the local player's own camera is active
 * (through one of the mod's scopes, or aiming a TACZ gun: {@code TremorScopeShake} decides). The picture-in-picture
 * lens reuses the main projection captured at {@code WorldRenderer#render} HEAD, so the lens shows the same shake,
 * magnified. It adds on top of the hurt tilt, the USEC recoil, bolt sway and Rys-T daze (their wraps of the same calls
 * are earlier in the mixin config, so nested inside this one and appended before it) and bobbing. The player's
 * rotation, the crosshair ray and every server-side aim stay untouched.
 * <p>
 * It wraps the two calls instead of injecting at the method's RETURN (as it did until 2026-12-05) because TACZ
 * Refabricated cancels {@code tiltViewWhenHurt} at its HEAD for half a second after the local player is hit by a
 * bullet ({@code GunHurtBobTweak}), and a cancelled call never reaches a RETURN injector: the shake would stop on
 * every hit of a firefight. Without such a cancel the result is the same as at RETURN.
 * 纯视觉的战栗开镜抖动，位于 USEC 拉栓晃动的接缝旁：在原版两处 {@code tiltViewWhenHurt} 调用（{@code renderWorld}，其视角栈并入
 * 世界投影；以及 {@code renderHand}）各自返回之后，只要本地玩家自己的镜头处于激活状态（透过本模组的瞄准镜，或用 TACZ 枪械瞄准：
 * 由 {@code TremorScopeShake} 判定），就把当前抖动作为视角旋转追加上去。画中画镜内渲染复用在 {@code WorldRenderer#render}
 * HEAD 捕获的主投影，因此镜内显示同一抖动并被放大。它叠加在受伤倾斜、USEC 后坐、拉栓晃动与 Rys-T 眩晕（它们对同一调用的
 * 包装在 mixin 配置中更靠前，嵌套在本包装之内，先于它追加）以及视角摇晃之上。玩家朝向、准星射线与服务端的一切瞄准都不受影响。
 * <p>
 * 之所以包装这两处调用，而不是像 2026-12-05 之前那样注入到方法的 RETURN：TACZ Refabricated 在本地玩家被子弹击中后的半秒内会在
 * {@code tiltViewWhenHurt} 的 HEAD 取消它（{@code GunHurtBobTweak}），而被取消的调用不会到达 RETURN 注入点，交火中每次中弹抖动
 * 都会中断。没有这种取消时，结果与注入 RETURN 相同。
 */
@Mixin(GameRenderer.class)
public abstract class TremorScopeShakeCameraMixin {
    @WrapOperation(
            method = {"renderWorld", "renderHand"},
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/GameRenderer;tiltViewWhenHurt(Lnet/minecraft/client/util/math/MatrixStack;F)V"
            ),
            require = 2
    )
    private void sparkdlc$applyTremorScopeShake(GameRenderer renderer, MatrixStack matrices, float tickDelta,
                                                Operation<Void> original) {
        original.call(renderer, matrices, tickDelta);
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
