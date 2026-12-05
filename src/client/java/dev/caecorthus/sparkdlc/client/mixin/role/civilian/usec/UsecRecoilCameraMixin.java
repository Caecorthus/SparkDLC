package dev.caecorthus.sparkdlc.client.mixin.role.civilian.usec;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecFireInput;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecRecoil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Purely visual USEC recoil kick: right after each of vanilla's two {@code tiltViewWhenHurt} calls
 * ({@code renderWorld}, whose view-bob stack is folded into the world projection, and {@code renderHand}), a decaying
 * upward pitch is appended while the local player's own camera is active. The player's rotation, the crosshair ray
 * and the fire packet's aim never change.
 * <p>
 * The two calls are wrapped, instead of injecting at the method's RETURN (as until 2026-12-05), because TACZ
 * Refabricated cancels {@code tiltViewWhenHurt} at its HEAD for half a second after the local player is hit by a
 * bullet ({@code GunHurtBobTweak}), and a cancelled call never reaches a RETURN injector. The four wraps of these
 * calls (recoil kick, bolt sway, Rys-T daze, Tremor shake) nest in mixin config order, the earliest innermost, so
 * they append in the order their RETURN injectors ran.
 * 纯视觉的 USEC 后坐抖动：在原版两处 {@code tiltViewWhenHurt} 调用（{@code renderWorld}，其视角晃动栈并入世界投影；以及
 * {@code renderHand}）各自返回之后，只要本地玩家自己的镜头处于激活状态，就追加一个逐渐衰减的上扬俯仰。玩家朝向、准星射线与开火数据包的朝向都不会改变。
 * <p>
 * 之所以包装这两处调用，而不是像 2026-12-05 之前那样注入到方法的 RETURN：TACZ Refabricated 在本地玩家被子弹击中后的半秒内会在
 * {@code tiltViewWhenHurt} 的 HEAD 取消它（{@code GunHurtBobTweak}），而被取消的调用不会到达 RETURN 注入点。对这两处调用的四个
 * 包装（后坐抖动、拉栓晃动、Rys-T 眩晕、战栗抖动）按 mixin 配置顺序嵌套，最早的在最内层，因此追加顺序与原先 RETURN 注入的执行
 * 顺序相同。
 */
@Mixin(GameRenderer.class)
public abstract class UsecRecoilCameraMixin {
    @WrapOperation(
            method = {"renderWorld", "renderHand"},
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/GameRenderer;tiltViewWhenHurt(Lnet/minecraft/client/util/math/MatrixStack;F)V"
            ),
            require = 2
    )
    private void sparkdlc$applyUsecRecoil(GameRenderer renderer, MatrixStack matrices, float tickDelta,
            Operation<Void> original) {
        original.call(renderer, matrices, tickDelta);
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.getCameraEntity() != client.player) {
            return;
        }
        float kick = UsecRecoil.currentKickDegrees(tickDelta, UsecFireInput.recoilFovMultiplier());
        if (kick != 0.0F) {
            // A negative X rotation of the view stack pitches the view up. / 视角栈绕 X 轴负向旋转即向上仰。
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-kick));
        }
    }
}
