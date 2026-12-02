package dev.caecorthus.sparkdlc.client.render;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.WorldChunk;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

/**
 * Draws the block entities near the camera into a private depth target that holds only the solid and cutout terrain
 * (copied at {@code WorldRenderEvents.BEFORE_ENTITIES}). Vanilla draws block entities after every entity, so they
 * cannot be captured on their own from the main depth; without this pass a Wathe door (a block entity) would be a hole
 * in a blocks-only line view. Shared by the blackout line vision ({@code client.sabotage.linesight}) and the Blind's
 * map depth ({@code BlindEchoView}), which never draw in the same frame. Every block entity the caller's
 * {@link Reach} accepts (and, when a frustum is given, whose surroundings are in it) goes through the normal block
 * entity render dispatcher, which still applies each renderer's own render distance, but into a vertex sink that keeps
 * only positions: no texture is sampled, so the alpha-0 glass of Wathe's doors is solid too. Translucent layers (sign
 * text, glass items) and non-quad layers (lines) are dropped. Colour writes are masked off. Render thread only; runs
 * with the main framebuffer bound, and binds the private target only for its own draw.
 * 把镜头附近的方块实体画进一个只含实心与镂空地形的私有深度目标（于 {@code WorldRenderEvents.BEFORE_ENTITIES} 拷贝）。
 * 原版在所有实体之后才画方块实体，因此无法从主深度单独捕获它们；没有这一步，Wathe 的门（方块实体）会在只画方块的线稿中
 * 成为一个洞。由熄灯线条视野（{@code client.sabotage.linesight}）与盲人的地图深度（{@code BlindEchoView}）共用，两者从不在
 * 同一帧绘制。调用方 {@link Reach} 接受的每个方块实体（给出视锥时还需其周围位于视锥内）都经由普通的方块实体渲染分发器绘制
 * （分发器仍应用各渲染器自己的渲染距离），但写入只保留位置的顶点接收器：不采样任何纹理，所以 Wathe 门上透明度为 0 的玻璃也是
 * 实心的。半透明层（告示牌文字、玻璃物品）与非四边形层（线条）被丢弃，颜色写入被屏蔽。仅限渲染线程；在主帧缓冲绑定时运行，
 * 只在自己的绘制期间绑定私有目标。
 */
public final class BlockEntityDepthPass {
    private static final int INITIAL_BUFFER_BYTES = 64 * 1024;
    private static final VertexConsumer DISCARD = new DiscardingVertexConsumer();
    @Nullable
    private static BufferAllocator allocator;
    private static boolean warned;

    /** Frustum margin around a block entity's block: Wathe doors draw beyond their own block. / 方块实体所在方块周围的视锥余量：Wathe 门会画出自身方块之外。 */
    private static final double FRUSTUM_MARGIN = 2.0;

    private BlockEntityDepthPass() {
    }

    /**
     * Which block entities a caller draws, by the camera-relative centre of their block. / 调用方绘制哪些方块实体，按其方块
     * 中心相对镜头的坐标判断。
     */
    @FunctionalInterface
    public interface Reach {
        boolean contains(double dx, double dy, double dz);
    }

    /**
     * Adds the block entities within {@code reach} blocks (chunk search) that {@code inReach} accepts, and that lie in
     * {@code frustum} when one is given, to {@code target}'s depth; {@code owner} names the caller in the one warning a
     * failing renderer logs. The caller restores the framebuffer binding.
     * 把 {@code reach} 格（区块搜索范围）内、被 {@code inReach} 接受、且（给出 {@code frustum} 时）位于视锥内的方块实体加入
     * {@code target} 的深度；{@code owner} 是渲染器出错时唯一一次警告中的调用方名称。帧缓冲绑定由调用方恢复。
     */
    public static void render(MinecraftClient client, Framebuffer target, Matrix4f projection, Matrix4f viewRotation,
                              Vec3d camera, float tickDelta, double reach, Reach inReach, @Nullable Frustum frustum,
                              String owner) {
        ClientWorld world = client.world;
        if (world == null) {
            return;
        }
        BufferBuilder builder = new BufferBuilder(allocator(), VertexFormat.DrawMode.QUADS,
                VertexFormats.POSITION_COLOR);
        PositionOnlyVertexConsumer sink = new PositionOnlyVertexConsumer(builder);
        VertexConsumerProvider provider = layer -> keepsDepth(layer) ? sink : DISCARD;
        BuiltBuffer built;
        try {
            collect(client.getBlockEntityRenderDispatcher(), world, camera, tickDelta, provider, reach, inReach,
                    frustum, owner);
        } finally {
            // A consumer another mod kept is dead from here on. / 其他模组保留的消费者从此失效。
            sink.close();
            built = builder.endNullable();
        }
        if (built == null) {
            return;
        }
        draw(target, built, projection, viewRotation);
    }

    /** Frees the vertex memory (disconnect, resource reload). / 释放顶点内存（断线、资源重载）。 */
    public static void close() {
        if (allocator != null) {
            allocator.close();
            allocator = null;
        }
    }

    private static boolean keepsDepth(RenderLayer layer) {
        return !layer.isTranslucent() && layer.getDrawMode() == VertexFormat.DrawMode.QUADS;
    }

    private static void collect(BlockEntityRenderDispatcher dispatcher, ClientWorld world, Vec3d camera,
                                float tickDelta, VertexConsumerProvider provider, double reach, Reach inReach,
                                @Nullable Frustum frustum, String owner) {
        int minChunkX = MathHelper.floor(camera.x - reach) >> 4;
        int maxChunkX = MathHelper.floor(camera.x + reach) >> 4;
        int minChunkZ = MathHelper.floor(camera.z - reach) >> 4;
        int maxChunkZ = MathHelper.floor(camera.z + reach) >> 4;
        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                WorldChunk chunk = world.getChunkManager().getWorldChunk(chunkX, chunkZ);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                    BlockPos pos = blockEntity.getPos();
                    double x = pos.getX() - camera.x;
                    double y = pos.getY() - camera.y;
                    double z = pos.getZ() - camera.z;
                    if (!inReach.contains(x + 0.5, y + 0.5, z + 0.5)
                            || frustum != null && !frustum.isVisible(new Box(pos).expand(FRUSTUM_MARGIN))) {
                        continue;
                    }
                    // A fresh stack per block entity, so one that throws mid-push cannot shift the next.
                    // 每个方块实体用新的矩阵栈，抛异常时未弹出的变换不会影响下一个。
                    MatrixStack matrices = new MatrixStack();
                    matrices.translate(x, y, z);
                    try {
                        dispatcher.render(blockEntity, tickDelta, matrices, provider);
                    } catch (RuntimeException exception) {
                        // A third-party renderer failing must not crash the frame; that block entity just has no depth.
                        // 第三方渲染器出错不能让整帧崩溃；该方块实体只是没有深度。
                        if (!warned) {
                            warned = true;
                            SparkDLC.LOGGER.warn("{}: block entity {} at {} failed to render", owner,
                                    blockEntity.getType(), pos, exception);
                        }
                    }
                }
            }
        }
    }

    private static void draw(Framebuffer target, BuiltBuffer built, Matrix4f projection, Matrix4f viewRotation) {
        boolean depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        float[] shaderColor = RenderSystem.getShaderColor();
        float red = shaderColor[0];
        float green = shaderColor[1];
        float blue = shaderColor[2];
        float alpha = shaderColor[3];
        // Own copy instead of the shared backup slot, which callers up the stack may be using.
        // 自行保存副本，而不是使用调用栈上层可能正在用的共享备份槽。
        Matrix4f savedProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorter savedSorting = RenderSystem.getVertexSorting();
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        target.beginWrite(false);
        modelView.pushMatrix();
        modelView.set(viewRotation);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(projection, VertexSorter.BY_DISTANCE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GlConst.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.disableCull();
        // position_color discards alpha 0 after the colour modulator. / position_color 在乘以颜色调制后丢弃 alpha 为 0 的片元。
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        try {
            BufferRenderer.drawWithGlobalProgram(built);
        } finally {
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.enableCull();
            if (depthTest) {
                RenderSystem.enableDepthTest();
            } else {
                RenderSystem.disableDepthTest();
            }
            RenderSystem.setShaderColor(red, green, blue, alpha);
            RenderSystem.setProjectionMatrix(savedProjection, savedSorting);
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private static BufferAllocator allocator() {
        if (allocator == null) {
            allocator = new BufferAllocator(INITIAL_BUFFER_BYTES);
        }
        return allocator;
    }

    /**
     * Keeps only positions (opaque white, which is never written: colour is masked); texture, overlay, light and
     * normal are ignored. Valid for one capture: every write after {@link #close()} is dropped, in case a renderer keeps
     * the consumer.
     * 只保留位置（不透明白色，但颜色被屏蔽、从不写入）；忽略纹理、覆盖层、光照与法线。仅在一次捕获内有效：
     * {@link #close()} 之后的写入全部丢弃，以防渲染器保留该消费者。
     */
    private static final class PositionOnlyVertexConsumer implements VertexConsumer {
        @Nullable
        private VertexConsumer delegate;

        PositionOnlyVertexConsumer(VertexConsumer delegate) {
            this.delegate = delegate;
        }

        void close() {
            delegate = null;
        }

        @Override
        public VertexConsumer vertex(float x, float y, float z) {
            VertexConsumer target = delegate;
            if (target != null) {
                target.vertex(x, y, z).color(255, 255, 255, 255);
            }
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer texture(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer overlay(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer light(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }
    }

    /** Drops everything (translucent and non-quad layers). / 丢弃一切（半透明层与非四边形层）。 */
    private static final class DiscardingVertexConsumer implements VertexConsumer {
        @Override
        public VertexConsumer vertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer texture(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer overlay(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer light(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }
    }
}
