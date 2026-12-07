package dev.caecorthus.sparkdlc.client.mixin.render;

import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.WorldRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Shared client access to one terrain layer draw of the world renderer ({@link
 * dev.caecorthus.sparkdlc.client.render.TranslucentTerrainDepthPass}). The invoker goes through every other mod's
 * hooks on {@code renderLayer} (Sodium replaces its body, Wathe offsets the scenery), so a private target gets the same
 * geometry the frame draws. The Fabulous! translucent target is swapped only for the duration of that one draw.
 * 共享客户端访问：世界渲染器的单个地形层绘制（{@link dev.caecorthus.sparkdlc.client.render.TranslucentTerrainDepthPass}）。
 * 调用器会经过其他模组对 {@code renderLayer} 的所有钩子（Sodium 替换其方法体，Wathe 偏移远景），因此私有目标得到与本帧相同
 * 的几何。Fabulous! 的半透明目标只在这一次绘制期间被替换。
 */
@Mixin(WorldRenderer.class)
public interface WorldRendererLayerAccessor {
    @Invoker("renderLayer")
    void sparkdlc$renderLayer(RenderLayer layer, double x, double y, double z, Matrix4f positionMatrix,
                              Matrix4f projectionMatrix);

    @Accessor("translucentFramebuffer")
    Framebuffer sparkdlc$getTranslucentFramebuffer();

    @Accessor("translucentFramebuffer")
    void sparkdlc$setTranslucentFramebuffer(Framebuffer framebuffer);
}
