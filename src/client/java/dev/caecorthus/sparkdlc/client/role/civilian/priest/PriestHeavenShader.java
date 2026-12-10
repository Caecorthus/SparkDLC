/*
 * Derived from StarRailExpress ImmersiveFilterShader (the made_in_heaven pass) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.priest;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.compat.iris.IrisShaderPacks;
import dev.caecorthus.sparkdlc.client.render.ManagedPostEffect;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

/**
 * The warm, turning screen of the Priest's sequence, seen by everyone (StarRailExpress's {@code made_in_heaven} pass
 * of {@code ImmersiveFilterShader}): a faint golden tint from the transformation on, and a swirl, squeeze and colour
 * fringe that climb with the square of the strength, so they only show once time accelerates. A private
 * {@link ManagedPostEffect} on {@code sparkdlc:shaders/post/priest_heaven.json} (program
 * {@code sparkdlc_priest_heaven}, uniforms {@code Strength} and {@code Time}), run from {@code WorldPostEffectsMixin}
 * after the world and before the HUD. The strength is eased per client tick in {@link PriestHeavenClient} and
 * interpolated per frame. Under an Iris shader pack (or after a failed load) the pass is skipped and
 * {@link #renderHudFallback} lays a faint golden veil instead; the swirl has no fallback.
 * 神父流程中所有人看到的暖色旋转画面（StarRailExpress {@code ImmersiveFilterShader} 的 {@code made_in_heaven} pass）：自转变起有淡淡的
 * 金色染色，旋绕、挤压与色差随强度的平方增长，因此时间加速后才明显。使用私有 {@link ManagedPostEffect}，着色器为
 * {@code sparkdlc:shaders/post/priest_heaven.json}（程序 {@code sparkdlc_priest_heaven}，uniform {@code Strength} 与 {@code Time}），由
 * {@code WorldPostEffectsMixin} 在世界之后、HUD 之前运行。强度在 {@link PriestHeavenClient} 中按客户端刻缓动、按帧插值。使用 Iris
 * 光影包（或加载失败）时跳过此 pass，改由 {@link #renderHudFallback} 铺一层淡金色；旋绕没有回退。
 */
public final class PriestHeavenShader {
    private static final Identifier SHADER = SparkDLC.id("shaders/post/priest_heaven.json");
    private static final ManagedPostEffect EFFECT =
            new ManagedPostEffect(SHADER, "Unable to load the Priest heaven shader");
    private static final float MIN_VISIBLE = 0.01F;
    /** Strongest veil of the HUD fallback (alpha 0-255), about the shader's own tint. / HUD 回退叠层的最大不透明度。 */
    private static final int FALLBACK_MAX_ALPHA = 40;
    private static final int FALLBACK_RGB = 0xFFE8A8;

    private PriestHeavenShader() {
    }

    static void registerLifecycle() {
        ManagedPostEffect.registerLifecycle(SparkDLC.id("priest_heaven_filter"),
                EFFECT::close, EFFECT::close, EFFECT::close);
    }

    /** Render thread, after the world and before the HUD. / 渲染线程：世界之后、HUD 之前。 */
    public static void render(MinecraftClient client, float tickDelta) {
        float strength = PriestHeavenClient.filterStrength(tickDelta);
        if (strength < MIN_VISIBLE || IrisShaderPacks.inUseOrUnknown()) {
            EFFECT.release();
            return;
        }
        Framebuffer framebuffer = client.getFramebuffer();
        PostEffectProcessor processor = EFFECT.acquire(client, framebuffer);
        if (processor == null) {
            return;
        }
        processor.setUniforms("Strength", strength);
        processor.setUniforms("Time", PriestHeavenClient.filterTime(tickDelta));
        EFFECT.draw(framebuffer, tickDelta);
    }

    /** HUD: a faint golden veil, only while the post pass cannot run. / HUD：仅在后处理无法运行时绘制淡金色叠层。 */
    static void renderHudFallback(DrawContext context, float tickDelta) {
        float strength = PriestHeavenClient.filterStrength(tickDelta);
        if (strength < MIN_VISIBLE || !(EFFECT.loadFailed() || IrisShaderPacks.inUseOrUnknown())) {
            return;
        }
        int alpha = Math.round(FALLBACK_MAX_ALPHA * strength);
        context.fill(0, 0, context.getScaledWindowWidth(), context.getScaledWindowHeight(),
                alpha << 24 | FALLBACK_RGB);
    }
}
