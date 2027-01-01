package dev.caecorthus.sparkdlc.mapedit;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The pure display transform of the scenery loop, shared verbatim by the editor preview, the client
 * renderer and the tests: nothing here touches a world, a packet or a clock — the caller feeds the
 * travelled {@code distance} (the UI clock times the configured speed) and receives one rigid
 * placement per clip per period copy.
 * <p>
 * Layout: the clips tile a conveyor of length {@code period()} along the loop axis, each clip's X
 * width followed by the configured gap. The conveyor window centers on the scene center; the loop
 * axis runs along the Minecraft-yaw forward {@code D = (-sin yaw, 0, cos yaw)}, the lateral axis along
 * {@code R = (-cos yaw, 0, -sin yaw)} — the pairing that makes the horizontal mapping a proper rotation
 * (determinant +1), never a mirror. Vertically a block keeps its height above the source box floor
 * over the center height ({@code srcY - minY + centerY}); laterally the source box is centered on its
 * own middle. Motion is a pure phase shift: {@code offset + distance} forward, {@code offset - distance}
 * in reverse, wrapped per clip anchor into the centered window. Because the wrap tears a clip that
 * straddles the window edge, {@code repeats} additional period copies (clamped to 16 per side) tile
 * the conveyor seamlessly around the central one — renderers draw the copies in range and the loop
 * never shows a seam.
 * 外景循环的纯显示变换，编辑预览、客户端渲染器与测试逐字共用：这里的一切不触碰世界、数据包或时钟——
 * 调用方喂入已行进 {@code distance}（UI 时钟乘以配置速度），收到每片段每周期副本一个刚体放置。
 * 布局：片段沿循环轴铺成长度为 {@code period()} 的传送带，每个片段的 X 宽度后接配置间距。传送带窗口
 * 以场景中心为中心；循环轴沿 Minecraft yaw 前向 {@code D = (-sin yaw, 0, cos yaw)}，侧向轴沿
 * {@code R = (-cos yaw, 0, -sin yaw)}——使水平映射成为真旋转（行列式+1）而非镜像的配对。
 * 垂直方向方块保持其在源盒底面上的高度叠加中心高度
 * （{@code srcY - minY + centerY}）；侧向以源盒自身中点为中心。运动是纯相位移动：正向
 * {@code offset + distance}，反向 {@code offset - distance}，按片段锚点缠绕进居中窗口。由于缠绕会
 * 撕裂横跨窗口边缘的片段，{@code repeats} 个额外周期副本（每侧钳制 16）在中央副本周围无缝铺接——
 * 渲染器绘制范围内的副本，循环绝不露出接缝。
 */
public final class MapSceneryTransform {
    private MapSceneryTransform() {
    }

    /** Hard clamp of the period copies per side, mirroring the clip budget. / 每侧周期副本的硬钳制，与片段预算镜像。 */
    public static final int MAX_REPEATS = 16;

    /**
     * One rigid placement of one clip copy: {@code matrix} transforms original-world source coordinates
     * into display-world coordinates, {@code bounds} the axis-aligned bounds of the transformed source
     * box in display space. / 一个片段副本的一次刚体放置：{@code matrix} 把原始世界源坐标变换到显示世界
     * 坐标，{@code bounds} 是变换后源盒在显示空间的轴对齐边界。
     */
    public record Placement(String clipId, Matrix4f matrix, Box bounds) {
        /**
         * Express the camera-relative origin in clip axes. The placement is a yaw rotation R plus translation T,
         * so R (vertex + offset) = R (vertex + anchor) + T - camera. Yaw preserves both fog distance shapes.
         * 将相机相对平移转回片段坐标，绘制时只剩偏航旋转。球形和柱形雾距都与世界坐标一致。
         */
        public Vector3f chunkOffset(Vec3d camera, double anchorX, double anchorY, double anchorZ) {
            return new Vector3f((float) (matrix.m30() - camera.x), (float) (matrix.m31() - camera.y),
                    (float) (matrix.m32() - camera.z)).mulTransposeDirection(matrix)
                    .add((float) anchorX, (float) anchorY, (float) anchorZ);
        }
    }

    /**
     * Every placement of the scene at one travelled distance: per clip (skipping sourceless ones, which
     * occupy no period space anyway) and per period copy in {@code [-repeats, +repeats]}, clamped.
     * {@code distance} is the travelled distance in blocks — never a time or a tick; speed scaling is
     * the caller's clock business. An empty or zero-period scene yields no placements.
     * 场景在某一行进距离下的全部放置：逐片段（跳过无源盒者——它们本来就不占周期空间）逐周期副本，
     * 范围为钳制后的 {@code [-repeats, +repeats]}。{@code distance} 是以格为单位的行进距离——绝非时间
     * 或刻；速度换算是调用方时钟的事。空场景或零周期场景不产生放置。
     */
    public static List<Placement> positions(MapSceneryConfig.Scene scene, double distance, int repeats) {
        double period = scene.period();
        List<Placement> placements = new ArrayList<>();
        if (period <= 0.0 || scene.center() == null || scene.clips().isEmpty()) {
            return placements;
        }
        int copies = Math.max(0, Math.min(MAX_REPEATS, repeats));
        double phase = scene.reverse() ? scene.offset() - distance : scene.offset() + distance;
        double halfPeriod = period / 2.0;
        double yawRadians = Math.toRadians(scene.center().yaw());
        double sin = Math.sin(yawRadians);
        double cos = Math.cos(yawRadians);
        double cx = scene.center().x();
        double cy = scene.center().y();
        double cz = scene.center().z();

        double clipStart = 0.0;
        for (MapSceneryConfig.Clip clip : scene.clips()) {
            Box source = clip.source();
            double length = clip.length();
            double start = clipStart;
            clipStart += length + scene.gap();
            if (source == null || length <= 0.0) {
                continue;
            }
            double centerQ = start + length / 2.0;
            double wrappedCenter = wrap(centerQ + phase, period) - halfPeriod;
            for (int copy = -copies; copy <= copies; copy++) {
                double axialCenter = wrappedCenter + copy * period;
                Matrix4f matrix = buildMatrix(source, axialCenter, length, sin, cos, cx, cy, cz);
                placements.add(new Placement(clip.id(), matrix, transformBounds(source, matrix)));
            }
        }
        return placements;
    }

    /** Wraps a conveyor coordinate into {@code [0, period)}. / 把传送带坐标缠绕进 {@code [0, period)}。 */
    private static double wrap(double value, double period) {
        double wrapped = value % period;
        return wrapped < 0.0 ? wrapped + period : wrapped;
    }

    /**
     * The affine matrix of one copy: axial along the loop axis, lateral along the sideways axis, vertical
     * over the box floor. The rotation part is a pure rotation: with {@code D = (-sin, 0, cos)} and
     * {@code R = (-cos, 0, -sin)} the rows read {@code pos.x = cx - sin·u - cos·lat},
     * {@code pos.y = cy + dy}, {@code pos.z = cz + cos·u - sin·lat} — the sign pair whose determinant
     * stays +1 at every yaw, so culling-safe front faces never flip inside out. {@code u} is the axial
     * coordinate of the source point, {@code lat} its lateral offset from the box middle and {@code dy}
     * its height over the box floor. / 一个副本的仿射矩阵：轴向沿循环轴，侧向沿横轴，垂直在盒底之上。
     * 旋转部分是纯旋转：D=(-sin,0,cos)、R=(-cos,0,-sin) 时各行读作 pos.x = cx - sin·u - cos·lat、
     * pos.y = cy + dy、pos.z = cz + cos·u - sin·lat——任意 yaw 下行列式保持 +1 的符号对，使正面剔除
     * 永不内外翻转。
     */
    private static Matrix4f buildMatrix(Box source, double axialCenter, double length,
                                        double sin, double cos, double cx, double cy, double cz) {
        double anchorX = source.minX + length / 2.0 - axialCenter;
        double anchorZ = source.minZ + source.getLengthZ() / 2.0;
        float tx = (float) (cx + sin * anchorX + cos * anchorZ);
        float ty = (float) (cy - source.minY);
        float tz = (float) (cz - cos * anchorX + sin * anchorZ);
        Matrix4f matrix = new Matrix4f();
        matrix.m00((float) -sin);
        matrix.m10(0.0f);
        matrix.m20((float) -cos);
        matrix.m30(tx);
        matrix.m01(0.0f);
        matrix.m11(1.0f);
        matrix.m21(0.0f);
        matrix.m31(ty);
        matrix.m02((float) cos);
        matrix.m12(0.0f);
        matrix.m22((float) -sin);
        matrix.m32(tz);
        matrix.m03(0.0f);
        matrix.m13(0.0f);
        matrix.m23(0.0f);
        matrix.m33(1.0f);
        return matrix;
    }

    /** The axis-aligned bounds of the transformed source box: the yaw rotation is arbitrary, so the
     * tight box of the eight corners it is. / 变换后源盒的轴对齐边界：yaw 旋转角度任意，因此取八个角点
     * 的最紧盒。 */
    private static Box transformBounds(Box source, Matrix4f matrix) {
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        double maxZ = Double.NEGATIVE_INFINITY;
        for (int corner = 0; corner < 8; corner++) {
            double x = (corner & 1) == 0 ? source.minX : source.maxX;
            double y = (corner & 2) == 0 ? source.minY : source.maxY;
            double z = (corner & 4) == 0 ? source.minZ : source.maxZ;
            org.joml.Vector4f point = new org.joml.Vector4f((float) x, (float) y, (float) z, 1.0f);
            point.mul(matrix);
            minX = Math.min(minX, point.x);
            minY = Math.min(minY, point.y);
            minZ = Math.min(minZ, point.z);
            maxX = Math.max(maxX, point.x);
            maxY = Math.max(maxY, point.y);
            maxZ = Math.max(maxZ, point.z);
        }
        return new Box(minX, minY, minZ, maxX, maxY, maxZ);
    }

    /** The forward direction unit vector of one yaw, for callers drawing the motion arrow. / 一个 yaw 的前向单位向量，供调用方绘制运动箭头。 */
    public static double[] forward(float yaw) {
        double radians = Math.toRadians(yaw);
        return new double[]{-Math.sin(radians), 0.0, Math.cos(radians)};
    }
}
