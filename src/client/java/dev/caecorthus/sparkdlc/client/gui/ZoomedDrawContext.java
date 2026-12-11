package dev.caecorthus.sparkdlc.client.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/**
 * A {@link DrawContext} that renders a panel matrix-scaled by 1/{@code zoom} towards one pivot corner, for the
 * GUI-scale-3 half-size rule of the inventory cards and the role reader. It shares the original context's vertex
 * consumers and copies its matrix stack once at construction, so {@link #draw(Runnable)} batches, z translations
 * and atlas draws all behave exactly as in the original.
 * <p>The catch is clipping: {@code enableScissor} never applies the matrix, so a library painter scissoring inside
 * the scaled frame would cut at the unscaled coordinates. This wrapper is the seam: every scissor coordinate the
 * inner painters push is converted back to the physical pixel box (scaled towards the same pivot, rounded outwards),
 * which keeps nested library clips correct without touching {@code ReaderPainter}, {@code GuidebookDecorator} or
 * the card painters. Mouse coordinates convert with {@link #mouseX}/{@link #mouseY}, the inverse transform.
 * <p>以面板一个角为轴、按 1/zoom 矩阵缩放绘制的 {@link DrawContext} 包装，用于背包卡片与角色阅读区在 GUI 缩放 3 下的
 * 半尺寸规则。它与原上下文共享顶点消费者，并在构造时复制一次矩阵栈，因此 {@link #draw(Runnable)} 批次、z 平移与
 * 图集绘制与原上下文完全一致。
 * <p>关键在于裁剪：{@code enableScissor} 不做矩阵变换，库内绘制器在缩放框架内裁剪时会按未缩放坐标切错位置。本包装即
 * 接缝：内部绘制器压入的每个裁剪坐标都换算回物理像素矩形（绕同一轴缩放、向外取整），无需改动 ReaderPainter、
 * GuidebookDecorator 或卡片绘制器即可保证嵌套裁剪正确。鼠标坐标经 {@link #mouseX}/{@link #mouseY}（逆变换）换算。
 * <p>Render thread only, one frame at a time. 仅限渲染线程，逐帧使用。
 */
public final class ZoomedDrawContext extends DrawContext {
    private final double zoom;
    private final double pivotX;
    private final double pivotY;

    public static double guiZoom() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) return 1.0;
        return dev.caecorthus.sparkdlc.guidebook.GuidebookInventoryLayout.readerZoom(client.getWindow().getScaleFactor());
    }

    /**
     * @param original the context being wrapped; its matrix is copied (z translations included) and then scaled
     *                 towards the pivot / 被包装的上下文；复制其矩阵（含 z 平移）后绕轴缩放
     * @param pivotX   the pivot in unscaled layout units; drawing at this x does not move / 缩放轴心（未缩放坐标）
     */
    public ZoomedDrawContext(DrawContext original, double zoom, double pivotX, double pivotY) {
        super(MinecraftClient.getInstance(), original.getVertexConsumers());
        this.zoom = Math.max(1, zoom);
        this.pivotX = pivotX;
        this.pivotY = pivotY;
        getMatrices().peek().getPositionMatrix().set(original.getMatrices().peek().getPositionMatrix());
        float scale = (float) (1.0 / this.zoom);
        getMatrices().translate((float) pivotX, (float) pivotY, 0.0F);
        getMatrices().scale(scale, scale, 1.0F);
        getMatrices().translate((float) -pivotX, (float) -pivotY, 0.0F);
    }

    /** Physical x of a layout-space coordinate (outwards rounding picks floor or ceil by side). 物理横坐标。 */
    private double physicalX(double x) {
        return pivotX + (x - pivotX) / zoom;
    }

    private double physicalY(double y) {
        return pivotY + (y - pivotY) / zoom;
    }

    /** The inverse transform for hit tests: layout-space coordinates of a screen point. 命中测试的逆变换。 */
    public double mouseX(double screenX) {
        return pivotX + (screenX - pivotX) * zoom;
    }

    public double mouseY(double screenY) {
        return pivotY + (screenY - pivotY) * zoom;
    }

    /** Layout-space left/right/top/bottom of the physical box a layout rect covers on screen. 物理覆盖矩形（向外取整）。 */
    public int physicalLeft(double x) {
        return (int) Math.floor(physicalX(x));
    }

    public int physicalTop(double y) {
        return (int) Math.floor(physicalY(y));
    }

    public int physicalRight(double x) {
        return (int) Math.ceil(physicalX(x));
    }

    public int physicalBottom(double y) {
        return (int) Math.ceil(physicalY(y));
    }

    @Override
    public void enableScissor(int x1, int y1, int x2, int y2) {
        // Coordinates arrive in the scaled layout space; the real clip is their physical image. 传入坐标位于缩放后的
        // 排版空间；真实裁剪是其物理映像。
        super.enableScissor(physicalLeft(x1), physicalTop(y1), physicalRight(x2), physicalBottom(y2));
    }
}
