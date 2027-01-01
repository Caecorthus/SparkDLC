package dev.caecorthus.sparkdlc.client.mapedit;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig;
import dev.caecorthus.sparkdlc.mapedit.MapSceneryTransform;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.random.Random;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Exact source-box meshes, independent of either vanilla or Sodium's terrain section manager. */
public final class MapSceneryMesh implements AutoCloseable {
    private static final long MAX_CLIP_GPU_BYTES = 128L * 1024 * 1024;
    private final MapSceneryConfig.Clip clip;
    private final SnapshotBlockRenderView view;
    private final List<NbtCompound> pending;
    private final List<LayerMesh> meshes = new ArrayList<>();
    private final double anchorX, anchorY, anchorZ;
    private int next;
    private long bytes;
    private boolean closed;

    private record LayerMesh(RenderLayer layer, VertexBuffer buffer, long bytes, boolean translucent) { }
    private record Builder(BufferAllocator allocator, BufferBuilder consumer) { }

    private MapSceneryMesh(MapSceneryConfig.Clip clip, List<NbtCompound> sections) {
        if (clip.source() == null) throw new IllegalArgumentException("missing_source");
        if (sections.size() > 256) throw new IllegalArgumentException("section_budget");
        this.clip = clip;
        this.pending = sections.stream().map(NbtCompound::copy).toList();
        this.view = new SnapshotBlockRenderView(clip.source(), pending, MinecraftClient.getInstance().world);
        anchorX = clip.source().minX; anchorY = clip.source().minY; anchorZ = clip.source().minZ;
    }

    public static MapSceneryMesh build(MapSceneryConfig.Clip clip, List<NbtCompound> sections) {
        return new MapSceneryMesh(clip, sections);
    }

    public boolean ready() { return closed || next >= pending.size(); }
    public long byteSize() { return bytes; }

    /** At most one 16-cubed section is baked per frame; all sections share their neighbor view. */
    public boolean step() {
        if (closed || ready()) return true;
        NbtCompound section = pending.get(next++);
        int sx = section.getInt("sx") << 4, sy = section.getInt("sy") << 4, sz = section.getInt("sz") << 4;
        MinecraftClient client = MinecraftClient.getInstance();
        var blocks = client.getBlockRenderManager();
        Map<RenderLayer, Builder> builders = new LinkedHashMap<>();
        MatrixStack matrices = new MatrixStack();
        Random random = Random.create(0);
        BlockPos.Mutable pos = new BlockPos.Mutable();
        Box box = clip.source();
        try {
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                int wx = sx + x, wy = sy + y, wz = sz + z;
                if (wx < box.minX || wx >= box.maxX || wy < box.minY || wy >= box.maxY || wz < box.minZ || wz >= box.maxZ) continue;
                pos.set(wx, wy, wz);
                BlockState state = view.getBlockState(pos);
                if (state.isAir()) continue;
                var fluid = state.getFluidState();
                if (!fluid.isEmpty()) {
                    var consumer = consumer(builders, RenderLayers.getFluidLayer(fluid));
                    blocks.renderFluid(pos, view, new OffsetConsumer(consumer, (float) (sx - anchorX),
                            (float) (sy - anchorY), (float) (sz - anchorZ)), state, fluid);
                }
                if (state.getRenderType() == BlockRenderType.MODEL) {
                    var consumer = consumer(builders, RenderLayers.getBlockLayer(state));
                    matrices.push();
                    matrices.translate(wx - anchorX, wy - anchorY, wz - anchorZ);
                    try { blocks.renderBlock(state, pos, view, matrices, consumer, true, random); }
                    finally { matrices.pop(); }
                }
            }
            for (var entry : builders.entrySet()) {
                BuiltBuffer built = entry.getValue().consumer().endNullable();
                if (built == null) continue;
                VertexBuffer buffer = null;
                try (built) {
                    long size = built.getBuffer().remaining();
                    if (bytes + size > MAX_CLIP_GPU_BYTES) throw new IllegalStateException("gpu_budget");
                    buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
                    buffer.bind(); buffer.upload(built);
                    boolean transparent = entry.getKey() == RenderLayer.getTranslucent() || entry.getKey() == RenderLayer.getTripwire();
                    meshes.add(new LayerMesh(entry.getKey(), buffer, size, transparent));
                    bytes += size; buffer = null;
                } finally {
                    VertexBuffer.unbind();
                    if (buffer != null) buffer.close();
                }
            }
        } finally {
            for (Builder builder : builders.values()) builder.allocator().close();
        }
        return ready();
    }

    private static VertexConsumer consumer(Map<RenderLayer, Builder> builders, RenderLayer layer) {
        Builder builder = builders.computeIfAbsent(layer, ignored -> {
            BufferAllocator allocator = new BufferAllocator(64 * 1024);
            return new Builder(allocator, new BufferBuilder(allocator, VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR_TEXTURE_LIGHT_NORMAL));
        });
        return builder.consumer();
    }

    public void draw(WorldRenderContext context, MapSceneryTransform.Placement placement, boolean translucent) {
        if (closed) return;
        MinecraftClient client = MinecraftClient.getInstance();
        // Terrain shaders compute fog distance from Position + ChunkOffset before applying ModelViewMat.
        // 地形着色器在模型视图矩阵之前就用 Position + ChunkOffset 求雾距，平移量必须交给着色器。
        Vector3f offset = placement.chunkOffset(context.camera().getPos(), anchorX, anchorY, anchorZ);
        Matrix4f rotation = new Matrix4f(placement.matrix()).setTranslation(0, 0, 0);
        Matrix4f model = new Matrix4f(context.positionMatrix()).mul(rotation);
        client.gameRenderer.getLightmapTextureManager().enable();
        for (LayerMesh mesh : meshes) {
            if (mesh.translucent() != translucent) continue;
            mesh.layer().startDrawing();
            try {
                RenderSystem.enableDepthTest();
                RenderSystem.depthMask(!translucent);
                ShaderProgram shader = RenderSystem.getShader();
                if (shader == null) throw new IllegalStateException("scenery_shader_unavailable");
                mesh.buffer().bind();
                if (shader.chunkOffset == null) {
                    mesh.buffer().draw(new Matrix4f(model).translate(offset), context.projectionMatrix(), shader);
                } else {
                    shader.chunkOffset.set(offset.x, offset.y, offset.z);
                    try { mesh.buffer().draw(model, context.projectionMatrix(), shader); }
                    finally { shader.chunkOffset.set(0.0F, 0.0F, 0.0F); }
                }
            } finally {
                VertexBuffer.unbind();
                RenderSystem.depthMask(true);
                mesh.layer().endDrawing();
                RenderSystem.enableDepthTest(); RenderSystem.enableCull();
            }
        }
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        for (LayerMesh mesh : meshes) mesh.buffer().close();
        meshes.clear(); bytes = 0;
    }

    /** FluidRenderer emits section-local positions, whereas block models are already anchor-relative. */
    private static final class OffsetConsumer implements VertexConsumer {
        private final VertexConsumer delegate;
        private final float x, y, z;
        OffsetConsumer(VertexConsumer delegate, float x, float y, float z) { this.delegate = delegate; this.x = x; this.y = y; this.z = z; }
        @Override public VertexConsumer vertex(float x, float y, float z) { delegate.vertex(x + this.x, y + this.y, z + this.z); return this; }
        @Override public VertexConsumer color(int r, int g, int b, int a) { delegate.color(r, g, b, a); return this; }
        @Override public VertexConsumer texture(float u, float v) { delegate.texture(u, v); return this; }
        @Override public VertexConsumer overlay(int u, int v) { delegate.overlay(u, v); return this; }
        @Override public VertexConsumer light(int u, int v) { delegate.light(u, v); return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { delegate.normal(x, y, z); return this; }
    }
}
