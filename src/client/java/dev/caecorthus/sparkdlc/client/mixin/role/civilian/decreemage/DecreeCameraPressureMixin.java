/*
 * Derived from StarRailExpress DecreeCameraMixin at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.client.role.civilian.decreemage.DecreeImpactFx;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The 0.45 s tremble of the camera when a decree is issued around the local player: at most 2.2 cm up and sideways,
 * dying away. {@code update} rebuilds the camera every frame, so the offset added at its RETURN never accumulates and
 * touches neither the player's look, the crosshair target nor any setting. Only the local player's own camera.
 * Vanilla target, remap = true.
 * 律令在本地玩家周围颁布时镜头 0.45 秒的震颤：上下与左右至多 2.2 厘米，逐渐消失。{@code update} 每帧都会重建镜头，因此在其 RETURN
 * 处叠加的位移不会累积，也不影响玩家朝向、准星目标或任何设置。只作用于本地玩家自己的镜头。原版目标，remap = true。
 */
@Mixin(Camera.class)
public abstract class DecreeCameraPressureMixin {
    @Shadow
    protected abstract void moveBy(float f, float g, float h);

    @Inject(method = "update", at = @At("RETURN"))
    private void sparkdlc$decreeCameraPressure(BlockView area, Entity focusedEntity, boolean thirdPerson,
                                               boolean inverseView, float tickDelta, CallbackInfo ci) {
        float pressure = DecreeImpactFx.cameraPressure();
        if (pressure <= 0.0F || focusedEntity != MinecraftClient.getInstance().player) {
            return;
        }
        double time = System.nanoTime() / 1_000_000_000.0D;
        this.moveBy(0.0F, (float) Math.sin(time * 75.0D) * pressure, (float) Math.cos(time * 62.0D) * pressure);
    }
}
