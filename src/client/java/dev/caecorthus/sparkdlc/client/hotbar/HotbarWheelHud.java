package dev.caecorthus.sparkdlc.client.hotbar;

import dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Draws the open hotbar wheel around the crosshair in the mahogany-and-brass colours of the in-round inventory: one
 * ring segment per hotbar slot with its item (count, durability and cooldown as on the hotbar) and its hotbar key, the
 * slot in hand in a darker red with a brass rim, the highlighted one in brass, and the name of the highlighted item
 * (or of the one in hand) in the hub. Geometry is plain quads in {@link RenderLayer#getGui()}, wound like
 * {@link DrawContext#fill}, so back-face culling keeps it.
 * 以局内背包的桃花心木与黄铜配色在准星周围绘制打开的快捷栏轮盘：每个快捷栏槽位一段圆环，带物品（数量、耐久、冷却与快捷栏
 * 一致）和对应的数字键；手中的槽位为深红底配黄铜边，高亮的槽位为黄铜色，中心显示高亮物品（没有高亮时为手中物品）的名字。
 * 几何体是写入 RenderLayer.getGui() 的普通四边形，绕序与 DrawContext.fill 相同，背面剔除不会丢掉它们。
 */
final class HotbarWheelHud {
    private static final String EMPTY_KEY = "hud.sparkdlc.hotbar_wheel.empty";
    private static final int MAX_OUTER = 84;
    private static final int MIN_OUTER = 44;
    /** Hotbar (22) plus Wathe's stamina row above it, with a gap. 快捷栏（22）加上其上方的 Wathe 体力条，再留空隙。 */
    private static final int BOTTOM_CLEAR = 42;
    /** Pixels kept between a segment and its neighbours. 相邻两格之间留出的像素。 */
    private static final float GAP = 1.5f;
    private static final int ARC_STEPS = 10;
    private static final int HUB_STEPS = 36;
    /** Depth the wheel is drawn at, in front of every HUD layer. 轮盘绘制所在的深度，位于所有 HUD 层之前。 */
    private static final float FRONT_Z = 1000.0f;

    private static final int FILL = withAlpha(ExpressPalette.BODY, 0xB4);
    private static final int FILL_IN_HAND = withAlpha(ExpressPalette.SELECT, 0xDC);
    private static final int FILL_HOVER = withAlpha(ExpressPalette.BRASS_LO, 0xD8);
    private static final int RIM = withAlpha(ExpressPalette.RIM_HI, 0xC8);
    private static final int RIM_IN_HAND = ExpressPalette.BRASS;
    private static final int RIM_HOVER = ExpressPalette.POLISHED;
    private static final int HUB = ExpressPalette.WELL;
    private static final int HUB_RING = ExpressPalette.BRASS_LO;
    private static final int POINTER = ExpressPalette.POLISHED;
    private static final int KEY_TEXT = ExpressPalette.MUTED;
    private static final int KEY_TEXT_HOVER = ExpressPalette.TEXT_HI;
    private static final int NAME_TEXT = ExpressPalette.TEXT_HI;
    private static final int EMPTY_TEXT = ExpressPalette.FAINT;

    private HotbarWheelHud() {
    }

    static void render(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (!HotbarWheel.takesInput(client) || player == null || HotbarWheel.slotCount(client) <= 0) {
            return;
        }
        // Lifted in front of the whole HUD: this callback runs after the layered HUD has dropped its depth offsets,
        // so the crosshair (layer 2, z 200) would otherwise show through the hub.
        // 抬到整个 HUD 前方：本回调在分层 HUD 撤掉其深度偏移之后运行，否则准星（第 2 层，z 200）会透过中心显示出来。
        context.getMatrices().push();
        context.getMatrices().translate(0.0f, 0.0f, FRONT_Z);
        draw(context, client, player);
        context.getMatrices().pop();
    }

    private static void draw(DrawContext context, MinecraftClient client, ClientPlayerEntity player) {
        HotbarWheelSession session = HotbarWheel.session();
        int count = HotbarWheel.slotCount(client);
        PlayerInventory inventory = player.getInventory();
        int inHand = inventory.selectedSlot;
        int hovered = session.hovered();
        float cx = context.getScaledWindowWidth() / 2.0f;
        float cy = context.getScaledWindowHeight() / 2.0f;
        int outer = outerRadius(context.getScaledWindowWidth(), context.getScaledWindowHeight());
        int inner = Math.round(outer * 0.42f);
        float itemRadius = (inner + outer) / 2.0f - 2.0f;
        float keyRadius = outer - 8.0f;
        float step = (float) (Math.PI * 2.0 / count);

        // Segments, their rims and the hub, in one buffer. 各格、外沿与中心，写入同一个缓冲。
        Matrix4f matrix = context.getMatrices().peek().getPositionMatrix();
        VertexConsumer buffer = context.getVertexConsumers().getBuffer(RenderLayer.getGui());
        for (int slot = 0; slot < count; slot++) {
            float from = slot * step - step / 2.0f;
            float to = from + step;
            boolean isHovered = slot == hovered;
            boolean isInHand = slot == inHand;
            int fill = isHovered ? FILL_HOVER : isInHand ? FILL_IN_HAND : FILL;
            int rim = isHovered ? RIM_HOVER : isInHand ? RIM_IN_HAND : RIM;
            float rimWidth = isHovered || isInHand ? 2.0f : 1.0f;
            ring(buffer, matrix, cx, cy, inner, outer - rimWidth, from, to, GAP, ARC_STEPS, fill);
            ring(buffer, matrix, cx, cy, outer - rimWidth, outer, from, to, GAP, ARC_STEPS, rim);
        }
        ring(buffer, matrix, cx, cy, 0.0f, inner - 3.0f, 0.0f, (float) (Math.PI * 2.0), 0.0f, HUB_STEPS, HUB);
        ring(buffer, matrix, cx, cy, inner - 4.0f, inner - 3.0f, 0.0f, (float) (Math.PI * 2.0), 0.0f, HUB_STEPS,
                HUB_RING);
        if (session.aiming()) {
            // A short brass tick on the hub's rim shows where the mouse points. 中心边沿的一小段黄铜刻度指示鼠标方向。
            float angle = (float) session.pointerAngle();
            float half = 2.5f / Math.max(1.0f, inner - 5.0f);
            ring(buffer, matrix, cx, cy, inner - 7.0f, inner - 3.0f, angle - half, angle + half, 0.0f, 2, POINTER);
        }
        context.draw();

        TextRenderer font = client.textRenderer;
        for (int slot = 0; slot < count; slot++) {
            float angle = slot * step;
            float sin = (float) Math.sin(angle);
            float cos = (float) Math.cos(angle);
            ItemStack stack = inventory.getStack(slot);
            if (!stack.isEmpty()) {
                drawItem(context, font, stack, cx + itemRadius * sin, cy - itemRadius * cos,
                        slot == hovered ? 1.25f : 1.0f);
            }
            KeyBinding hotbarKey = client.options.hotbarKeys[slot];
            if (!hotbarKey.isUnbound()) {
                String label = font.trimToWidth(hotbarKey.getBoundKeyLocalizedText().getString(), 14);
                int x = Math.round(cx + keyRadius * sin - font.getWidth(label) / 2.0f);
                int y = Math.round(cy - keyRadius * cos - 4.0f);
                context.drawTextWithShadow(font, label, x, y, slot == hovered ? KEY_TEXT_HOVER : KEY_TEXT);
            }
        }
        drawName(context, font, inventory.getStack(hovered >= 0 ? hovered : inHand), cx, cy, inner);
    }

    /**
     * Outer radius for a scaled window: as large as fits, never above {@code MAX_OUTER}, and clear of the hotbar and
     * the stamina row under it (the bottom {@code BOTTOM_CLEAR} scaled pixels).
     * 缩放后窗口下的外半径：尽量大但不超过 MAX_OUTER，并避开下方的快捷栏与体力条（底部 BOTTOM_CLEAR 个缩放像素）。
     */
    static int outerRadius(int width, int height) {
        int fit = Math.min(width / 2 - 16, height / 2 - BOTTOM_CLEAR);
        return Math.max(MIN_OUTER, Math.min(MAX_OUTER, fit));
    }

    private static void drawItem(DrawContext context, TextRenderer font, ItemStack stack, float x, float y,
                                 float scale) {
        context.getMatrices().push();
        context.getMatrices().translate(x, y, 0.0f);
        context.getMatrices().scale(scale, scale, 1.0f);
        context.drawItem(stack, -8, -8);
        context.drawItemInSlot(font, stack, -8, -8);
        context.getMatrices().pop();
    }

    /** The highlighted item's name in the hub, wrapped to at most two lines. 中心的高亮物品名，最多折成两行。 */
    private static void drawName(DrawContext context, TextRenderer font, ItemStack stack, float cx, float cy,
                                 int inner) {
        Text name = stack.isEmpty()
                ? Text.translatable(EMPTY_KEY)
                : Text.empty().append(stack.getName()).formatted(stack.getRarity().getFormatting());
        int color = stack.isEmpty() ? EMPTY_TEXT : NAME_TEXT;
        int width = Math.max(24, inner * 2 - 10);
        List<OrderedText> lines = font.wrapLines(name, width);
        int shown = Math.min(2, lines.size());
        int top = Math.round(cy - shown * font.fontHeight / 2.0f) + 1;
        for (int i = 0; i < shown; i++) {
            OrderedText line = lines.get(i);
            int x = Math.round(cx - font.getWidth(line) / 2.0f);
            context.drawTextWithShadow(font, line, x, top + i * font.fontHeight, color);
        }
    }

    /**
     * A ring segment from {@code from} to {@code to} (clockwise radians from twelve o'clock) between two radii, with
     * {@code gap} pixels cut from each straight edge so neighbours stay apart by the same width at every radius.
     * 两个半径之间、从 from 到 to（自 12 点起顺时针弧度）的一段圆环；两条直边各削去 gap 像素，使相邻两段在任意半径处间距相同。
     */
    private static void ring(VertexConsumer buffer, Matrix4f matrix, float cx, float cy, float rIn, float rOut,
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

    private static void vertex(VertexConsumer buffer, Matrix4f matrix, float cx, float cy, float radius, float angle,
                               int color) {
        float x = cx + radius * (float) Math.sin(angle);
        float y = cy - radius * (float) Math.cos(angle);
        buffer.vertex(matrix, x, y, 0.0f).color(color);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static int withAlpha(int argb, int alpha) {
        return (alpha << 24) | (argb & 0x00FFFFFF);
    }
}
