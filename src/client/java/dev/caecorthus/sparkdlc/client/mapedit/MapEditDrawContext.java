package dev.caecorthus.sparkdlc.client.mapedit;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/**
 * The inventory reader's inverse-canvas convention, local to the map-reset core so it does not
 * depend on guidebook feature types. GUI3 uses a 1.5x canvas and 2/3 drawing scale: the physical
 * density stays GUI2 without changing the player's global GUI option. Clips are converted too.
 * 背包阅读区同款逆向画布约定；在地图重置核心内实现，避免依赖指南功能类型。
 * GUI3 使用1.5倍画布和2/3绘制缩放，物理密度保持GUI2，玩家全局GUI设置不变，裁剪同步换算。
 */
public final class MapEditDrawContext extends DrawContext {
    private final double zoom;

    public static double zoomForScale(double guiScale) {
        return Math.abs(guiScale - 3.0) < 0.01 ? 1.5 : 1.0;
    }

    public static double guiZoom() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client == null || client.getWindow() == null ? 1.0 : zoomForScale(client.getWindow().getScaleFactor());
    }

    public MapEditDrawContext(DrawContext original, double zoom) {
        super(MinecraftClient.getInstance(), original.getVertexConsumers());
        this.zoom = Math.max(1, zoom);
        getMatrices().peek().getPositionMatrix().set(original.getMatrices().peek().getPositionMatrix());
        float scale = (float) (1.0 / this.zoom);
        getMatrices().scale(scale, scale, 1.0f);
    }

    @Override
    public void enableScissor(int x1, int y1, int x2, int y2) {
        super.enableScissor((int) Math.floor(x1 / zoom), (int) Math.floor(y1 / zoom),
                (int) Math.ceil(x2 / zoom), (int) Math.ceil(y2 / zoom));
    }
}
