package dev.caecorthus.sparkdlc.client.gamemode.selfselect;

import org.jetbrains.annotations.Nullable;

/**
 * The geometry of the self-select opening screen, in GUI pixels: one model the screen both draws from and hit-tests
 * against, so a click always lands on what is drawn there. Pure arithmetic (no client class), so the game tests check
 * it on the server for every window size.
 * <p>
 * Departure clock above a route list, a ticket with a fixed illustrated head, and (only for talking seats) a roster
 * and chat. The choice stays above the button while browsing. After the draw its result precedes the list.
 * 自选开局界面的几何（GUI 像素）：绘制与点击共用一份纯算术模型，游戏测试可在服务端检查。发车钟下方是站点式列表、页眉固定的
 * 车票和可交流分组才有的名单与聊天栏。浏览时已选身份留在按钮上方，抽签后结果放到列表之前。整体居中并限制最大尺寸，避免长行。
 */
public final class SelfSelectLayout {
    public static final int ROW = 17;
    /** A single line for the member and their role. / 名字与身份同一行。 */
    public static final int MEMBER_ROW = 12;
    public static final int LINE = 10;
    public static final int HEADER = 26;
    public static final int BUTTON = 20;
    public static final int INPUT = 16;
    public static final int LABEL = 14;
    public static final int BANNER = 32;
    public static final int SCROLLBAR = 5;
    public static final int SHEET_MARGINS = 18;
    public static final int NAME_INSET = 13;
    public static final int NAME_MARGIN = 3;
    public static final int PICK_MARK = 9;
    public static final int MATE_MARK = 14;
    public static final int MARK_GAP = 3;
    public static final int NOTE_PAD = 4;

    static final int MAX_WIDTH = 680;
    static final int MAX_WIDTH_FACTION = 876;
    static final int MAX_HEIGHT = 720;
    public static final int MIN_READER_WIDTH = 148;
    private static final int MIN_LIST_ROWS = 2;
    private static final int MIN_LOG_LINES = 11;

    private SelfSelectLayout() {
    }

    public record Rect(int x, int y, int width, int height) {
        public int right() {
            return x + width;
        }

        public int bottom() {
            return y + height;
        }

        public boolean contains(double px, double py) {
            return px >= x && px < right() && py >= y && py < bottom();
        }

        /** Whether the two share a pixel. / 两者是否有公共像素。 */
        public boolean intersects(Rect other) {
            return x < other.right() && other.x < right() && y < other.bottom() && other.y < bottom();
        }

        /** Whether this lies wholly inside {@code outer}. / 本矩形是否完全位于 {@code outer} 之内。 */
        public boolean inside(Rect outer) {
            return x >= outer.x && y >= outer.y && right() <= outer.right() && bottom() <= outer.bottom();
        }

        /** The part of this inside {@code clip}, or null when there is none. / 本矩形位于 {@code clip} 内的部分；没有则为 null。 */
        public @Nullable Rect clip(Rect clip) {
            int left = Math.max(x, clip.x);
            int top = Math.max(y, clip.y);
            int right = Math.min(right(), clip.right());
            int bottom = Math.min(bottom(), clip.bottom());
            return right > left && bottom > top ? new Rect(left, top, right - left, bottom - top) : null;
        }
    }

    /**
     * What decides the geometry: the window, whether the pick button is there, whether the faction column is there,
     * how many lines the pick or result needs, and how many faction members the roster lists.
     * 决定几何的输入：窗口尺寸、是否有“选这个”按钮、是否有阵营栏、选择或抽签结果所需的行数，以及名单列出的阵营成员数。
     */
    public record Spec(int width, int height, boolean picking, boolean faction, int noteLines, int members) {
    }

    /** The page's fixed notice, scrolling text and separate drag target. / 固定提示、滚动正文与单独的拖动热区。 */
    public record Page(@Nullable Rect notice, Rect text, Rect scrollHit) {
        public int maxScroll(int contentHeight) {
            return Math.max(0, contentHeight - text.height());
        }
    }

    /** The two roster cells share a line, clear of the scrollbar. / 名单两格共用一行，避开滚动条。 */
    public record Cells(Rect name, Rect status) {
    }

    /**
     * The button exists only while picking. The optional note gets up to noteLines lines. Only a talking seat
     * has the six faction boxes. / 仅自选时有按钮。可选说明最多显示 noteLines 行。只有能交流的分组有阵营栏的六个区域。
     */
    public record Frame(Rect bounds, Rect header, Rect column, Rect listView, @Nullable Rect pickButton,
                        @Nullable Rect note, int noteLines, Rect reader, Rect banner, Rect sheet, @Nullable Rect faction,
                        @Nullable Rect rosterLabel, @Nullable Rect roster, @Nullable Rect chatLabel,
                        @Nullable Rect chatLog, @Nullable Rect chatInput) {
        public int measure() {
            return Math.max(24, sheet.width() - SHEET_MARGINS);
        }

        /** Fixed clock room even when the seconds change from 10 to 09. / 秒数从 10 到 09 也不挪动两侧文字。 */
        public Rect clock() {
            return new Rect(header.x() + (header.width() - 56) / 2, header.y(), 56, 21);
        }

        /**
         * Keep a tooltip on its own side when possible. Wider tips clear the fixed ticket head and promotion.
         * 提示尽量留在原栏，宽提示避开固定票头与晋升说明。宽高含内边距。
         */
        public Rect tooltip(int mouseX, int mouseY, int width, int height, int promotionLines) {
            boolean right = faction != null && mouseX >= faction.x();
            Rect side = right ? faction : column;
            int w = clamp(width, 1, bounds.width());
            int x = right ? side.right() - w : side.x();
            int top = w > side.width() ? page(promotionLines).text().y() : side.y();
            int bottom = right ? chatInput.y() - 3 : pickButton == null ? side.bottom() : pickButton.y() - 4;
            int h = clamp(height, 1, Math.max(1, bottom - top));
            int y = mouseY + 12 + h <= bottom ? mouseY + 12 : mouseY - 12 - h;
            return new Rect(x, clamp(y, top, bottom - h), w, h);
        }

        /** A different role may need a promotion notice. Only the text viewport changes. / 晋升提示随身份变化，只影响正文视口。 */
        public Page page(int promotionLines) {
            int h = promotionLines > 0 ? Math.min(promotionLines * LINE + 6, Math.max(0, sheet.height() - 60)) : 0;
            Rect notice = h > 0 ? new Rect(sheet.x(), sheet.y(), sheet.width(), h) : null;
            int y = sheet.y() + h + 5;
            int height = Math.max(1, sheet.bottom() - y - 4);
            return new Page(notice, new Rect(sheet.x() + 8, y, measure(), height),
                    new Rect(sheet.right() - 7, y, SCROLLBAR, height));
        }
    }

    public static Frame frame(Spec spec) {
        boolean narrow = spec.width() < 380;
        boolean compact = spec.width() < 540 || spec.height() < 300;
        int margin = narrow ? 4 : compact ? 6 : 12;
        int gap = narrow ? 4 : compact ? 6 : 10;
        int width = clamp(spec.width() - 2 * margin, 1, spec.faction() ? MAX_WIDTH_FACTION : MAX_WIDTH);
        int height = clamp(spec.height() - 2 * margin, 1, MAX_HEIGHT);
        int x = (spec.width() - width) / 2;
        int y = (spec.height() - height) / 2;
        Rect bounds = new Rect(x, y, width, height);
        Rect header = new Rect(x, y, width, Math.min(HEADER, height / 3));
        int bodyY = header.bottom() + gap;
        int bodyHeight = Math.max(1, bounds.bottom() - bodyY);

        // The side columns take a share within their limits. At 320 px the ticket still takes 148 px.
        // 两侧栏按比例取宽并设上限；320 像素宽时车票仍有 148 像素。
        int listWidth = spec.faction() ? clamp(width * 22 / 100, 68, 160) : clamp(width * 26 / 100, 80, 166);
        int factionWidth = spec.faction() ? clamp(width * 28 / 100, 88, 214) : 0;
        int readerWidth = Math.max(1, width - listWidth - factionWidth - gap * (spec.faction() ? 2 : 1));
        Rect column = new Rect(x, bodyY, listWidth, bodyHeight);
        Rect reader = new Rect(column.right() + gap, bodyY, readerWidth, bodyHeight);
        Rect banner = new Rect(reader.x(), bodyY, readerWidth, BANNER);
        Rect sheet = new Rect(reader.x(), banner.bottom(), readerWidth, Math.max(1, bodyHeight - BANNER));

        // Both states of the pick reserve the same space. Even an unusually long result leaves two rows visible.
        // 已选与未选预留相同的空间。即使抽签结果特别长，也给列表留下两行。
        int top = bodyY;
        int bottom = column.bottom();
        Rect pickButton = null;
        if (spec.picking()) {
            pickButton = new Rect(x, bottom - BUTTON, listWidth, BUTTON);
            bottom = pickButton.y() - 4;
        }
        int available = bottom - top - MIN_LIST_ROWS * ROW - 4 - 2 * NOTE_PAD;
        int lines = clamp(spec.noteLines(), 0, Math.max(0, available / LINE));
        Rect note = null;
        if (lines > 0) {
            int noteHeight = lines * LINE + 2 * NOTE_PAD;
            note = new Rect(x, spec.picking() ? bottom - noteHeight : top, listWidth, noteHeight);
            if (spec.picking()) {
                bottom = note.y() - 4;
            } else {
                top = note.bottom() + 4;
            }
        }
        Rect listView = new Rect(x, top, listWidth, Math.max(1, bottom - top));

        if (!spec.faction()) {
            return new Frame(bounds, header, column, listView, pickButton, note, lines, reader, banner, sheet,
                    null, null, null, null, null, null);
        }
        // Bound the roster in whole rows: at 427x240 three people and eleven lines of chat fit together.
        // 名单按整行限高：427x240 下三名成员与十一行聊天可以同时显示。
        Rect faction = new Rect(reader.right() + gap, bodyY, factionWidth, bodyHeight);
        int fx = faction.x();
        Rect chatInput = new Rect(fx, faction.bottom() - INPUT, factionWidth, INPUT);
        int shared = bodyHeight - 2 * LABEL - INPUT - 6;
        int limit = Math.max(1, Math.min(shared - MIN_LOG_LINES * LINE, shared / 2) / MEMBER_ROW);
        int rosterHeight = clamp(spec.members(), 1, limit) * MEMBER_ROW;
        Rect rosterLabel = new Rect(fx, bodyY, factionWidth, LABEL);
        Rect roster = new Rect(fx, rosterLabel.bottom(), factionWidth, rosterHeight);
        Rect chatLabel = new Rect(fx, roster.bottom() + 3, factionWidth, LABEL);
        Rect chatLog = new Rect(fx, chatLabel.bottom(), factionWidth, Math.max(1, chatInput.y() - 3 - chatLabel.bottom()));
        return new Frame(bounds, header, column, listView, pickButton, note, lines, reader, banner, sheet,
                faction, rosterLabel, roster, chatLabel, chatLog, chatInput);
    }

    // ================================================================ list rows / 列表行

    public static int maxListScroll(Frame frame, int rows) {
        return Math.max(0, rows * ROW - frame.listView().height());
    }

    /** Row {@code index} at {@code scroll}, not clipped to the list view. / 第 {@code index} 行在 {@code scroll} 下的位置，未按列表视口裁剪。 */
    public static Rect row(Frame frame, int index, int scroll) {
        Rect view = frame.listView();
        return new Rect(view.x(), view.y() + index * ROW - scroll, view.width(), ROW);
    }

    /**
     * Right edge of the rows: the list view's, less the scrollbar's gutter when the list scrolls.
     * 各行的右缘：列表视口的右缘；列表可滚动时再减去滚动条的槽宽。
     */
    public static int rowRight(Frame frame, int rows) {
        return frame.listView().right() - (maxListScroll(frame, rows) > 0 ? SCROLLBAR : 0);
    }

    /** The scrollbar's gutter of the list, null when the list does not scroll. / 列表滚动条的槽；列表不可滚动时为 null。 */
    public static @Nullable Rect listScrollbar(Frame frame, int rows) {
        Rect view = frame.listView();
        return maxListScroll(frame, rows) > 0
                ? new Rect(view.right() - SCROLLBAR, view.y(), SCROLLBAR, view.height()) : null;
    }

    /**
     * Width left for a row's name: from after the station marker to the row's right edge, less the badges
     * ({@code chipWidth}, 0 for none) and its gap.
     * 留给行内名字的宽度：自站点标记之后到行右缘，再减去徽记（{@code chipWidth}，没有则为 0）及其间隔。
     */
    public static int nameRoom(Frame frame, int rows, int chipWidth) {
        return Math.max(0, rowRight(frame, rows) - NAME_MARGIN - (chipWidth > 0 ? chipWidth + MARK_GAP : 0)
                - (frame.listView().x() + NAME_INSET));
    }

    /**
     * The row under the pointer, -1 for none; only the part of a row inside the list view counts, and the scrollbar's
     * gutter belongs to no row. 指针下的行，没有则为 -1；只有位于列表视口内的部分才算，滚动条的槽不属于任何行。
     */
    public static int rowAt(Frame frame, int rows, int scroll, double mouseX, double mouseY) {
        Rect view = frame.listView();
        if (!view.contains(mouseX, mouseY) || mouseX >= rowRight(frame, rows)) {
            return -1;
        }
        int index = Math.floorDiv((int) Math.floor(mouseY) - view.y() + scroll, ROW);
        return index >= 0 && index < rows ? index : -1;
    }

    /** The scroll nearest to {@code scroll} that shows row {@code index} whole. / 距 {@code scroll} 最近且能完整显示第 {@code index} 行的滚动量。 */
    public static int reveal(Frame frame, int rows, int index, int scroll) {
        int top = index * ROW;
        int next = scroll;
        if (top < next) {
            next = top;
        } else if (top + ROW > next + frame.listView().height()) {
            next = top + ROW - frame.listView().height();
        }
        return clamp(next, 0, maxListScroll(frame, rows));
    }

    /**
     * The list's scroll after a sync. The row being read is brought back into view when the sync moved it (another
     * index: a re-deal reordered the offer), replaced it, or changed the view's size; otherwise the player's own
     * scrolling is left alone, so a faction member's pick does not pull the list back.
     * 一次同步之后列表的滚动量。同步让正在阅读的行换了位置（下标变了：重新发牌打乱了名单）、换了内容，或改变了视口大小时，把该行
     * 带回视口内；其余情况不动玩家自己的滚动，因此阵营成员的一次选择不会把列表拉回去。
     */
    public static int settle(@Nullable Frame before, Frame after, int rows, int selectedBefore, int selected,
                             boolean subjectChanged, int scroll) {
        boolean reveal = selected >= 0 && (subjectChanged || selected != selectedBefore || before == null
                || before.listView().height() != after.listView().height());
        return reveal ? reveal(after, rows, selected, scroll) : clamp(scroll, 0, maxListScroll(after, rows));
    }

    /**
     * The list's scroll that puts the middle of its scrollbar thumb ({@code thumb} px tall) under the pointer.
     * 让列表滚动条滑块（高 {@code thumb} 像素）的中点位于指针处的滚动量。
     */
    public static int listScrollAt(Frame frame, int rows, int thumb, double mouseY) {
        Rect view = frame.listView();
        double fraction = (mouseY - view.y() - thumb / 2.0) / Math.max(1, view.height() - thumb);
        return (int) Math.round(Math.max(0, Math.min(1, fraction)) * maxListScroll(frame, rows));
    }

    // ================================================================ faction column / 阵营栏

    public static int maxRosterScroll(Frame frame, int members) {
        return frame.roster() == null ? 0 : Math.max(0, members * MEMBER_ROW - frame.roster().height());
    }

    /** Roster row {@code index} at {@code scroll}, not clipped. / 名单第 {@code index} 行在 {@code scroll} 下的位置，未裁剪。 */
    public static Rect member(Frame frame, int index, int scroll) {
        Rect view = frame.roster();
        return new Rect(view.x(), view.y() + index * MEMBER_ROW - scroll, view.width(), MEMBER_ROW);
    }

    /** Short statuses lend room to long names. A long status still leaves the name legible.
     * 短状态给长名字让位，长状态也留出读名字的空间。 */
    public static Cells cells(Frame frame, int members, Rect row, int statusWidth) {
        int end = row.right() - 2 - (maxRosterScroll(frame, members) > 0 ? SCROLLBAR : 0);
        int width = clamp(statusWidth, 1, (end - row.x()) * 3 / 5);
        return new Cells(new Rect(row.x() + 2, row.y(), end - width - row.x() - 6, row.height()),
                new Rect(end - width, row.y(), width, row.height()));
    }

    /** Whole chat lines the log shows at once. / 聊天记录一次能完整显示的行数。 */
    public static int chatLines(Frame frame) {
        return frame.chatLog() == null ? 0 : Math.max(1, frame.chatLog().height() / LINE);
    }

    /** How many lines the chat log can be scrolled back from its newest line. / 聊天记录从最新一行最多可回滚的行数。 */
    public static int maxChatScroll(Frame frame, int lines) {
        return Math.max(0, lines - chatLines(frame));
    }

    static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
