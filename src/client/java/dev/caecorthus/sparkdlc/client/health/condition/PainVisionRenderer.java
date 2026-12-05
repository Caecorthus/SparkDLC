package dev.caecorthus.sparkdlc.client.health.condition;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.render.ManagedPostEffect;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionEffects;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/**
 * The Pain view ({@link PainVisionRules}): a private {@link ManagedPostEffect} running
 * {@code sparkdlc:shaders/post/body_pain_vision.json} over the main framebuffer while the local player has the
 * {@code pain} effect. Two passes of {@code sparkdlc_body_pain_blur} make a full-resolution Gaussian blur of the world
 * picture; {@code sparkdlc_body_pain_vision} sharpens the picture (a luminance-only 3x3 unsharp mask) and fades it into
 * that blur toward the screen edges. The server only gives that effect while health mode applies, so the client just
 * reacts to its presence. Drawn first in {@code WorldPostEffectsMixin}, on the raw world picture, before the role views
 * stack on top; under Iris it behaves like the other managed effects there (no shader-pack check).
 * 疼痛视野（{@link PainVisionRules}）：本地玩家带有 {@code pain} 效果时，在主帧缓冲上运行私有的 {@link ManagedPostEffect}
 * （{@code sparkdlc:shaders/post/body_pain_vision.json}）。两次 {@code sparkdlc_body_pain_blur} 生成世界画面的全分辨率高斯
 * 模糊；{@code sparkdlc_body_pain_vision} 锐化画面（只作用于亮度的 3x3 反锐化掩模），并向屏幕边缘渐变为该模糊画面。服务端只在
 * 部位血量模式生效时给出该效果，因此客户端只需响应效果是否存在。它在 {@code WorldPostEffectsMixin} 中最先绘制，作用于原始世界
 * 画面，之后各职业视图再叠加其上；Iris 下与那里其他受管效果的表现一致（不检查光影包）。
 */
public final class PainVisionRenderer {
    private static final Identifier SHADER = SparkDLC.id("shaders/post/body_pain_vision.json");
    private static final ManagedPostEffect EFFECT =
            new ManagedPostEffect(SHADER, "Unable to load the Pain view shader; Pain has no screen effect");

    private static float previousLevel;
    private static float level;

    private PainVisionRenderer() {
    }

    /** End of client tick: fade toward the effect's presence. / 客户端 tick 末：向效果是否存在渐变。 */
    public static void tick(MinecraftClient client) {
        previousLevel = level;
        level = PainVisionRules.stepLevel(level, pained(client.player));
    }

    private static boolean pained(ClientPlayerEntity player) {
        return player != null && player.isAlive() && !player.isSpectator()
                && player.hasStatusEffect(BodyConditionEffects.pain());
    }

    /** Render thread, after the world and before the HUD. / 渲染线程：世界之后、HUD 之前。 */
    public static void render(MinecraftClient client, float tickDelta) {
        float strength = PainVisionRules.strength(MathHelper.lerp(tickDelta, previousLevel, level));
        if (strength < PainVisionRules.MIN_VISIBLE_STRENGTH) {
            EFFECT.release();
            return;
        }
        Framebuffer framebuffer = client.getFramebuffer();
        PostEffectProcessor activeProcessor = EFFECT.acquire(client, framebuffer);
        if (activeProcessor == null) {
            return;
        }
        activeProcessor.setUniforms("Sharpen", PainVisionRules.sharpen(strength));
        activeProcessor.setUniforms("EdgeBlur", PainVisionRules.edgeBlur(strength));
        EFFECT.draw(framebuffer, tickDelta);
    }

    /** Render thread: disconnect and shutdown. Clears the fade, then {@link #close()}. / 断开连接与关闭时：清除渐变，然后 close()。 */
    public static void reset() {
        previousLevel = 0.0F;
        level = 0.0F;
        close();
    }

    /** Render thread: resource reload, disconnect and shutdown. Allows a fresh load. / 资源重载等时调用，允许重新加载。 */
    public static void close() {
        EFFECT.close();
    }
}
