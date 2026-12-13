/*
 * Behavioral port of StarRailExpress's SkyboxMixin — licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 */

package dev.caecorthus.sparkdlc.client.mixin.compat.mapcontent;

import dev.caecorthus.sparkdlc.client.compat.mapcontent.scene.SceneSkyboxRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.WorldRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces the vanilla sky with the scene skybox the round-synced state selects, exactly the
 * original hook: only while a synced skybox applies does this take over; otherwise the vanilla sky
 * (sun, moon, stars) draws untouched. {@code require = 0}: the skybox is cosmetic, so a renderer
 * mod that reworks this method costs the effect instead of the launch. Priority 900 like the
 * original, so a show that cancelled the sky earlier keeps its say through {@code isCancelled()}.
 * 以局中同步状态选择的场景天空盒替换原版天空，与原作钩子一致：仅在同步的天空盒生效时接管；否则原版
 * 天空（太阳、月亮、星星）照常绘制。{@code require = 0}：天空盒只是表现，改写此方法的渲染模组只会
 * 失去该效果而不至于无法启动。与原作一样 priority 取 900，因此更早取消天空的演出通过
 * {@code isCancelled()} 保持其优先权。
 */
@Mixin(value = WorldRenderer.class, priority = 900)
public abstract class SceneSkyboxWorldRendererMixin {
    @Inject(method = "renderSky", at = @At("HEAD"), cancellable = true, require = 0)
    private void sparkdlc$renderSceneSkybox(Matrix4f matrices, Matrix4f projection, float tickDelta, Camera camera,
            boolean thickFog, Runnable fogCallback, CallbackInfo ci) {
        if (ci.isCancelled()) {
            // Another hook already cancelled the sky (a settlement show); the skybox must not draw over it.
            // 其他钩子已取消天空（结算演出）；天空盒不应覆盖它。
            return;
        }
        if (dev.caecorthus.sparkdlc.client.compat.mapcontent.scene.SceneAmbienceClient.activeSkybox() == null) {
            return;
        }
        // Where vanilla draws no sky (thick fog, lava, powder snow, blindness, darkness) the skybox stays
        // hidden too. / 原版不画天空的情形（浓雾、岩浆、细雪、失明、黑暗）天空盒同样不画。
        var submersion = camera.getSubmersionType();
        if (thickFog || submersion == net.minecraft.block.enums.CameraSubmersionType.LAVA
                || submersion == net.minecraft.block.enums.CameraSubmersionType.POWDER_SNOW
                || camera.getFocusedEntity() instanceof net.minecraft.entity.LivingEntity living
                && (living.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.BLINDNESS)
                || living.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.DARKNESS))) {
            return;
        }
        // Vanilla renderSky's first statement is fogCallback.run() (setting the sky fog). Cancelling
        // the whole method means this hook must run it or the sky fog is lost. / 原版 renderSky 的
        // 第一条指令就是 fogCallback.run()（设置天空雾）。我们取消整个原版方法，所以必须在这里补上，
        // 否则天空雾会丢失。
        fogCallback.run();
        if (SceneSkyboxRenderer.render(matrices, projection, tickDelta)) {
            ci.cancel();
        }
    }
}
