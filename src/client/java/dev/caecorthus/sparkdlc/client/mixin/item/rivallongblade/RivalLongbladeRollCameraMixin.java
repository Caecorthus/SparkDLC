/*
 * Derived from StarRailExpress RivalBladeRollCameraMixin at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.item.rivallongblade;

import dev.caecorthus.sparkdlc.client.item.rivallongblade.RivalLongbladeAnimations;
import dev.caecorthus.sparkdlc.client.item.rivallongblade.RivalLongbladeMoves;
import net.minecraft.client.MinecraftClient;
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
 * The local dodge roll's camera: a dip and a small pull back ({@code moveBy(-0.10c, -0.35c, lateral)}, with
 * {@code lateral = dot(rollDir, cameraLeft)·8c·0.02}), position only, so aim and the crosshair ray keep the player's
 * yaw and pitch; the camera never turns over. Only while the camera follows the local player (not the Seeker remote or
 * the Raven crow, which swap the focused entity at {@code update} HEAD). At {@code update} TAIL: {@code update}
 * rebuilds position and rotation every frame, so nothing accumulates. It composes with the other TAIL / RETURN hooks
 * on {@code update} (Wathe's scenery offset, a camera shake turning yaw / pitch) whatever their order: each adds its
 * own small offset or rotation.
 * 本机闪避翻滚的镜头：下沉并轻微后拉（{@code moveBy(-0.10c, -0.35c, lateral)}，{@code lateral = dot(翻滚方向, 镜头左方)·8c·0.02}），
 * 只改位置，瞄准与准星射线保持玩家的偏航与俯仰；镜头从不翻转。仅在镜头跟随本机玩家时（搜寻者遥控与化鸦乌鸦会在 {@code update} HEAD
 * 替换焦点实体，此时不生效）。位于 {@code update} TAIL：{@code update} 每帧重建位置与朝向，不会累积。与 {@code update} 上其他
 * TAIL / RETURN 钩子（Wathe 的场景偏移、改动偏航 / 俯仰的震屏）无论先后都能叠加：各自只加上自己的小偏移或旋转。
 */
@Mixin(Camera.class)
public abstract class RivalLongbladeRollCameraMixin {
    @Shadow
    protected abstract void moveBy(float forward, float up, float sideways);

    @Inject(method = "update", at = @At("TAIL"))
    private void sparkdlc$rivalRollCamera(BlockView area, Entity focusedEntity, boolean thirdPerson,
                                          boolean inverseView, float tickDelta, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || focusedEntity != client.player) {
            return;
        }
        float progress = RivalLongbladeAnimations.rollProgress(focusedEntity.getUuid());
        if (progress < 0.0F) {
            return;
        }
        float curl = RivalLongbladeMoves.rollCurl(progress);
        if (curl <= 0.001F) {
            return;
        }
        float lateral = 0.0F;
        Vec3d rollDir = RivalLongbladeAnimations.rollDirection(focusedEntity.getUuid());
        if (rollDir != null && rollDir.horizontalLengthSquared() > 1.0E-6) {
            float yawRad = (float) Math.toRadians(((Camera) (Object) this).getYaw());
            Vec3d left = new Vec3d(Math.cos(yawRad), 0.0, Math.sin(yawRad));
            lateral = (float) rollDir.normalize().dotProduct(left) * RivalLongbladeMoves.rollCameraTilt(progress) * 0.02F;
        }
        moveBy(-0.10F * curl, RivalLongbladeMoves.rollCameraDrop(progress), lateral);
    }
}
