/*
 * Derived from StarRailExpress TimeStopShader at commit 398b503c46e278a11b310343c47264121cebacea (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.timestop;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.compat.iris.IrisShaderPacks;
import dev.caecorthus.sparkdlc.client.render.ManagedPostEffect;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.ColorHelper;
import net.minecraft.util.math.MathHelper;

/**
 * The grey world of a running time stop, seen by everyone (StarRailExpress {@code TimeStopShader}): over the first
 * 1.95 s a ripple runs out from the centre of the screen, the picture drains to grey with a little grain, colour
 * fringe and vignette, and in the last 1.4 s the colour comes back. A private {@link ManagedPostEffect} on
 * {@code sparkdlc:shaders/post/time_stop.json} (program {@code sparkdlc_time_stop}, the StarRailExpress
 * {@code timestop} fragment shader with its uniforms {@code TimeProgress}, {@code StopAmount} and {@code TimeTotal}),
 * run from {@code WorldPostEffectsMixin} after the world and before the HUD; the entity-outline framebuffer is
 * composited again afterwards so instinct outlines keep their colours (the Noose view's precedent). StarRailExpress
 * eased per frame; here the grey amount eases per client tick and is interpolated per frame. Under an Iris shader pack
 * (or after a failed load) the pass is skipped and {@code TimeStopHudFallbackMixin} lays a grey veil under the HUD.
 * 时停期间所有人看到的灰色世界（StarRailExpress {@code TimeStopShader}）：最初 1.95 秒内波纹从屏幕中心扩散，画面褪成带少许颗粒、
 * 色差与暗角的灰色，最后 1.4 秒颜色恢复。使用私有 {@link ManagedPostEffect}，着色器为 {@code sparkdlc:shaders/post/time_stop.json}
 * （程序 {@code sparkdlc_time_stop}，即 StarRailExpress 的 {@code timestop} 片元着色器及其 uniform {@code TimeProgress}、
 * {@code StopAmount}、{@code TimeTotal}），由 {@code WorldPostEffectsMixin} 在世界之后、HUD 之前运行；之后重新合成实体描边
 * 帧缓冲，使本能描边保留颜色（参照套绳视图）。StarRailExpress 按帧缓动；这里灰度按客户端刻缓动、按帧插值。使用 Iris 光影包
 * （或加载失败）时跳过此 pass，改由 {@code TimeStopHudFallbackMixin} 在 HUD 之下铺一层灰色。
 */
public final class TimeStopScreenFilter {
    private static final Identifier SHADER = SparkDLC.id("shaders/post/time_stop.json");
    private static final ManagedPostEffect EFFECT =
            new ManagedPostEffect(SHADER, "Unable to load the time stop shader");
    /** Opening ripple: rise, hold, fall, in seconds (StarRailExpress). / 开场波纹：上升、保持、下降（秒）。 */
    private static final float RIPPLE_RISE = 0.65F;
    private static final float RIPPLE_HOLD_END = 1.3F;
    private static final float RIPPLE_END = 1.95F;
    private static final float RIPPLE_PEAK = 0.7F;
    /** Colour returns over the last seconds of the stop. / 时停最后这几秒内颜色恢复。 */
    private static final float RECOVER_SECONDS = 1.4F;
    /** Share of the distance to the target the grey amount covers per tick. / 灰度每刻向目标靠近的比例。 */
    private static final float EASE_PER_TICK = 0.5F;
    private static final float MIN_VISIBLE = 0.01F;
    /** Strongest grey veil of the HUD fallback (alpha 0-255). / HUD 回退灰色叠层的最大不透明度（0-255）。 */
    private static final int FALLBACK_MAX_ALPHA = 110;

    private static float previousStop;
    private static float stop;

    private TimeStopScreenFilter() {
    }

    static void registerLifecycle() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick());
        ManagedPostEffect.registerLifecycle(SparkDLC.id("time_stop_filter"),
                TimeStopScreenFilter::reset, TimeStopScreenFilter::reset, TimeStopScreenFilter::close);
    }

    /** End of client tick: ease the grey amount toward its target. / 客户端刻末：灰度向目标缓动。 */
    private static void tick() {
        previousStop = stop;
        float target = targetStop();
        stop = MathHelper.clamp(stop + (target - stop) * EASE_PER_TICK, 0.0F, 1.0F);
        if (target == 0.0F && stop < MIN_VISIBLE) {
            stop = 0.0F;
        }
    }

    private static float targetStop() {
        if (!TimeStopClient.isActive()) {
            return 0.0F;
        }
        float remainingSeconds = TimeStopClient.remainingTicks() / 20.0F;
        return remainingSeconds <= RECOVER_SECONDS ? Math.max(0.0F, remainingSeconds / RECOVER_SECONDS) : 1.0F;
    }

    /** The opening ripple at {@code seconds} into the stop. / 时停开始 {@code seconds} 秒时的开场波纹强度。 */
    static float ripple(float seconds) {
        if (seconds < 0.0F || seconds >= RIPPLE_END) {
            return 0.0F;
        }
        if (seconds < RIPPLE_RISE) {
            return seconds / RIPPLE_RISE * RIPPLE_PEAK;
        }
        if (seconds < RIPPLE_HOLD_END) {
            return RIPPLE_PEAK;
        }
        return MathHelper.clamp(RIPPLE_PEAK - (seconds - RIPPLE_HOLD_END) / (RIPPLE_END - RIPPLE_HOLD_END)
                * RIPPLE_PEAK, 0.0F, 1.0F);
    }

    private static float stopAmount(float tickDelta) {
        return MathHelper.lerp(tickDelta, previousStop, stop);
    }

    /** Render thread, after the world and before the HUD. / 渲染线程：世界之后、HUD 之前。 */
    public static void render(MinecraftClient client, float tickDelta) {
        float amount = stopAmount(tickDelta);
        float seconds = (TimeStopClient.elapsedTicks() + tickDelta) / 20.0F;
        float ripple = TimeStopClient.isActive() ? ripple(seconds) : 0.0F;
        if ((amount < MIN_VISIBLE && ripple < MIN_VISIBLE) || IrisShaderPacks.inUseOrUnknown()) {
            EFFECT.release();
            return;
        }
        Framebuffer framebuffer = client.getFramebuffer();
        PostEffectProcessor processor = EFFECT.acquire(client, framebuffer);
        if (processor == null) {
            return;
        }
        processor.setUniforms("TimeProgress", ripple);
        processor.setUniforms("StopAmount", amount);
        processor.setUniforms("TimeTotal", seconds);
        EFFECT.draw(framebuffer, tickDelta);
        // Outlines were greyed with the world; composite them again so their colours stay exact.
        // 描边随世界一起被去色；重新合成，使其颜色保持原样。
        client.worldRenderer.drawEntityOutlinesFramebuffer();
    }

    /**
     * HUD HEAD, under every HUD layer: a grey veil, only while the post pass cannot run.
     * HUD 的 HEAD，位于所有 HUD 层之下：仅在后处理无法运行时绘制灰色叠层。
     */
    public static void renderHudFallback(DrawContext context, float tickDelta) {
        float amount = stopAmount(tickDelta);
        if (amount < MIN_VISIBLE || !(EFFECT.loadFailed() || IrisShaderPacks.inUseOrUnknown())) {
            return;
        }
        int alpha = Math.round(FALLBACK_MAX_ALPHA * amount);
        context.fill(0, 0, context.getScaledWindowWidth(), context.getScaledWindowHeight(),
                ColorHelper.Argb.getArgb(alpha, 96, 96, 96));
    }

    /** Disconnect and shutdown: forget the fade and free the processor. / 断线与关闭：清除渐变并释放处理器。 */
    private static void reset() {
        previousStop = 0.0F;
        stop = 0.0F;
        close();
    }

    /** Resource reload, disconnect, shutdown: allows a fresh load. / 资源重载、断线、关闭：允许重新加载。 */
    private static void close() {
        EFFECT.close();
    }
}
