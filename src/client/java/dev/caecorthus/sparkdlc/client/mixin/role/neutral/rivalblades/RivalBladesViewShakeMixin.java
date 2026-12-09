package dev.caecorthus.sparkdlc.client.mixin.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.client.role.neutral.rivalblades.RivalBladesFeedback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Rival Blades screen shake as a view rotation after the vanilla hurt tilt (the Tremor pattern): only the picture moves,
 * the player's aim stays where it was. Skipped while the camera follows another entity.
 * 对立双刃的震屏以视角旋转的形式加在原版受伤倾斜之后（与震颤相同的做法）：只有画面在动，玩家的准星方向不变。镜头跟随其他实体时跳过。
 */
@Mixin(GameRenderer.class)
public abstract class RivalBladesViewShakeMixin {
    @Inject(method = "tiltViewWhenHurt", at = @At("RETURN"))
    private void sparkdlc$applyRivalBladesShake(MatrixStack matrices, float tickDelta, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.getCameraEntity() != client.player) {
            return;
        }
        float[] angles = RivalBladesFeedback.shakeAngles();
        if (angles == null) {
            return;
        }
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(angles[0]));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-angles[1]));
    }
}
