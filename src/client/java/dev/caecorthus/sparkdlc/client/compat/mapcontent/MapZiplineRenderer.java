/*
 * Behavioral port of StarRailExpress's io.wifi.starrailexpress.client.render.block_entity.ZiplineBlockEntityRenderer,
 * licensed GPL-3.0 by its authors; original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The ropes are pure line geometry — no
 * texture, no mesh: the sagging quadratic bezier of the anchor block sampled into LINES strips,
 * each pair of samples carrying its own direction as the line normal so the wire keeps its width
 * from every angle.
 */

package dev.caecorthus.sparkdlc.client.compat.mapcontent;

import dev.caecorthus.sparkdlc.compat.mapcontent.MapZiplineBlock;
import dev.caecorthus.sparkdlc.compat.mapcontent.MapZiplineBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.Set;

/**
 * The dynamic rope renderer of the zipline anchors. Every linked pair draws once — the
 * lower-valued endpoint's entity renders it — as a segmented quadratic bezier sagging 0.18 per
 * block of span, in the original's rope color. Rendering is distance-capped to the manual-link
 * ceiling and skips when the player somehow cannot see either end.
 * <p>
 * 滑索锚点的动态绳索渲染器。每条已连索道只画一次——由键值较小一端的实体负责——按每格跨度下垂 0.18
 * 的二次贝塞尔分段绘制，用原作的绳索色。渲染距离以手动连线上限封项。
 */
public final class MapZiplineRenderer implements BlockEntityRenderer<MapZiplineBlockEntity> {
    /** Aligned with the manual-link ceiling: midway along a long wire both ends can be far. / 与手动连线上限对齐：站在长索中段时两端柱子都可能离得很远。 */
    private static final double MAX_RENDER_DISTANCE_SQ = MapZiplineBlock.MAX_LINK_DISTANCE
            * (double) MapZiplineBlock.MAX_LINK_DISTANCE;

    private static boolean registered;

    public MapZiplineRenderer(BlockEntityRendererFactory.Context context) {
    }

    /**
     * Binds the renderer once, only while this module's own implementation owns the zipline id —
     * with the original mod installed its own renderer rules. Frozen wiring: the map-content
     * client module calls this beside its other renderer bindings.
     * 一次性绑定渲染器，且仅当本模块自己的实现属主该滑索 ID——装有原模组时由它的渲染器说了算。冻结接线：
     * 地图内容客户端模块在其他渲染器绑定旁调用本方法。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        if (MapZiplineBlock.ownsImplementation() && MapZiplineBlock.entityType() != null) {
            net.minecraft.client.render.block.entity.BlockEntityRendererFactories.register(
                    MapZiplineBlock.entityType(), MapZiplineRenderer::new);
        }
    }

    @Override
    public void render(MapZiplineBlockEntity entity, float tickDelta, MatrixStack matrices,
            VertexConsumerProvider consumers, int light, int overlay) {
        Set<BlockPos> connections = entity.getConnectedPositions();
        if (connections.isEmpty()) {
            return;
        }

        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            return;
        }

        BlockPos fromPos = entity.getPos();
        double distanceSq = player.squaredDistanceTo(
                fromPos.getX() + 0.5, fromPos.getY() + 0.5, fromPos.getZ() + 0.5);
        if (distanceSq > MAX_RENDER_DISTANCE_SQ) {
            return;
        }

        VertexConsumer consumer = consumers.getBuffer(RenderLayer.getLines());

        for (BlockPos toPos : connections) {
            // Each wire draws once: only the endpoint with the smaller packed position renders it.
            // 每条索道只画一次：由压缩坐标较小的一端负责绘制。
            if (fromPos.asLong() > toPos.asLong()) {
                continue;
            }
            double distance = Vec3d.ofCenter(fromPos).distanceTo(Vec3d.ofCenter(toPos));
            if (distance > MapZiplineBlock.MAX_LINK_DISTANCE) {
                continue;
            }
            int segments = Math.max(8, (int) (distance * 3));
            renderRope(matrices, consumer, fromPos, toPos, segments);
        }
    }

    private void renderRope(MatrixStack matrices, VertexConsumer consumer, BlockPos fromPos, BlockPos toPos,
            int segments) {
        MatrixStack.Entry entry = matrices.peek();
        Matrix4f pose = entry.getPositionMatrix();

        Vec3d prevPoint = null;
        for (int i = 0; i <= segments; i++) {
            float t = (float) i / segments;
            Vec3d currentPoint = MapZiplineBlock.ropePoint(fromPos, toPos, t);

            if (prevPoint != null) {
                float dx = (float) (prevPoint.x - fromPos.getX());
                float dy = (float) (prevPoint.y - fromPos.getY());
                float dz = (float) (prevPoint.z - fromPos.getZ());
                float dx2 = (float) (currentPoint.x - fromPos.getX());
                float dy2 = (float) (currentPoint.y - fromPos.getY());
                float dz2 = (float) (currentPoint.z - fromPos.getZ());

                // The line normal is the segment's own direction: the shader expands the width
                // along it in screen space, and a fixed up-vector would collapse to zero width
                // when the rope is sighted end-on. 线法线是线段自身的方向：着色器在屏幕空间沿它展开线宽，
                // 写死的上向量会在正对绳索端点时退化到零宽。
                float nx = dx2 - dx;
                float ny = dy2 - dy;
                float nz = dz2 - dz;
                float len = MathHelper.sqrt(nx * nx + ny * ny + nz * nz);
                if (len < 1.0e-5f) {
                    prevPoint = currentPoint;
                    continue;
                }
                nx /= len;
                ny /= len;
                nz /= len;

                // The original's rope color, exactly as archived. / 原作的绳索色，与归档完全一致。
                consumer.vertex(pose, dx, dy, dz).color(176, 137, 81, 255).normal(entry, nx, ny, nz);
                consumer.vertex(pose, dx2, dy2, dz2).color(176, 137, 81, 255).normal(entry, nx, ny, nz);
            }
            prevPoint = currentPoint;
        }
    }

    @Override
    public boolean rendersOutsideBoundingBox(MapZiplineBlockEntity blockEntity) {
        return true;
    }
}
