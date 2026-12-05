package dev.caecorthus.sparkdlc.client.item.noose;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.compat.iris.IrisShaderPacks;
import dev.caecorthus.sparkdlc.client.render.ManagedPostEffect;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

/**
 * The hanged victim's view: the world grows strongly sharpened and fades to near-full grey as the strangle clock runs
 * ({@link NooseClientState#strangleProgress}). A private {@link ManagedPostEffect} on
 * {@code sparkdlc:shaders/post/noose_strangle.json} (program {@code sparkdlc_noose_strangle}: a 3x3 unsharp mask on
 * luminance with {@code Amount}, then {@code Saturation}), run from {@code WorldPostEffectsMixin} after the world and
 * before the HUD; the entity-outline framebuffer is composited again afterwards so instinct outlines keep their
 * colours (the Riftwalker grey view's precedent). Under an Iris shader pack (or after a failed load) the pass is
 * skipped and {@code NooseStrangleHudFallbackMixin} draws a grey tint and vignette under the HUD instead.
 * 被吊受害者的画面：随勒杀计时推进（{@link NooseClientState#strangleProgress}），世界变得强烈锐化并褪成接近全灰。使用私有
 * {@link ManagedPostEffect}，着色器为 {@code sparkdlc:shaders/post/noose_strangle.json}（程序 {@code sparkdlc_noose_strangle}：
 * 先以 {@code Amount} 在亮度上做 3x3 反锐化，再应用 {@code Saturation}），由 {@code WorldPostEffectsMixin} 在世界之后、
 * HUD 之前运行；之后重新合成实体描边帧缓冲，使本能描边保留颜色（参照裂隙行者灰色视图）。使用 Iris 光影包（或加载失败）时
 * 跳过此 pass，改由 {@code NooseStrangleHudFallbackMixin} 在 HUD 之下绘制灰色叠层与暗角。
 */
public final class NooseStrangleView {
    private static final Identifier SHADER = SparkDLC.id("shaders/post/noose_strangle.json");
    private static final Identifier VIGNETTE_TEXTURE = Identifier.ofVanilla("textures/misc/vignette.png");
    private static final ManagedPostEffect EFFECT =
            new ManagedPostEffect(SHADER, "Unable to load the Noose strangle shader");

    private NooseStrangleView() {
    }

    /** Render thread, after the world and before the HUD. / 渲染线程：世界之后、HUD 之前。 */
    public static void render(MinecraftClient client, float tickDelta) {
        float progress = NooseClientState.strangleProgress(tickDelta);
        if (progress < NooseClientRules.MIN_VISIBLE_PROGRESS || IrisShaderPacks.inUseOrUnknown()) {
            EFFECT.release();
            return;
        }
        Framebuffer framebuffer = client.getFramebuffer();
        PostEffectProcessor processor = EFFECT.acquire(client, framebuffer);
        if (processor == null) {
            return;
        }
        processor.setUniforms("Amount", NooseClientRules.sharpenAmount(progress));
        processor.setUniforms("Saturation", NooseClientRules.saturation(progress));
        EFFECT.draw(framebuffer, tickDelta);
        // Outlines were sharpened and greyed with the world; composite them again so their colours stay exact.
        // 描边随世界一起被锐化与去色；重新合成，使其颜色保持原样。
        client.worldRenderer.drawEntityOutlinesFramebuffer();
    }

    /**
     * HUD HEAD, under every HUD layer: the grey tint and vignette, only while the post pass cannot run.
     * HUD 的 HEAD，位于所有 HUD 层之下：仅在后处理无法运行时绘制灰色叠层与暗角。
     */
    public static void renderHudFallback(DrawContext context, float tickDelta) {
        float progress = NooseClientState.strangleProgress(tickDelta);
        if (progress < NooseClientRules.MIN_VISIBLE_PROGRESS
                || !(EFFECT.loadFailed() || IrisShaderPacks.inUseOrUnknown())) {
            return;
        }
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        float vignette = NooseClientRules.fallbackVignette(progress);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        // Vanilla vignette blend: darkens by the texture colour. / 原版暗角混合：按贴图颜色变暗。
        RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.ZERO, GlStateManager.DstFactor.ONE_MINUS_SRC_COLOR,
                GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ZERO);
        context.setShaderColor(vignette, vignette, vignette, 1.0F);
        context.drawTexture(VIGNETTE_TEXTURE, 0, 0, -90, 0.0F, 0.0F, width, height, width, height);
        context.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.defaultBlendFunc();
        context.fill(0, 0, width, height, NooseClientRules.fallbackTint(progress));
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    /** Render thread: resource reload, disconnect, shutdown. Allows a fresh load. / 资源重载、断线、关闭时调用，允许重新加载。 */
    public static void close() {
        EFFECT.close();
    }
}
