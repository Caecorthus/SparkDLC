package dev.caecorthus.sparkdlc.client.compat.tacz;

import dev.caecorthus.sparkdlc.client.mixin.compat.tacz.TaczBufferBuilderAccessor;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;

/**
 * The scene half of the vertex pair that TACZ Refabricated's thermal scope hands an entity renderer (crash fix,
 * 2026-12-06: "Not building!" on a corpse seen through a thermal scope). While the local player aims a thermal scope,
 * TACZ's {@code ScopeThermalRenderer.ThermalBuffers} answers every outline-capable layer with
 * {@code VertexConsumers.union(scene, mask)}: the buffer the renderer asked for plus TACZ's heat mask. A renderer keeps
 * that pair for the whole model, but the scene buffer can be drawn before the model is finished: Entity Texture
 * Features draws its emissive and enchanted overlays after each top-level model part by asking the same provider for
 * another layer, which in 1.21 ends the {@code BufferBuilder} of the first one. ETF then fetches a new one for the
 * rest of the model, but only when the renderer holds a bare {@code BufferBuilder}; inside TACZ's pair the ended
 * builder stayed, and the next model part threw.
 *
 * <p>This consumer takes the scene's place in the pair ({@code TaczThermalBuffersMixin}) and forwards everything to
 * it. At the start of each vertex, a scene buffer that is a {@code BufferBuilder} no longer building is replaced by
 * what the provider now gives for the same layer, which is what vanilla hands any renderer that asks again. Since the
 * pair no longer shows ETF a consumer of its own, ETF draws no emissive or enchanted overlay for an entity while its
 * vertices go to the thermal mask (the overlay never reached the mask), and Entity Model Features skips a model part
 * whose model file gives it a texture of its own; the replacement covers any other mid-model draw of a bare builder
 * (a glowing entity's scene half is vanilla's outline pair, which is passed on as it is). Vertices, layers and the mask
 * are otherwise the ones TACZ chose. Render thread only.</p>
 *
 * TACZ Refabricated 热成像瞄具交给实体渲染器的顶点对中的“场景”一半（崩溃修复，2026-12-06：透过热成像瞄具看到尸体时抛出
 * “Not building!”）。本地玩家用热成像瞄具瞄准时，TACZ 的 {@code ScopeThermalRenderer.ThermalBuffers} 对每个可描边图层都回答
 * {@code VertexConsumers.union(scene, mask)}：渲染器请求的缓冲加上 TACZ 的热源遮罩。渲染器在整个模型期间一直持有这对消费者，但
 * 场景缓冲可能在模型画完之前就被绘制：Entity Texture Features 在每个顶层模型部件之后向同一个 provider 请求另一个图层来绘制发光与
 * 附魔覆盖层，这在 1.21 中会结束前一个图层的 {@code BufferBuilder}。ETF 随后会为模型余下部分重新取一个，但只在渲染器持有的是裸
 * {@code BufferBuilder} 时才这样做；在 TACZ 的顶点对里，已结束的 builder 留了下来，下一个模型部件便抛出异常。
 *
 * <p>本消费者在顶点对中顶替场景缓冲（{@code TaczThermalBuffersMixin}），并把一切转发给它。每个顶点开始时，若场景缓冲是已不在
 * 构建中的 {@code BufferBuilder}，就换成 provider 此刻为同一图层给出的缓冲，也就是原版交给任何再次请求的渲染器的那个。由于顶点对
 * 不再向 ETF 暴露它自己的消费者，实体的顶点写入热源遮罩期间 ETF 不为它绘制发光与附魔覆盖层（覆盖层本来也不会进入遮罩），
 * Entity Model Features 也会跳过模型文件中带有独立贴图的模型部件；重新取缓冲则覆盖其他任何在模型中途绘制裸 builder 的情形
 * （发光实体的场景一半是原版的描边顶点对，原样传递）。除此之外，顶点、图层与遮罩仍是 TACZ 选定的那些。仅限渲染线程。</p>
 */
public final class TaczThermalSceneVertices implements VertexConsumer {
    private final VertexConsumerProvider source;
    private final RenderLayer layer;
    private VertexConsumer scene;

    /**
     * {@code scene} is what {@code source} gave for {@code layer}; {@code source} is asked again when it was drawn.
     * {@code scene} 是 {@code source} 为 {@code layer} 给出的缓冲；它被绘制后会再次向 {@code source} 请求。
     */
    public TaczThermalSceneVertices(VertexConsumerProvider source, RenderLayer layer, VertexConsumer scene) {
        this.source = source;
        this.layer = layer;
        this.scene = scene;
    }

    /** The scene buffer to start a vertex in. / 用来开始一个顶点的场景缓冲。 */
    private VertexConsumer live() {
        if (scene instanceof BufferBuilder builder && !((TaczBufferBuilderAccessor) builder).sparkdlc$isBuilding()) {
            scene = source.getBuffer(layer);
        }
        return scene;
    }

    @Override
    public VertexConsumer vertex(float x, float y, float z) {
        live().vertex(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer color(int red, int green, int blue, int alpha) {
        scene.color(red, green, blue, alpha);
        return this;
    }

    @Override
    public VertexConsumer texture(float u, float v) {
        scene.texture(u, v);
        return this;
    }

    @Override
    public VertexConsumer overlay(int u, int v) {
        scene.overlay(u, v);
        return this;
    }

    @Override
    public VertexConsumer light(int u, int v) {
        scene.light(u, v);
        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z) {
        scene.normal(x, y, z);
        return this;
    }

    /** Whole vertices go to the scene buffer's own fast path, as vanilla's pair does. / 整顶点写入走场景缓冲自己的快速路径，与原版顶点对相同。 */
    @Override
    public void vertex(float x, float y, float z, int color, float u, float v, int overlay, int light,
                       float normalX, float normalY, float normalZ) {
        live().vertex(x, y, z, color, u, v, overlay, light, normalX, normalY, normalZ);
    }
}
