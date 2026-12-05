package dev.caecorthus.sparkdlc.client.mixin.role.civilian.usec;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecBoltSway;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecBoltSwayClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Purely visual scoped AXMC bolt sway, the recoil kick's seam: right after each of vanilla's two
 * {@code tiltViewWhenHurt} calls ({@code renderWorld}, whose view stack is folded into the world projection, and
 * {@code renderHand}) the current sway is appended as a view rotation while the local player's own camera is active.
 * It adds on top of the hurt tilt, the recoil kick, bobbing (applied
 * after this stack) and FOV changes. The PiP lens pass never calls this method; it reuses the main projection captured
 * at {@code WorldRenderer#render} HEAD, so the lens shows the same rotation, magnified. Reads are side-effect free
 * (state advances once per client tick), so both calls per frame agree. The player's rotation, the crosshair ray and
 * the fire packet's aim never change.
 * <p>
 * The two calls are wrapped, instead of injecting at the method's RETURN (as until 2026-12-05), because TACZ
 * Refabricated cancels {@code tiltViewWhenHurt} at its HEAD for half a second after the local player is hit by a
 * bullet ({@code GunHurtBobTweak}), and a cancelled call never reaches a RETURN injector. The four wraps of these
 * calls (recoil kick, bolt sway, Rys-T daze, Tremor shake) nest in mixin config order, the earliest innermost, so
 * they append in the order their RETURN injectors ran.
 * 纯视觉的开镜 AXMC 拉栓晃动，沿用后坐抖动的接缝：在原版两处 {@code tiltViewWhenHurt} 调用（{@code renderWorld}，其视角栈并入
 * 世界投影；以及 {@code renderHand}）各自返回之后，只要本地玩家自己的镜头处于激活状态，就把当前晃动作为视角旋转追加上去。它叠加在受伤倾斜、后坐抖动、视角摇晃
 * （在此栈之后应用）与视野变化之上。画中画镜内渲染从不调用该方法，而是复用在 {@code WorldRenderer#render} HEAD 捕获的主投影，
 * 因此镜内显示同一旋转并被放大。读取没有副作用（状态每个客户端刻推进一次），所以每帧的两次调用结果一致。玩家朝向、准星射线
 * 与开火数据包的朝向都不会改变。
 * <p>
 * 之所以包装这两处调用，而不是像 2026-12-05 之前那样注入到方法的 RETURN：TACZ Refabricated 在本地玩家被子弹击中后的半秒内会在
 * {@code tiltViewWhenHurt} 的 HEAD 取消它（{@code GunHurtBobTweak}），而被取消的调用不会到达 RETURN 注入点。对这两处调用的四个
 * 包装（后坐抖动、拉栓晃动、Rys-T 眩晕、战栗抖动）按 mixin 配置顺序嵌套，最早的在最内层，因此追加顺序与原先 RETURN 注入的执行
 * 顺序相同。
 */
@Mixin(GameRenderer.class)
public abstract class UsecBoltSwayCameraMixin {
    @WrapOperation(
            method = {"renderWorld", "renderHand"},
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/GameRenderer;tiltViewWhenHurt(Lnet/minecraft/client/util/math/MatrixStack;F)V"
            ),
            require = 2
    )
    private void sparkdlc$applyUsecBoltSway(GameRenderer renderer, MatrixStack matrices, float tickDelta,
            Operation<Void> original) {
        original.call(renderer, matrices, tickDelta);
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.getCameraEntity() != client.player) {
            return;
        }
        UsecBoltSway.Angles sway = UsecBoltSwayClient.currentAngles(tickDelta);
        if (sway.isZero()) {
            return;
        }
        // View-space rotations: +Y turns the view right, -X tilts it up, +Z rolls the camera clockwise.
        // 视角空间旋转：绕 +Y 视角右转，绕 -X 视角上抬，绕 +Z 镜头顺时针滚转。
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(sway.yaw()));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-sway.pitch()));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(sway.roll()));
    }
}
