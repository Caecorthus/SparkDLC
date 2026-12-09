package dev.caecorthus.sparkdlc.client.mapedit;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import org.joml.Matrix4f;

/**
 * GUI-batched rounded surfaces. Geometry is local and cached independently of color and screen position;
 * GUI's own layer preserves blending, matrix transforms and scissor state without direct GL changes.
 * GUI 批处理圆角表面；局部几何缓存与颜色、屏幕位置独立，沿用 GUI 图层的混合、矩阵和剪裁，不直接改变 GL 状态。
 */
public final class MapEditSurface {
    private static final int CACHE_LIMIT = 128;
    private static final ThreadLocal<DrawContext> BATCH = new ThreadLocal<>();
    private record Key(int width, int height, int radius, double scale, boolean stroke) { }
    private static final Map<Key, MapEditSurfaceMesh.Mesh> MESHES = new LinkedHashMap<>(32, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Key, MapEditSurfaceMesh.Mesh> entry) {
            return size() > CACHE_LIMIT;
        }
    };

    private MapEditSurface() { }

    public static void fill(DrawContext context, int x, int y, int width, int height, int radius, int color) {
        draw(context, x, y, width, height, radius, color, false);
    }

    public static void stroke(DrawContext context, int x, int y, int width, int height, int radius, int color) {
        draw(context, x, y, width, height, radius, color, true);
    }

    /** Native managed GUI batching flushes automatically at scissor changes and at frame boundaries.
     * / 原生托管GUI批处理在剪裁变化与帧边界自动提交，不再逐控件强制提交。 */
    public static void batch(DrawContext context, Runnable paint) {
        if (BATCH.get() == context) { paint.run(); return; }
        DrawContext previous = BATCH.get();
        context.draw(() -> {
            BATCH.set(context);
            try { paint.run(); }
            finally {
                if (previous == null) BATCH.remove(); else BATCH.set(previous);
            }
        });
    }

    /** Keep immediate semantics for standalone callers while using native boundaries inside a batch.
     * / 独立调用保持即时语义，批处理内部沿用原生提交边界。 */
    static void finishPrimitive(DrawContext context) {
        if (BATCH.get() != context) context.draw();
    }

    private static void draw(DrawContext context, int x, int y, int width, int height, int radius, int color, boolean stroke) {
        if (width <= 0 || height <= 0 || (color >>> 24) == 0) return;
        double scale = MinecraftClient.getInstance().getWindow().getScaleFactor()
                * Math.abs(context.getMatrices().peek().getPositionMatrix().m00());
        int clampedRadius = Math.max(0, Math.min(radius, Math.min(width, height) / 2));
        Key key = new Key(width, height, clampedRadius, scale, stroke);
        MapEditSurfaceMesh.Mesh mesh = MESHES.computeIfAbsent(key, item -> item.stroke()
                ? MapEditSurfaceMesh.stroke(item.width(), item.height(), item.radius(), item.scale())
                : MapEditSurfaceMesh.fill(item.width(), item.height(), item.radius(), item.scale()));
        Matrix4f matrix = context.getMatrices().peek().getPositionMatrix();
        VertexConsumer consumer = context.getVertexConsumers().getBuffer(RenderLayer.getGui());
        for (MapEditSurfaceMesh.Quad quad : mesh.quads()) {
            vertex(consumer, matrix, quad.a(), x, y, color);
            vertex(consumer, matrix, quad.b(), x, y, color);
            vertex(consumer, matrix, quad.c(), x, y, color);
            vertex(consumer, matrix, quad.d(), x, y, color);
        }
        // Managed DrawContext flushes before changing its scissor; standalone calls remain immediate.
        // 托管DrawContext会在切换剪裁前提交；独立调用仍立即绘制。
        finishPrimitive(context);
    }

    private static void vertex(VertexConsumer consumer, Matrix4f matrix, MapEditSurfaceMesh.Vertex point, int x, int y, int color) {
        int alpha = Math.round((color >>> 24) * point.opacity());
        consumer.vertex(matrix, x + point.x(), y + point.y(), 0.0f).color((alpha << 24) | (color & 0xFFFFFF));
    }
}
