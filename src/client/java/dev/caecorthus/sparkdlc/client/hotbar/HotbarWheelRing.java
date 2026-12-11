package dev.caecorthus.sparkdlc.client.hotbar;

import dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette;
import java.util.List;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.item.ItemStack;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import org.joml.Matrix4f;

/**
 * Shapes and colours shared by the wheel in play ({@link HotbarWheelHud}) and its editor ({@link HotbarWheelEditScreen}),
 * so both look the same: the mahogany-and-brass colours of the in-round inventory, ring segments as plain quads in
 * {@code RenderLayer.getGui()} wound like {@link DrawContext#fill} (back-face culling keeps them), the item drawn as on
 * the hotbar and a name wrapped in the hub.
 * 游戏中的轮盘（HotbarWheelHud）与其编辑界面（HotbarWheelEditScreen）共用的形状与颜色，使两者外观一致：局内背包的桃花心木与
 * 黄铜配色；圆环段是写入 RenderLayer.getGui() 的普通四边形，绕序与 DrawContext.fill 相同（背面剔除不会丢掉它们）；物品绘制方式
 * 与快捷栏一致；名字在中心折行显示。
 */
final class HotbarWheelRing {
    /** Pixels kept between a segment and its neighbours. 相邻两格之间留出的像素。 */
    static final float GAP = 1.5f;
    /** Straight pieces per full turn of an arc, so a long arc is as round as a short one. 每整圈圆弧的直线段数。 */
    static final int STEPS_PER_TURN = 90;
    static final int HUB_STEPS = 36;
    static final float FULL_TURN = (float) (Math.PI * 2.0);

    static final int FILL = withAlpha(ExpressPalette.BODY, 0xB4);
    static final int FILL_IN_HAND = withAlpha(ExpressPalette.SELECT, 0xDC);
    static final int FILL_HOVER = withAlpha(ExpressPalette.BRASS_LO, 0xD8);
    /** An empty position of the editor, darker than a bound one. 编辑界面中的空位置，比有绑定的更暗。 */
    static final int FILL_EMPTY = withAlpha(ExpressPalette.WELL, 0xA0);
    static final int RIM = withAlpha(ExpressPalette.RIM_HI, 0xC8);
    static final int RIM_IN_HAND = ExpressPalette.BRASS;
    static final int RIM_HOVER = ExpressPalette.POLISHED;
    static final int HUB = ExpressPalette.WELL;
    static final int HUB_RING = ExpressPalette.BRASS_LO;
    static final int POINTER = ExpressPalette.POLISHED;
    static final int KEY_TEXT = ExpressPalette.MUTED;
    static final int KEY_TEXT_HOVER = ExpressPalette.TEXT_HI;
    static final int NAME_TEXT = ExpressPalette.TEXT_HI;
    static final int EMPTY_TEXT = ExpressPalette.FAINT;

    private HotbarWheelRing() {
    }

    /** The hub's radius for an outer radius. 给定外半径时中心区域的半径。 */
    static int innerRadius(int outer) {
        return Math.round(outer * 0.42f);
    }

    /**
     * Where items sit, between the hub and the rim; on a small wheel pulled inwards so an item's count never runs
     * into the key label outside it.
     * 物品所在的半径，介于中心与外沿之间；轮盘较小时向内收，使物品的数量不会压到外侧的数字键标签。
     */
    static float itemRadius(int inner, int outer) {
        return Math.min((inner + outer) / 2.0f - 2.0f, keyRadius(outer) - 14.0f);
    }

    /** Where key labels sit, just inside the rim. 数字键标签所在的半径，紧贴外沿内侧。 */
    static float keyRadius(int outer) {
        return outer - 8.0f;
    }

    /**
     * Segment {@code index} of {@code count}: its fill and its rim, {@code rimWidth} pixels thick, centred on
     * {@code index * 360 / count} degrees clockwise from twelve o'clock. A lone segment is a closed ring, no gap.
     * count 格中的第 index 格：填充与 rimWidth 像素宽的外沿，以自 12 点起顺时针 index * 360 / count 度为中心。只有一格时
     * 是闭合的圆环，没有缝隙。
     */
    static void segment(VertexConsumer buffer, Matrix4f matrix, float cx, float cy, int inner, int outer, int index,
                        int count, int fill, int rim, float rimWidth) {
        float step = FULL_TURN / count;
        float from = index * step - step / 2.0f;
        float to = from + step;
        float gap = count > 1 ? GAP : 0.0f;
        int steps = Math.max(4, Math.round(STEPS_PER_TURN / (float) count));
        ring(buffer, matrix, cx, cy, inner, outer - rimWidth, from, to, gap, steps, fill);
        ring(buffer, matrix, cx, cy, outer - rimWidth, outer, from, to, gap, steps, rim);
    }

    /** The opaque hub with its brass ring. 不透明的中心与其黄铜圈。 */
    static void hub(VertexConsumer buffer, Matrix4f matrix, float cx, float cy, int inner) {
        ring(buffer, matrix, cx, cy, 0.0f, inner - 3.0f, 0.0f, FULL_TURN, 0.0f, HUB_STEPS, HUB);
        ring(buffer, matrix, cx, cy, inner - 4.0f, inner - 3.0f, 0.0f, FULL_TURN, 0.0f, HUB_STEPS, HUB_RING);
    }

    /**
     * A ring segment from {@code from} to {@code to} (clockwise radians from twelve o'clock) between two radii, with
     * {@code gap} pixels cut from each straight edge so neighbours stay apart by the same width at every radius.
     * 两个半径之间、从 from 到 to（自 12 点起顺时针弧度）的一段圆环；两条直边各削去 gap 像素，使相邻两段在任意半径处间距相同。
     */
    static void ring(VertexConsumer buffer, Matrix4f matrix, float cx, float cy, float rIn, float rOut,
                     float from, float to, float gap, int steps, int color) {
        if (rOut <= rIn) {
            return;
        }
        float inFrom = from + (rIn > 0.0f ? gap / rIn : 0.0f);
        float inTo = to - (rIn > 0.0f ? gap / rIn : 0.0f);
        float outFrom = from + gap / rOut;
        float outTo = to - gap / rOut;
        if (outTo <= outFrom) {
            return;
        }
        if (inTo < inFrom) {
            inFrom = inTo = (from + to) / 2.0f;
        }
        for (int i = 0; i < steps; i++) {
            float t0 = (float) i / steps;
            float t1 = (float) (i + 1) / steps;
            float a0 = lerp(inFrom, inTo, t0);
            float a1 = lerp(inFrom, inTo, t1);
            float b0 = lerp(outFrom, outTo, t0);
            float b1 = lerp(outFrom, outTo, t1);
            // Inner edge forward, then outer edge back: the same (negative) winding as fill's corners in screen axes.
            // 先沿内沿前进，再沿外沿返回：在屏幕坐标下与 fill 的角点绕序相同（面积为负）。
            vertex(buffer, matrix, cx, cy, rIn, a0, color);
            vertex(buffer, matrix, cx, cy, rIn, a1, color);
            vertex(buffer, matrix, cx, cy, rOut, b1, color);
            vertex(buffer, matrix, cx, cy, rOut, b0, color);
        }
    }

    /** The item centred on a point, with count, durability and cooldown as on the hotbar. 以某点为中心绘制物品。 */
    static void drawItem(DrawContext context, TextRenderer font, ItemStack stack, float x, float y, float scale) {
        context.getMatrices().push();
        context.getMatrices().translate(x, y, 0.0f);
        context.getMatrices().scale(scale, scale, 1.0f);
        context.drawItem(stack, -8, -8);
        context.drawItemInSlot(font, stack, -8, -8);
        context.getMatrices().pop();
    }

    /** Text centred on a point, wrapped to at most two lines of {@code width}. 以某点为中心、最多两行的文字。 */
    static void drawCentredLines(DrawContext context, TextRenderer font, Text text, float cx, float cy, int width,
                                 int color) {
        List<OrderedText> lines = font.wrapLines(text, width);
        int shown = Math.min(2, lines.size());
        int top = Math.round(cy - shown * font.fontHeight / 2.0f) + 1;
        for (int i = 0; i < shown; i++) {
            OrderedText line = lines.get(i);
            int x = Math.round(cx - font.getWidth(line) / 2.0f);
            context.drawTextWithShadow(font, line, x, top + i * font.fontHeight, color);
        }
    }

    /** The item's name in its rarity colour. 物品名，按稀有度着色。 */
    static Text itemName(ItemStack stack) {
        return Text.empty().append(stack.getName()).formatted(stack.getRarity().getFormatting());
    }

    private static void vertex(VertexConsumer buffer, Matrix4f matrix, float cx, float cy, float radius, float angle,
                               int color) {
        float x = cx + radius * (float) Math.sin(angle);
        float y = cy - radius * (float) Math.cos(angle);
        buffer.vertex(matrix, x, y, 0.0f).color(color);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    static int withAlpha(int argb, int alpha) {
        return (alpha << 24) | (argb & 0x00FFFFFF);
    }
}
