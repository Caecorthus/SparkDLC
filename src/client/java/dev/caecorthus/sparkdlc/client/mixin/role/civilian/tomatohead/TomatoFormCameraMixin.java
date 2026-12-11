package dev.caecorthus.sparkdlc.client.mixin.role.civilian.tomatohead;

import dev.caecorthus.sparkdlc.client.role.civilian.tomatohead.TomatoFormView;
import dev.caecorthus.sparkdlc.client.role.civilian.tomatohead.TomatoFormViewRules;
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
 * Where the forced third-person camera of the local tomato sits. Vanilla turns the camera around the eyes, 4 blocks
 * behind them; a tomato's eyes are 0.18 above the floor, so that camera lies on the ground and, as soon as the player
 * looks up, is clipped back into the tomato. Right after vanilla's own third-person pull-back (the first
 * {@code moveBy} of {@code update}), this puts the camera again: around a point higher above the tomato
 * ({@code TomatoFormView#cameraPivot}), {@code CAMERA_DISTANCE} behind it, pulled in by vanilla's own
 * {@code clipToSpace} so it never enters a block. The player's position and look are untouched. The hook is inside
 * the third-person branch and not at RETURN on purpose: every RETURN hook of {@code update} (Wathe's train shake, the
 * Rival Blades intro and roll cameras) still runs after it and works on the camera placed here. Vanilla target,
 * remap = true.
 * 本地西红柿的强制第三人称镜头放在哪里。原版让镜头环绕眼睛、位于其后方 4 格；西红柿的眼睛离地 0.18，这样镜头会贴在地面上，玩家一抬头
 * 就被裁剪回西红柿内部。紧接在原版自己的第三人称后拉（{@code update} 中的第一个 {@code moveBy}）之后，这里重新放置镜头：环绕西红柿上方
 * 更高的一点（{@code TomatoFormView#cameraPivot}），位于其后方 {@code CAMERA_DISTANCE} 处，并由原版自己的 {@code clipToSpace} 拉近，因此
 * 从不进入方块。玩家的位置与朝向不变。钩子特意放在第三人称分支内而不是 RETURN：{@code update} 的所有 RETURN 钩子（Wathe 的列车晃动、
 * 对立双刃的开场与翻滚镜头）仍在其后运行，作用于这里放好的镜头。原版目标，remap = true。
 */
@Mixin(Camera.class)
public abstract class TomatoFormCameraMixin {
    @Shadow
    protected abstract void setPos(Vec3d pos);

    @Shadow
    protected abstract void moveBy(float f, float g, float h);

    @Shadow
    private float clipToSpace(float f) {
        throw new AssertionError();
    }

    @Inject(
            method = "update",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;moveBy(FFF)V", ordinal = 0,
                    shift = At.Shift.AFTER)
    )
    private void sparkdlc$placeTomatoFormCamera(BlockView area, Entity focusedEntity, boolean thirdPerson,
                                                boolean inverseView, float tickDelta, CallbackInfo ci) {
        Vec3d pivot = TomatoFormView.cameraPivot(area, focusedEntity, tickDelta);
        if (pivot == null) {
            return;
        }
        this.setPos(pivot);
        this.moveBy(-this.clipToSpace(TomatoFormViewRules.CAMERA_DISTANCE), 0.0F, 0.0F);
    }
}
