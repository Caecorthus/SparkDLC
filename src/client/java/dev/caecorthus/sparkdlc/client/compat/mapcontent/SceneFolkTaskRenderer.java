/*
 * Port of StarRailExpress's io.wifi.starrailexpress.jiangnan.client.renderer.JiangnanInteractiveRenderers.FolkTask
 * with the box, quad and ring helpers of JiangnanMeshPrimitives and JiangnanMeshGeometry it draws with, licensed
 * GPL-3.0 by their authors; original: https://github.com/catmoon-train/StarRailExpress at commit
 * 3dba73fa6eeaa2692561c7646d783269d1ac6f70. Ported into the Fabric/Yarn workspace of SparkDLC; shapes, colours
 * and animation timings are unchanged.
 */

package dev.caecorthus.sparkdlc.client.compat.mapcontent;

import dev.caecorthus.sparkdlc.compat.mapcontent.SceneTaskBlocks;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;

/**
 * Draws the five Jiangnan folk fixtures from flat-coloured boxes, quads and rings, swaying idly and playing a short
 * motion for two seconds after each use. / 以纯色方块、四边形与圆环绘制江南五种民俗任务台，平时轻微摆动，每次使用后
 * 播放两秒的动作。
 */
public final class SceneFolkTaskRenderer implements BlockEntityRenderer<SceneTaskBlocks.FolkEntity> {
    private static final RenderLayer PAINT = RenderLayer.getEntityTranslucent(Identifier.ofVanilla("textures/misc/white.png"));

    public SceneFolkTaskRenderer(BlockEntityRendererFactory.Context context) {
    }

    @Override
    public void render(SceneTaskBlocks.FolkEntity entity, float tickDelta, MatrixStack matrices,
            VertexConsumerProvider buffers, int light, int overlay) {
        if (!(entity.getCachedState().getBlock() instanceof SceneTaskBlocks.Folk block)) {
            return;
        }
        matrices.push();
        matrices.translate(0.5, 0.0, 0.5);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F - entity.getCachedState().get(SceneTaskBlocks.Folk.FACING).asRotation()));
        matrices.translate(-0.5, 0.0, -0.5);
        VertexConsumer vc = buffers.getBuffer(PAINT);
        float time = entity.getWorld() != null ? (entity.getWorld().getTime() + tickDelta) * 0.08F : 0F;
        float act = entity.actionTicks() > 0 ? (entity.actionTicks() - tickDelta) / 40.0F : 0F;
        switch (block.kind) {
            case TEA_STOVE -> {
                // A red clay stove, a purple-clay teapot and a curl of steam. / 红泥小火炉、紫砂壶与袅袅茶烟。
                box(matrices, vc, 0.24F, 0.0F, 0.24F, 0.76F, 0.38F, 0.76F, 0.55F, 0.32F, 0.24F, 1.0F, light);
                box(matrices, vc, 0.36F, 0.38F, 0.36F, 0.64F, 0.56F, 0.64F, 0.36F, 0.20F, 0.16F, 1.0F, light);
                float steam = MathHelper.sin(time * 1.4F) * 0.06F + act * 0.25F;
                box(matrices, vc, 0.45F, 0.68F + steam, 0.45F, 0.55F, 0.84F + steam, 0.55F,
                        0.94F, 0.94F, 0.92F, 0.55F, LightmapTextureManager.MAX_LIGHT_COORDINATE);
            }
            case DYE_RACK -> {
                // A tall drying frame with blue-and-white cloth rippling in the wind. / 晒布高木架与随风起伏的青花长布。
                box(matrices, vc, 0.08F, 0.0F, 0.44F, 0.16F, 1.45F, 0.56F, 0.34F, 0.21F, 0.13F, 1.0F, light);
                box(matrices, vc, 0.84F, 0.0F, 0.44F, 0.92F, 1.45F, 0.56F, 0.34F, 0.21F, 0.13F, 1.0F, light);
                box(matrices, vc, 0.06F, 1.38F, 0.45F, 0.94F, 1.48F, 0.55F, 0.38F, 0.24F, 0.15F, 1.0F, light);
                for (int s = 0; s < 5; s++) {
                    float y0 = 1.38F - s * 0.24F;
                    float y1 = y0 - 0.24F;
                    float z0 = 0.50F + MathHelper.sin(time + s * 0.7F + act * 4.0F) * (0.04F * s);
                    float z1 = 0.50F + MathHelper.sin(time + (s + 1) * 0.7F + act * 4.0F) * (0.04F * (s + 1));
                    float blue = s % 2 == 0 ? 0.56F : 0.74F;
                    quad(matrices, vc, 0.18F, y0, z0, 0.82F, y0, z0, 0.82F, y1, z1, 0.18F, y1, z1,
                            0.24F, 0.42F, blue, 0.96F, light);
                }
            }
            case CALLIGRAPHY_DESK -> {
                // A rosewood desk, a scroll of Xuan paper and a moving brush. / 紫檀条案、宣纸长卷与挥毫毛笔。
                box(matrices, vc, 0.08F, 0.0F, 0.18F, 0.92F, 0.62F, 0.82F, 0.32F, 0.18F, 0.12F, 1.0F, light);
                quad(matrices, vc, 0.18F, 0.64F, 0.28F, 0.82F, 0.64F, 0.28F, 0.82F, 0.64F, 0.72F, 0.18F, 0.64F, 0.72F,
                        0.95F, 0.92F, 0.84F, 1.0F, light);
                float brushX = 0.50F + MathHelper.sin(act * 12.0F) * 0.18F;
                box(matrices, vc, brushX - 0.02F, 0.65F, 0.46F, brushX + 0.02F, 0.96F, 0.50F,
                        0.20F, 0.16F, 0.14F, 1.0F, light);
            }
            case WELL_WINCH -> {
                // A stone well rim, a winch frame and a bucket going up and down. / 青石井栏、辘轳摇架与升降木桶。
                // Centred under the winch; the original drew the rim around the block's corner. / 居中于辘轳之下；
                // 原作把井栏画在了方块角上。
                matrices.push();
                matrices.translate(0.5F, 0.0F, 0.5F);
                ring(matrices, vc, 0.26F, 0.28F, 0.46F, 0.50F, 0.53F, 0.52F, 1.0F, 10);
                matrices.pop();
                box(matrices, vc, 0.12F, 0.0F, 0.44F, 0.20F, 1.12F, 0.56F, 0.36F, 0.23F, 0.14F, 1.0F, light);
                box(matrices, vc, 0.80F, 0.0F, 0.44F, 0.88F, 1.12F, 0.56F, 0.36F, 0.23F, 0.14F, 1.0F, light);
                box(matrices, vc, 0.18F, 0.94F, 0.45F, 0.82F, 1.06F, 0.55F, 0.45F, 0.30F, 0.18F, 1.0F, light);
                float bucketY = 0.34F + MathHelper.sin(act * (float) Math.PI) * 0.42F;
                box(matrices, vc, 0.40F, bucketY, 0.40F, 0.60F, bucketY + 0.24F, 0.60F, 0.42F, 0.28F, 0.16F, 1.0F, light);
            }
            case OPERA_GONG -> {
                // A red stage frame with a hanging brass gong that shivers when struck. / 红漆戏台木架与敲击时震颤的黄铜大锣。
                box(matrices, vc, 0.10F, 0.0F, 0.44F, 0.18F, 1.32F, 0.56F, 0.62F, 0.14F, 0.12F, 1.0F, light);
                box(matrices, vc, 0.82F, 0.0F, 0.44F, 0.90F, 1.32F, 0.56F, 0.62F, 0.14F, 0.12F, 1.0F, light);
                box(matrices, vc, 0.06F, 1.24F, 0.42F, 0.94F, 1.36F, 0.58F, 0.66F, 0.16F, 0.14F, 1.0F, light);
                matrices.push();
                matrices.translate(0.5F, 0.78F, 0.5F);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90.0F + MathHelper.sin(act * 18.0F) * 12.0F));
                ring(matrices, vc, 0.0F, 0.01F, 0.32F, 0.86F, 0.68F, 0.24F, 1.0F, 14);
                matrices.pop();
            }
        }
        matrices.pop();
    }

    @Override
    public int getRenderDistance() {
        return 144;
    }

    /** An axis-aligned box, its sides shaded like the original. / 轴对齐方块，各面明暗与原作一致。 */
    private static void box(MatrixStack matrices, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1,
            float r, float g, float b, float a, int light) {
        quad(matrices, vc, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, b, a, light);
        quad(matrices, vc, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r * 0.78F, g * 0.78F, b * 0.78F, a, light);
        quad(matrices, vc, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r * 0.90F, g * 0.90F, b * 0.90F, a, light);
        quad(matrices, vc, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r * 0.92F, g * 0.92F, b * 0.92F, a, light);
        quad(matrices, vc, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r * 0.86F, g * 0.86F, b * 0.86F, a, light);
        quad(matrices, vc, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r * 0.88F, g * 0.88F, b * 0.88F, a, light);
    }

    private static void quad(MatrixStack matrices, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1,
            float x2, float y2, float z2, float x3, float y3, float z3, float r, float g, float b, float a, int light) {
        float ux = x1 - x0, uy = y1 - y0, uz = z1 - z0;
        float vx = x2 - x0, vy = y2 - y0, vz = z2 - z0;
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        float length = MathHelper.sqrt(nx * nx + ny * ny + nz * nz);
        if (length > 1e-5F) {
            nx /= length;
            ny /= length;
            nz /= length;
        } else {
            nx = 0F;
            ny = 1F;
            nz = 0F;
        }
        MatrixStack.Entry entry = matrices.peek();
        Matrix4f matrix = entry.getPositionMatrix();
        vertex(vc, entry, matrix, x0, y0, z0, nx, ny, nz, r, g, b, a, light);
        vertex(vc, entry, matrix, x1, y1, z1, nx, ny, nz, r, g, b, a, light);
        vertex(vc, entry, matrix, x2, y2, z2, nx, ny, nz, r, g, b, a, light);
        vertex(vc, entry, matrix, x3, y3, z3, nx, ny, nz, r, g, b, a, light);
    }

    /** A flat ring, always fully lit. / 始终全亮的扁平圆环。 */
    private static void ring(MatrixStack matrices, VertexConsumer vc, float y, float inner, float outer,
            float r, float g, float b, float a, int segments) {
        MatrixStack.Entry entry = matrices.peek();
        Matrix4f matrix = entry.getPositionMatrix();
        int light = LightmapTextureManager.MAX_LIGHT_COORDINATE;
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2.0 * i / segments;
            double a1 = Math.PI * 2.0 * (i + 1) / segments;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            vertex(vc, entry, matrix, c0 * inner, y, s0 * inner, 0F, 1F, 0F, r, g, b, a, light);
            vertex(vc, entry, matrix, c0 * outer, y, s0 * outer, 0F, 1F, 0F, r, g, b, a, light);
            vertex(vc, entry, matrix, c1 * outer, y, s1 * outer, 0F, 1F, 0F, r, g, b, a, light);
            vertex(vc, entry, matrix, c1 * inner, y, s1 * inner, 0F, 1F, 0F, r, g, b, a, light);
        }
    }

    private static void vertex(VertexConsumer vc, MatrixStack.Entry entry, Matrix4f matrix, float x, float y, float z,
            float nx, float ny, float nz, float r, float g, float b, float a, int light) {
        vc.vertex(matrix, x, y, z)
                .color(MathHelper.clamp(r, 0F, 1F), MathHelper.clamp(g, 0F, 1F), MathHelper.clamp(b, 0F, 1F), MathHelper.clamp(a, 0F, 1F))
                .texture(0.5F, 0.5F)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(light)
                .normal(entry, nx, ny, nz);
    }
}
