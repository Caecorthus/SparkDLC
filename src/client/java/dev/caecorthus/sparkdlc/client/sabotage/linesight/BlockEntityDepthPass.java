package dev.caecorthus.sparkdlc.client.sabotage.linesight;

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
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.WorldChunk;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

/**
 * Draws the block entities near the camera into the line view's private depth target, which at that point holds only
 * the solid and cutout terrain. Vanilla draws block entities after every entity, so they cannot be captured on their
 * own from the main depth; without this pass a Wathe door (a block entity) would be a hole in the line art. Every
 * block entity within {@link BlackoutLineSightClientRules#BLOCK_ENTITY_REACH} goes through the normal block entity render
 * dispatcher, but into a vertex sink that keeps only positions: no texture is sampled, so the alpha-0 glass of Wathe's
 * doors is solid too. Translucent layers (sign text, glass items) and non-quad layers (lines) are dropped. Colour
 * writes are masked off. Render thread only; runs at {@code WorldRenderEvents.BEFORE_ENTITIES} with the main
 * framebuffer bound, and binds the private target only for its own draw.
 * 把镜头附近的方块实体画进线条视图的私有深度目标，此时该目标只含实心与镂空地形。原版在所有实体之后才画方块实体，
 * 因此无法从主深度单独捕获它们；没有这一步，Wathe 的门（方块实体）会在线稿中成为一个洞。
 * {@link BlackoutLineSightClientRules#BLOCK_ENTITY_REACH} 以内的每个方块实体都经由普通的方块实体渲染分发器绘制，但写入只保留
 * 位置的顶点接收器：不采样任何纹理，所以 Wathe 门上透明度为 0 的玻璃也是实心的。半透明层（告示牌文字、玻璃物品）与非四边形层
 * （线条）被丢弃，颜色写入被屏蔽。仅限渲染线程；在主帧缓冲绑定时于 {@code WorldRenderEvents.BEFORE_ENTITIES} 运行，
 * 只在自己的绘制期间绑定私有目标。
 */
final class BlockEntityDepthPass {
    private static final int INITIAL_BUFFER_BYTES = 64 * 1024;
    private static final VertexConsumer DISCARD = new DiscardingVertexConsumer();
    @Nullable
    private static BufferAllocator allocator;
    private static boolean warned;

    private BlockEntityDepthPass() {
    }

    /**
     * Adds the nearby block entities to {@code target}'s depth. The caller restores the framebuffer binding.
     * 把附近的方块实体加入 {@code target} 的深度。帧缓冲绑定由调用方恢复。
     */
    static void render(MinecraftClient client, Framebuffer target, Matrix4f projection, Matrix4f viewRotation,
                       Vec3d camera, float tickDelta) {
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
            collect(client.getBlockEntityRenderDispatcher(), world, camera, tickDelta, provider);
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
    static void close() {
        if (allocator != null) {
            allocator.close();
            allocator = null;
        }
    }

    private static boolean keepsDepth(RenderLayer layer) {
        return !layer.isTranslucent() && layer.getDrawMode() == VertexFormat.DrawMode.QUADS;
    }

    private static void collect(BlockEntityRenderDispatcher dispatcher, ClientWorld world, Vec3d camera,
                                float tickDelta, VertexConsumerProvider provider) {
        double reach = BlackoutLineSightClientRules.BLOCK_ENTITY_REACH;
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
                    if (!BlackoutLineSightClientRules.blockEntityInReach(x + 0.5, y + 0.5, z + 0.5)) {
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
                            SparkDLC.LOGGER.warn("Blackout line vision: block entity {} at {} failed to render",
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
