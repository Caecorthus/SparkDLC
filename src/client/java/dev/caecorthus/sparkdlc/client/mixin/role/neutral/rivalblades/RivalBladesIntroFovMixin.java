package dev.caecorthus.sparkdlc.client.mixin.role.neutral.rivalblades;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.client.role.neutral.rivalblades.RivalBladesIntro;
import dev.caecorthus.sparkdlc.client.role.neutral.rivalblades.RivalBladesIntroPath;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The world field of view along the Rival Blades intro path (the hand pass, {@code changingFov == false}, is left alone).
 * 对立双刃开场路径上的世界视野（手部渲染那一次，即 {@code changingFov == false}，保持不变）。
 */
@Mixin(GameRenderer.class)
public abstract class RivalBladesIntroFovMixin {
    @ModifyReturnValue(method = "getFov(Lnet/minecraft/client/render/Camera;FZ)D", at = @At("RETURN"))
    private double sparkdlc$rivalIntroFov(double original, @Local(argsOnly = true) float tickDelta,
                                          @Local(argsOnly = true) boolean changingFov) {
        if (!changingFov) {
            return original;
        }
        RivalBladesIntroPath.Pose pose = RivalBladesIntro.pose(tickDelta);
        return pose == null ? original : pose.fov();
    }
}
