package dev.caecorthus.sparkdlc.client.hud.rolecard;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.mapedit.SnapshotBlockRenderView;
import dev.caecorthus.sparkdlc.gamemode.DrawPreview;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;

/**
 * The five entrances meet the same platform. Neither the scenery nor the camera belongs to the live map.
 * 五条通道共用一座站台。布景和镜头都独立于实际地图。
 */
final class PlatformScene {
    private static final String STRUCTURES = "/data/sparkdlc/structure/";
    private static final long MAX_NBT_BYTES = 8L * 1024 * 1024;
    private static final int WIDTH = 24;
    private static final int HEIGHT = 15;
    private static final int LENGTH = 48;
    private static final int ENTRANCE_SIZE = 16;
    private static final int ENTRANCE_LENGTH = 32;
    private static final float TRAVEL_BLOCKS = 34.0F;
    static final int STOP_TICKS = 5 * 20;
    private static final float PAN_TICKS = 79.0F;
    private static final float VERTICAL_FOV = (float) Math.toRadians(55.0D);
    static final float HALF_FRAME = (float) Math.tan(VERTICAL_FOV * 0.5F);
    private static final float[] TUNNEL_COLOR = {0.025F, 0.035F, 0.05F, 1.0F};

    private static ShaderProgram headlights;
    private static @Nullable PlatformScene scene;
    private static boolean failed;

    private final VertexBuffer station = new VertexBuffer(VertexBuffer.Usage.STATIC);
    private final VertexBuffer train = new VertexBuffer(VertexBuffer.Usage.STATIC);
    private final VertexBuffer signs = new VertexBuffer(VertexBuffer.Usage.STATIC);
    private final VertexBuffer livery = new VertexBuffer(VertexBuffer.Usage.STATIC);

    private @Nullable TicketGate gate;
    private final EnumMap<PlatformRoute, VertexBuffer> entrances = new EnumMap<>(PlatformRoute.class);

    private PlatformScene() {
    }

    static void registerHeadlights(CoreShaderRegistrationCallback.RegistrationContext context) throws IOException {
        context.register(SparkDLC.id("boarding_headlights"), VertexFormats.POSITION_TEXTURE_COLOR,
                program -> headlights = program);
    }

    static void draw(DrawContext context, float ticks, PlatformRoute route) {
        if (failed) {
            return;
        }
        try {
            if (scene == null) {
                scene = new PlatformScene();
                load("platform", WIDTH, HEIGHT, LENGTH, scene.station, scene.train);
                PlatformMarkings.bake(scene.signs, scene.livery);
            }
            if (ticks < DrawPreview.ENTRANCE_TICKS && !scene.entrances.containsKey(route)) {
                VertexBuffer entry = new VertexBuffer(VertexBuffer.Usage.STATIC);
                scene.entrances.put(route, entry);
                load("boarding/" + route.structure, ENTRANCE_SIZE, ENTRANCE_SIZE, ENTRANCE_LENGTH, entry, null);
                if (route == PlatformRoute.GATE) {
                    scene.gate = new TicketGate();
                    scene.gate.bake();
                }
            }
            scene.render(context, ticks, route);
        } catch (IOException | RuntimeException failure) {
            clear();
            failed = true;
            SparkDLC.LOGGER.error("Could not render the platform scene", failure);
        }
    }

    /** The mesh UVs belong to the current block atlas. Render thread only. / 网格 UV 依赖当前方块图集，仅在渲染线程清理。 */
    static void clear() {
        if (scene != null) {
            scene.station.close();
            scene.train.close();
            scene.signs.close();
            scene.livery.close();
            scene.entrances.values().forEach(VertexBuffer::close);
            if (scene.gate != null) {
                scene.gate.close();
            }
            scene = null;
        }
        failed = false;
    }

    private static void load(String name, int width, int height, int length, VertexBuffer fixedMesh,
                             @Nullable VertexBuffer movingMesh) throws IOException {
        String path = STRUCTURES + name + ".nbt";
        int volume = width * height * length;
        int columns = (width + 15) / 16;
        NbtCompound structure;
        try (InputStream input = PlatformScene.class.getResourceAsStream(path)) {
            if (input == null) {
                throw new IOException("Missing " + path);
            }
            structure = NbtIo.readCompressed(input, NbtSizeTracker.of(MAX_NBT_BYTES));
        }
        NbtList size = structure.getList("size", NbtElement.INT_TYPE);
        NbtList palette = structure.getList("palette", NbtElement.COMPOUND_TYPE);
        NbtList blocks = structure.getList("blocks", NbtElement.COMPOUND_TYPE);
        if (size.size() != 3 || size.getInt(0) != width || size.getInt(1) != height || size.getInt(2) != length
                || palette.isEmpty() || palette.size() > volume || blocks.size() > volume) {
            throw new IOException("Invalid platform structure dimensions or palette");
        }
        int[] states = new int[palette.size()];
        for (int i = 0; i < states.length; i++) {
            states[i] = Block.getRawIdFromState(NbtHelper.toBlockState(Registries.BLOCK.getReadOnlyWrapper(),
                    palette.getCompound(i)));
        }
        // Cull against the same body only: the moving train must not leave holes in the platform edge.
        // 只在同一网格内剔除遮挡面，避免列车移动时露出站台边缘的空洞。
        int[][] fixed = emptySections(columns * (length / 16));
        int[][] moving = movingMesh == null ? null : emptySections(fixed.length);
        for (int i = 0; i < blocks.size(); i++) {
            NbtCompound block = blocks.getCompound(i);
            NbtList pos = block.getList("pos", NbtElement.INT_TYPE);
            int x = pos.getInt(0), y = pos.getInt(1), z = pos.getInt(2);
            int state = block.getInt("state");
            if (pos.size() != 3 || x < 0 || x >= width || y < 0 || y >= height || z < 0 || z >= length
                    || state < 0 || state >= states.length) {
                throw new IOException("Invalid platform block at index " + i);
            }
            int[][] body = moving != null && x >= 1 && x <= 11 && y >= 2 && y <= 10 ? moving : fixed;
            int section = (z >> 4) * columns + (x >> 4);
            body[section][(y << 8) | ((z & 15) << 4) | (x & 15)] = states[state];
        }
        bake(fixedMesh, fixed, columns, width, height, length);
        if (movingMesh != null) {
            bake(movingMesh, moving, columns, width, height, length);
        }
    }

    private static int[][] emptySections(int count) {
        int[][] sections = new int[count][4096];
        int air = Block.getRawIdFromState(Blocks.AIR.getDefaultState());
        for (int[] section : sections) {
            Arrays.fill(section, air);
        }
        return sections;
    }

    private static void bake(VertexBuffer target, int[][] sections, int columns, int width, int height, int length) {
        List<NbtCompound> frames = new ArrayList<>(sections.length);
        byte[] dark = new byte[2048];
        for (int index = 0; index < sections.length; index++) {
            NbtCompound frame = new NbtCompound();
            frame.putInt("sx", index % columns);
            frame.putInt("sz", index / columns);
            frame.putIntArray("states", sections[index]);
            frame.putByteArray("sky_light", dark);
            frame.putByteArray("block_light", dark);
            frames.add(frame);
        }
        Box bounds = new Box(0, 0, 0, width, height, length);
        SnapshotBlockRenderView view = new SnapshotBlockRenderView(bounds, frames, null);

        BlockRenderManager renderer = MinecraftClient.getInstance().getBlockRenderManager();
        MatrixStack matrices = new MatrixStack();
        Random random = Random.create(0L);
        try (BufferAllocator allocator = new BufferAllocator(256 * 1024)) {
            BufferBuilder vertices = new BufferBuilder(allocator, VertexFormat.DrawMode.QUADS,
                    VertexFormats.POSITION_TEXTURE_COLOR);
            VertexConsumer lit = PlatformLight.lit(vertices, view, width, height, length);
            for (BlockPos pos : BlockPos.iterate(0, 0, 0, width - 1, height - 1, length - 1)) {
                BlockState state = view.getBlockState(pos);
                if (state.getRenderType() != BlockRenderType.MODEL) {
                    continue;
                }
                matrices.push();
                matrices.translate(pos.getX(), pos.getY(), pos.getZ());
                renderer.renderBlock(state, pos, view, matrices, lit, true, random);
                matrices.pop();
            }
            target.bind();
            target.upload(vertices.end());
        } finally {
            VertexBuffer.unbind();
        }
    }

    private void render(DrawContext context, float ticks, PlatformRoute route) {
        boolean depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        int texture = RenderSystem.getShaderTexture(0);
        float[] color = RenderSystem.getShaderColor().clone();
        try {
            context.draw();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.disableBlend();
            GL30.glClearBufferfv(GL11.GL_COLOR, 0, TUNNEL_COLOR);
            RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.setShaderTexture(0, SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE);
            float aspect = (float) context.getScaledWindowWidth() / context.getScaledWindowHeight();
            drawMeshes(ticks, aspect, route);
        } finally {
            VertexBuffer.unbind();
            RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
            RenderSystem.depthMask(depthMask);
            RenderSystem.depthFunc(depthFunc);
            if (!depthTest) {
                RenderSystem.disableDepthTest();
            }
            if (blend) {
                RenderSystem.enableBlend();
            } else {
                RenderSystem.disableBlend();
            }
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
        }
    }

    // Pass both matrices straight to the buffers; the GUI keeps its orthographic projection throughout.
    // 矩阵直接传给顶点缓冲，界面始终保留自己的正交投影。
    private static Matrix4f arrival(float ticks) {
        float pan = PlatformRoute.ease(ticks, 0, PAN_TICKS);
        float glance = PlatformRoute.ease(ticks, 56, PAN_TICKS);
        return new Matrix4f().setLookAt(16.25F, 5.62F, 6.0F,
                7.0F, MathHelper.lerp(pan, 6.6F, 5.55F) - glance * 1.05F, MathHelper.lerp(pan, 29.0F, 9.2F),
                0.0F, 1.0F, 0.0F);
    }

    private void drawMeshes(float ticks, float aspect, PlatformRoute route) {
        Matrix4f projection = new Matrix4f().setPerspective(VERTICAL_FOV, aspect, 0.05F, 96.0F);
        if (ticks >= DrawPreview.ENTRANCE_TICKS) {
            platform(projection, ticks - DrawPreview.ENTRANCE_TICKS);
            return;
        }
        ShaderProgram shader = GameRenderer.getPositionTexColorProgram();
        Matrix4f view = route.camera(ticks);
        VertexBuffer entrance = entrances.get(route);
        entrance.bind();
        entrance.draw(view, projection, shader);
        if (route == PlatformRoute.GATE) {
            gate.draw(view, projection, shader, ticks);
        }
        route.draw(view, projection, shader, ticks);
    }

    private void platform(Matrix4f projection, float ticks) {
        Matrix4f view = arrival(ticks);
        float remaining = 1.0F - MathHelper.clamp(ticks / STOP_TICKS, 0.0F, 1.0F);
        float trainZ = TRAVEL_BLOCKS * remaining * remaining;
        Matrix4f carriage = new Matrix4f(view).translate(0.0F, 0.0F, trainZ);
        drawLit(station, view, projection, trainZ);
        drawLit(train, carriage, projection, 0);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderTexture(0, PlatformMarkings.TEXTURE);
        drawLit(signs, view, projection, trainZ);
        drawLit(livery, carriage, projection, 0);
    }

    private static void drawLit(VertexBuffer mesh, Matrix4f view, Matrix4f projection, float trainZ) {
        headlights.getUniformOrDefault("TrainZ").set(trainZ);
        mesh.bind();
        mesh.draw(view, projection, headlights);
    }
}
