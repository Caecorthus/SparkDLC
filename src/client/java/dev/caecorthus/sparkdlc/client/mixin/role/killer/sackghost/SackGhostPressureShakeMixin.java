package dev.caecorthus.sparkdlc.client.mixin.role.killer.sackghost;

import dev.caecorthus.sparkdlc.client.role.killer.sackghost.fx.SackGhostScreenFeedback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The view's slow sway while the local player stands in a Sack Ghost realm's pressure, as a view rotation after the
 * vanilla hurt tilt (the hook of {@code RivalBladesViewShakeMixin}): only the picture moves, the player's aim stays
 * where it was. Skipped while the camera follows another entity.
 * 本地玩家身处布袋鬼里世界压迫范围时画面的缓慢晃动，以视角旋转的形式加在原版受伤倾斜之后（与 {@code RivalBladesViewShakeMixin}
 * 相同的钩子）：只有画面在动，玩家的准星方向不变。镜头跟随其他实体时跳过。
 */
@Mixin(GameRenderer.class)
public abstract class SackGhostPressureShakeMixin {
    @Inject(method = "tiltViewWhenHurt", at = @At("RETURN"))
    private void sparkdlc$applySackGhostPressureShake(MatrixStack matrices, float tickDelta, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.getCameraEntity() != client.player) {
            return;
        }
        float[] angles = SackGhostScreenFeedback.shakeAngles(tickDelta);
        if (angles == null) {
            return;
        }
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(angles[0]));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-angles[1]));
    }
}
