package dev.caecorthus.sparkdlc.client.mixin.compat.tacz;

import net.minecraft.client.render.BufferBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Read-only view of whether a vanilla {@code BufferBuilder} still accepts vertices; it stops when its batch is drawn
 * ({@code BufferBuilder#endNullable}), and writing to it afterwards throws "Not building!".
 * {@code TaczThermalSceneVertices} asks before each vertex it forwards. Never written.
 * 只读访问：原版 {@code BufferBuilder} 是否仍接受顶点；其批次被绘制后（{@code BufferBuilder#endNullable}）即停止，之后再写入会抛出
 * “Not building!”。{@code TaczThermalSceneVertices} 在转发每个顶点之前询问。从不写入。
 */
@Mixin(BufferBuilder.class)
public interface TaczBufferBuilderAccessor {
    @Accessor("building")
    boolean sparkdlc$isBuilding();
}
