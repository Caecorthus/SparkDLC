package dev.caecorthus.sparkdlc.client.item.m1903a4;

import dev.caecorthus.sparkdlc.client.scope.ScopeFrame;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;

/**
 * Draws a {@link M1903A4ReticleGeometry.Layout} (the M73B1's plain fine crosshair) with plain HUD fills in framebuffer
 * pixels: the matrix is scaled by {@code 1 / guiScale}, so the wire is whole device pixels at every GUI scale, as the
 * AXMC's reticle renderer does. Nothing is baked into a texture, and the magnification is never read: the wire has one
 * thickness at every zoom. Called on the HUD crosshair layer by the scope module, after the lens rim.
 * 用普通 HUD 填充以帧缓冲像素绘制 {@link M1903A4ReticleGeometry.Layout}（M73B1 的朴素细十字线）：矩阵按 {@code 1 / guiScale}
 * 缩放，因此细丝在任何 GUI 缩放下都是整数个设备像素，与 AXMC 的分划渲染器一致。不烘焙任何贴图，也从不读取倍率：任何倍率下
 * 细丝粗细相同。由开镜模块在 HUD 准星层、画完镜框之后调用。
 */
public final class M1903A4ReticleRenderer {
    private M1903A4ReticleRenderer() {
    }

    /**
     * @param guiScale the window's GUI scale factor (device px per scaled GUI px) / 窗口的 GUI 缩放（每个缩放后 GUI 像素
     *                 对应的设备像素）
     */
    public static void draw(DrawContext context, ScopeFrame frame, double guiScale) {
        if (frame == null || !(guiScale > 0.0) || !Double.isFinite(guiScale)) {
            return;
        }
        M1903A4ReticleGeometry.Layout layout = M1903A4ReticleGeometry.layout(frame.lensCenterX() * guiScale,
                frame.lensCenterY() * guiScale, frame.lensRadius() * guiScale, frame.scaledHeight() * guiScale);
        if (layout.wires().isEmpty()) {
            return;
        }
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        float pixel = (float) (1.0 / guiScale);
        matrices.scale(pixel, pixel, 1.0F);
        for (M1903A4ReticleGeometry.Rect rect : layout.halo()) {
            context.fill(rect.x0(), rect.y0(), rect.x1(), rect.y1(), M1903A4ReticleGeometry.HALO_COLOR);
        }
        for (M1903A4ReticleGeometry.Rect rect : layout.wires()) {
            context.fill(rect.x0(), rect.y0(), rect.x1(), rect.y1(), M1903A4ReticleGeometry.WIRE_COLOR);
        }
        matrices.pop();
    }
}
