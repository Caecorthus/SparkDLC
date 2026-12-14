package dev.caecorthus.sparkdlc.client.gamemode.selfselect;

import org.jetbrains.annotations.Nullable;

/**
 * The geometry of the self-select opening screen, in GUI pixels: one model the screen both draws from and hit-tests
 * against, so a click always lands on what is drawn there. Pure arithmetic (no client class), so the game tests check
 * it on the server for every window size.
 * <p>
 * A header strip across the top, then columns of equal height: the list column on the left (rows, and under them the
 * pick button while picks are open and a short note), the reader in the middle (a brass panel around the guide's
 * paper sheet) and, for a seat that talks, the faction column on the right (roster above, chat log and input line
 * below). The block is centred and capped so a line of the guide never grows unreadably long on a large window.
 * <p>
 * 自选开局界面的几何（GUI 像素）：界面的绘制与点击判定共用这一份模型，因此点击总是落在画在那里的东西上。纯算术（不含客户端类），
 * 游戏测试可以在服务端对各种窗口尺寸进行检查。顶部一条标题带，其下是等高的几栏：左侧列表栏（各行；选择开放时其下有“选这个”按钮
 * 以及一小段说明）、中间阅读栏（黄铜面板包着指南的纸页），可交流的分组在右侧还有阵营栏（上为名单，下为聊天记录与输入行）。整体
 * 居中并限制最大尺寸，大窗口下指南的一行不会长到难以阅读。
 */
public final class SelfSelectLayout {
    /** Height of a list row (a caption or a tab). / 列表行（标题或标签）的高度。 */
    public static final int ROW = 16;
    /** Height of a roster row: the name line and the role line. / 名单行高度：名字一行、身份一行。 */
    public static final int MEMBER_ROW = 22;
    /** Height of a line of small text (the note, the chat log). / 小字行高（说明、聊天记录）。 */
    public static final int LINE = 10;
    public static final int HEADER = 26;
    public static final int BUTTON = 18;
    public static final int INPUT = 14;
    /** Height of a caption inside the faction column. / 阵营栏内标题的高度。 */
    public static final int LABEL = 12;
    /** Inset of a panel's content from its outer edge. / 面板内容距外沿的缩进。 */
    public static final int PAD = 4;
    /** Inset of the paper sheet inside the reader panel. / 纸页在阅读面板内的缩进。 */
    public static final int SHEET_INSET = 5;
    /** The sheet's text column is this much narrower than the sheet (the guide's 11 px margins). / 纸页版心比纸页窄的量（指南两侧各 11 像素）。 */
    public static final int SHEET_MARGINS = 22;
    public static final int GAP = 4;
    /** Width kept free at the right of a scrolling list for its scrollbar. / 可滚动列表右侧为滚动条留出的宽度。 */
    public static final int SCROLLBAR = 5;
    /** A row's name starts this far from the row's left edge (after the gem). / 行内名字距行左缘的距离（宝石之后）。 */
    public static final int NAME_INSET = 14;
    /** Room kept between a row's name (or its chip) and the row's right edge. / 行内名字（或徽记）与行右缘之间的留白。 */
    public static final int NAME_MARGIN = 3;

    static final int MAX_WIDTH = 700;
    static final int MAX_WIDTH_FACTION = 920;
    static final int MAX_HEIGHT = 720;
    /** The reader is never narrower than this while the window allows it. / 只要窗口允许，阅读栏不会比这更窄。 */
    public static final int MIN_READER_WIDTH = 150;
    private static final int MIN_LIST_COLUMN = 72;
    private static final int MIN_FACTION_COLUMN = 96;
    private static final int MIN_LIST_ROWS = 2;
    private static final int MIN_LOG_LINES = 3;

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
     * how many note lines the list column wants under its rows, and how many faction members the roster lists.
     * 决定几何的输入：窗口尺寸、是否有“选这个”按钮、是否有阵营栏、列表栏在各行之下想要的说明行数，以及名单列出的阵营成员数。
     */
    public record Spec(int width, int height, boolean picking, boolean faction, int noteLines, int members) {
    }

    /**
     * Every box of the screen. {@code pickButton} is null when nothing can be picked, {@code note} when no note line
     * fits or none was asked for ({@code noteLines} is how many were granted), and the five faction boxes are null
     * for a seat that does not talk.
     * 界面上的每个区域。没有可选内容时 {@code pickButton} 为 null；没有说明或放不下时 {@code note} 为 null（{@code noteLines}
     * 为实际给出的行数）；不可交流的分组没有阵营栏，其五个区域均为 null。
     */
    public record Frame(Rect bounds, Rect header, Rect column, Rect listView, @Nullable Rect pickButton,
                        @Nullable Rect note, int noteLines, Rect reader, Rect sheet, @Nullable Rect faction,
                        @Nullable Rect rosterLabel, @Nullable Rect roster, @Nullable Rect chatLabel,
                        @Nullable Rect chatLog, @Nullable Rect chatInput) {
        /** Width the guide's body is typeset to. / 指南正文的排版宽度。 */
        public int measure() {
            return Math.max(24, sheet.width() - SHEET_MARGINS);
        }
    }

    public static Frame frame(Spec spec) {
        int margin = spec.width() < 480 || spec.height() < 270 ? 4 : 8;
        int width = clamp(spec.width() - 2 * margin, 1, spec.faction() ? MAX_WIDTH_FACTION : MAX_WIDTH);
        int height = clamp(spec.height() - 2 * margin, 1, MAX_HEIGHT);
        int x = (spec.width() - width) / 2;
        int y = (spec.height() - height) / 2;
        Rect bounds = new Rect(x, y, width, height);

        int headerHeight = Math.min(HEADER, height / 3);
        Rect header = new Rect(x, y, width, headerHeight);
        int bodyY = y + headerHeight + GAP;
        int bodyHeight = Math.max(1, y + height - bodyY);

        // Columns: the side columns take a share of the width within their limits and give some back when the
        // reader would be too narrow to read.
        // 各栏：两侧栏在各自限度内按比例取宽度；阅读栏窄到难以阅读时再让出一些。
        int gaps = GAP * (spec.faction() ? 2 : 1);
        int listWidth = clamp(Math.round(width * 0.24F), 88, 168);
        int factionWidth = spec.faction() ? clamp(Math.round(width * 0.28F), 112, 220) : 0;
        int lack = MIN_READER_WIDTH - (width - listWidth - factionWidth - gaps);
        if (lack > 0) {
            int give = clamp(spec.faction() ? lack / 2 : lack, 0, listWidth - MIN_LIST_COLUMN);
            listWidth -= give;
            lack -= give;
            if (spec.faction()) {
                give = clamp(lack, 0, factionWidth - MIN_FACTION_COLUMN);
                factionWidth -= give;
                lack -= give;
            }
            listWidth -= clamp(lack, 0, listWidth - MIN_LIST_COLUMN);
        }
        int readerWidth = width - listWidth - factionWidth - gaps;
        if (readerWidth < 40) {
            // A window too small to be used: keep every box at least one pixel wide. / 小到无法使用的窗口：保证每个区域至少一像素宽。
            int usable = Math.max(3, width - gaps);
            listWidth = Math.max(1, usable * 3 / 10);
            factionWidth = spec.faction() ? Math.max(1, usable * 3 / 10) : 0;
            readerWidth = Math.max(1, usable - listWidth - factionWidth);
        }

        Rect column = new Rect(x, bodyY, listWidth, bodyHeight);
        Rect reader = new Rect(column.right() + GAP, bodyY, readerWidth, bodyHeight);
        Rect sheet = inset(reader, SHEET_INSET);

        // The list column, from its bottom edge up: the note, the pick button, then the rows take the rest.
        // 列表栏自底向上：说明、“选这个”按钮，剩下的都给各行。
        Rect inner = inset(column, PAD);
        int buttonRoom = spec.picking() ? BUTTON + 3 : 0;
        int lines = Math.max(0, spec.noteLines());
        while (lines > 0 && inner.height() - buttonRoom - (lines * LINE + 3) < MIN_LIST_ROWS * ROW) {
            lines--;
        }
        int cursor = inner.bottom();
        Rect note = null;
        if (lines > 0) {
            note = new Rect(inner.x(), cursor - lines * LINE, inner.width(), lines * LINE);
            cursor = note.y() - 3;
        }
        Rect pickButton = null;
        if (spec.picking()) {
            pickButton = new Rect(inner.x(), cursor - BUTTON, inner.width(), BUTTON);
            cursor = pickButton.y() - 3;
        }
        Rect listView = new Rect(inner.x(), inner.y(), inner.width(), Math.max(1, cursor - inner.y()));

        if (!spec.faction()) {
            return new Frame(bounds, header, column, listView, pickButton, note, lines, reader, sheet,
                    null, null, null, null, null, null);
        }
        // The faction column: roster caption and rows, chat caption, the log, and the input line at the bottom. The
        // roster takes what it needs up to half of what the two share; the log keeps at least three lines.
        // 阵营栏：名单标题与各行、聊天标题、聊天记录，输入行在最下。名单按需取用，至多占两者共用空间的一半；聊天记录至少保留三行。
        Rect faction = new Rect(reader.right() + GAP, bodyY, factionWidth, bodyHeight);
        Rect side = inset(faction, PAD);
        Rect chatInput = new Rect(side.x(), side.bottom() - INPUT, side.width(), INPUT);
        int shared = side.height() - (LABEL + 3 + LABEL + 3 + INPUT);
        int rosterHeight = clamp(Math.max(0, spec.members()) * MEMBER_ROW, 0,
                Math.max(MEMBER_ROW, Math.min(shared - MIN_LOG_LINES * LINE, shared / 2)));
        Rect rosterLabel = new Rect(side.x(), side.y(), side.width(), LABEL);
        Rect roster = new Rect(side.x(), rosterLabel.bottom(), side.width(), rosterHeight);
        Rect chatLabel = new Rect(side.x(), roster.bottom() + 3, side.width(), LABEL);
        Rect chatLog = new Rect(side.x(), chatLabel.bottom(), side.width(),
                Math.max(1, chatInput.y() - 3 - chatLabel.bottom()));
        return new Frame(bounds, header, column, listView, pickButton, note, lines, reader, sheet,
                faction, rosterLabel, roster, chatLabel, chatLog, chatInput);
    }

    private static Rect inset(Rect rect, int by) {
        return new Rect(rect.x() + by, rect.y() + by, Math.max(1, rect.width() - 2 * by),
                Math.max(1, rect.height() - 2 * by));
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
     * Width left for a row's name: from after the gem to the row's right edge, less the chip of a picked row
     * ({@code chipWidth}, 0 for none) and its gap.
     * 留给行内名字的宽度：自宝石之后到行右缘，再减去已选行的徽记（{@code chipWidth}，没有则为 0）及其间隔。
     */
    public static int nameRoom(Frame frame, int rows, int chipWidth) {
        return Math.max(0, rowRight(frame, rows) - NAME_MARGIN - (chipWidth > 0 ? chipWidth + 4 : 0)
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
