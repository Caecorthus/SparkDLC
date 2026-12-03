package dev.caecorthus.sparkdlc.client.health.medical;

import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import dev.caecorthus.sparkdlc.client.health.BodyPortraitPainter;
import dev.caecorthus.sparkdlc.client.health.BodyPortraitRules;
import dev.caecorthus.sparkdlc.client.inventory.EquipmentPanelPainter;
import dev.caecorthus.sparkdlc.client.inventory.layout.InventoryScreenLayout;
import dev.caecorthus.sparkdlc.client.inventory.layout.InventoryScreenZones;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.medical.MedicalCheck;
import dev.caecorthus.sparkdlc.health.medical.MedicalKind;
import dev.caecorthus.sparkdlc.health.medical.MedicalRules;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.text.Text;

/**
 * Draws the inventory medical use over the 装备 portrait, on top of what {@link EquipmentPanelPainter} painted (the
 * portrait's own look is unchanged): the progress of a running use ({@link InventoryMedicalUse#progress}) as a 1 px
 * ring in the place of the hover outline, {@code POLISHED} brass filling clockwise over a dark track for a timed use,
 * a pulsing {@code READY_TEXT} ring for a medkit, and a faint wash of the same colour rising over the part; with a
 * medical stack on the cursor, the hovered part's outline turns {@code ALERT_TEXT} where the use would be refused, and
 * a one-line tooltip at the merged tooltip spot says what a click does there or why not ({@link #hoverLine}).
 * 在“装备”正面像上、{@link EquipmentPanelPainter} 绘制的内容之上绘制背包医疗使用（正面像本身的外观不变）：进行中使用的进度
 * （{@link InventoryMedicalUse#progress}）画成悬停轮廓位置上的 1 像素环——计时使用为暗色底环上顺时针填充的 {@code POLISHED}
 * 黄铜色，急救包为脉动的 {@code READY_TEXT} 环——并在部位上叠加同色、自下而上升起的淡色；光标上是医疗物品时，悬停部位在使用会被
 * 拒绝时轮廓改为 {@code ALERT_TEXT}，并在合并提示位置显示一行提示，说明点击此处会做什么或为何不行（{@link #hoverLine}）。
 */
public final class MedicalPortraitOverlay {
    private static final String KEY = "gui.sparkdlc.medical.";
    private static final String PART_KEY = "screen.sparkdlc.inventory.body_part.";
    /** Dark track under the ring. / 环下的暗色底。 */
    private static final int TRACK = 0xC0000000;
    /** Peak alpha of the wash over a part in progress. / 进行中部位叠加色的最高不透明度。 */
    private static final int WASH_ALPHA = 0x48;

    private MedicalPortraitOverlay() {
    }

    /**
     * Draws the overlay of {@code screen} (nothing without a 装备 panel or with the health mode off).
     * 绘制 {@code screen} 的叠加层（没有“装备”面板或血量模式关闭时什么也不画）。
     */
    public static void render(DrawContext context, TextRenderer font, Screen screen, ScreenHandler handler,
                              PlayerEntity player, int mouseX, int mouseY, float tickDelta) {
        InventoryScreenLayout.EquipmentPanel panel = InventoryMedicalUse.equipmentOf(screen);
        if (panel == null) {
            return;
        }
        boolean slim = BodyPortraitPainter.Portrait.of(player, false).slim();
        InventoryMedicalUse.Progress progress = InventoryMedicalUse.progress(handler, tickDelta);
        if (progress != null) {
            paintProgress(context, EquipmentPanelPainter.partBounds(panel, slim, progress.part()), progress);
        }
        ItemStack cursor = handler.getCursorStack();
        MedicalKind kind = InventoryMedicalUse.cursorKind(handler);
        BodyPart hovered = kind == null ? null : InventoryMedicalUse.portraitPartAt(screen, player, mouseX, mouseY);
        if (hovered == null) {
            return;
        }
        MedicalCheck check = InventoryMedicalUse.predict(player, cursor, kind, hovered);
        if (!check.ok() && (progress == null || progress.part() != hovered)) {
            InventoryScreenLayout.Rect box = EquipmentPanelPainter.partBounds(panel, slim, hovered);
            InventoryCardPaint.batch(context, () -> context.drawBorder(box.x() - 1, box.y() - 1, box.width() + 2,
                    box.height() + 2, InventoryCardPaint.ALERT_TEXT));
        }
        InventoryScreenLayout.Result layout = InventoryScreenZones.layoutOf(screen);
        if (layout != null) {
            Text line = hoverLine(kind, hovered, check);
            InventoryScreenLayout.Point anchor = layout.tooltipMouse(font.getWidth(line));
            context.drawTooltip(font, line, anchor.x(), anchor.y());
        }
    }

    /**
     * The tooltip line for a click with {@code kind} on {@code part}: the refusal ({@code message.sparkdlc.medical.
     * refused.<reason>}, the server's own words) in {@code ALERT_TEXT}, or in {@code READY_TEXT} what the click starts:
     * {@code use_on} (a one-part kind, on that part), {@code use} (a whole-body kind), {@code treat_from} (a medkit,
     * that part first), with {@code _timed} and the use time in seconds for a timed kind.
     * 用 {@code kind} 点击 {@code part} 的提示行：拒绝原因（{@code message.sparkdlc.medical.refused.<reason>}，即服务端的原话）
     * 用 {@code ALERT_TEXT}；否则用 {@code READY_TEXT} 说明点击会开始什么：{@code use_on}（单部位种类，用于该部位）、
     * {@code use}（作用于全身的种类）、{@code treat_from}（急救包，优先该部位），计时种类加 {@code _timed} 与以秒计的使用时间。
     */
    public static Text hoverLine(MedicalKind kind, BodyPart part, MedicalCheck check) {
        String refusal = check.translationKey();
        if (refusal != null) {
            return Text.translatable(refusal).withColor(InventoryCardPaint.ALERT_TEXT & 0xFFFFFF);
        }
        Text partName = Text.translatable(PART_KEY + part.id());
        String seconds = seconds(kind.useTicks());
        Text line;
        if (kind.continuous()) {
            line = Text.translatable(KEY + "treat_from", partName);
        } else if (MedicalRules.treatsOnePart(kind)) {
            line = kind.instant() ? Text.translatable(KEY + "use_on", partName)
                    : Text.translatable(KEY + "use_on_timed", partName, seconds);
        } else {
            line = kind.instant() ? Text.translatable(KEY + "use")
                    : Text.translatable(KEY + "use_timed", seconds);
        }
        return line.copy().withColor(InventoryCardPaint.READY_TEXT & 0xFFFFFF);
    }

    /** Ticks as seconds, without a trailing ".0". / 以秒表示的刻数，整数不带“.0”。 */
    private static String seconds(int ticks) {
        return ticks % 20 == 0 ? Integer.toString(ticks / 20) : Float.toString(ticks / 20.0F);
    }

    private static void paintProgress(DrawContext context, InventoryScreenLayout.Rect box,
                                      InventoryMedicalUse.Progress progress) {
        boolean medkit = progress.kind().continuous();
        int alpha = medkit ? MedicalProgressRules.pulseAlpha(progress.elapsedTicks()) : 0xFF;
        int rgb = (medkit ? InventoryCardPaint.READY_TEXT : InventoryCardPaint.POLISHED) & 0xFFFFFF;
        float fraction = progress.fraction();
        int washHeight = medkit ? box.height() : Math.round(box.height() * fraction);
        int washAlpha = medkit ? WASH_ALPHA * alpha / 0xFF : WASH_ALPHA;
        InventoryCardPaint.batch(context, () -> {
            if (washHeight > 0) {
                context.fill(box.x(), box.y() + box.height() - washHeight, box.right(), box.y() + box.height(),
                        (washAlpha << 24) | rgb);
            }
            for (BodyPortraitRules.Area piece : MedicalProgressRules.ring(box.x(), box.y(), box.width(),
                    box.height(), 1.0F)) {
                context.fill(piece.x(), piece.y(), piece.x() + piece.width(), piece.y() + piece.height(), TRACK);
            }
            for (BodyPortraitRules.Area piece : MedicalProgressRules.ring(box.x(), box.y(), box.width(),
                    box.height(), fraction)) {
                context.fill(piece.x(), piece.y(), piece.x() + piece.width(), piece.y() + piece.height(),
                        (alpha << 24) | rgb);
            }
        });
    }
}
