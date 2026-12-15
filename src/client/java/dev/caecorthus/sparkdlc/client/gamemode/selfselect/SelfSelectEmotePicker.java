package dev.caecorthus.sparkdlc.client.gamemode.selfselect;

import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectChatLog.Caption;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectLayout.Frame;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectLayout.Picker;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectLayout.Rect;
import dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPaint;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectEmote;
import java.util.List;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;

/** The face in the footer, the picker and the server-confirmed emotes above the conversation.
 * 底栏的笑脸、向上展开的表情盘和对话上方弹出的回传表情。 */
final class SelfSelectEmotePicker {
    private static final String KEY = "screen.sparkdlc.self_select.";
    private static final int NIGHT = 0xFF101C28;
    private static final int SLATE = 0xFF213649;
    private static final int RULE = 0xFF364D61;
    private static final int MUTED = 0xFF9DB6C9;
    private static final int AMBER = 0xFFFFC96A;
    private static final int YELLOW = 0xFFFFF34F;
    private static final int MINT = 0xFF75EAC1;
    private static final int TICK_MS = 50;
    private int focus = -1;

    boolean open() {
        return focus >= 0;
    }

    void toggle() {
        focus = open() ? -1 : SelfSelectEmote.LET_ME_PICK.id();
    }

    void close() {
        focus = -1;
    }

    SelfSelectEmote focused() {
        return SelfSelectEmote.byId(focus);
    }

    void move(int dx, int dy) {
        focus = Picker.move(focus, dx, dy);
    }

    void step(int delta) {
        focus = Math.floorMod(focus + delta, Picker.COLUMNS * Picker.ROWS);
    }

    // Only an actual pointer movement changes keyboard focus. / 鼠标真的移动时才接管键盘焦点。
    void hover(int cell) {
        if (cell >= 0) {
            focus = cell;
        }
    }

    static String numberLabel(int number) {
        return Text.translatable(KEY + "mate.number", number).getString();
    }

    void drawLauncher(DrawContext c, TextRenderer font, Frame frame, boolean enabled, boolean hovered) {
        Rect face = frame.launcher();
        Rect key = frame.launcherKey();
        int color = !enabled ? MUTED : open() ? MINT : AMBER;
        // One continuous button. The killers' footer has no text well or caret.
        // 整块底栏是一个按钮。杀手没有输入槽或光标。
        int field = open() ? 0xFF153B36 : hovered ? 0xFF30495C : SLATE;
        int left = frame.chatInput() == null ? frame.faction().x() : key.x();
        ExpressPaint.roundedFill(c, left, face.y(), face.right() - left, face.height(), field);
        if (frame.chatInput() == null) {
            for (int i = 0; i < 3; i++) {
                int y = face.y() + (open() ? 6 + i : 9 - i);
                c.fill(left + 5 + i, y, left + 10 - i, y + 1, color);
            }
            c.drawText(font, Text.translatable(KEY + (open() ? "emotes.close" : "emotes")),
                    left + 13, face.y() + 4, color, false);
        }
        ExpressPaint.roundedFill(c, key.x(), key.y() + 1, key.width(), key.height() - 2, NIGHT);
        ExpressPaint.roundedOutline(c, key.x(), key.y() + 1, key.width(), key.height() - 2, hovered || open() ? color : RULE);
        c.drawText(font, "B", key.x() + (key.width() - font.getWidth("B")) / 2, key.y() + 4, color, false);

        int x = face.x();
        int y = face.y();
        c.fill(x + 4, y + 2, x + 12, y + 14, color);
        c.fill(x + 2, y + 4, x + 14, y + 12, color);
        c.fill(x + 5, y + 5, x + 6, y + 8, NIGHT);
        c.fill(x + 10, y + 5, x + 11, y + 8, NIGHT);
        c.fill(x + 5, y + 9, x + 6, y + 10, NIGHT);
        c.fill(x + 10, y + 9, x + 11, y + 10, NIGHT);
        c.fill(x + 6, y + 10, x + 10, y + 11, NIGHT);
    }

    void drawTray(DrawContext c, TextRenderer font, Picker picker, boolean enabled, Caption caption) {
        Rect panel = picker.panel();
        ExpressPaint.roundedFill(c, panel.x(), panel.y(), panel.width(), panel.height(), NIGHT);
        ExpressPaint.roundedOutline(c, panel.x(), panel.y(), panel.width(), panel.height(), RULE);
        int ink = enabled ? MINT : MUTED;
        for (int id = 0; id < Picker.COLUMNS * Picker.ROWS; id++) {
            Rect cell = picker.cell(id);
            Rect label = picker.label(id);
            if (id == focus) {
                c.fill(cell.x(), cell.y(), cell.right(), cell.bottom(), ink);
                c.fill(cell.x() + 1, cell.y() + 1, cell.right() - 1, cell.bottom() - 1, SLATE);
                // On a 21 px key the label nearly touches both sides. Open the ring alongside the word.
                // 21 像素宽的按键内文字几乎贴边，焦点框在文字两侧留空。
                if (label.width() < 22) {
                    c.fill(cell.x(), label.y() - 1, cell.right(), cell.bottom() - 1, SLATE);
                }
            }
            int x = cell.x() + (cell.width() - 16) / 2;
            int y = label.y() - 17;
            SelfSelectEmoteArt.draw(c, id, x, y, 16);
            if (!enabled) {
                c.fill(x, y, x + 16, y + 16, 0xAD263342);
            }
            String key = SelfSelectEmote.byId(id).key();
            String word = Text.translatable(KEY + "short." + key).getString();
            if (font.getWidth(word) >= label.width()) {
                word = Text.translatable(KEY + "compact." + key).getString();
            }
            c.drawText(font, word, label.x() + (label.width() - font.getWidth(word)) / 2, label.y(),
                    id == focus ? ink : MUTED, false);
        }
        Rect box = picker.caption();
        int divider = (picker.grid().bottom() + box.y()) / 2;
        c.fill(box.x(), divider, box.right(), divider + 1, RULE);
        // Reflow an unusually long translation before scaling it. Never cut off the requested role.
        // 超长译文先重新换行再缩放，保留完整的请求身份名。
        int lineHeight = SelfSelectLayout.LINE;
        List<Caption> lines = caption.wrap(box.width(), font::getWidth);
        float scale = 1;
        if (lines.size() * lineHeight > box.height()) {
            scale = 0.8f;
            lines = caption.wrap((int) (box.width() / scale), font::getWidth);
            scale = Math.min(scale, box.height() / (float) (lines.size() * lineHeight));
        }
        c.getMatrices().push();
        c.getMatrices().translate(box.x(), box.y(), 0);
        c.getMatrices().scale(scale, scale, 1);
        int y = ((int) (box.height() / scale) - lines.size() * lineHeight) / 2 + 1;
        for (Caption line : lines) {
            drawCaption(c, font, line, ((int) (box.width() / scale) - font.getWidth(line.text())) / 2, y);
            y += lineHeight;
        }
        c.getMatrices().pop();
    }

    /** The preview and every wrapped part of an echo share one palette. / 预览与回传的每一行共用配色。 */
    static void drawCaption(DrawContext c, TextRenderer font, Caption line, int x, int y) {
        var span = line.role();
        String text = line.text();
        if (span != null) {
            String before = text.substring(0, span.start());
            String role = text.substring(span.start(), span.end());
            c.drawText(font, before, x, y, YELLOW, false);
            x += font.getWidth(before);
            c.drawText(font, role, x, y, 0xFF000000 | span.rgb(), false);
            x += font.getWidth(role);
            text = text.substring(span.end());
        }
        c.drawText(font, text, x, y, YELLOW, false);
    }

    /** Every echo gets a slot, including two in a row from the same player. The tag still identifies a sender
     * scrolled out of the roster. No hit targets, even when the tray is up.
     * 每个回传都有位置，同一人连发也各自弹出。即使名单已滚走，名签仍标明发送者。弹出层不接收点击。 */
    static void drawPops(DrawContext c, TextRenderer font, Frame frame, int above, long now) {
        var recent = SelfSelectClient.emotes().recent(now, TICK_MS * SelfSelectEmoteArt.POP_TICKS);
        if (recent.isEmpty()) {
            return;
        }
        Rect space = SelfSelectLayout.popSpace(frame, above);
        if (space.inside(frame.rosterLabel())) {
            c.fill(space.x(), space.y(), space.right(), space.bottom(), 0xFF000000);
        }
        for (int i = 0; i < recent.size(); i++) {
            var line = recent.get(i);
            Rect slot = SelfSelectLayout.pop(space, i, recent.size());
            float age = (now - line.arrivedMillis()) / (float) TICK_MS;
            int alpha = Math.round(255 * SelfSelectEmoteArt.popAlpha(age));
            if (alpha < 5) {
                continue;
            }
            boolean beside = slot.height() == SelfSelectLayout.LABEL && slot.width() >= 42;
            int tag = slot.height() >= 28 && slot.width() >= 24 ? 12 : 0;
            int spriteWidth = beside ? 16 : slot.width();
            int cx = slot.x() + spriteWidth / 2;
            int baseline = slot.bottom() - tag;
            // At its peak the sprite is 48 square and rises at most eight pixels.
            // 最大图案为 48 像素见方，另留最多八像素的上飘空间。
            float scale = Math.min(1, Math.min((spriteWidth / 2) / 24f, (slot.height() - tag) / 56f));
            c.getMatrices().push();
            c.getMatrices().translate(cx, baseline, 0);
            c.getMatrices().scale(scale, scale, 1);
            int radius = Math.round(16 * SelfSelectEmoteArt.popScale(age));
            SelfSelectEmoteArt.drawPop(c, line.emote().id(), 0, -Math.max(20, radius), age);
            c.getMatrices().pop();
            if (tag > 0 || beside) {
                String sender = SelfSelectChatLog.sender(line.name(), line.number(), SelfSelectEmotePicker::numberLabel);
                int room = slot.width() - (beside ? spriteWidth : 0) - 6;
                String label = SelfSelectChatLog.ellipsize(sender, room, font::getWidth);
                OrderedText text = OrderedText.styledForwardsVisitedString(label, Style.EMPTY);
                int width = font.getWidth(text);
                int x = beside ? slot.x() + spriteWidth + 2 : cx - width / 2;
                int y = beside ? slot.y() + 1 : baseline;
                c.fill(x - 2, y, x + width + 2, y + 12, alpha << 24 | NIGHT & 0xFFFFFF);
                c.drawText(font, text, x, y + 2, alpha << 24 | (line.self() ? MINT : AMBER) & 0xFFFFFF, false);
            }
        }
    }
}
