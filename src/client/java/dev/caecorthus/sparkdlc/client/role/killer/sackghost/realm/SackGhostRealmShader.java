/*
 * Derived from StarRailExpress OtherworldShader and OtherworldShaderMixin at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.compat.iris.IrisShaderPacks;
import dev.caecorthus.sparkdlc.client.render.ManagedPostEffect;
import dev.caecorthus.sparkdlc.client.role.civilian.blind.BlindView;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/**
 * The realm's screen for everyone inside (StarRailExpress {@code OtherworldShader}): an edge-only warp of at most
 * 0.9 px, 12 % desaturation with a slight red tint, edge darkening up to about 30 %, slow dark-red cracks along the
 * screen border and light grain; the centre stays readable and nothing flashes. A private {@link ManagedPostEffect} on
 * {@code sparkdlc:shaders/post/sack_ghost_realm.json} (program {@code sparkdlc_sack_ghost_realm}, the StarRailExpress
 * {@code otherworld} fragment shader with its uniforms {@code Strength}, {@code Pressure}, {@code Condemned} and
 * {@code Entry} and its time uniform renamed {@code RealmTime}, all from {@link SackGhostRealmFx}), run from
 * {@code WorldPostEffectsMixin}
 * after the world and before the HUD; the entity-outline framebuffer is composited again afterwards so the mutual cyan
 * outline and instinct outlines keep their colours (the time stop's precedent). The Specter's own filter is the
 * unrelated post effect {@code otherworld}.
 *
 * <p>It stands down, like every screen filter, while {@code BlindView.isActive} (the Blind sees the echo view only).
 * Under an Iris shader pack, or after a failed load, the pass is skipped and {@link #renderHudFallback} lays a dark
 * vignette under the HUD instead ({@code SackGhostRealmHudEdgeMixin}, the time stop's fallback pattern); the timer
 * panel and the breathing edge never depend on it.</p>
 *
 * 身处里世界的每个人看到的画面（StarRailExpress {@code OtherworldShader}）：仅在边缘、最多 0.9 像素的扭曲，12% 去饱和并略微偏红，
 * 边缘最多压暗约 30%，沿屏幕边框缓慢漂移的暗红裂纹与轻微颗粒；画面中心保持可读，没有闪烁。使用私有 {@link ManagedPostEffect}，
 * 着色器为 {@code sparkdlc:shaders/post/sack_ghost_realm.json}（程序 {@code sparkdlc_sack_ghost_realm}，即 StarRailExpress 的
 * {@code otherworld} 片元着色器及其 uniform {@code Strength}、{@code Pressure}、{@code Condemned}、{@code Entry}，时间 uniform 改名为
 * {@code RealmTime}，全部来自 {@link SackGhostRealmFx}），由 {@code WorldPostEffectsMixin} 在世界之后、HUD 之前运行；之后重新合成实体描边帧缓冲，
 * 使同界青色描边与本能描边保留颜色（参照时停）。幽灵自己的滤镜是无关的后处理 {@code otherworld}。
 *
 * <p>与所有屏幕滤镜一样，{@code BlindView.isActive} 时让路（盲人只看到回声视图）。使用 Iris 光影包或加载失败时跳过此 pass，改由
 * {@link #renderHudFallback} 在 HUD 之下铺一层暗角（{@code SackGhostRealmHudEdgeMixin}，与时停的回退方式相同）；倒计时面板与呼吸
 * 边缘从不依赖它。</p>
 */
public final class SackGhostRealmShader {
    private static final Identifier SHADER = SparkDLC.id("shaders/post/sack_ghost_realm.json");
    private static final Identifier VIGNETTE_TEXTURE = Identifier.ofVanilla("textures/misc/vignette.png");
    private static final ManagedPostEffect EFFECT =
            new ManagedPostEffect(SHADER, "Unable to load the Sack Ghost realm shader");
    private static final float MIN_VISIBLE = 0.01F;

    private SackGhostRealmShader() {
    }

    static void registerLifecycle() {
        ManagedPostEffect.registerLifecycle(SparkDLC.id("sack_ghost_realm_filter"),
                EFFECT::close, EFFECT::close, EFFECT::close);
    }

    /** Render thread, after the world and before the HUD. / 渲染线程：世界之后、HUD 之前。 */
    public static void render(MinecraftClient client, float tickDelta) {
        float strength = SackGhostRealmFx.hasVisuals() ? SackGhostRealmFx.strength(tickDelta) : 0.0F;
        if (strength < MIN_VISIBLE || BlindView.isActive(client) || IrisShaderPacks.inUseOrUnknown()) {
            EFFECT.release();
            return;
        }
        Framebuffer framebuffer = client.getFramebuffer();
        PostEffectProcessor processor = EFFECT.acquire(client, framebuffer);
        if (processor == null) {
            return;
        }
        processor.setUniforms("Strength", strength);
        // Not "Time": vanilla's pass overwrites a uniform of that name with its own looping value every frame.
        // 不能叫 “Time”：原版 pass 每帧都会用自己循环的值覆盖同名 uniform。
        processor.setUniforms("RealmTime", SackGhostRealmFx.time(tickDelta));
        processor.setUniforms("Pressure", SackGhostRealmFx.pressure(tickDelta));
        processor.setUniforms("Condemned", SackGhostRealmFx.markStrength(tickDelta));
        processor.setUniforms("Entry", SackGhostRealmFx.entry(tickDelta));
        EFFECT.draw(framebuffer, tickDelta);
        // Outlines were darkened with the world; composite them again so their colours stay exact.
        // 描边随世界一起被压暗；重新合成，使其颜色保持原样。
        client.worldRenderer.drawEntityOutlinesFramebuffer();
    }

    /**
     * HUD HEAD, under every HUD layer, only while the post pass cannot run: the shader's edge darkening as vanilla's
     * vignette, and its faint overall dimming as a dark-red veil. The caller has checked the realm's visuals and the
     * Blind view.
     * HUD 的 HEAD，位于所有 HUD 层之下，仅在后处理无法运行时绘制：用原版暗角表现着色器的边缘压暗，用一层暗红表现其轻微的整体变暗。
     * 调用方已检查里世界画面与盲人视图。
     */
    static void renderHudFallback(DrawContext context, float tickDelta) {
        float strength = SackGhostRealmFx.strength(tickDelta);
        if (strength < MIN_VISIBLE || !(EFFECT.loadFailed() || IrisShaderPacks.inUseOrUnknown())) {
            return;
        }
        float pressure = SackGhostRealmFx.pressure(tickDelta);
        float breath = 0.5F + 0.5F * MathHelper.sin(SackGhostRealmFx.time(tickDelta) * (1.6F + pressure * 0.8F));
        // The shader's edge term: 0.13 + pressure 0.08 + breath 0.035 + condemned 0.04 + entry 0.035, on top of 0.05.
        // 着色器的边缘项：0.13 + 压迫 0.08 + 呼吸 0.035 + 判死 0.04 + 入场 0.035，再加基础 0.05。
        float edge = strength * (0.13F + pressure * 0.08F + breath * 0.035F
                + SackGhostRealmFx.markStrength(tickDelta) * 0.04F + SackGhostRealmFx.entry(tickDelta) * 0.035F);
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        // Vanilla vignette blend: darkens by the texture colour. / 原版暗角混合：按贴图颜色变暗。
        RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.ZERO, GlStateManager.DstFactor.ONE_MINUS_SRC_COLOR,
                GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ZERO);
        float vignette = MathHelper.clamp(edge * 2.5F, 0.0F, 1.0F);
        context.setShaderColor(vignette, vignette, vignette, 1.0F);
        context.drawTexture(VIGNETTE_TEXTURE, 0, 0, -90, 0.0F, 0.0F, width, height, width, height);
        context.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.defaultBlendFunc();
        context.fill(0, 0, width, height, ((int) (strength * 0.05F * 255.0F) << 24) | SackGhostRealmFx.EDGE_RGB);
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    /** The effect is off: free the processor (a load failure stays until a reload). / 效果关闭：释放处理器（加载失败保留到重载）。 */
    static void release() {
        EFFECT.release();
    }
}
