package dev.caecorthus.sparkdlc.client.hud.rolecard;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;

/**
 * A bank of scissor gates, not world blocks. Model units are sixteenths of a block: 32 × 6 × 18 per cabinet.
 * 剪式检票闸机组，仅为布景。模型单位为 1/16 格，单机长 32、宽 6、高 18。
 */
final class TicketGate implements AutoCloseable {
    private static final Identifier METAL = SparkDLC.id("textures/gui/boarding/turnstile.png");
    private static final Identifier READER = SparkDLC.id("textures/gui/boarding/reader.png");
    private static final int STEEL = -1;
    private static final int BLACK = 0;
    private static final int RUBBER = 1;
    private static final int GLASS = 2;
    private static final int FRAME = 3;
    private static final int GREEN = 8;
    private static final int AMBER = 9;
    private static final int PITCH = 20;
    private static final int CENTRE = 10;
    private static final int LAST = CENTRE + 4 * PITCH;
    static final int SCAN = 89;
    static final float READER_X = CENTRE / 16.0F;
    static final float READER_Y = 1 + 18.2F / 16;
    static final float READER_Z = 10 + 5.5F / 16;
    private final VertexBuffer cabinets = new VertexBuffer(VertexBuffer.Usage.STATIC);
    private final VertexBuffer readers = new VertexBuffer(VertexBuffer.Usage.STATIC);

    void bake() {
        try (BufferAllocator memory = new BufferAllocator(512 * 1024)) {
            BufferBuilder body = new BufferBuilder(memory, VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
            for (int x = -LAST; x <= LAST; x += PITCH) {
                cabinet(body, x);
                if (x < LAST && x != -CENTRE) {
                    wings(body, x + CENTRE, 0);
                }
            }
            cabinets.bind();
            cabinets.upload(body.end());
            BufferBuilder tops = new BufferBuilder(memory, VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
            for (int x = -LAST; x <= LAST; x += PITCH) {
                tops.vertex(x + 2.5F, 18.2F, 3).texture(0, 1).color(-1);
                tops.vertex(x - 2.5F, 18.2F, 3).texture(1, 1).color(-1);
                tops.vertex(x - 2.5F, 18.2F, 8).texture(1, 0).color(-1);
                tops.vertex(x + 2.5F, 18.2F, 8).texture(0, 0).color(-1);
            }
            readers.bind();
            readers.upload(tops.end());
        } finally {
            VertexBuffer.unbind();
        }
    }

    void draw(Matrix4f view, Matrix4f projection, ShaderProgram shader, float t) {
        Matrix4f model = new Matrix4f(view).translate(8, 1, 10).scale(1.0F / 16);
        RenderSystem.setShaderTexture(0, METAL);
        cabinets.bind();
        cabinets.draw(model, projection, shader);
        BufferBuilder moving = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        float open = PlatformRoute.ease(t, SCAN + 2, SCAN + 12);
        wings(moving, 0, open);
        for (int x = -LAST; x <= LAST; x += PITCH) {
            boolean lane = x == -CENTRE * PlatformRoute.hand();
            boolean accepted = lane && t >= SCAN;
            indicator(moving, x, lane);
            int lamp = accepted ? GREEN : lane ? AMBER : 5;
            box(moving, lamp, x - 2.4F, 15.72F, 0.1F, x + 2.4F, 16.04F, 0.49F);
            box(moving, lamp, x - 2.2F, 18.16F, 8, x + 2.2F, 18.22F, 8.5F);
            box(moving, lamp, x - 1.65F, 18.41F, 10, x + 1.65F, 18.45F, 10.36F);
        }
        VertexBuffer buffer = VertexFormats.POSITION_TEXTURE_COLOR.getBuffer();
        buffer.bind();
        buffer.upload(moving.end());
        buffer.draw(model, projection, shader);
        RenderSystem.setShaderTexture(0, READER);
        readers.bind();
        readers.draw(model, projection, shader);
    }

    private static void cabinet(BufferBuilder out, float x) {
        box(out, BLACK, x - 2.9F, 0, 1, x + 2.9F, 1.6F, 31);
        box(out, STEEL, x - 3, 1.5F, 0.8F, x + 3, 15.5F, 31.2F);
        box(out, RUBBER, x - 2.8F, 4, 0.1F, x + 2.8F, 15.75F, 1);
        box(out, BLACK, x - 2.5F, 5, 0, x + 2.5F, 14, 0.15F);
        box(out, STEEL, x - 3, 15.5F, 0.45F, x + 3, 16.8F, 31.55F);
        box(out, STEEL, x - 3, 16.8F, 1.05F, x + 3, 17.55F, 30.95F);
        box(out, STEEL, x - 3, 17.55F, 1.85F, x + 3, 18, 30.15F);
        box(out, BLACK, x - 2.55F, 18, 2.5F, x + 2.55F, 18.15F, 25);
        box(out, FRAME, x - 2.45F, 18.15F, 9, x + 2.45F, 18.33F, 13);
        box(out, GLASS, x - 2.05F, 18.33F, 9.25F, x + 2.05F, 18.41F, 12.75F);
        box(out, 12, x - 1.5F, 18.41F, 11, x + 1.5F, 18.45F, 11.22F);
        box(out, 12, x - 1.5F, 18.41F, 11.75F, x + 0.2F, 18.45F, 11.97F);
        for (int side = -1; side <= 1; side += 2) {
            float edge = x + side * 3;
            box(out, FRAME, edge - 0.04F, 1.6F, 15, edge + 0.04F, 15.4F, 17);
            box(out, GLASS, edge - 0.08F, 3.5F, 15.4F, edge + 0.08F, 14.7F, 16.6F);
            box(out, RUBBER, edge - 0.03F, 10.5F, 1, edge + 0.03F, 13.5F, 31);
            for (int z = 3; z <= 30; z += 5) {
                box(out, GLASS, edge - 0.08F, 11.5F, z, edge + 0.08F, 12.5F, z + 1);
            }
        }
    }

    private static void wings(BufferBuilder out, float centre, float open) {
        for (int side = -1; side <= 1; side += 2) {
            float hinge = centre + side * 7;
            for (int i = 0; i < 7; i++) {
                float span = i + 1 - 7 * open;
                if (span <= 0) {
                    continue;
                }
                float x = hinge - side * span;
                float next = hinge - side * Math.max(0, span - 1);
                box(out, i == 6 ? 4 : i > 2 ? 5 : 6, Math.min(x, next), 4 + (6 - i) * 0.7F,
                        15.6F, Math.max(x, next), 14.2F - i * 0.7F, 16.4F);
            }
        }
    }

    private static void indicator(BufferBuilder out, int x, boolean entry) {
        float u = entry ? 0 : 0.5F;
        out.vertex(x + 2.4F, 8.8F, -0.02F).texture(u, 1).color(-1);
        out.vertex(x - 2.4F, 8.8F, -0.02F).texture(u + 0.5F, 1).color(-1);
        out.vertex(x - 2.4F, 13.6F, -0.02F).texture(u + 0.5F, 0.5F).color(-1);
        out.vertex(x + 2.4F, 13.6F, -0.02F).texture(u, 0.5F).color(-1);
    }

    /** The upper-left tile is brushed steel. Solid two-pixel swatches fill the other half above the two LEDs.
     * 左上为拉丝钢，右上是纯色色块，下半部为两种通行灯。 */
    private static void box(BufferBuilder out, int material, float x, float y, float z, float X, float Y, float Z) {
        float u = material == STEEL ? 0.001F : (9 + 2 * (material % 4)) / 16.0F;
        float v = material == STEEL ? 0.001F : (1 + 2 * (material / 4)) / 16.0F;
        float endU = material == STEEL ? 0.499F : u;
        float endV = material == STEEL ? 0.499F : v;
        face(out, u, v, endU, endV, X, y, z, x, Y, z, 0xFFD1D7DE);
        face(out, u, v, endU, endV, x, y, Z, X, Y, Z, 0xFFB9BEC8);
        face(out, u, v, endU, endV, x, y, z, x, Y, Z, 0xFFB1BAC6);
        face(out, u, v, endU, endV, X, y, Z, X, Y, z, 0xFF9BA3B2);
        out.vertex(X, Y, z).texture(u, endV).color(-1);
        out.vertex(x, Y, z).texture(endU, endV).color(-1);
        out.vertex(x, Y, Z).texture(endU, v).color(-1);
        out.vertex(X, Y, Z).texture(u, v).color(-1);
    }

    private static void face(BufferBuilder out, float u, float v, float endU, float endV,
                             float x, float y, float z, float X, float Y, float Z, int color) {
        out.vertex(x, y, z).texture(u, endV).color(color);
        out.vertex(X, y, Z).texture(endU, endV).color(color);
        out.vertex(X, Y, Z).texture(endU, v).color(color);
        out.vertex(x, Y, z).texture(u, v).color(color);
    }

    @Override
    public void close() {
        cabinets.close();
        readers.close();
    }
}
