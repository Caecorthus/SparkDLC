package dev.caecorthus.sparkdlc.client.gamemode.selfselect;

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

    static String caption(SelfSelectEmote emote, String role) {
        return role.isEmpty() || !emote.namesRole() ? Text.translatable(emote.translationKey()).getString()
                : Text.translatable(emote.roleTranslationKey(), role).getString();
    }

    void drawLauncher(DrawContext c, TextRenderer font, Frame frame, boolean enabled, boolean hovered) {
        Rect face = frame.launcher();
        Rect key = frame.launcherKey();
        int color = !enabled ? MUTED : open() ? MINT : AMBER;
        int field = (hovered && enabled) || open() ? SLATE : NIGHT;
        if (frame.chatInput() == null) {
            Rect side = frame.faction();
            ExpressPaint.roundedFill(c, side.x(), face.y(), side.width(), face.height(), field);
            c.drawText(font, Text.translatable(KEY + "emotes"), side.x() + 4, face.y() + 4, color, false);
        }
        ExpressPaint.roundedFill(c, key.x(), key.y() + 1, key.width(), key.height() - 2, field);
        ExpressPaint.roundedOutline(c, key.x(), key.y() + 1, key.width(), key.height() - 2, hovered ? color : RULE);
        c.drawText(font, "B", key.x() + (key.width() - font.getWidth("B")) / 2, key.y() + 4, color, false);

        int x = face.x();
        int y = face.y();
        ExpressPaint.roundedFill(c, x, y, 16, 16, field);
        c.fill(x + 4, y + 2, x + 12, y + 14, color);
        c.fill(x + 2, y + 4, x + 14, y + 12, color);
        c.fill(x + 5, y + 5, x + 6, y + 8, NIGHT);
        c.fill(x + 10, y + 5, x + 11, y + 8, NIGHT);
        c.fill(x + 5, y + 9, x + 6, y + 10, NIGHT);
        c.fill(x + 10, y + 9, x + 11, y + 10, NIGHT);
        c.fill(x + 6, y + 10, x + 10, y + 11, NIGHT);
    }

    void drawTray(DrawContext c, TextRenderer font, Picker picker, boolean enabled, String role) {
        Rect panel = picker.panel();
        ExpressPaint.roundedFill(c, panel.x(), panel.y(), panel.width(), panel.height(), NIGHT);
        ExpressPaint.roundedOutline(c, panel.x(), panel.y(), panel.width(), panel.height(), RULE);
        int ink = enabled ? AMBER : MUTED;
        for (int id = 0; id < Picker.COLUMNS * Picker.ROWS; id++) {
            Rect cell = picker.cell(id);
            if (id == focus) {
                c.fill(cell.x(), cell.y(), cell.right(), cell.bottom(), ink);
                c.fill(cell.x() + 1, cell.y() + 1, cell.right() - 1, cell.bottom() - 1, SLATE);
            }
            int x = cell.x() + (cell.width() - 16) / 2;
            int y = cell.y() + (cell.height() - (picker.hasLabels() ? 26 : 16)) / 2;
            SelfSelectEmoteArt.draw(c, id, x, y, 16);
            if (!enabled) {
                c.fill(x, y, x + 16, y + 16, 0xAD263342);
            }
            if (picker.hasLabels()) {
                String key = KEY + "short." + SelfSelectEmote.byId(id).key();
                String label = SelfSelectChatLog.ellipsize(Text.translatable(key).getString(), cell.width() - 4,
                        font::getWidth);
                c.drawText(font, label, cell.x() + (cell.width() - font.getWidth(label)) / 2, y + 18,
                        id == focus ? ink : MUTED, false);
            }
        }
        Rect box = picker.caption();
        c.fill(box.x(), box.y() - 1, box.right(), box.y(), RULE);
        List<String> lines = SelfSelectChatLog.wrap(caption(focused(), role), box.width(), font::getWidth);
        int count = Math.min(lines.size(), box.height() / SelfSelectLayout.LINE);
        int y = box.y() + (box.height() - count * SelfSelectLayout.LINE) / 2 + 1;
        for (int i = 0; i < count; i++) {
            String text = lines.get(i);
            if (i == count - 1 && lines.size() > count) {
                text = SelfSelectChatLog.ellipsize(text + "…", box.width(), font::getWidth);
            }
            c.drawText(font, text, box.x() + (box.width() - font.getWidth(text)) / 2, y, ink, false);
            y += SelfSelectLayout.LINE;
        }
    }

    /** Every echo gets a slot, including two in a row from the same player. The tag still identifies a sender
     * scrolled out of the roster. No hit targets, even when the tray is up.
     * 每个回传都有位置，同一人连发也各自弹出。即使名单已滚走，名签仍标明发送者。弹出层不接收点击。 */
    static void drawPops(DrawContext c, TextRenderer font, Frame frame, int above, long now) {
        var recent = SelfSelectClient.emotes().recent(now, TICK_MS * SelfSelectEmoteArt.POP_TICKS);
        for (int i = 0; i < recent.size(); i++) {
            var line = recent.get(i);
            Rect slot = SelfSelectLayout.pop(frame, above, i, recent.size());
            float age = (now - line.arrivedMillis()) / (float) TICK_MS;
            int alpha = Math.round(255 * SelfSelectEmoteArt.popAlpha(age));
            if (alpha < 5) {
                continue;
            }
            int tag = slot.height() >= 28 && slot.width() >= 20 ? 12 : 0;
            int cx = slot.x() + slot.width() / 2;
            int baseline = slot.bottom() - tag;
            // At its peak the sprite is 48 square and rises at most eight pixels.
            // 最大图案为 48 像素见方，另留最多八像素的上飘空间。
            float scale = Math.min(1, Math.min((slot.width() / 2) / 24f, (slot.height() - tag) / 56f));
            c.getMatrices().push();
            c.getMatrices().translate(cx, baseline, 0);
            c.getMatrices().scale(scale, scale, 1);
            SelfSelectEmoteArt.drawPop(c, line.emote().id(), 0, -24, age);
            c.getMatrices().pop();
            if (tag > 0) {
                String sender = SelfSelectChatLog.sender(line.name(), line.number(), SelfSelectEmotePicker::numberLabel);
                String label = SelfSelectChatLog.ellipsize(sender, slot.width() - 6, font::getWidth);
                OrderedText text = OrderedText.styledForwardsVisitedString(label, Style.EMPTY);
                int width = font.getWidth(text);
                int x = cx - width / 2;
                c.fill(x - 2, baseline, x + width + 2, slot.bottom(), alpha << 24 | NIGHT & 0xFFFFFF);
                c.drawText(font, text, x, baseline + 2, alpha << 24 | (line.self() ? MINT : AMBER) & 0xFFFFFF, false);
            }
        }
    }
}
