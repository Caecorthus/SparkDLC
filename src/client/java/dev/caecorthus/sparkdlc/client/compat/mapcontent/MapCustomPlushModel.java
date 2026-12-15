/*
 * Behavioral port of StarRailExpress's io.wifi.starrailexpress.client.model.entity.CustomPlayerPlushModel,
 * licensed GPL-3.0 by its authors; original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The hardcoded geometry and texture UVs are
 * the original's Blockbench export verbatim — element bounds, pivot rotations and per-face UV
 * rotations included — because the custom player plush shape exists nowhere as a data file.
 * The pose-editing joint overrides of the original's interactive editor stay out of scope;
 * the default sitting pose the archive blocks show is exactly this table.
 */

package dev.caecorthus.sparkdlc.client.compat.mapcontent;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Direction;

/**
 * The hardcoded plush-figure geometry of the custom player plush: thirteen boxes in block-space
 * sixteenths, each with its pivot rotation (splayed legs, angled arms) and per-face UVs laid out
 * for a 64×64 player-skin texture. Rendering is manual quads — no baked model, no geometry file
 * exists for this shape — so the skin the renderer supplies drapes the figure directly.
 * <p>
 * 自定义玩家玩偶的硬编码人形几何：十三个方块空间十六分之一单位的盒体，各自带枢轴旋转（外撇的腿、
 * 张开的手臂）与为 64×64 玩家皮肤纹理排布的逐面 UV。渲染是手工四边形——该形状没有任何烘焙模型或
 * 几何文件——渲染器给的皮肤直接披上玩偶。
 */
public final class MapCustomPlushModel {
    private static final float TEX_SIZE = 64f;

    private MapCustomPlushModel() {
    }

    private enum Part {
        BOTTOM,
        RIGHT_LEG,
        LEFT_LEG,
        RIGHT_ARM,
        LEFT_ARM,
        BODY,
        HEAD
    }

    private record FaceUV(Direction dir, float u0, float v0, float u1, float v1, int rotation) {
    }

    private record Elem(Part part, float x0, float y0, float z0,
            float x1, float y1, float z1,
            float pivotX, float pivotY, float pivotZ,
            Direction.Axis axis, float angleDeg,
            FaceUV[] faces) {
    }

    // Blockbench's UV unit counts sixteenths; with texture_size 64 the export values scale by 4
    // into real pixels. / Blockbench 的 UV 单位按 16 格计算；texture_size=64 时导出值乘 4 换成真实像素。
    private static FaceUV f(Direction dir, float u0, float v0, float u1, float v1, int rot) {
        return new FaceUV(dir, u0 * 4f, v0 * 4f, u1 * 4f, v1 * 4f, rot);
    }

    private static Elem e(Part part, float x0, float y0, float z0, float x1, float y1, float z1,
            Float pivotX, Float pivotY, Float pivotZ,
            Direction.Axis axis, float angle, FaceUV... faces) {
        return new Elem(part, x0, y0, z0, x1, y1, z1,
                pivotX == null ? 0 : pivotX, pivotY == null ? 0 : pivotY, pivotZ == null ? 0 : pivotZ,
                axis, angle, faces);
    }

    private static final Elem[] ELEMENTS = new Elem[] {
            // 0: bottom
            e(Part.BOTTOM, 3.4f, -0.1f, 7f, 12.6f, 2.1f, 12.45f, null, null, null, null, 0f,
                    f(Direction.NORTH, 5, 7, 7, 8, 0),
                    f(Direction.EAST, 4, 7, 5, 8, 0),
                    f(Direction.SOUTH, 8, 7, 10, 8, 0),
                    f(Direction.WEST, 7, 7, 8, 8, 0),
                    f(Direction.UP, 5, 7, 7, 8, 0),
                    f(Direction.DOWN, 5, 7, 7, 8, 0)),
            // 1: right_leg part
            e(Part.RIGHT_LEG, 9.01f, 0.01f, 5.01f, 10.99f, 1.99f, 7.99f, 10f, 0f, 7f, Direction.Axis.Y, -22.5f,
                    f(Direction.NORTH, 1, 4, 2, 5, 0),
                    f(Direction.EAST, 0, 5, 1, 8, 270),
                    f(Direction.SOUTH, 2, 4, 3, 5, 0),
                    f(Direction.WEST, 2, 5, 3, 8, 270),
                    f(Direction.UP, 1, 5, 2, 8, 180),
                    f(Direction.DOWN, 3, 5, 4, 8, 0)),
            // 2: right_leg part
            e(Part.RIGHT_LEG, 9f, 0f, 5f, 11f, 2f, 8f, 10f, 0f, 7f, Direction.Axis.Y, -22.5f,
                    f(Direction.NORTH, 1, 8, 2, 9, 0),
                    f(Direction.EAST, 0, 9, 1, 12, 270),
                    f(Direction.SOUTH, 2, 8, 3, 9, 0),
                    f(Direction.WEST, 2, 9, 3, 12, 270),
                    f(Direction.UP, 1, 9, 2, 12, 180),
                    f(Direction.DOWN, 3, 9, 4, 12, 0)),
            // 3: right_leg part
            e(Part.RIGHT_LEG, 8.5f, 0f, 3f, 11.5f, 3f, 5f, 10f, 0f, 7f, Direction.Axis.Y, -22.5f,
                    f(Direction.NORTH, 1, 4, 2, 5, 0),
                    f(Direction.EAST, 2, 7.25f, 3, 8, 270),
                    f(Direction.SOUTH, 2, 4, 3, 5, 0),
                    f(Direction.WEST, 0, 7.25f, 1, 8, 90),
                    f(Direction.UP, 1, 7.25f, 2, 8, 180),
                    f(Direction.DOWN, 3, 7.25f, 4, 8, 0)),
            // 4: left_leg part
            e(Part.LEFT_LEG, 5.01f, 0.01f, 5.01f, 6.99f, 1.99f, 7.99f, 6f, 0f, 7f, Direction.Axis.Y, 22.5f,
                    f(Direction.NORTH, 5, 12, 6, 13, 0),
                    f(Direction.EAST, 4, 13, 5, 16, 270),
                    f(Direction.SOUTH, 6, 12, 7, 13, 0),
                    f(Direction.WEST, 6, 13, 7, 16, 270),
                    f(Direction.UP, 5, 13, 6, 16, 180),
                    f(Direction.DOWN, 7, 13, 8, 16, 0)),
            // 5: left_leg part
            e(Part.LEFT_LEG, 5f, 0f, 5f, 7f, 2f, 8f, 6f, 0f, 7f, Direction.Axis.Y, 22.5f,
                    f(Direction.NORTH, 1, 12, 2, 13, 0),
                    f(Direction.EAST, 0, 13, 1, 16, 270),
                    f(Direction.SOUTH, 2, 12, 3, 13, 0),
                    f(Direction.WEST, 2, 13, 3, 16, 270),
                    f(Direction.UP, 1, 13, 2, 16, 180),
                    f(Direction.DOWN, 3, 13, 4, 16, 0)),
            // 6: left_leg part
            e(Part.LEFT_LEG, 4.5f, 0f, 3f, 7.5f, 3f, 5f, 6f, 0f, 7f, Direction.Axis.Y, 22.5f,
                    f(Direction.NORTH, 5, 12, 6, 13, 0),
                    f(Direction.EAST, 6, 15.25f, 7, 16, 270),
                    f(Direction.SOUTH, 6, 12, 7, 13, 0),
                    f(Direction.WEST, 4, 15.25f, 5, 16, 90),
                    f(Direction.UP, 5, 15.25f, 6, 16, 180),
                    f(Direction.DOWN, 7, 15.25f, 8, 16, 0)),
            // 7: right_arm
            e(Part.RIGHT_ARM, 9.9f, 3.9f, 8.4f, 15.1f, 6.1f, 10.6f, 11f, 5f, 9.5f, Direction.Axis.Z, -22.5f,
                    f(Direction.NORTH, 11, 5, 11.75f, 8, 90),
                    f(Direction.EAST, 11.75f, 4, 12.5f, 5, 0),
                    f(Direction.SOUTH, 12.5f, 5, 13.5f, 8, 270),
                    f(Direction.WEST, 11, 4, 11.75f, 5, 0),
                    f(Direction.UP, 11.75f, 5, 12.5f, 8, 270),
                    f(Direction.DOWN, 10, 5, 11, 8, 270)),
            // 8: left_arm
            e(Part.LEFT_ARM, 0.9f, 3.9f, 8.4f, 6.1f, 6.1f, 10.6f, 5f, 5f, 9.5f, Direction.Axis.Z, 22.5f,
                    f(Direction.NORTH, 9, 13, 9.75f, 16, 270),
                    f(Direction.EAST, 9, 12, 9.75f, 13, 0),
                    f(Direction.SOUTH, 10.5f, 13, 11.5f, 16, 90),
                    f(Direction.WEST, 9.75f, 12, 10.5f, 13, 0),
                    f(Direction.UP, 9.75f, 13, 10.5f, 16, 90),
                    f(Direction.DOWN, 8, 13, 9, 16, 90)),
            // 9: body inside_cube
            e(Part.BODY, 5.5f, 0.25f, 7.5f, 10.5f, 6.25f, 11.5f, null, null, null, null, 0f,
                    f(Direction.NORTH, 5, 5, 7, 8, 0),
                    f(Direction.EAST, 4, 5, 5, 8, 0),
                    f(Direction.SOUTH, 8, 5, 10, 8, 0),
                    f(Direction.WEST, 7, 5, 8, 8, 0),
                    f(Direction.UP, 5, 4, 7, 5, 0),
                    f(Direction.DOWN, 7, 4, 9, 5, 0)),
            // 10: body outside_cube
            e(Part.BODY, 5.25f, 0f, 7.25f, 10.75f, 6.5f, 11.75f, null, null, null, null, 0f,
                    f(Direction.NORTH, 5, 9, 7, 12, 0),
                    f(Direction.EAST, 4, 9, 5, 12, 0),
                    f(Direction.SOUTH, 8, 9, 10, 12, 0),
                    f(Direction.WEST, 7, 9, 8, 12, 0),
                    f(Direction.UP, 5, 8, 7, 9, 0),
                    f(Direction.DOWN, 7, 8, 9, 9, 0)),
            // 11: head inside_cube
            e(Part.HEAD, 3.5f, 6f, 5f, 12.5f, 15f, 14f, 8f, 6f, 9f, Direction.Axis.Y, 0f,
                    f(Direction.NORTH, 2, 2, 4, 4, 0),
                    f(Direction.EAST, 0, 2, 2, 4, 0),
                    f(Direction.SOUTH, 6, 2, 8, 4, 0),
                    f(Direction.WEST, 4, 2, 6, 4, 0),
                    f(Direction.UP, 2, 0, 4, 2, 180),
                    f(Direction.DOWN, 4, 0, 6, 2, 180)),
            // 12: head outside_cube
            e(Part.HEAD, 3.25f, 5.75f, 4.75f, 12.75f, 15.25f, 14.25f, 8f, 6f, 9f, Direction.Axis.Y, 0f,
                    f(Direction.NORTH, 10, 2, 12, 4, 0),
                    f(Direction.EAST, 8, 2, 10, 4, 0),
                    f(Direction.SOUTH, 14, 2, 16, 4, 0),
                    f(Direction.WEST, 12, 2, 14, 4, 0),
                    f(Direction.UP, 10, 0, 12, 2, 180),
                    f(Direction.DOWN, 12, 0, 14, 2, 180)),
    };

    /** Renders the default sitting pose into the current matrix frame. / 以默认坐姿渲染到当前矩阵帧。 */
    public static void render(MatrixStack matrices, VertexConsumer buffer, int light, int overlay) {
        for (Elem el : ELEMENTS) {
            matrices.push();
            if (el.axis() != null && el.angleDeg() != 0f) {
                matrices.translate(el.pivotX() / 16f, el.pivotY() / 16f, el.pivotZ() / 16f);
                switch (el.axis()) {
                    case X -> matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotationDegrees(el.angleDeg()));
                    case Y -> matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotationDegrees(el.angleDeg()));
                    case Z -> matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotationDegrees(el.angleDeg()));
                }
                matrices.translate(-el.pivotX() / 16f, -el.pivotY() / 16f, -el.pivotZ() / 16f);
            }
            renderElement(matrices, buffer, el, light, overlay);
            matrices.pop();
        }
    }

    private static void renderElement(MatrixStack matrices, VertexConsumer buffer, Elem el, int light, int overlay) {
        float x0 = el.x0() / 16f, y0 = el.y0() / 16f, z0 = el.z0() / 16f;
        float x1 = el.x1() / 16f, y1 = el.y1() / 16f, z1 = el.z1() / 16f;

        MatrixStack.Entry entry = matrices.peek();

        for (FaceUV face : el.faces()) {
            float[][] pos = cornersFor(face.dir(), x0, y0, z0, x1, y1, z1);
            float[] n = normalFor(face.dir());
            float[][] uv = uvFor(face);

            for (int i = 0; i < 4; i++) {
                float[] p = pos[i];
                float[] u = uv[i];
                if (p == null || u == null) {
                    continue;
                }
                buffer.vertex(entry, p[0], p[1], p[2])
                        .color(255, 255, 255, 255)
                        .texture(u[0] / TEX_SIZE, u[1] / TEX_SIZE)
                        .overlay(overlay)
                        .light(light)
                        .normal(entry, n[0], n[1], n[2]);
            }
        }
    }

    private static float[][] cornersFor(Direction dir, float x0, float y0, float z0, float x1, float y1, float z1) {
        return switch (dir) {
            case NORTH -> new float[][] { { x1, y1, z0 }, { x0, y1, z0 }, { x0, y0, z0 }, { x1, y0, z0 } };
            case SOUTH -> new float[][] { { x0, y1, z1 }, { x1, y1, z1 }, { x1, y0, z1 }, { x0, y0, z1 } };
            case EAST -> new float[][] { { x1, y1, z0 }, { x1, y1, z1 }, { x1, y0, z1 }, { x1, y0, z0 } };
            case WEST -> new float[][] { { x0, y1, z1 }, { x0, y1, z0 }, { x0, y0, z0 }, { x0, y0, z1 } };
            case UP -> new float[][] { { x0, y1, z0 }, { x1, y1, z0 }, { x1, y1, z1 }, { x0, y1, z1 } };
            case DOWN -> new float[][] { { x0, y0, z1 }, { x1, y0, z1 }, { x1, y0, z0 }, { x0, y0, z0 } };
        };
    }

    private static float[] normalFor(Direction dir) {
        return switch (dir) {
            case NORTH -> new float[] { 0, 0, -1 };
            case SOUTH -> new float[] { 0, 0, 1 };
            case EAST -> new float[] { 1, 0, 0 };
            case WEST -> new float[] { -1, 0, 0 };
            case UP -> new float[] { 0, 1, 0 };
            case DOWN -> new float[] { 0, -1, 0 };
        };
    }

    private static float[][] uvFor(FaceUV face) {
        float[][] base = {
                { face.u0(), face.v0() }, // TL
                { face.u1(), face.v0() }, // TR
                { face.u1(), face.v1() }, // BR
                { face.u0(), face.v1() }, // BL
        };
        int shift = (face.rotation() / 90) % 4;
        float[][] out = new float[4][2];
        for (int i = 0; i < 4; i++) {
            out[i] = base[(i + shift) % 4];
        }
        return out;
    }

    /** The no-overlay constant the original passes for unhurt plushies. / 原作传给无伤玩偶的无叠加常量。 */
    public static int noOverlay() {
        return OverlayTexture.DEFAULT_UV;
    }
}
