package dev.caecorthus.sparkdlc.client.health.ward;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.gui.widget.UiColors;
import dev.caecorthus.sparkdlc.client.health.BodyHealthHudRules;
import dev.caecorthus.sparkdlc.health.ward.Wards;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.math.RotationAxis;

import java.util.IdentityHashMap;
import java.util.Map;

/** Rain veil for the body figure and paper charm shared with the spectator panels.
 * 身体示意图外的雨幕，以及与旁观面板共用的纸符。 */
public final class WardHudPainter {
    private static final Identifier VEIL = SparkDLC.id("textures/gui/ward/veil.png");
    private static final Identifier TALISMAN = SparkDLC.id("textures/gui/ward/talisman.png");
    public static final Text NAME = Text.translatable("hud.sparkdlc.ward");
    private static final int WIDTH = BodyHealthHudRules.FIGURE_WIDTH + WardHudRules.VEIL_MARGIN * 2;
    private static final int HEIGHT = BodyHealthHudRules.FIGURE_HEIGHT + WardHudRules.VEIL_MARGIN * 2;
    private static final int INK = 0x152D2B, JADE = 0x9BCEC5, PAPER = 0xE2EEE4;
    private static final int HIT = 0xFFB687, GAIN = 0x9FFFF0;
    private static final Map<PlayerEntity, WardHudRules.Reading> READINGS = new IdentityHashMap<>();

    private WardHudPainter() {
    }

    /** Keep following previously drawn players while their HUD is hidden, so a later opening cannot replay an
     * old break. Entity replacement starts a fresh reading. / HUD 隐藏期间继续记录已显示过的玩家，恢复显示时不会
     * 重播旧的破碎效果。实体替换后重新记录。 */
    public static void tick(MinecraftClient client) {
        if (READINGS.isEmpty()) {
            return;
        }
        long now = Util.getMeasuringTimeMs();
        var iterator = READINGS.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            PlayerEntity player = entry.getKey();
            if (player.isRemoved() || player.getWorld() != client.world) {
                iterator.remove();
            } else {
                WardHudRules.Reading last = entry.getValue();
                WardHudRules.Reading next = last.observe(Wards.points(player), now);
                if (last != next) {
                    entry.setValue(next);
                }
            }
        }
    }

    /** All views of this player share the last observed value and the same animation clock.
     * 同一玩家的各处显示共用上次读数与动画时钟。 */
    public static WardHudRules.Frame frame(PlayerEntity player) {
        int points = Wards.points(player);
        long now = Util.getMeasuringTimeMs();
        WardHudRules.Reading last = READINGS.get(player);
        WardHudRules.Reading next = last == null ? WardHudRules.Reading.initial(points) : last.observe(points, now);
        if (next != last) {
            READINGS.put(player, next);
        }
        return next.frame(now);
    }

    public static void drawFigure(DrawContext context, TextRenderer font, WardHudRules.Frame frame,
                                  int figureX, int figureY, boolean besideEquipment) {
        if (!frame.visible() || alpha(frame) < 4) {
            return;
        }
        int x = figureX - WardHudRules.VEIL_MARGIN;
        int y = figureY - WardHudRules.VEIL_MARGIN;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // A thin ink edge under the pale fibres keeps them visible against the sky. / 浅色纤维下衬一线墨色，在天空前也看得清。
        tint(context, INK, 0.70F * frame.opacity());
        veil(context, x, y + 1, frame);
        float weight = 0.59F + 0.35F * frame.fractionOfPeak();
        tint(context, pigment(JADE, frame), Math.max(weight, frame.strength()) * frame.opacity());
        veil(context, x, y, frame);
        if (frame.cue() == WardHudRules.Cue.GAIN) {
            int sweep = Math.round((HEIGHT - 7) * frame.strength());
            tint(context, PAPER, frame.strength());
            context.drawTexture(VEIL, x, y + sweep, 0, sweep, WIDTH, 7, WIDTH, HEIGHT);
        }
        context.setShaderColor(1, 1, 1, 1);
        RenderSystem.disableBlend();

        MatrixStack matrices = context.getMatrices();
        if (besideEquipment) {
            WardHudRules.BadgePlacement badge = WardHudRules.inventoryBadge(figureX, figureY,
                    BodyHealthHudRules.FIGURE_HEIGHT, badgeWidth(font, frame));
            matrices.push();
            matrices.translate(badge.x(), badge.y(), 0);
            if (badge.vertical()) {
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(90));
            }
            matrices.scale(badge.scale(), badge.scale(), 1);
            drawBadge(context, font, frame, 0, 0);
            matrices.pop();
            return;
        }

        // Two lines in the figure column keep the task list clear even for a seven-digit ward.
        // 符名和点数在示意图下分两行，即使点数有七位也不会碰到任务列。
        String name = NAME.getString();
        WardHudRules.Caption caption = WardHudRules.caption(figureX, figureY, BodyHealthHudRules.FIGURE_WIDTH,
                BodyHealthHudRules.FIGURE_HEIGHT, font.getWidth(name), font.getWidth(frame.digits()));
        matrices.push();
        matrices.translate(caption.titleX(), caption.titleY(), 0);
        matrices.scale(WardHudRules.TITLE_SCALE, WardHudRules.TITLE_SCALE, 1);
        inscription(context, font, frame, 0, 0, name);
        matrices.pop();
        matrices.push();
        matrices.translate(caption.numberX(), caption.numberY(), 0);
        matrices.scale(caption.numberScale(), caption.numberScale(), 1);
        context.drawTextWithShadow(font, frame.digits(), 0, 0, textColor(frame));
        matrices.pop();
    }

    private static void veil(DrawContext context, int x, int y, WardHudRules.Frame frame) {
        if (frame.cue() != WardHudRules.Cue.BREAK) {
            context.drawTexture(VEIL, x, y, 0, 0, WIDTH, HEIGHT, WIDTH, HEIGHT);
            return;
        }
        // The ink opens in three places and falls towards the foot ripple. / 墨线断作三截，落向脚下水纹。
        float elapsed = 1.0F - frame.strength();
        for (int i = 0; i < 3; i++) {
            int end = (i + 1) * HEIGHT / 3;
            int start = i * HEIGHT / 3 + 3 + Math.round(12 * elapsed);
            int drop = Math.round((3 - i) * elapsed);
            context.drawTexture(VEIL, x, y + start + drop, 0, start, WIDTH, end - start, WIDTH, HEIGHT);
        }
    }

    public static int badgeWidth(TextRenderer font, WardHudRules.Frame frame) {
        return frame.visible() ? WardHudRules.badgeWidth(font.getWidth(frame.digits())) : 0;
    }

    /** Bounds the inventory's other panels avoid, including the hanging charm.
     * 背包内其他面板需避开的范围，包含示意图旁的纸符。 */
    public static BodyHealthHudRules.Cell inventoryBounds(TextRenderer font, WardHudRules.Frame frame, int x, int y) {
        int w = BodyHealthHudRules.FIGURE_WIDTH, h = BodyHealthHudRules.FIGURE_HEIGHT;
        if (!frame.visible()) {
            return new BodyHealthHudRules.Cell(x, y, w, h);
        }
        int margin = WardHudRules.VEIL_MARGIN;
        int left = Math.min(x - margin, WardHudRules.inventoryBadge(x, y, h, badgeWidth(font, frame)).left());
        return new BodyHealthHudRules.Cell(left, y - margin, x + w + margin - left, HEIGHT + 1);
    }

    /** The same nine-pixel-high mark in the roster, focus card and equipment screen.
     * 名单、焦点卡和装备界面共用的九像素高纸符与读数。 */
    public static void drawBadge(DrawContext context, TextRenderer font, WardHudRules.Frame frame, int x, int y) {
        if (frame.visible() && alpha(frame) >= 4) {
            inscription(context, font, frame, x, y, frame.digits());
        }
    }

    private static void inscription(DrawContext context, TextRenderer font, WardHudRules.Frame frame,
                                    int x, int y, String text) {
        int w = WardHudRules.CHARM_WIDTH, h = WardHudRules.CHARM_HEIGHT;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        float paper = 0.70F + 0.30F * frame.fractionOfPeak();
        context.setShaderColor(paper, paper, paper, frame.opacity());
        context.drawTexture(TALISMAN, x, y, 0, 0, w, h, w, h);
        context.setShaderColor(1, 1, 1, 1);
        RenderSystem.disableBlend();
        context.drawTextWithShadow(font, text, x + w + WardHudRules.TEXT_GAP, y, textColor(frame));
    }

    private static int pigment(int base, WardHudRules.Frame frame) {
        return switch (frame.cue()) {
            case STILL -> base;
            case HIT -> UiColors.mix(base, HIT, frame.strength());
            case GAIN -> UiColors.mix(base, GAIN, frame.strength());
            case BREAK -> HIT;
        };
    }

    private static int alpha(WardHudRules.Frame frame) {
        return Math.round(255 * frame.opacity());
    }

    private static int textColor(WardHudRules.Frame frame) {
        return UiColors.withAlpha(pigment(PAPER, frame), alpha(frame));
    }

    private static void tint(DrawContext context, int rgb, float alpha) {
        context.setShaderColor((rgb >> 16 & 255) / 255.0F, (rgb >> 8 & 255) / 255.0F, (rgb & 255) / 255.0F, alpha);
    }
}
