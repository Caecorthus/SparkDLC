package dev.caecorthus.sparkdlc.client.hud.rolecard;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.util.Identifier;

/**
 * Signs and glass highlights in platform.nbt coordinates. The train markings ride the same transform as the body.
 * 指示牌和玻璃反光采用 platform.nbt 的方块坐标。列车标识随车体一起移动。
 */
final class PlatformMarkings {
    static final Identifier TEXTURE = SparkDLC.id("textures/gui/boarding/markings.png");
    private static final float ATLAS = 1024.0F;
    private static final float OFFSET = 0.008F;

    private PlatformMarkings() {
    }

    static void bake(VertexBuffer signs, VertexBuffer livery) {
        try (BufferAllocator allocator = new BufferAllocator(32 * 1024)) {
            BufferBuilder vertices = new BufferBuilder(allocator, VertexFormat.DrawMode.QUADS,
                    VertexFormats.POSITION_TEXTURE_COLOR);
            station(vertices);
            signs.bind();
            signs.upload(vertices.end());
            vertices = new BufferBuilder(allocator, VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
            train(vertices);
            livery.bind();
            livery.upload(vertices.end());
        } finally {
            VertexBuffer.unbind();
        }
    }

    private static void station(BufferBuilder vertices) {
        for (int z : new int[]{16, 32, 46}) {
            panel(vertices, 19, 7, z - OFFSET, -6, 0, 2, 0, 0, 768, 256);
        }
        for (int z = 12; z < 48; z += 8) {
            panel(vertices, 20, 6, z - OFFSET, -1, 0, 1, 768, 0, 256, 256);
        }
        for (int z : new int[]{12, 28, 44}) {
            panel(vertices, 1 + OFFSET, 5, z + 3, 0, -6, 2, 0, 768, 768, 256);
        }
        for (int z = 0; z < 47; z++) {
            floor(vertices, 14, z, 512);
            if (z % 8 == 3) {
                floor(vertices, 15, z, 768);
            }
        }
    }

    private static void train(BufferBuilder vertices) {
        panel(vertices, 9, 7, 2 - OFFSET, -5, 0, 1, 0, 256, 640, 128);
        panel(vertices, 8, 4, 2 - OFFSET, -3, 0, 1, 0, 384, 384, 128);
        panel(vertices, 9, 5, 3 - OFFSET, -5, 0, 2, 0, 512, 512, 256);
        panel(vertices, 8.5F, 2, 1 - OFFSET, -4, 0, 0.9F, 384, 384, 256, 128);
        for (int x : new int[]{3, 9}) {
            float outer = x + 1 + OFFSET;
            float front = 2 - OFFSET;
            float top = 5 + OFFSET;
            panel(vertices, outer, 4, front, x - outer, 0, top - 4, 512, 512, 128, 128);
            panel(vertices, outer, 4, 3, 0, front - 3, top - 4, 640, 512, 128, 128);
            vertices.vertex(x, top, front).texture(0.626F, 0.501F).color(-1);
            vertices.vertex(x, top, 3).texture(0.626F, 0.624F).color(-1);
            vertices.vertex(outer, top, 3).texture(0.749F, 0.624F).color(-1);
            vertices.vertex(outer, top, front).texture(0.749F, 0.501F).color(-1);
        }
        for (int z : new int[]{10, 13, 16, 29, 32, 35, 42}) {
            panel(vertices, 11 + OFFSET, 5, z + 2, 0, -2, 2, 0, 512, 512, 256);
        }
        for (int z : new int[]{7, 20, 26, 39}) {
            panel(vertices, 11 + OFFSET, 6.15F, z + 2, 0, -2, 0.7F, 640, 384, 384, 128);
        }
        for (int z : new int[]{13, 32}) {
            panel(vertices, 11 + OFFSET, 4.05F, z + 2.5F, 0, -3, 0.8F, 640, 256, 384, 128);
        }
    }

    /** Bottom left, then the signed rightward span on the X or Z axis. / 从左下角出发，沿 X 或 Z 轴向右的有符号跨度。 */
    static void panel(BufferBuilder out, float x, float y, float z, float dx, float dz, float height,
                              int u, int v, int w, int h) {
        float left = (u + 0.5F) / ATLAS, right = (u + w - 0.5F) / ATLAS;
        float top = (v + 0.5F) / ATLAS, bottom = (v + h - 0.5F) / ATLAS;
        out.vertex(x, y, z).texture(left, bottom).color(-1);
        out.vertex(x + dx, y, z + dz).texture(right, bottom).color(-1);
        out.vertex(x + dx, y + height, z + dz).texture(right, top).color(-1);
        out.vertex(x, y + height, z).texture(left, top).color(-1);
    }

    private static void floor(BufferBuilder out, int x, int z, int v) {
        float y = 4.0F + OFFSET;
        float top = (v + 0.5F) / ATLAS, bottom = (v + 255.5F) / ATLAS;
        int paint = 0xFFADB4C5;
        out.vertex(x, y, z).texture(0.751F, bottom).color(paint);
        out.vertex(x - 1, y, z).texture(0.999F, bottom).color(paint);
        out.vertex(x - 1, y, z + 1).texture(0.999F, top).color(paint);
        out.vertex(x, y, z + 1).texture(0.751F, top).color(paint);
    }
}
