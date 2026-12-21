package dev.caecorthus.sparkdlc.client.hud.rolecard;

import dev.caecorthus.sparkdlc.client.mapedit.SnapshotBlockRenderView;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ColorHelper;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.chunk.light.ChunkLightProvider;

import java.util.ArrayDeque;

/**
 * One local block-light volume per mesh. Neither the moving train nor the live world's sky can light the station.
 * 每个网格单独烘焙方块光，移动的列车和实际世界的天空都不会照亮车站。
 */
final class PlatformLight implements VertexConsumer {
    private static final int MAX_LEVEL = 15;
    private static final float AMBIENT_RED = 0.34F;
    private static final float AMBIENT_GREEN = 0.39F;
    private static final float AMBIENT_BLUE = 0.48F;

    private final VertexConsumer out;
    private final int width, height, length;
    private final int[] red, green, blue;
    private float x, y, z;
    private int r, g, b, a;
    private float emission;

    private PlatformLight(VertexConsumer out, int width, int height, int length) {
        this.out = out;
        this.width = width;
        this.height = height;
        this.length = length;
        int volume = width * height * length;
        red = new int[volume];
        green = new int[volume];
        blue = new int[volume];
    }

    static VertexConsumer lit(VertexConsumer out, SnapshotBlockRenderView view, int width, int height, int length) {
        PlatformLight light = new PlatformLight(out, width, height, length);
        light.flood(view);
        return light;
    }

    private void flood(SnapshotBlockRenderView view) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (BlockPos pos : BlockPos.iterate(0, 0, 0, width - 1, height - 1, length - 1)) {
            BlockState state = view.getBlockState(pos);
            int level = state.getLuminance();
            if (level > 0) {
                lamp(index(pos), state, level);
                queue.add(pos.toImmutable());
            }
        }
        Direction[] directions = Direction.values();
        BlockPos.Mutable next = new BlockPos.Mutable();
        while (!queue.isEmpty()) {
            BlockPos pos = queue.remove();
            int from = index(pos);
            BlockState source = view.getBlockState(pos);
            for (Direction direction : directions) {
                next.set(pos, direction);
                if (!view.contains(next.getX(), next.getY(), next.getZ())) {
                    continue;
                }
                BlockState target = view.getBlockState(next);
                int loss = ChunkLightProvider.getRealisticOpacity(view, source, pos, target, next, direction,
                        Math.max(1, target.getOpacity(view, next)));
                if (spread(from, index(next), loss)) {
                    queue.add(next.toImmutable());
                }
            }
        }
    }

    private int index(BlockPos pos) {
        return (pos.getZ() * height + pos.getY()) * width + pos.getX();
    }

    // Wathe already folds both lit and active into luminance. Tint the spill, not the bulb's own texture.
    // Wathe 的亮度已计入 lit 和 active。只给投出的光着色，保留灯具本身的贴图颜色。
    private void lamp(int i, BlockState state, int level) {
        int tint = tint(state);
        red[i] = level * ColorHelper.Argb.getRed(tint) / 255;
        green[i] = level * ColorHelper.Argb.getGreen(tint) / 255;
        blue[i] = level * ColorHelper.Argb.getBlue(tint) / 255;
    }

    private static int tint(BlockState state) {
        if (state.isOf(Blocks.PEARLESCENT_FROGLIGHT) || state.isOf(Blocks.CRYING_OBSIDIAN)
                || state.isOf(Blocks.AMETHYST_CLUSTER)) {
            return 0xDD99FF;
        }
        if (state.isOf(Blocks.REDSTONE_TORCH) || state.isOf(Blocks.REDSTONE_WALL_TORCH)) {
            return 0xFF5533;
        }
        return state.isOf(Blocks.REDSTONE_LAMP) ? 0xFFBB88 : 0xFFEECC;
    }

    private boolean spread(int from, int to, int loss) {
        int r = red[from] - loss, g = green[from] - loss, b = blue[from] - loss;
        if (r <= red[to] && g <= green[to] && b <= blue[to]) {
            return false;
        }
        red[to] = Math.max(red[to], r);
        green[to] = Math.max(green[to], g);
        blue[to] = Math.max(blue[to], b);
        return true;
    }

    @Override
    public VertexConsumer vertex(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
        out.vertex(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer color(int r, int g, int b, int a) {
        this.r = r;
        this.g = g;
        this.b = b;
        this.a = a;
        return this;
    }

    @Override
    public VertexConsumer texture(float u, float v) {
        out.texture(u, v);
        return this;
    }

    @Override
    public VertexConsumer overlay(int u, int v) {
        return this;
    }

    @Override
    public VertexConsumer light(int block, int sky) {
        emission = (float) block / LightmapTextureManager.MAX_BLOCK_LIGHT_COORDINATE;
        return this;
    }

    // Vanilla and Indigo finish block vertices with the normal. Sample half a block outside the face, then
    // multiply the model's shaded colour (including AO). Only self-lit faces can override the diffuse shade.
    // 原版与 Indigo 最后写入法线。沿法线向外半格采光，乘上模型已有的明暗和环境光遮蔽，仅自发光面可突破漫反射明暗。
    @Override
    public VertexConsumer normal(float nx, float ny, float nz) {
        x = MathHelper.clamp(x + 0.5F * nx - 0.5F, 0.0F, width - 1.0F);
        y = MathHelper.clamp(y + 0.5F * ny - 0.5F, 0.0F, height - 1.0F);
        z = MathHelper.clamp(z + 0.5F * nz - 0.5F, 0.0F, length - 1.0F);
        float floor = emission * 255.0F / Math.max(1, Math.max(r, Math.max(g, b)));
        out.color(shade(r, red, AMBIENT_RED, floor), shade(g, green, AMBIENT_GREEN, floor),
                shade(b, blue, AMBIENT_BLUE, floor), a);
        return this;
    }

    private int shade(int color, int[] levels, float ambient, float floor) {
        int x0 = (int) x, y0 = (int) y, z0 = (int) z;
        int i = (z0 * height + y0) * width + x0;
        int dx = x0 + 1 < width ? 1 : 0;
        int dy = y0 + 1 < height ? width : 0;
        int dz = z0 + 1 < length ? width * height : 0;
        float t = (float) MathHelper.lerp3(x - x0, y - y0, z - z0,
                levels[i], levels[i + dx], levels[i + dy], levels[i + dy + dx],
                levels[i + dz], levels[i + dz + dx], levels[i + dz + dy], levels[i + dz + dy + dx]) / MAX_LEVEL;
        float brightness = MathHelper.lerp(t * (0.5F + 0.5F * t), ambient, 1.0F);
        return Math.round(color * Math.max(floor, brightness));
    }
}
