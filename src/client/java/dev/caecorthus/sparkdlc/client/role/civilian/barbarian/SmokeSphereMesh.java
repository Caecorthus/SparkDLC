/*
 * Derived from StarRailExpress SphereRenderHelper at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.barbarian;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;

/**
 * Sphere mesh for the Barbarian's smoke ball: a UV sphere (latitude × longitude quads) written into a
 * {@link VertexConsumer} in the entity vertex format, around the matrix stack's origin. Every vertex samples the middle
 * of the texture, so a plain white texture gives a flat colour; the normal is the vertex direction.
 * 野人烟雾球的球体网格：以 UV 球（纬度 × 经度四边形）按实体顶点格式写入 {@link VertexConsumer}，以矩阵栈原点为球心。每个顶点都
 * 采样贴图中心，因此纯白贴图得到纯色；法线即顶点方向。
 */
final class SmokeSphereMesh {
    private SmokeSphereMesh() {
    }

    /**
     * @param latSegments latitude bands (≥ 4) / 纬度分段（≥4）
     * @param lonSegments longitude slices (≥ 8) / 经度分段（≥8）
     */
    static void render(MatrixStack matrices, VertexConsumer consumer, float radius, int latSegments, int lonSegments,
                       int red, int green, int blue, int alpha, int light) {
        MatrixStack.Entry entry = matrices.peek();
        Matrix4f matrix = entry.getPositionMatrix();
        for (int lat = 0; lat < latSegments; lat++) {
            double theta0 = Math.PI * lat / latSegments;
            double theta1 = Math.PI * (lat + 1) / latSegments;
            for (int lon = 0; lon < lonSegments; lon++) {
                double phi0 = 2.0 * Math.PI * lon / lonSegments;
                double phi1 = 2.0 * Math.PI * (lon + 1) / lonSegments;
                // One quad per cell (the entity layers draw QUADS). / 每格一个四边形（实体渲染层为 QUADS 模式）。
                vertex(consumer, matrix, entry, radius, theta0, phi0, red, green, blue, alpha, light);
                vertex(consumer, matrix, entry, radius, theta1, phi0, red, green, blue, alpha, light);
                vertex(consumer, matrix, entry, radius, theta1, phi1, red, green, blue, alpha, light);
                vertex(consumer, matrix, entry, radius, theta0, phi1, red, green, blue, alpha, light);
            }
        }
    }

    private static void vertex(VertexConsumer consumer, Matrix4f matrix, MatrixStack.Entry entry, float radius,
                               double theta, double phi, int red, int green, int blue, int alpha, int light) {
        float nx = (float) (Math.sin(theta) * Math.cos(phi));
        float ny = (float) Math.cos(theta);
        float nz = (float) (Math.sin(theta) * Math.sin(phi));
        consumer.vertex(matrix, nx * radius, ny * radius, nz * radius)
                .color(red, green, blue, alpha)
                .texture(0.5F, 0.5F)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(light)
                .normal(entry, nx, ny, nz);
    }
}
