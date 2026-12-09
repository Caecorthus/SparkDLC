package dev.caecorthus.sparkdlc.client.mapedit;

import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * Geometry of the solid highlight edges. GL line primitives are rasterisation-dependent — widths above one pixel
 * are clipped or ignored by most drivers, which is exactly why the old two-pass {@code lineWidth} wireframe
 * shimmered — so the highlight edges are thin rectangular prisms emitted as ordinary quads instead: every edge of
 * a box becomes one prism with real volume, crisp and stable at any angle and any driver. Corner cubes mark the
 * eight corners; small directional arrows mark the facing of position points. Pure double math keeps
 * the solid shapes independently testable.
 * 实心高亮边缘的几何。GL 线图元依赖光栅化实现——超过一像素的宽度在多数驱动上被裁剪或忽略，这正是旧的双通道
 * {@code lineWidth} 线框闪烁的原因——因此高亮边缘改为以普通四边形发出的细棱柱：盒子的每条边是一根有真实体积的
 * 棱柱，任何角度、任何驱动都锐利稳定。角立方标记八个角点；小型朝向箭头标记位置点的朝向。
 * 纯 double 数学使实体形状可独立测试。
 */
public final class MapEditEdgeGeometry {
    /** Half thickness of an edge prism, in blocks. / 棱柱半粗（格）。 */
    public static final double EDGE_HALF = 0.015;
    /** Half size of a corner cube, in blocks. / 角立方的半边长（格）。 */
    public static final double CORNER_HALF = 0.05;

    private MapEditEdgeGeometry() {
    }

    /** Receives each solid quad as four coordinate triples. / 按四个坐标三元组接收实体件四边形。 */
    public interface QuadSink {
        void quad(double x0, double y0, double z0, double x1, double y1, double z1,
                  double x2, double y2, double z2, double x3, double y3, double z3);
    }

    /**
     * The twelve edge prisms of a box plus the eight corner cubes. Corner cubes share the edges' colour, so a
     * single colour paints an unbroken frame: the prisms are inset into the cubes rather than the other way round.
     * 盒子的十二条棱柱加八个角立方。角立方与棱柱同色，因此单一颜色绘出不断裂的框：棱柱缩进角立方之内而非相反。
     */
    public static void boxFrame(Box box, double halfThickness, double cornerHalf, QuadSink sink) {
        double x0 = box.minX, y0 = box.minY, z0 = box.minZ;
        double x1 = box.maxX, y1 = box.maxY, z1 = box.maxZ;
        // Bottom rectangle. / 底面矩形。
        edgePrism(x0, y0, z0, x1, y0, z0, halfThickness, sink);
        edgePrism(x1, y0, z0, x1, y0, z1, halfThickness, sink);
        edgePrism(x1, y0, z1, x0, y0, z1, halfThickness, sink);
        edgePrism(x0, y0, z1, x0, y0, z0, halfThickness, sink);
        // Top rectangle. / 顶面矩形。
        edgePrism(x0, y1, z0, x1, y1, z0, halfThickness, sink);
        edgePrism(x1, y1, z0, x1, y1, z1, halfThickness, sink);
        edgePrism(x1, y1, z1, x0, y1, z1, halfThickness, sink);
        edgePrism(x0, y1, z1, x0, y1, z0, halfThickness, sink);
        // Vertical edges. / 竖直边。
        edgePrism(x0, y0, z0, x0, y1, z0, halfThickness, sink);
        edgePrism(x1, y0, z0, x1, y1, z0, halfThickness, sink);
        edgePrism(x1, y0, z1, x1, y1, z1, halfThickness, sink);
        edgePrism(x0, y0, z1, x0, y1, z1, halfThickness, sink);
        // Corner cubes. / 八个角立方。
        cornerCube(x0, y0, z0, cornerHalf, sink);
        cornerCube(x1, y0, z0, cornerHalf, sink);
        cornerCube(x1, y0, z1, cornerHalf, sink);
        cornerCube(x0, y0, z1, cornerHalf, sink);
        cornerCube(x0, y1, z0, cornerHalf, sink);
        cornerCube(x1, y1, z0, cornerHalf, sink);
        cornerCube(x1, y1, z1, cornerHalf, sink);
        cornerCube(x0, y1, z1, cornerHalf, sink);
    }

    /** A single corner cube centred on {@code (x, y, z)}. / 以 (x,y,z) 为中心的单个角立方。 */
    public static void cornerCube(double x, double y, double z, double half, QuadSink sink) {
        axisPrism(x - half, y - half, z - half, x + half, y + half, z + half, sink);
    }

    /**
     * A thin rectangular prism centred on the segment from {@code (ax, ay, az)} to {@code (bx, by, bz)}, with a
     * square cross-section of half-size {@code half} perpendicular to the segment. Zero-length segments emit
     * nothing; the cross-section is picked from the dominant axis so it is exact for axis-aligned edges (the only
     * kind a box frame has) and well-behaved for anything else.
     * 以 (ax,ay,az) 到 (bx,by,bz) 线段为中心的细矩形棱柱，垂直于线段的正方形截面半边长为 {@code half}。零长线段不
     * 发出任何几何；截面按主导轴选取，因此轴对齐边（盒框唯一的情形）精确，其余方向也表现良好。
     */
    public static void edgePrism(double ax, double ay, double az, double bx, double by, double bz,
                                 double half, QuadSink sink) {
        double dx = bx - ax, dy = by - ay, dz = bz - az;
        double lengthSq = dx * dx + dy * dy + dz * dz;
        if (lengthSq < 1.0E-12) {
            return;
        }
        // Pick the axis least aligned with the segment for the first perpendicular direction; cross products do
        // the rest. / 取与线段对齐程度最低的轴作为第一个垂直方向，其余由叉积完成。
        double ux, uy, uz;
        double adx = Math.abs(dx), ady = Math.abs(dy), adz = Math.abs(dz);
        if (adx <= ady && adx <= adz) {
            ux = 0; uy = -dz; uz = dy;
        } else if (ady <= adz) {
            ux = dz; uy = 0; uz = -dx;
        } else {
            ux = -dy; uy = dx; uz = 0;
        }
        double ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux = ux / ul * half; uy = uy / ul * half; uz = uz / ul * half;
        double vx = (dy * uz - dz * uy), vy = (dz * ux - dx * uz), vz = (dx * uy - dy * ux);
        double vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
        vx = vx / vl * half; vy = vy / vl * half; vz = vz / vl * half;
        // The eight corners: a±u±v and b±u±v, as six side quads plus two end caps. / 八角与六面。
        double a0x = ax - ux - vx, a0y = ay - uy - vy, a0z = az - uz - vz;
        double a1x = ax + ux - vx, a1y = ay + uy - vy, a1z = az + uz - vz;
        double a2x = ax + ux + vx, a2y = ay + uy + vy, a2z = az + uz + vz;
        double a3x = ax - ux + vx, a3y = ay - uy + vy, a3z = az - uz + vz;
        double b0x = bx - ux - vx, b0y = by - uy - vy, b0z = bz - uz - vz;
        double b1x = bx + ux - vx, b1y = by + uy - vy, b1z = bz + uz - vz;
        double b2x = bx + ux + vx, b2y = by + uy + vy, b2z = bz + uz + vz;
        double b3x = bx - ux + vx, b3y = by - uy + vy, b3z = bz - uz + vz;
        // Side faces. / 四个侧面。
        sink.quad(a0x, a0y, a0z, a1x, a1y, a1z, b1x, b1y, b1z, b0x, b0y, b0z);
        sink.quad(a1x, a1y, a1z, a2x, a2y, a2z, b2x, b2y, b2z, b1x, b1y, b1z);
        sink.quad(a2x, a2y, a2z, a3x, a3y, a3z, b3x, b3y, b3z, b2x, b2y, b2z);
        sink.quad(a3x, a3y, a3z, a0x, a0y, a0z, b0x, b0y, b0z, b3x, b3y, b3z);
        // End caps. / 两端面。
        sink.quad(a0x, a0y, a0z, a3x, a3y, a3z, a2x, a2y, a2z, a1x, a1y, a1z);
        sink.quad(b0x, b0y, b0z, b1x, b1y, b1z, b2x, b2y, b2z, b3x, b3y, b3z);
    }

    /** An axis-aligned box as six solid quads, for corner cubes; faces point outward. / 轴对齐盒的六个实心四边形。 */
    public static void axisPrism(double x0, double y0, double z0, double x1, double y1, double z1, QuadSink sink) {
        sink.quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        sink.quad(x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        sink.quad(x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
        sink.quad(x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1);
        sink.quad(x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0);
        sink.quad(x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
    }

    /**
     * The facing arrow of a position point: a thin shaft lying on the ground pointing along {@code yaw}, with two
     * wing prisms forming the head. The arrow hovers slightly above the feet block so it never z-fights the floor
     * slabs of real rooms; its length and proportions are fixed, so the same point reads the same way at any
     * distance inside the label range.
     * 位置点的朝向箭头：一根贴地的细箭杆沿 {@code yaw} 指向，两根翼棱柱组成箭头。箭头悬在脚下方块上方少许，因此绝不
     * 与真实房间的地板 z-fighting；长度与比例固定，因此同一点在标签距离内任何距离读法一致。
     */
    public static void facingArrow(Vec3d pos, float yaw, double half, QuadSink sink) {
        double radians = Math.toRadians(yaw);
        // Minecraft yaw: 0 faces south (+z), positive rotates clockwise when seen from above. / 0 朝南，正值俯视顺时针。
        double fx = -Math.sin(radians), fz = Math.cos(radians);
        double y = pos.y + 0.1;
        double baseX = pos.x, baseZ = pos.z;
        double shaftEnd = 0.62, headLength = 0.26, wingSpread = 0.18;
        double sx = baseX + fx * shaftEnd, sz = baseZ + fz * shaftEnd;
        edgePrism(baseX, y, baseZ, sx, y, sz, half, sink);
        // Head: two wings from the tip backwards and outwards. / 箭头：自尖端向后外侧的两翼。
        double tipX = baseX + fx * (shaftEnd + headLength), tipZ = baseZ + fz * (shaftEnd + headLength);
        double px = -fz, pz = fx;
        edgePrism(tipX, y, tipZ, sx + px * wingSpread, y, sz + pz * wingSpread, half, sink);
        edgePrism(tipX, y, tipZ, sx - px * wingSpread, y, sz - pz * wingSpread, half, sink);
    }
}
