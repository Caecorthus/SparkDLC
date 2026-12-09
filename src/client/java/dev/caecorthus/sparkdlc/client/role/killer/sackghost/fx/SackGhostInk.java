/*
 * Derived from StarRailExpress SackGhostEffects (quad, ring, shards, band, groundFace, drawHand), SackGhostMist (puff,
 * cloud) and SackGhostRenderer (draw) at commit 0b90bbf (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see
 * THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost.fx;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

/**
 * The brush of the Sack Ghost's world effects. Everything is translucent geometry on vanilla's entity layer with the
 * one texture {@code textures/entity/sack_ghost.png}: flat shapes sample its white corner texel and take their colour
 * from the vertex, the ghost and the hand are models on the same sheet. Because it is the plain entity layer, the
 * shapes are depth-tested, are fogged, and go through a shader pack's entity programs like any entity (nothing here
 * reads or writes the vanilla targets, so no Iris fallback is needed). Shapes are full bright. Render thread only.
 * <p>The mist primitives ({@link #puff}, {@link #cloud}) are the one port of StarRailExpress's mist: the world effects
 * use them facing the camera, and the form body of a realm ghost or shade ({@code SackGhostMist}, one package up) draws
 * through the same two with the entity dispatcher's rotation, which is why they are public.
 * 布袋鬼世界特效的画笔。全部是原版实体图层上的半透明几何体，只用一张贴图 {@code textures/entity/sack_ghost.png}：平面图形采样其
 * 白色角落纹素并由顶点着色，厉鬼与鬼手是同一张图上的模型。因为使用的是普通实体图层，图形会做深度测试、受雾影响，并像任何实体一样
 * 经过光影包的实体着色程序（这里不读写原版渲染目标，因此不需要 Iris 回退）。图形为全亮。仅限渲染线程。
 * 雾的基本图形（{@link #puff}、{@link #cloud}）是 StarRailExpress 黑雾的唯一移植：世界特效让它们朝向镜头；里世界鬼形态与鬼影的
 * 形态身体（上一级包中的 {@code SackGhostMist}）用实体分发器的朝向通过同样的两个方法绘制，因此它们是 public。
 */
public final class SackGhostInk {
    static final Identifier TEXTURE = SparkDLC.id("textures/entity/sack_ghost.png");
    /** Translucent geometry on the sheet. / 贴图上的半透明几何体。 */
    public static final RenderLayer LAYER = RenderLayer.getEntityTranslucent(TEXTURE);
    /** The emissive pass of the ghost's eyes and the mist body's eye slits. / 厉鬼眼睛与黑雾身体细眼所用的自发光图层。 */
    public static final RenderLayer EYES = RenderLayer.getEntityTranslucentEmissive(TEXTURE);

    private static final int FULL_BRIGHT = LightmapTextureManager.MAX_LIGHT_COORDINATE;
    /** Inside the white corner of the sheet. / 位于贴图白色角落之内。 */
    private static final float QUAD_UV = 63.0F / 64.0F;
    /** The centre of the white corner texel, so filtering never reaches a neighbour. / 白色角落纹素的中心，过滤时不会采到相邻纹素。 */
    private static final float PUFF_UV = 63.5F / 64.0F;
    private static final int PUFF_SEGMENTS = 16;
    private static final float GOLDEN_ANGLE = 2.39996F;

    private static SackGhostModel ghost;
    private static SackGhostHandModel hand;

    private SackGhostInk() {
    }

    // ---- Models / 模型 ----

    /**
     * The ghost, feet at the origin of a world-aligned frame, facing {@code yaw}. {@code light} is a packed light
     * value; the eyes are a second, dimmer pass (no additive glow, so stacked afterimages do not burn out).
     * 厉鬼，脚位于世界对齐坐标系的原点，朝向 {@code yaw}。{@code light} 为打包的光照值；眼睛是第二遍较暗的绘制（不用加法发光，
     * 因此叠加的残影不会过曝）。
     */
    static void ghost(MatrixStack matrices, VertexConsumerProvider consumers, int light, float time, float yaw,
                      float pitch, float scale, float alpha, float scream, float reach) {
        if (alpha <= 0.005F) {
            return;
        }
        if (ghost == null) {
            ghost = new SackGhostModel();
        }
        ghost.animate(time, 0.0F, pitch, scream, reach);
        matrices.push();
        matrices.translate(0.0D, 1.75D * scale + MathHelper.sin(time * 0.065F) * 0.035D, 0.0D);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F - yaw));
        matrices.scale(-scale, -scale, scale);
        int color = (MathHelper.clamp((int) (alpha * 255.0F), 0, 255) << 24) | 0x8C8394;
        ghost.render(matrices, consumers.getBuffer(LAYER), light, OverlayTexture.DEFAULT_UV, color);
        ghost.renderEyes(matrices, consumers.getBuffer(EYES), ((int) ((color >>> 24) * 0.65F) << 24) | 0xB02B39);
        matrices.pop();
    }

    /** The giant hand: {@code grip} 0 open .. 1 closed. / 巨大鬼手：{@code grip} 0 张开 .. 1 握紧。 */
    static void hand(MatrixStack matrices, VertexConsumerProvider consumers, float time, float grip, float alpha,
                     float scale) {
        if (hand == null) {
            hand = new SackGhostHandModel();
        }
        matrices.push();
        matrices.scale(scale, -scale, scale);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotation(MathHelper.sin(time * 0.12F) * 0.05F));
        hand.render(matrices, consumers, grip, alpha);
        matrices.pop();
    }

    // ---- Flat shapes / 平面图形 ----

    /** A ring on the ground: a vertical wall of {@code height} at {@code radius} and a flat band inside it. / 地面上的环：竖直的墙与其内侧的平带。 */
    static void ring(MatrixStack matrices, VertexConsumerProvider consumers, float radius, float y, float height,
                     float alpha, int detail) {
        VertexConsumer out = consumers.getBuffer(LAYER);
        MatrixStack.Entry entry = matrices.peek();
        int segments = SackGhostFxRules.ringSegments(detail);
        float inner = Math.max(0.0F, radius - 0.15F);
        for (int i = 0; i < segments; i++) {
            float a = i * MathHelper.TAU / segments;
            float b = (i + 1) * MathHelper.TAU / segments;
            float x = MathHelper.cos(a) * radius;
            float z = MathHelper.sin(a) * radius;
            float xx = MathHelper.cos(b) * radius;
            float zz = MathHelper.sin(b) * radius;
            quad(out, entry, x, y, z, xx, y, zz, xx, y + height, zz, x, y + height, z, 0x211425, alpha);
            quad(out, entry, x, y, z, xx, y, zz, MathHelper.cos(b) * inner, y, MathHelper.sin(b) * inner,
                    MathHelper.cos(a) * inner, y, MathHelper.sin(a) * inner, 0x6B263C, alpha * 0.7F);
        }
    }

    /** Dark splinters flying outward and sinking as {@code progress} goes 0..1. / 随 {@code progress} 0..1 向外飞散并下沉的黑色碎片。 */
    static void shards(MatrixStack matrices, VertexConsumerProvider consumers, float age, float progress, float fade,
                       int detail) {
        VertexConsumer out = consumers.getBuffer(LAYER);
        MatrixStack.Entry entry = matrices.peek();
        for (int i = 0; i < detail * 6; i++) {
            float angle = i * GOLDEN_ANGLE + age * 0.025F;
            float radius = progress * (1.5F + i % 3 * 0.6F);
            float x = MathHelper.cos(angle) * radius;
            float z = MathHelper.sin(angle) * radius;
            float y = (1.0F - progress) * (0.3F + i % 4 * 0.4F);
            quad(out, entry, x - 0.07F, y, z, x + 0.07F, y, z, x + 0.15F, y + 0.65F, z + 0.1F, x, y + 0.8F, z + 0.1F,
                    0x18101C, fade * (1.0F - progress));
        }
    }

    /** A flat shadow band from (x, y, z) to (xx, yy, zz). / 从 (x, y, z) 到 (xx, yy, zz) 的平面阴影带。 */
    static void band(MatrixStack matrices, VertexConsumerProvider consumers, float x, float y, float z, float xx,
                     float yy, float zz, float alpha) {
        quad(consumers.getBuffer(LAYER), matrices.peek(), x, y, z, xx, y, z, xx, yy, zz, x, yy, zz, 0x271329, alpha);
    }

    /** The Push's giant face on the ground: an oval, two slanted red eyes and a jagged mouth. / 推走在地面上的巨大鬼面：椭圆轮廓、两只斜眼与锯齿口。 */
    static void groundFace(MatrixStack matrices, VertexConsumerProvider consumers, float size, float alpha) {
        VertexConsumer out = consumers.getBuffer(LAYER);
        MatrixStack.Entry entry = matrices.peek();
        for (int i = 0; i < 32; i++) {
            float a = i * MathHelper.TAU / 32.0F;
            float b = (i + 1) * MathHelper.TAU / 32.0F;
            quad(out, entry, 0.0F, 0.035F, 0.0F, MathHelper.cos(a) * size, 0.035F, MathHelper.sin(a) * size * 0.8F,
                    MathHelper.cos(b) * size, 0.035F, MathHelper.sin(b) * size * 0.8F, 0.0F, 0.035F, 0.0F, 0x09070E,
                    alpha * 0.9F);
        }
        for (int side = -1; side <= 1; side += 2) {
            float x = side * size * 0.4F;
            quad(out, entry, x - size * 0.22F, 0.055F, -size * 0.2F, x + size * 0.22F, 0.055F, -size * 0.3F,
                    x + size * 0.17F, 0.055F, -size * 0.05F, x - size * 0.17F, 0.055F, -size * 0.1F, 0xD41F3D, alpha);
        }
        for (int i = 0; i < 9; i++) {
            float x = (i - 4) * size * 0.13F;
            float z = size * (0.28F + Math.abs(i - 4) * 0.025F);
            quad(out, entry, x, 0.06F, z, x + size * 0.12F, 0.06F, z, x + size * 0.07F, 0.06F, z + size * 0.16F, x,
                    0.06F, z + size * 0.23F, 0x8E2941, alpha * 0.85F);
        }
    }

    static void quad(VertexConsumer out, MatrixStack.Entry entry, float x1, float y1, float z1, float x2, float y2,
                     float z2, float x3, float y3, float z3, float x4, float y4, float z4, int rgb, float alpha) {
        int a = MathHelper.clamp((int) (alpha * 255.0F), 0, 255);
        vertex(out, entry, x1, y1, z1, rgb, a);
        vertex(out, entry, x2, y2, z2, rgb, a);
        vertex(out, entry, x3, y3, z3, rgb, a);
        vertex(out, entry, x4, y4, z4, rgb, a);
    }

    private static void vertex(VertexConsumer out, MatrixStack.Entry entry, float x, float y, float z, int rgb,
                               int alpha) {
        out.vertex(entry, x, y, z).color((alpha << 24) | rgb).texture(QUAD_UV, QUAD_UV)
                .overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(entry, 0.0F, 1.0F, 0.0F);
    }

    // ---- Mist / 雾 ----

    /**
     * One soft dark puff facing the camera: an ellipse of {@code width} x {@code height} turned by {@code spin}, fading
     * to nothing at its rim in two steps.
     * 一团朝向镜头的柔和黑雾：{@code width} x {@code height} 的椭圆，旋转 {@code spin}，分两段向边缘衰减到透明。
     */
    static void puff(MatrixStack matrices, VertexConsumerProvider consumers, float x, float y, float z, float width,
                     float height, float spin, float alpha, int rgb) {
        puff(matrices, consumers, LAYER, MinecraftClient.getInstance().gameRenderer.getCamera().getRotation(), x, y, z,
                width, height, spin, alpha, rgb);
    }

    /**
     * The puff on {@code layer}, turned by {@code facing} (the rotation that makes it face its viewer), or lying in
     * the current frame's XY plane when {@code facing} is null. A fan of 16 segments whose alpha falls from the centre
     * to 52 % at 0.42 of the radius and to nothing at the rim, which hides the polygon and leaves no hard core.
     * 位于 {@code layer} 上的雾团，按 {@code facing}（使其朝向观察者的旋转）转向；{@code facing} 为 null 时位于当前坐标系的 XY
     * 平面内。16 段扇形，透明度从中心降到半径 0.42 处的 52 %，再到边缘归零，看不出多边形，也没有过硬的中心。
     */
    public static void puff(MatrixStack matrices, VertexConsumerProvider consumers, RenderLayer layer,
                            @Nullable Quaternionf facing, float x, float y, float z, float width, float height,
                            float spin, float alpha, int rgb) {
        if (alpha <= 0.01F) {
            return;
        }
        matrices.push();
        matrices.translate(x, y, z);
        if (facing != null) {
            matrices.multiply(facing);
        }
        VertexConsumer out = consumers.getBuffer(layer);
        MatrixStack.Entry entry = matrices.peek();
        int center = MathHelper.clamp((int) (alpha * 255.0F), 0, 255);
        int middle = (int) (center * 0.52F);
        float cosine = MathHelper.cos(spin);
        float sine = MathHelper.sin(spin);
        for (int i = 0; i < PUFF_SEGMENTS; i++) {
            float a = i * MathHelper.TAU / PUFF_SEGMENTS;
            float b = (i + 1) * MathHelper.TAU / PUFF_SEGMENTS;
            float x1 = MathHelper.cos(a) * width;
            float y1 = MathHelper.sin(a) * height;
            float x2 = MathHelper.cos(b) * width;
            float y2 = MathHelper.sin(b) * height;
            float ax = x1 * cosine - y1 * sine;
            float ay = x1 * sine + y1 * cosine;
            float bx = x2 * cosine - y2 * sine;
            float by = x2 * sine + y2 * cosine;
            puffVertex(out, entry, 0.0F, 0.0F, rgb, center);
            puffVertex(out, entry, ax * 0.42F, ay * 0.42F, rgb, middle);
            puffVertex(out, entry, bx * 0.42F, by * 0.42F, rgb, middle);
            puffVertex(out, entry, 0.0F, 0.0F, rgb, center);
            puffVertex(out, entry, ax * 0.42F, ay * 0.42F, rgb, middle);
            puffVertex(out, entry, ax, ay, rgb, 0);
            puffVertex(out, entry, bx, by, rgb, 0);
            puffVertex(out, entry, bx * 0.42F, by * 0.42F, rgb, middle);
        }
        matrices.pop();
    }

    private static void puffVertex(VertexConsumer out, MatrixStack.Entry entry, float x, float y, int rgb, int alpha) {
        out.vertex(entry, x, y, 0.0F).color((alpha << 24) | rgb).texture(PUFF_UV, PUFF_UV)
                .overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(entry, 0.0F, 0.0F, 1.0F);
    }

    /**
     * A standing figure of mist, feet at the origin: six joined puffs for head, shoulders, trunk and a narrowing hem,
     * with inner layers and thin rising wisps by detail. The realm's leaving and returning body.
     * 一个站立的雾形，脚位于原点：六团相接的雾构成头、肩、躯干与渐收的下摆，并按细节增加内部层次与细长上升的雾丝。即里世界离体与
     * 回归时的身体。
     */
    static void cloud(MatrixStack matrices, VertexConsumerProvider consumers, float time, float scale, float alpha,
                      int detail) {
        cloud(matrices, consumers, MinecraftClient.getInstance().gameRenderer.getCamera().getRotation(), time, scale,
                alpha, detail);
    }

    /**
     * The standing figure of mist with its puffs turned by {@code facing}: the world effects pass the camera's
     * rotation, the form body the entity dispatcher's (the same in the world, and right inside a GUI too).
     * 雾团按 {@code facing} 转向的站立雾形：世界特效传入镜头的旋转，形态身体传入实体分发器的旋转（在世界中两者相同，在界面中也正确）。
     */
    public static void cloud(MatrixStack matrices, VertexConsumerProvider consumers, Quaternionf facing, float time,
                             float scale, float alpha, int detail) {
        float breath = MathHelper.sin(time * 0.025F) * 0.012F;
        float sway = MathHelper.sin(time * 0.018F) * 0.018F;
        matrices.push();
        matrices.scale(scale, scale, scale);
        puff(matrices, consumers, LAYER, facing, sway, 1.5F + breath, 0.025F, 0.225F, 0.265F, 0.04F, alpha * 0.82F,
                0x0B0A0F);
        puff(matrices, consumers, LAYER, facing, sway * 0.6F, 1.02F + breath, 0.0F, 0.295F, 0.53F, -0.03F,
                alpha * 0.68F, 0x08080B);
        puff(matrices, consumers, LAYER, facing, -0.18F + sway, 1.21F + breath, 0.015F, 0.21F, 0.32F, -0.12F,
                alpha * 0.4F, 0x100F14);
        puff(matrices, consumers, LAYER, facing, 0.18F + sway, 1.19F + breath, 0.02F, 0.21F, 0.32F, 0.12F,
                alpha * 0.4F, 0x100F14);
        puff(matrices, consumers, LAYER, facing, 0.01F - sway * 0.5F, 0.53F + breath, -0.015F, 0.185F, 0.46F, sway,
                alpha * 0.58F, 0x0B0A10);
        puff(matrices, consumers, LAYER, facing, -sway, 0.26F + breath, -0.025F, 0.095F, 0.22F, -sway, alpha * 0.36F,
                0x121017);
        // Higher detail adds inner layers and thin wisps, never more big blobs. / 细节档只增加内部层次与细长逸散，不增加大圆团。
        for (int i = 0; i < detail * 2; i++) {
            float phase = time * 0.018F + i * 1.7F;
            puff(matrices, consumers, LAYER, facing, MathHelper.sin(phase) * 0.035F, 0.55F + i * 0.24F + breath,
                    MathHelper.cos(phase) * 0.025F, 0.13F, 0.36F, phase * 0.05F, alpha * 0.12F, 0x17161C);
        }
        int wisps = 2 + detail * 2;
        for (int i = 0; i < wisps; i++) {
            float phase = (time * 0.0035F + i / (float) wisps) % 1.0F;
            float side = i % 2 == 0 ? -1.0F : 1.0F;
            float drift = MathHelper.sin(time * 0.015F + i * 1.7F) * 0.035F;
            puff(matrices, consumers, LAYER, facing, side * (0.22F + phase * 0.1F) + drift, 0.4F + phase * 1.1F,
                    MathHelper.cos(i * 1.7F) * 0.06F, 0.045F + phase * 0.018F, 0.22F + phase * 0.17F, side * 0.13F,
                    alpha * (1.0F - phase) * 0.17F, 0x151419);
        }
        matrices.pop();
    }
}
