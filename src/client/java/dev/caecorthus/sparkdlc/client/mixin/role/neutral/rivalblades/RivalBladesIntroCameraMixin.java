package dev.caecorthus.sparkdlc.client.mixin.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.client.role.neutral.rivalblades.RivalBladesIntro;
import dev.caecorthus.sparkdlc.client.role.neutral.rivalblades.RivalBladesIntroPath;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Places the camera on the Rival Blades intro path after vanilla has placed it. The cinematic is driven by the client
 * (SparkDLC has no server camera packet); the player's own position and look are untouched.
 * 在原版放好镜头之后，把镜头放到对立双刃开场的路径上。开场动画由客户端驱动（SparkDLC 没有服务端镜头数据包）；玩家自身的位置与朝向不变。
 */
@Mixin(Camera.class)
public abstract class RivalBladesIntroCameraMixin {
    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Shadow
    protected abstract void setPos(Vec3d pos);

    @Inject(method = "update", at = @At("RETURN"))
    private void sparkdlc$placeRivalIntroCamera(BlockView area, Entity focusedEntity, boolean thirdPerson,
                                                boolean inverseView, float tickDelta, CallbackInfo ci) {
        RivalBladesIntroPath.Pose pose = RivalBladesIntro.pose(tickDelta);
        if (pose == null) {
            return;
        }
        this.setRotation(pose.yaw(), pose.pitch());
        this.setPos(pose.pos());
    }
}
