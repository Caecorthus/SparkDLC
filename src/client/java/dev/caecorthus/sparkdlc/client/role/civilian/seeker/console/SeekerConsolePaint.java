package dev.caecorthus.sparkdlc.client.role.civilian.seeker.console;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import dev.caecorthus.sparkdlc.client.role.civilian.seeker.remote.SeekerCctvRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerRules;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.MutableText;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.List;

import static dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint.bitmap;
import static dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint.ellipsize;
import static dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint.roundedFill;
import static dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint.roundedOutline;
import static dev.caecorthus.sparkdlc.client.role.civilian.seeker.console.SeekerConsoleLayout.LINE;
import static dev.caecorthus.sparkdlc.client.role.civilian.seeker.console.SeekerConsoleLayout.PLATE_HEIGHT;
import static dev.caecorthus.sparkdlc.client.role.civilian.seeker.console.SeekerConsoleLayout.PLATE_WIDTH;

/** The handheld's case, device plates and key caps. / 手持机的外壳、设备图版与键帽。 */
final class SeekerConsolePaint {
    private static final Identifier DEVICES = SparkDLC.id("textures/gui/seeker/devices.png");
    private static final int LILAC = 0xFF000000 | SeekerRules.COLOR;
    private static final int GOLD = 0xFFFFCC57;
    private static final int RED = 0xFFFF8084;
    private static final int TEXT = 0xFFF4F5FF;
    private static final int MUTED = 0xFFAAB3CD;
    private static final int EDGE = 0xFF080B17;
    private static final int WELL = 0xFF101629;

    enum Key {
        DRIVE("drive_car"), VIEW("view_camera"), RECALL("recall_car"), TABLET("network"),
        CLOSE("close"), CONFIRM("confirm"), CANCEL("cancel");

        private final String key;

        Key(String suffix) {
            key = "screen.sparkdlc.seeker_console." + suffix;
        }

        MutableText label() {
            return Text.translatable(key);
        }
    }

    private SeekerConsolePaint() {
    }

    static void panel(DrawContext c, TextRenderer font, SeekerConsoleLayout p, Text title, Text mark, boolean marked) {
        int x = p.x();
        int y = p.y();
        int w = p.width();
        int h = p.height();
        int center = y + 17;
        String label = ellipsize(font, mark.getString(), p.innerWidth() / 2 - 12);
        int markX = p.left() + p.innerWidth() - font.getWidth(label) - 5;
        int accent = marked ? RED : MUTED;
        InventoryCardPaint.batch(c, () -> {
            c.fill(0, 0, c.getScaledWindowWidth(), c.getScaledWindowHeight(), 0x90000000);
            roundedFill(c, x + 2, y + 4, w - 4, h, 0x99000000);
            roundedFill(c, x, y + 3, w, h - 6, EDGE);
            roundedFill(c, x + 3, y, w - 6, h, EDGE);
            roundedFill(c, x + 1, y + 3, w - 2, h - 6, 0xFF555D81);
            roundedFill(c, x + 3, y + 1, w - 6, h - 3, 0xFF777DA1);
            roundedFill(c, x + 2, y + 4, w - 4, h - 8, 0xFF232A43);
            roundedFill(c, x + 4, y + 2, w - 8, h - 6, 0xFF232A43);
            c.fill(x + 5, y + h - 4, x + w - 5, y + h - 2, 0xFF16192D);
            c.fill(x + w / 2 - 15, y + 1, x + w / 2 + 15, y + 3, LILAC);
            for (int i = 0; i < 5; i++) {
                int grip = y + h / 2 - 10 + i * 5;
                c.fill(x + 3, grip, x + 7, grip + 2, WELL);
                c.fill(x + w - 7, grip, x + w - 3, grip + 2, WELL);
                c.fill(x + 3, grip + 2, x + 7, grip + 3, 0xFF3D4563);
                c.fill(x + w - 7, grip + 2, x + w - 3, grip + 3, 0xFF3D4563);
            }
            int lens = p.left();
            bitmap(c, lens, center - 6, LILAC,
                    "####.........####", "#...............#", "#.....#####.....#", "....##.....##....",
                    "..##...###...##..", ".#....#####....#.", "#.....#####.....#", ".#....#####....#.",
                    "..##...###...##..", "....##.....##....", "#.....#####.....#", "#...............#",
                    "####.........####");
            c.fill(lens + 7, center - 2, lens + 9, center, TEXT);
            roundedFill(c, markX - 17, center - 8, font.getWidth(label) + 22, 16, marked ? 0xFF442337 : WELL);
            bitmap(c, markX - 13, center - 4, accent, "....#....", "..#####..", ".#.....#.", ".#.....#.",
                    "##..#..##", ".#.....#.", ".#.....#.", "..#####..", "....#....");
            socket(c, p, p.left());
            socket(c, p, p.right());
        });
        // Both crops are opaque RGB, drawn 1:1 after the fill batch. / 两幅均为不透明 RGB，合批后按原尺寸裁取。
        int u = (PLATE_WIDTH - p.bayWidth()) / 2;
        c.drawTexture(DEVICES, p.left(), p.plateY(), u, 0, p.bayWidth(), PLATE_HEIGHT, PLATE_WIDTH, PLATE_HEIGHT * 2);
        c.drawTexture(DEVICES, p.right(), p.plateY(), u, PLATE_HEIGHT, p.bayWidth(), PLATE_HEIGHT,
                PLATE_WIDTH, PLATE_HEIGHT * 2);
        c.drawText(font, ellipsize(font, title.getString(), markX - p.left() - 48),
                p.left() + 24, center - 4, TEXT, false);
        c.drawText(font, label, markX, center - 4, accent, false);
    }

    private static void socket(DrawContext c, SeekerConsoleLayout p, int x) {
        int y = p.plateY();
        int h = p.primaryY() - y;
        roundedFill(c, x - 2, y - 2, p.bayWidth() + 4, h + 2, EDGE);
        c.fill(x, y, x + p.bayWidth(), p.primaryY() - 2, WELL);
    }

    static void car(DrawContext c, TextRenderer font, SeekerConsoleLayout p, SeekerConsoleRules.CarStatus status,
                    Text value, int battery) {
        int color = switch (status) {
            case READY, DEPLOYED -> GOLD;
            case NONE -> MUTED;
            case COOLDOWN, SWALLOWED -> RED;
        };
        int right = p.left() + p.bayWidth() - p.captionInset();
        int y = p.plateY() + PLATE_HEIGHT + 5;
        if (battery >= 0) {
            int level = SeekerCctvRules.batteryColor(battery);
            String charge = Text.translatable("screen.sparkdlc.seeker_console.battery", battery).getString();
            right -= font.getWidth(charge);
            c.drawText(font, charge, right, y, level, false);
            right -= 4;
            InventoryCardPaint.batch(c, () -> gauge(c, p.left() + p.bayWidth() - 15, p.plateY() + 7, battery, level));
        }
        caption(c, font, p, p.left(), right, "screen.sparkdlc.seeker_console.car", value, color);
    }

    private static void gauge(DrawContext c, int x, int y, int battery, int color) {
        roundedFill(c, x, y, 11, 34, EDGE);
        c.fill(x + 3, y - 2, x + 8, y, EDGE);
        int lit = SeekerCctvRules.batterySegments(battery);
        for (int i = 0; i < SeekerCctvRules.BATTERY_SEGMENTS; i++) {
            int bottom = y + 31 - 3 * i;
            c.fill(x + 2, bottom - 1, x + 9, bottom + 1, i < lit ? color : 0xFF40465A);
        }
        if (SeekerRules.isBatteryWarning(battery)) {
            c.fill(x, y + 33, x + 11, y + 44, EDGE);
            if (SeekerRules.isBatteryCritical(battery)) {
                bitmap(c, x + 3, y + 35, color, "##.##", "##.##", "##.##", "##.##", ".....", "##.##", "##.##");
            } else {
                bitmap(c, x + 4, y + 35, color, "###", "###", "###", ".#.", "...", ".#.", ".#.");
            }
        }
    }

    static void camera(DrawContext c, TextRenderer font, SeekerConsoleLayout p, Text value, boolean placed) {
        caption(c, font, p, p.right(), p.right() + p.bayWidth() - p.captionInset(),
                "screen.sparkdlc.seeker_console.camera", value, placed ? 0xFFB5B5FF : MUTED);
    }

    private static void caption(DrawContext c, TextRenderer font, SeekerConsoleLayout p, int x, int end,
                                String label, Text value, int color) {
        int y = p.plateY() + PLATE_HEIGHT + 5;
        int start = x + p.captionInset();
        c.drawText(font, ellipsize(font, Text.translatable(label).getString(), end - start), start, y, TEXT, false);
        lines(c, font, font.wrapLines(value, p.bayWidth() - 2 * p.captionInset()), start, y + 21, color, false);
    }

    static void notice(DrawContext c, TextRenderer font, SeekerConsoleLayout p, List<OrderedText> lines,
                       boolean confirm) {
        if (confirm) {
            int x = p.left();
            int y = p.primaryY();
            InventoryCardPaint.batch(c, () -> {
                roundedFill(c, x, y, p.innerWidth(), 29, 0xFF382735);
                roundedOutline(c, x, y, p.innerWidth(), 29, 0xFF935A45);
                bitmap(c, x + 8, y + 10, GOLD, "....#....", "....#....", "...###...", "...#.#...", "..##.##..",
                        "..##.##..", ".#######.", ".###.###.", "#########");
            });
            lines(c, font, lines, x + 24, y + 15, GOLD, false);
        } else {
            lines(c, font, lines, p.x() + p.width() / 2, p.hintY() + Math.min(2, lines.size()) * LINE / 2, MUTED, true);
        }
    }

    static void button(DrawContext c, TextRenderer font, ButtonWidget button, Key key, boolean down) {
        int x = button.getX();
        int y = button.getY();
        int w = button.getWidth();
        int h = button.getHeight();
        boolean enabled = button.active;
        boolean focus = enabled && button.isFocused();
        boolean hot = enabled && (focus || button.isHovered());
        boolean pressed = enabled && down;
        int face = !enabled ? 0xFF282E43 : switch (key) {
            case DRIVE -> GOLD;
            case VIEW -> LILAC;
            case CONFIRM -> RED;
            default -> 0xFF424C6D;
        };
        int fill = InventoryCardPaint.mix(face, pressed ? EDGE : TEXT, pressed ? 0.18 : hot ? 0.24 : 0);
        boolean bright = key == Key.DRIVE || key == Key.VIEW || key == Key.CONFIRM;
        int ink = !enabled ? MUTED : bright ? EDGE : TEXT;
        int top = y + (pressed ? 2 : 0);
        int center = top + h / 2 - 1;
        InventoryCardPaint.batch(c, () -> {
            roundedFill(c, x, y, w, h, hot ? TEXT : EDGE);
            roundedFill(c, x + 1, top + 1, w - 2, h - 4, fill);
            c.fill(x + 2, top + 1, x + w - 2, top + 2, enabled ? 0x54FFFFFF : 0x14FFFFFF);
            if (!pressed) {
                c.fill(x + 2, y + h - 3, x + w - 2, y + h - 1, InventoryCardPaint.mix(face, EDGE, 0.5));
            }
            if (focus) {
                roundedOutline(c, x - 1, y - 1, w + 2, h + 2, TEXT);
            }
            if (!enabled) {
                InventoryCardPaint.padlock(c, x + 6, center - 4, ink, fill);
            } else {
                symbol(c, x + 7, center - 4, key, ink);
            }
        });
        lines(c, font, font.wrapLines(button.getMessage(), w - 20), x + w / 2 + 4, center + 1, ink, true);
    }

    private static void symbol(DrawContext c, int x, int y, Key key, int ink) {
        switch (key) {
            case DRIVE, VIEW -> bitmap(c, x, y + 1, ink, "#...#...", "##..##..", ".##..##.", "..##..##",
                    ".##..##.", "##..##..", "#...#...");
            case RECALL -> bitmap(c, x, y, ink, "...#....", "..##....", ".######.", "########", ".##...##",
                    "..##..##", "...#.##.", "....##..");
            case TABLET -> bitmap(c, x, y, ink, "#######", "#.....#", "#.....#", "#.....#", "#.....#", "#.....#",
                    "#######", "###.###");
            case CLOSE, CANCEL -> bitmap(c, x, y + 1, ink, "#.....#", "##...##", ".##.##.", "..###..", ".##.##.",
                    "##...##", "#.....#");
            case CONFIRM -> InventoryCardPaint.check(c, x + 1, y + 2, ink);
        }
    }

    private static void lines(DrawContext c, TextRenderer font, List<OrderedText> lines, int x, int center,
                              int color, boolean centered) {
        int count = Math.min(2, lines.size());
        int y = center - (count == 2 ? 10 : 4);
        for (int i = 0; i < count; i++) {
            OrderedText line = lines.get(i);
            c.drawText(font, line, centered ? x - font.getWidth(line) / 2 : x, y + i * LINE, color, false);
        }
    }
}
