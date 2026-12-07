package dev.caecorthus.sparkdlc.client.hud.moodle;

import dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPaint;
import dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette;
import dev.caecorthus.sparkdlc.client.health.BodyHealthHudRules;
import dev.caecorthus.sparkdlc.client.inventory.armor.LimitedInventoryArmorLayout;
import dev.caecorthus.sparkdlc.client.inventory.armor.LimitedInventoryArmorSlots;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The button in Wathe's in-round inventory that opens {@link MoodleEffectsScreen} (owner 2026-12-07: "在身体部位血量
 * GUI 旁边或左下角加一个按钮，点进去就有 GUI 能看到目前身上所有的效果（记得分类）"). It stands under the body-part figure
 * that the inventory draws left of its equipment slots, its right edge on the figure's and its bottom on the slot
 * column's, in the same place when health mode is off and the figure is not drawn; it shows the worst effect's icon
 * and how many there are, and only while there is one. The guide's 22 px brass button, so it reads as one of the
 * inventory's.
 * Wathe 局内背包中打开 {@link MoodleEffectsScreen} 的按钮（所有者 2026-12-07：“在身体部位血量 GUI 旁边或左下角加一个按钮，
 * 点进去就有 GUI 能看到目前身上所有的效果（记得分类）”）。它位于背包画在装备槽位左侧的身体部位示意图下方，右边缘与示意图对齐、
 * 底边与槽位列对齐；健康模式关闭、示意图不绘制时位置不变；显示最严重效果的图标与效果数量，且只在有效果时显示。外观为指南的 22 像素黄铜按钮，与背包其他按钮一致。
 */
public final class MoodleEffectsButton extends ButtonWidget {
    public static final int SIZE = ExpressPaint.ICON_BUTTON_SIZE;
    /** Gap right of the button in the HUD-corner fallback. / HUD 左上角后备位置中按钮右侧的空隙。 */
    private static final int FIGURE_GAP = 4;

    public MoodleEffectsButton(int x, int y, Screen parent) {
        super(x, y, SIZE, SIZE, Text.translatable("button.sparkdlc.effects.open"),
                button -> MinecraftClient.getInstance().setScreen(new MoodleEffectsScreen(parent)),
                DEFAULT_NARRATION_SUPPLIER);
    }

    /**
     * Top-left corner of the button beside {@code panel}, the inventory's equipment panel: under the figure's rectangle
     * ({@code panel.figure()}, drawn there while health mode is on), right edges together, its bottom on the headset
     * slot's, the column's last. The figure is 64 px tall and the column 90, so the 22 px button fits below it.
     * Without the panel (its gate closed) the figure stays in the HUD corner, and the button goes right of it, level
     * with its feet ({@code hudFigure}), or in its place when it is not drawn (null).
     * 按钮在装备面板 {@code panel} 旁的左上角：位于示意图矩形（{@code panel.figure()}，健康模式开启时画在此处）下方，右边缘对齐，底边与
     * 槽位列最后的耳机槽底边对齐。示意图高 64 像素、槽位列高 90，22 像素的按钮正好放在其下方。没有面板（开关关闭）时示意图留在 HUD
     * 左上角，按钮位于其右侧、与脚部齐平（{@code hudFigure}）；示意图不绘制（null）时占用其位置。
     */
    public static int[] position(LimitedInventoryArmorLayout.@Nullable Panel panel, BodyHealthHudRules.@Nullable Cell hudFigure) {
        if (panel != null) {
            return new int[] {panel.figure().right() - SIZE, panel.headsetSlot().bottom() - SIZE};
        }
        if (hudFigure != null) {
            return new int[] {hudFigure.x() + hudFigure.width() + FIGURE_GAP, hudFigure.y() + hudFigure.height() - SIZE};
        }
        return new int[] {BodyHealthHudRules.FIGURE_X,
                BodyHealthHudRules.FIGURE_Y + BodyHealthHudRules.FIGURE_HEIGHT - SIZE};
    }

    /** The button's place on {@code screen} in this frame. / 本帧按钮在 {@code screen} 上的位置。 */
    public static int[] position(MinecraftClient client, Screen screen) {
        return position(LimitedInventoryArmorSlots.panelOf(screen),
                BodyHealthHudRules.visible(client) ? BodyHealthHudRules.figure() : null);
    }

    /** Shows the button only while the player has an effect, and keeps it beside the figure. / 仅在玩家有效果时显示，并保持在示意图旁。 */
    public void refresh(MinecraftClient client, Screen screen) {
        ClientPlayerEntity player = client.player;
        this.visible = player != null && !MoodleHud.effects(player).isEmpty();
        int[] position = position(client, screen);
        this.setPosition(position[0], position[1]);
    }

    @Override
    protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        List<StatusEffectInstance> effects = player == null ? List.of() : MoodleHud.effects(player);
        int x = this.getX();
        int y = this.getY();
        // The button's body without its book icon, then the worst effect's icon in the 16 px icon box.
        // 不带书本图标的按钮主体，然后在 16 像素图标框中画最严重效果的图标。
        context.draw(() -> {
            ExpressPaint.dropShadow(context, x, y, SIZE, SIZE);
            ExpressPaint.roundedOutline(context, x, y, SIZE, SIZE, ExpressPalette.EDGE);
            context.fill(x + 1, y + 1, x + SIZE - 1, y + SIZE - 1,
                    this.isHovered() ? ExpressPalette.BUTTON_HOVER : ExpressPalette.BODY);
            ExpressPaint.bevel(context, x, y, SIZE, SIZE);
            ExpressPaint.ring(context, x, y, SIZE, SIZE, this.isHovered() ? ExpressPalette.COIN : ExpressPalette.BRASS_HI,
                    this.isHovered() ? ExpressPalette.BRASS : ExpressPalette.BRASS_LO);
        });
        if (effects.isEmpty()) {
            return;
        }
        context.drawSprite(x + 3, y + 3, 0, 16, 16,
                client.getStatusEffectSpriteManager().getSprite(effects.getFirst().getEffectType()));
        String count = Integer.toString(effects.size());
        TextRenderer textRenderer = client.textRenderer;
        context.getMatrices().push();
        context.getMatrices().translate(0.0F, 0.0F, 200.0F);
        context.drawTextWithShadow(textRenderer, count, x + SIZE - 2 - textRenderer.getWidth(count),
                y + SIZE - 1 - textRenderer.fontHeight, ExpressPalette.TEXT_HI);
        context.getMatrices().pop();
    }

    /**
     * The brass tag right of the button, as the guide's own tooltips. Call it after the screen has drawn.
     * 按钮右侧的黄铜提示框，与指南自己的提示框相同。应在界面绘制完成后调用。
     */
    public void renderTooltip(DrawContext context, TextRenderer textRenderer) {
        boolean keyboardFocus = this.isFocused() && MinecraftClient.getInstance().getNavigationType().isKeyboard();
        if (!this.visible || !(this.isHovered() || keyboardFocus)) {
            return;
        }
        List<Text> lines = List.of(this.getMessage());
        int width = ExpressPaint.tooltipWidth(textRenderer, lines);
        int x = this.getX() + SIZE + 4 + 4;
        // Over the equipment slots while hovered, as any tooltip; kept on screen. / 悬停时盖在装备槽上，与任何提示框一样；保持在屏幕内。
        Screen screen = MinecraftClient.getInstance().currentScreen;
        if (screen != null) {
            x = Math.max(2, Math.min(x, screen.width - width - 2));
        }
        int y = this.getY() + (SIZE - ExpressPaint.tooltipHeight(lines.size())) / 2;
        ExpressPaint.tooltip(context, textRenderer, lines, x, y, width);
    }
}
