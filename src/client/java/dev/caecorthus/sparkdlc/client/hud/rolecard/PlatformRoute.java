package dev.caecorthus.sparkdlc.client.hud.rolecard;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcFactions;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;

/**
 * First-person paths in five separate locations. The moving parts use the same local clock as the hand.
 * 五个独立场景中的第一人称路线。活动部件与手部动作共用一条时间轴。
 */
enum PlatformRoute {
    GATE("gate"), PASSAGE("passage"), STAIRS("stairs"), STAFF("staff"), DUCT("duct");

    private static final Identifier TEXTURE = SparkDLC.id("textures/gui/boarding/entrance.png");
    static final int DOOR_SLIDE = 64;
    static final int BADGE_READ = 76;
    static final int CROSS_PORTAL = 65;
    static final int KICK = 89;
    static final int GRATE_FALL_TICKS = 19;
    private static final float STRIDE_BLOCKS = 1.25F;
    final String structure;

    PlatformRoute(String structure) {
        this.structure = structure;
    }

    static PlatformRoute of(Identifier faction) {
        if (FactionIds.KILLER.equals(faction)) {
            return PASSAGE;
        }
        if (SparkDlcFactions.WITCH.equals(faction)) {
            return STAIRS;
        }
        if (SparkDlcFactions.JIAHAO.equals(faction)) {
            return STAFF;
        }
        return FactionIds.CIVILIAN.equals(faction) ? GATE : DUCT;
    }

    static int hand() {
        return MinecraftClient.getInstance().player.getMainArm() == Arm.RIGHT ? 1 : -1;
    }

    static float ease(float t, float start, float end) {
        float x = MathHelper.clamp((t - start) / (end - start), 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }

    // The footfall is the low point of the camera stride, even if the clock skips a tick.
    // 落脚与镜头步幅的最低点同步，校时跳刻也不例外。
    int strideAt(int age) {
        return MathHelper.floor(z(age) / STRIDE_BLOCKS + 0.25F);
    }

    float z(float t) {
        return switch (this) {
            case GATE -> 2.6F + 6.4F * ease(t, -7, 64) + ease(t, 53, 79) + 5.75F * ease(t, 105, 165);
            case STAFF -> 4 + 5.3F * ease(t, -8, 65) + 8.7F * ease(t, 88, 164);
            case PASSAGE -> 5 + 7.8F * ease(t, -12, 81) + 5.3F * ease(t, 75, 158);
            case STAIRS -> 0.8F + 5.2F * ease(t, 3, CROSS_PORTAL + 8) + 8.7F * ease(t, CROSS_PORTAL, 154);
            case DUCT -> 6 + 8.75F * ease(t, -12, KICK - 8) + 1.65F * ease(t, KICK + 10, 154);
        };
    }

    Matrix4f camera(float t) {
        float z = z(t);
        float stride = MathHelper.sin(z * MathHelper.TAU / STRIDE_BLOCKS);
        return switch (this) {
            case GATE -> {
                float approach = ease(t, 53, 79);
                float align = approach - ease(t, TicketGate.SCAN + 11, 122);
                float lean = approach - ease(t, 105, 122);
                float x = 8 + 0.86F * (1 - ease(t, 0, 48)) - hand() * 0.12F * lean;
                yield look(x, 2.63F + stride * 0.018F, z,
                        -0.85F * hand() * align + 0.34F * ease(t, 123, 160), 0.065F - 0.625F * align);
            }
            case STAFF -> {
                float exit = ease(t, 88, 164);
                yield look(8, 2.64F + stride * 0.018F, z,
                        -0.19F * ease(t, 35, 65) - 0.05F * exit, 0.13F - 0.17F * ease(t, 38, 65) + 0.12F * exit);
            }
            case PASSAGE -> {
                float exit = ease(t, 75, 158);
                yield look(8.08F + stride * 0.018F, 2.43F + stride * 0.02F + 0.2F * exit, z,
                        0.08F * MathHelper.sin((z - 5) * 0.7F) * (1 - exit) - 0.33F * exit, 0.03F);
            }
            case STAIRS -> {
                float climb = MathHelper.clamp(z - 8.75F, 0, 5);
                yield look(8, 2.65F + climb + stride * 0.025F, z, -0.05F * MathHelper.sin(z * 0.5F),
                        0.06F + 0.57F * ease(t, CROSS_PORTAL, 94) - 0.48F * ease(t, 106, 147));
            }
            case DUCT -> {
                float exit = ease(t, KICK + 10, 154);
                float rise = ease(z, 15.96F, 16.4F);
                yield look(8 + 0.04F * MathHelper.sin(z * 2), 1.76F + stride * 0.02F + 0.88F * rise, z,
                        0.12F * exit, 0.03F + 0.06F * rise);
            }
        };
    }

    private static Matrix4f look(float x, float y, float z, float dx, float dy) {
        return new Matrix4f().setLookAt(x, y, z, x + dx, y + dy, z + 1, 0, 1, 0);
    }

    void draw(Matrix4f view, Matrix4f projection, ShaderProgram shader, float ticks) {
        if (this == STAIRS && ticks >= CROSS_PORTAL) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderTexture(0, TEXTURE);
        if (this == DUCT) {
            duct(view, projection, shader, ticks);
            return;
        }
        BufferBuilder out = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        Matrix4f transform = new Matrix4f(view);
        switch (this) {
            case GATE -> {
                panel(out, 11, 4.25F, 9.99F, 6, 1.5F, 0, 0, 512, 128);
                panel(out, 11, 4.25F, 19.99F, 6, 1.5F, 0, 128, 256, 64);
            }
            case STAFF -> staff(out, ticks);
            case PASSAGE -> {
                float slide = ease(ticks, DOOR_SLIDE, 88);
                doors(out, 14.98F, slide);
                panel(out, 8.84F + slide, 2.3F, 14.96F, 0.83F, 0.24F, 0, 896, 512, 128);
            }
            case STAIRS -> {
                transform.translate(8, 2.95F, 6.0F).rotateZ(ticks * 0.017F);
                panel(out, 2.12F, -2.12F, 0, 4.24F, 4.24F, 0, 384, 512, 512);
            }
        }
        submit(out, transform, projection, shader);
    }

    private static void duct(Matrix4f view, Matrix4f projection, ShaderProgram shader, float ticks) {
        BufferBuilder out = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        panel(out, 8.5F, 6, 24.98F, 1, 1, 256, 128, 128, 128);
        // The grate finishes flat on the half-slab below the vent. / 格栅落在风口下方半砖上，最后平躺。
        float fall = MathHelper.clamp(ticks - KICK, 0, GRATE_FALL_TICKS);
        float spin = fall * 0.061F;
        float angle = fall * MathHelper.HALF_PI / GRATE_FALL_TICKS;
        float clearance = MathHelper.cos(angle) * (MathHelper.sin(spin) + MathHelper.cos(spin));
        float y = Math.max(0.51F + clearance, 2 + fall * (0.13F - 0.013F * fall));
        Matrix4f grate = new Matrix4f().translation(8 + fall * 0.065F, y, 15.9F + fall * 0.23F)
                .rotateX(angle).rotateZ(-spin);
        out.vertex(grate, 1, -1, 0).texture(0.5005F, 0.8745F).color(-1);
        out.vertex(grate, -1, -1, 0).texture(0.9995F, 0.8745F).color(-1);
        out.vertex(grate, -1, 1, 0).texture(0.9995F, 0.3755F).color(-1);
        out.vertex(grate, 1, 1, 0).texture(0.5005F, 0.3755F).color(-1);
        submit(out, view, projection, shader);
        if (ticks > KICK - 10 && ticks < KICK + 12) {
            float extension = ease(ticks, KICK - 10, KICK) - ease(ticks, KICK, KICK + 12);
            DuctKick.draw(view, projection, shader, extension);
        }
    }

    private static void submit(BufferBuilder out, Matrix4f view, Matrix4f projection, ShaderProgram shader) {
        VertexBuffer buffer = VertexFormats.POSITION_TEXTURE_COLOR.getBuffer();
        buffer.bind();
        buffer.upload(out.end());
        buffer.draw(view, projection, shader);
    }

    private static void staff(BufferBuilder out, float t) {
        panel(out, 10, 4, 11.98F, 4, 1, 512, 0, 512, 128);
        panel(out, 12, 5, 24.98F, 4, 1, 512, 0, 512, 128);
        doors(out, 12.04F, ease(t, BADGE_READ, BADGE_READ + 17));
        panel(out, 6.78F, 2.2F, 11.97F, 0.56F, 0.56F, 384, t < BADGE_READ ? 256 : 128, 128, 128);
    }

    private static void doors(BufferBuilder out, float z, float slide) {
        panel(out, 9 + slide, 1, z, 1, 3, 512, 128, 256, 256);
        panel(out, 8 - slide, 1, z, 1, 3, 768, 128, 256, 256);
    }

    private static void panel(BufferBuilder out, float x, float y, float z, float width, float height,
                              int u, int v, int w, int h) {
        PlatformMarkings.panel(out, x, y, z, -width, 0, height, u, v, w, h);
    }
}
