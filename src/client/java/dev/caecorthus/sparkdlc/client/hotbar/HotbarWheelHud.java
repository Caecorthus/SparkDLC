package dev.caecorthus.sparkdlc.client.hotbar;

import static dev.caecorthus.sparkdlc.client.hotbar.HotbarWheelRing.EMPTY_TEXT;
import static dev.caecorthus.sparkdlc.client.hotbar.HotbarWheelRing.FILL;
import static dev.caecorthus.sparkdlc.client.hotbar.HotbarWheelRing.FILL_HOVER;
import static dev.caecorthus.sparkdlc.client.hotbar.HotbarWheelRing.FILL_IN_HAND;
import static dev.caecorthus.sparkdlc.client.hotbar.HotbarWheelRing.KEY_TEXT;
import static dev.caecorthus.sparkdlc.client.hotbar.HotbarWheelRing.KEY_TEXT_HOVER;
import static dev.caecorthus.sparkdlc.client.hotbar.HotbarWheelRing.NAME_TEXT;
import static dev.caecorthus.sparkdlc.client.hotbar.HotbarWheelRing.POINTER;
import static dev.caecorthus.sparkdlc.client.hotbar.HotbarWheelRing.RIM;
import static dev.caecorthus.sparkdlc.client.hotbar.HotbarWheelRing.RIM_HOVER;
import static dev.caecorthus.sparkdlc.client.hotbar.HotbarWheelRing.RIM_IN_HAND;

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
import net.minecraft.text.Text;
import org.joml.Matrix4f;

/**
 * Draws the open hotbar wheel around the crosshair ({@link HotbarWheelRing} for the shapes and colours): one ring
 * segment per slot on the wheel, in the order the player chose ({@link HotbarWheelBindings}), with its item (count,
 * durability and cooldown as on the hotbar) and its hotbar key; the slot in hand in a darker red with a brass rim, the
 * highlighted one in brass, and the name of the highlighted item (or of the one in hand) in the hub.
 * 在准星周围绘制打开的快捷栏轮盘（形状与颜色见 HotbarWheelRing）：轮盘上每个槽位一段圆环，按玩家选的顺序排列
 * （HotbarWheelBindings），带物品（数量、耐久、冷却与快捷栏一致）和对应的数字键；手中的槽位为深红底配黄铜边，高亮的格为
 * 黄铜色，中心显示高亮物品（没有高亮时为手中物品）的名字。
 */
final class HotbarWheelHud {
    private static final String EMPTY_KEY = "hud.sparkdlc.hotbar_wheel.empty";
    private static final int MAX_OUTER = 84;
    private static final int MIN_OUTER = 44;
    /** Hotbar (22) plus Wathe's stamina row above it, with a gap. 快捷栏（22）加上其上方的 Wathe 体力条，再留空隙。 */
    private static final int BOTTOM_CLEAR = 42;
    /** Depth the wheel is drawn at, in front of every HUD layer. 轮盘绘制所在的深度，位于所有 HUD 层之前。 */
    private static final float FRONT_Z = 1000.0f;

    private HotbarWheelHud() {
    }

    static void render(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (!HotbarWheel.takesInput(client) || player == null) {
            return;
        }
        int[] segments = HotbarWheel.segments(client);
        if (segments.length == 0) {
            return;
        }
        // Lifted in front of the whole HUD: this callback runs after the layered HUD has dropped its depth offsets,
        // so the crosshair (layer 2, z 200) would otherwise show through the hub.
        // 抬到整个 HUD 前方：本回调在分层 HUD 撤掉其深度偏移之后运行，否则准星（第 2 层，z 200）会透过中心显示出来。
        context.getMatrices().push();
        context.getMatrices().translate(0.0f, 0.0f, FRONT_Z);
        draw(context, client, player, segments);
        context.getMatrices().pop();
    }

    private static void draw(DrawContext context, MinecraftClient client, ClientPlayerEntity player,
                             int[] segments) {
        HotbarWheelSession session = HotbarWheel.session();
        int count = segments.length;
        PlayerInventory inventory = player.getInventory();
        int inHand = inventory.selectedSlot;
        int hovered = session.hovered() < count ? session.hovered() : HotbarWheelSession.NONE;
        float cx = context.getScaledWindowWidth() / 2.0f;
        float cy = context.getScaledWindowHeight() / 2.0f;
        int outer = outerRadius(context.getScaledWindowWidth(), context.getScaledWindowHeight());
        int inner = HotbarWheelRing.innerRadius(outer);
        float itemRadius = HotbarWheelRing.itemRadius(inner, outer);
        float keyRadius = HotbarWheelRing.keyRadius(outer);
        float step = HotbarWheelRing.FULL_TURN / count;

        // Segments, their rims and the hub, in one buffer. 各格、外沿与中心，写入同一个缓冲。
        Matrix4f matrix = context.getMatrices().peek().getPositionMatrix();
        VertexConsumer buffer = context.getVertexConsumers().getBuffer(RenderLayer.getGui());
        for (int segment = 0; segment < count; segment++) {
            boolean isHovered = segment == hovered;
            boolean isInHand = segments[segment] == inHand;
            int fill = isHovered ? FILL_HOVER : isInHand ? FILL_IN_HAND : FILL;
            int rim = isHovered ? RIM_HOVER : isInHand ? RIM_IN_HAND : RIM;
            float rimWidth = isHovered || isInHand ? 2.0f : 1.0f;
            HotbarWheelRing.segment(buffer, matrix, cx, cy, inner, outer, segment, count, fill, rim, rimWidth);
        }
        HotbarWheelRing.hub(buffer, matrix, cx, cy, inner);
        if (session.aiming()) {
            // A short brass tick on the hub's rim shows where the mouse points. 中心边沿的一小段黄铜刻度指示鼠标方向。
            float angle = (float) session.pointerAngle();
            float half = 2.5f / Math.max(1.0f, inner - 5.0f);
            HotbarWheelRing.ring(buffer, matrix, cx, cy, inner - 7.0f, inner - 3.0f, angle - half, angle + half, 0.0f,
                    2, POINTER);
        }
        context.draw();

        TextRenderer font = client.textRenderer;
        for (int segment = 0; segment < count; segment++) {
            int slot = segments[segment];
            float angle = segment * step;
            float sin = (float) Math.sin(angle);
            float cos = (float) Math.cos(angle);
            ItemStack stack = inventory.getStack(slot);
            if (!stack.isEmpty()) {
                HotbarWheelRing.drawItem(context, font, stack, cx + itemRadius * sin, cy - itemRadius * cos,
                        segment == hovered ? 1.25f : 1.0f);
            }
            KeyBinding hotbarKey = client.options.hotbarKeys[slot];
            if (!hotbarKey.isUnbound()) {
                String label = font.trimToWidth(hotbarKey.getBoundKeyLocalizedText().getString(), 14);
                int x = Math.round(cx + keyRadius * sin - font.getWidth(label) / 2.0f);
                int y = Math.round(cy - keyRadius * cos - 4.0f);
                context.drawTextWithShadow(font, label, x, y, segment == hovered ? KEY_TEXT_HOVER : KEY_TEXT);
            }
        }
        ItemStack named = inventory.getStack(hovered >= 0 ? segments[hovered] : inHand);
        HotbarWheelRing.drawCentredLines(context, font,
                named.isEmpty() ? Text.translatable(EMPTY_KEY) : HotbarWheelRing.itemName(named), cx, cy,
                Math.max(24, inner * 2 - 10), named.isEmpty() ? EMPTY_TEXT : NAME_TEXT);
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
}
