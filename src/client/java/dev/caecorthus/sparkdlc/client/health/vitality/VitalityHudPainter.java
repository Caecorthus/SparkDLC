package dev.caecorthus.sparkdlc.client.health.vitality;

import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import dev.caecorthus.sparkdlc.client.health.BodyHealthHudRules;
import dev.caecorthus.sparkdlc.client.health.HealthReading;
import dev.caecorthus.sparkdlc.client.health.spectator.SpectatorHealthRules;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * What stands in for the nine-part body figure of a player whose life is one number ({@code health.vitality}): a
 * hooded soul of the figure's own size and in its look (black inside a one-pixel outline, flat fills), and on it the
 * shield's number over a thick bar, then the HP's number over its bar. The shield and, while it lasts, the soul's
 * outline and eyes are a cold violet-grey, apart from the ward's jade and the mana's purple; the HP has the health
 * colour of the figure's tooltips. The maxima are in the {@link #tooltip} only: the figure is 32 pixels wide.
 * 生命是单一数值的玩家（{@code health.vitality}）用来代替九部位示意图的图形：与示意图同样大小、同样画法（1 像素轮廓内的黑色，平涂）
 * 的兜帽魂影，其上先是护盾数值与一根粗条，再是血量数值与血量条。护盾，以及护盾尚存时魂影的轮廓与双眼，为冷调的紫灰色，与灵障的玉色和
 * 魔力的紫色区分开；血量使用示意图提示框的健康色。上限只写在 {@link #tooltip} 中：示意图只有 32 像素宽。
 */
public final class VitalityHudPainter {
    public static final Text SHIELD_NAME = Text.translatable("hud.sparkdlc.vitality.shield");
    private static final Text HP_NAME = Text.translatable("hud.sparkdlc.vitality.hp");
    /** The shield's numbers, and its bars. / 护盾的数字，以及护盾条。 */
    public static final int SHIELD_TEXT = 0xFFCFCAE4, SHIELD_FILL = 0xFF8D87B2;
    private static final int SHIELD_FRAME = 0xFF565170;

    private static final int WIDTH = BodyHealthHudRules.FIGURE_WIDTH, HEIGHT = BodyHealthHudRules.FIGURE_HEIGHT;
    /** How far each of the top rows is drawn in from the sides: the hood. / 顶部各行从两侧收进的距离：兜帽。 */
    private static final int[] HOOD = {13, 10, 8, 7, 5, 4, 3, 3, 2, 2, 1, 1, 1};
    /** Pixels missing under each column of the left half, mirrored: the torn hem. / 左半各列底部缺少的像素，右半对称：破碎的下摆。 */
    private static final int[] HEM = {3, 1, 0, 0, 1, 3, 5, 6, 5, 3, 2, 1, 0, 0, 0, 0};
    private static final List<Run> OUTLINE = runs(true);
    private static final List<Run> INSIDE = runs(false);

    private static final int EYES_Y = 9, EYE_X = 9;
    private static final int NUMBER_WIDTH = WIDTH - 4;
    private static final int BAR_X = 4, BAR_WIDTH = WIDTH - 2 * BAR_X;
    private static final int SHIELD_NUMBER_Y = 17, SHIELD_BAR_Y = 27, SHIELD_BAR_HEIGHT = 5;
    private static final int HP_NUMBER_Y = 37, HP_BAR_Y = 47, HP_BAR_HEIGHT = 3;

    private VitalityHudPainter() {
    }

    /** A filled rectangle of the soul, relative to the figure's origin; right and bottom are outside. / 魂影的一个填充矩形，相对示意图原点；右与下边界不含。 */
    private record Run(int left, int top, int right, int bottom) {
    }

    /** Draws the soul in the figure's rectangle at ({@code x}, {@code y}). / 在 ({@code x}, {@code y}) 处的示意图矩形内绘制魂影。 */
    public static void drawFigure(DrawContext context, TextRenderer font, HealthReading life, int x, int y) {
        int hpColor = BodyHealthHudRules.frameColor(life.hp(), life.maxHp());
        boolean shielded = life.shield() > 0;
        InventoryCardPaint.batch(context, () -> {
            fill(context, INSIDE, x, y, BodyHealthHudRules.FILL);
            fill(context, OUTLINE, x, y, shielded ? SHIELD_TEXT : BodyHealthHudRules.DESTROYED_OUTLINE);
            int eyes = shielded ? SHIELD_TEXT : hpColor;
            eye(context, x + EYE_X, 1, y + EYES_Y, eyes);
            eye(context, x + WIDTH - 1 - EYE_X, -1, y + EYES_Y, eyes);
            bar(context, x + BAR_X, y + SHIELD_BAR_Y, SHIELD_BAR_HEIGHT, life.shield(), life.maxShield(), SHIELD_FILL,
                    SHIELD_FRAME);
            bar(context, x + BAR_X, y + HP_BAR_Y, HP_BAR_HEIGHT, life.hp(), life.maxHp(), hpColor,
                    BodyHealthHudRules.DESTROYED_OUTLINE);
        });
        number(context, font, life.shield(), x, y + SHIELD_NUMBER_Y,
                shielded ? SHIELD_TEXT : BodyHealthHudRules.DESTROYED_OUTLINE);
        number(context, font, life.hp(), x, y + HP_NUMBER_Y, hpColor);
    }

    /** Outlines the soul as the thing under the mouse. / 把魂影作为鼠标所指之物描出轮廓。 */
    public static void paintHovered(DrawContext context, int x, int y) {
        InventoryCardPaint.batch(context, () -> fill(context, OUTLINE, x, y, BodyHealthHudRules.HOVERED_OUTLINE));
    }

    /** The shield, then the HP, each with its maximum. / 先护盾、后血量，各带上限。 */
    public static List<Text> tooltip(HealthReading life) {
        return List.of(
                SHIELD_NAME.copy().append(" " + life.shield() + " / " + life.maxShield()).withColor(SHIELD_TEXT & 0xFFFFFF),
                HP_NAME.copy().append(" " + life.hp() + " / " + life.maxHp())
                        .withColor(BodyHealthHudRules.frameColor(life.hp(), life.maxHp()) & 0xFFFFFF));
    }

    /** A number centred on the soul, made smaller only when it has more than four digits. / 在魂影上居中的数字，只有超过四位时才缩小。 */
    private static void number(DrawContext context, TextRenderer font, int value, int x, int y, int color) {
        String digits = String.valueOf(value);
        // The font leaves a blank column after the last digit. / 字体在最后一位数字后留有一列空白。
        int width = font.getWidth(digits) - 1;
        float scale = Math.min(1.0F, NUMBER_WIDTH / (float) width);
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(x + Math.round((WIDTH - width * scale) / 2), y, 0);
        matrices.scale(scale, scale, 1);
        context.drawText(font, digits, 0, 0, color, false);
        matrices.pop();
    }

    /** A framed bar with a lit top row and a shaded bottom one. / 带边框的条，顶行较亮、底行较暗。 */
    private static void bar(DrawContext context, int x, int y, int height, int current, int max, int color, int frame) {
        InventoryCardPaint.roundedOutline(context, x - 1, y - 1, BAR_WIDTH + 2, height + 2, frame);
        int right = x + SpectatorHealthRules.barFill(current, max, BAR_WIDTH);
        context.fill(x, y, right, y + height, color);
        context.fill(x, y, right, y + 1, InventoryCardPaint.mix(color, 0xFFFFFFFF, 0.35));
        context.fill(x, y + height - 1, right, y + height, InventoryCardPaint.mix(color, 0xFF000000, 0.35));
    }

    /** A slit that slants down from its outer corner at {@code x} towards the middle, {@code inward} (1 or -1). / 从外眼角 {@code x} 向中间（{@code inward}，1 或 -1）下斜的细缝。 */
    private static void eye(DrawContext context, int x, int inward, int y, int color) {
        for (int step = 0; step < 4; step++) {
            int column = x + step * inward;
            context.fill(column, y + (step + 1) / 2, column + 1, y + 2 + step / 2, color);
        }
    }

    private static void fill(DrawContext context, List<Run> runs, int x, int y, int color) {
        for (Run run : runs) {
            context.fill(x + run.left(), y + run.top(), x + run.right(), y + run.bottom(), color);
        }
    }

    // ---- The soul's shape / 魂影的形状 ----

    /** The outline's or the inside's pixels as rectangles, rows that look alike joined. / 轮廓或内部的像素化为矩形，相同的行合并。 */
    private static List<Run> runs(boolean outline) {
        List<Run> runs = new ArrayList<>();
        for (int y = 0; y < HEIGHT; y++) {
            int x = 0;
            while (x < WIDTH) {
                if (onOutline(x, y) != outline || !inSoul(x, y)) {
                    x++;
                    continue;
                }
                int left = x;
                while (x < WIDTH && inSoul(x, y) && onOutline(x, y) == outline) {
                    x++;
                }
                join(runs, left, y, x);
            }
        }
        return List.copyOf(runs);
    }

    private static void join(List<Run> runs, int left, int y, int right) {
        for (int i = 0; i < runs.size(); i++) {
            Run above = runs.get(i);
            if (above.bottom() == y && above.left() == left && above.right() == right) {
                runs.set(i, new Run(left, above.top(), right, y + 1));
                return;
            }
        }
        runs.add(new Run(left, y, right, y + 1));
    }

    private static boolean onOutline(int x, int y) {
        return inSoul(x, y)
                && !(inSoul(x - 1, y) && inSoul(x + 1, y) && inSoul(x, y - 1) && inSoul(x, y + 1));
    }

    private static boolean inSoul(int x, int y) {
        if (x < 0 || x >= WIDTH || y < 0 || y >= HEIGHT) {
            return false;
        }
        int fromSide = Math.min(x, WIDTH - 1 - x);
        return (y >= HOOD.length || fromSide >= HOOD[y]) && y < HEIGHT - HEM[fromSide];
    }
}
