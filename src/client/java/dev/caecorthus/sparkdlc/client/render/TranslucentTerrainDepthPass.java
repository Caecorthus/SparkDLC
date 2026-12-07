package dev.caecorthus.sparkdlc.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.mixin.render.WorldRendererLayerAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/**
 * Adds the translucent terrain layer (Wathe hull and privacy glass, stained glass, water) to a private depth target that
 * was copied from main's depth before the translucent layer drew ({@code WorldRenderEvents.BEFORE_ENTITIES}). Without it
 * a train window is a hole in a blocks-only line view and the whole passing scenery shows through it. It is the frame's
 * own translucent draw, run once more with colour writes masked off: every other mod's hook on it still applies, and
 * the translucent shader never discards, so the clear texels of hull glass write depth like the frame's world depth.
 * In Fabulous! the layer binds the world renderer's translucent target itself, so that target is swapped for the
 * private one for this draw only. Render thread only; the caller restores the framebuffer binding.
 * 把半透明地形层（Wathe 船体与隐私玻璃、染色玻璃、水）加入一个在半透明层绘制之前（{@code WorldRenderEvents.BEFORE_ENTITIES}）
 * 从主深度拷贝来的私有深度目标。没有这一步，车窗在只画方块的线稿里是个洞，窗外经过的整片远景都会透出来。这里是把本帧自己的
 * 半透明绘制在屏蔽颜色写入后再跑一次：其他模组对它的钩子依然生效，且半透明着色器从不丢弃片元，所以船体玻璃的透明像素也会
 * 像本帧世界深度那样写入深度。Fabulous! 下该层会自行绑定世界渲染器的半透明目标，因此仅在这次绘制期间把它换成私有目标。
 * 仅限渲染线程；帧缓冲绑定由调用方恢复。
 */
public final class TranslucentTerrainDepthPass {
    private static boolean warned;

    private TranslucentTerrainDepthPass() {
    }

    /**
     * Draws the translucent terrain into {@code target}'s depth; {@code owner} names the caller in the one warning a
     * failing draw logs (that frame then simply lacks the translucent depth).
     * 把半透明地形画进 {@code target} 的深度；{@code owner} 是绘制出错时唯一一次警告中的调用方名称（该帧只是缺少半透明深度）。
     */
    public static void render(MinecraftClient client, Framebuffer target, Matrix4f positionMatrix,
                              Matrix4f projectionMatrix, Vec3d camera, String owner) {
        WorldRenderer worldRenderer = client.worldRenderer;
        if (worldRenderer == null) {
            return;
        }
        WorldRendererLayerAccessor access = (WorldRendererLayerAccessor) worldRenderer;
        Framebuffer translucent = access.sparkdlc$getTranslucentFramebuffer();
        target.beginWrite(false);
        if (translucent != null) {
            access.sparkdlc$setTranslucentFramebuffer(target);
        }
        RenderSystem.colorMask(false, false, false, false);
        try {
            access.sparkdlc$renderLayer(RenderLayer.getTranslucent(), camera.x, camera.y, camera.z, positionMatrix,
                    projectionMatrix);
        } catch (RuntimeException exception) {
            if (!warned) {
                warned = true;
                SparkDLC.LOGGER.warn("{}: the translucent terrain depth draw failed", owner, exception);
            }
        } finally {
            RenderSystem.colorMask(true, true, true, true);
            if (translucent != null) {
                access.sparkdlc$setTranslucentFramebuffer(translucent);
            }
        }
    }
}
