package dev.caecorthus.sparkdlc.client.health;

import dev.caecorthus.sparkdlc.client.health.vitality.VitalityHudPainter;
import dev.caecorthus.sparkdlc.client.health.ward.WardHudPainter;
import dev.caecorthus.sparkdlc.client.inventory.armor.LimitedInventoryArmorSlots;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws the body health figure ({@link BodyHealthHudRules}): nine cells, one per {@link BodyPart}, no textures and no
 * numbers, each a black block in a one-pixel white outline with its corners cut, the inside reddening as its part
 * loses health and a destroyed part grey, after "Casualties: Unknown" (owner 2026-12-05). Called only by the
 * {@code RoleHudDispatcher.renderBodyHealth} layer of the main-HUD TAIL seam; every gate of its own is
 * {@link BodyHealthHudRules#visible}. The in-round inventory screen draws the figure beside its equipment slots instead
 * of the corner (owner 2026-12-07), outlines the part under the mouse ({@link #paintHovered}) and shows its
 * {@link #partTooltip}. A player whose life is one number has no parts: {@link VitalityHudPainter} draws in the same
 * rectangle instead, with one tooltip for all of it ({@link #hover}). Display only: it reads the local player's synced
 * {@link BodyHealthComponent} and predicts nothing.
 * 绘制身体健康示意图（{@link BodyHealthHudRules}）：九个（每个 {@link BodyPart} 一个）不使用贴图、不带数字的格子，仿照
 * 《Casualties: Unknown》（所有者 2026-12-05）：每格为切去四角的 1 像素白色轮廓内的黑色方块，内部随部位失去血量变红，归零部位为
 * 灰色。只由主 HUD TAIL 接缝的 {@code RoleHudDispatcher.renderBodyHealth} 层调用；本类自身的全部门槛在
 * {@link BodyHealthHudRules#visible} 中。局内背包界面改为把示意图画在装备槽位旁而非左上角（所有者 2026-12-07），为鼠标下的部位描出
 * 轮廓（{@link #paintHovered}）并显示其 {@link #partTooltip}。生命是单一数值的玩家没有部位：改由 {@link VitalityHudPainter} 在同一
 * 矩形内绘制，整个图形共用一个提示框（{@link #hover}）。仅用于展示：读取本地玩家同步的 {@link BodyHealthComponent}，不做任何预测。
 */
public final class BodyHealthHud {
    // values() clones its array on every call; the part order is fixed. / values() 每次调用都会复制数组；部位顺序固定。
    private static final BodyPart[] PARTS = BodyPart.values();
    private static final String PART_KEY = "screen.sparkdlc.inventory.body_part.";
    private static final String HP_KEY = "screen.sparkdlc.inventory.body_part.hp";
    /** HP line of a destroyed part (the black health colour would vanish on a tooltip). / 归零部位的 HP 行颜色。 */
    private static final int DESTROYED_HP_RGB = 0x8A8A8A;

    private BodyHealthHud() {
    }

    /**
     * The HUD layer: the figure in the top-left corner, except while the in-round inventory screen with its equipment
     * panel is on screen, open or drawn under a sheet opened from it ({@link LimitedInventoryArmorSlots#showsGatedInventory}):
     * that screen draws the figure beside its slots instead ({@link #render(DrawContext, int, int)}), and the corner
     * stays reserved but empty.
     * HUD 层：在左上角绘制示意图；带装备面板的局内背包界面在屏幕上时除外（打开着，或画在由它打开的图纸下方，
     * {@link LimitedInventoryArmorSlots#showsGatedInventory}）：此时由该界面把示意图画在槽位旁（{@link #render(DrawContext, int, int)}），
     * 左上角保留但留空。
     */
    public static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (LimitedInventoryArmorSlots.showsGatedInventory(client.currentScreen)) {
            return;
        }
        // Placed by the top-left corner, which steps around Simple Voice Chat's group heads.
        // 位置由左上角决定，它会避开 Simple Voice Chat 的群组头像。
        BodyHealthHudRules.Cell figure = BodyHealthHudRules.figure();
        render(context, figure.x(), figure.y(), false);
    }

    /**
     * The inventory figure at its equipment-panel origin, under the same gate ({@link BodyHealthHudRules#visible}).
     * 在背包装备面板的原点处绘制示意图，门槛相同（{@link BodyHealthHudRules#visible}）。
     */
    public static void render(DrawContext context, int originX, int originY) {
        render(context, originX, originY, true);
    }

    private static void render(DrawContext context, int originX, int originY, boolean besideEquipment) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!BodyHealthHudRules.visible(client)) {
            return;
        }
        ClientPlayerEntity player = client.player;
        if (player == null) {
            return;
        }
        HealthReading life = HealthReading.of(player);
        if (life.vitality()) {
            VitalityHudPainter.drawFigure(context, client.textRenderer, life, originX, originY);
        } else {
            drawParts(context, BodyHealthComponent.KEY.get(player), originX, originY);
        }
        WardHudPainter.drawFigure(context, client.textRenderer, WardHudPainter.frame(player), originX, originY,
                besideEquipment);
    }

    private static void drawParts(DrawContext context, BodyHealthComponent health, int originX, int originY) {
        for (BodyPart part : PARTS) {
            int current = health.health(part);
            int max = health.maxHealth(part);
            BodyHealthHudRules.Cell box = BodyHealthHudRules.box(part, originX, originY);
            outline(context, box, BodyHealthHudRules.outlineColor(current));
            context.fill(box.x() + 1, box.y() + 1, box.x() + box.width() - 1, box.y() + box.height() - 1,
                    BodyHealthHudRules.fillColor(current, max));
        }
    }

    /**
     * Marks what the mouse is over on the figure at ({@code originX}, {@code originY}), the part or the whole life that
     * is one number, and returns its tooltip; null when the mouse is on neither. The caller checks
     * {@link BodyHealthHudRules#visible}.
     * 标出 ({@code originX}, {@code originY}) 处示意图上鼠标所指之物（部位，或整个作为单一数值的生命），并返回其提示框；鼠标不在其上
     * 时返回 null。由调用方检查 {@link BodyHealthHudRules#visible}。
     */
    public static @Nullable List<Text> hover(DrawContext context, PlayerEntity player, double mouseX, double mouseY,
                                             int originX, int originY) {
        HealthReading life = HealthReading.of(player);
        if (life.vitality()) {
            if (mouseX < originX || mouseX >= originX + BodyHealthHudRules.FIGURE_WIDTH
                    || mouseY < originY || mouseY >= originY + BodyHealthHudRules.FIGURE_HEIGHT) {
                return null;
            }
            VitalityHudPainter.paintHovered(context, originX, originY);
            return VitalityHudPainter.tooltip(life);
        }
        BodyPart part = BodyHealthHudRules.partAt(mouseX, mouseY, originX, originY);
        if (part == null) {
            return null;
        }
        paintHovered(context, part, originX, originY);
        return partTooltip(player, BodyHealthComponent.KEY.get(player), part);
    }

    /**
     * Outlines {@code part} of the figure at ({@code originX}, {@code originY}) as the one under the mouse
     * ({@link BodyHealthHudRules#HOVERED_OUTLINE}), over what {@link #render} drew. / 把画在 ({@code originX},
     * {@code originY}) 的示意图的 {@code part} 作为鼠标下的部位描出轮廓（{@link BodyHealthHudRules#HOVERED_OUTLINE}），画在
     * {@link #render} 所画内容之上。
     */
    private static void paintHovered(DrawContext context, BodyPart part, int originX, int originY) {
        outline(context, BodyHealthHudRules.box(part, originX, originY), BodyHealthHudRules.HOVERED_OUTLINE);
    }

    /**
     * A one-pixel outline whose four corner pixels are left out, the rounded look of "Casualties: Unknown".
     * 省去四角像素的 1 像素轮廓，即《Casualties: Unknown》的圆角观感。
     */
    private static void outline(DrawContext context, BodyHealthHudRules.Cell box, int color) {
        int left = box.x(), top = box.y(), right = box.x() + box.width(), bottom = box.y() + box.height();
        context.fill(left + 1, top, right - 1, top + 1, color);
        context.fill(left + 1, bottom - 1, right - 1, bottom, color);
        context.fill(left, top + 1, left + 1, bottom - 1, color);
        context.fill(right - 1, top + 1, right, bottom - 1, color);
    }

    /**
     * Tooltip of a figure part: its name, {@code HP current / max} in the part's health colour
     * ({@link BodyHealthHudRules#frameColor}; a destroyed part in grey, since that colour's black would vanish on the
     * tooltip), then the {@link BodyPartStatusLines}.
     * 示意图部位的提示框：部位名、按部位健康色（{@link BodyHealthHudRules#frameColor}）着色的 {@code HP 当前 / 上限}（归零部位用灰色，
     * 因为该颜色的黑色在提示框上看不见），然后是 {@link BodyPartStatusLines}。
     */
    private static List<Text> partTooltip(PlayerEntity player, BodyHealthComponent health, BodyPart part) {
        int current = health.health(part);
        int max = health.maxHealth(part);
        int rgb = current <= 0 ? DESTROYED_HP_RGB : BodyHealthHudRules.frameColor(current, max) & 0xFFFFFF;
        List<Text> lines = new ArrayList<>();
        lines.add(Text.translatable(PART_KEY + part.id()));
        lines.add(Text.translatable(HP_KEY, current, max).withColor(rgb));
        lines.addAll(BodyPartStatusLines.lines(player, part));
        return lines;
    }
}
