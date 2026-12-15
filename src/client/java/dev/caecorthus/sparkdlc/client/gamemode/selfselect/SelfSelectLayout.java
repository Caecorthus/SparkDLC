package dev.caecorthus.sparkdlc.client.gamemode.selfselect;

import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Seat;
import org.jetbrains.annotations.Nullable;

/**
 * The geometry of the self-select opening screen, in GUI pixels: one model the screen both draws from and hit-tests
 * against, so a click always lands on what is drawn there. Pure arithmetic (no client class), so the game tests check
 * it on the server for every window size.
 * <p>
 * Below the departure clock the ticket fills the space between an optional team on the left and the route on the
 * right. The choice stays above the button while browsing. After the draw its result precedes the list.
 * 自选开局界面的几何（GUI 像素）：绘制与点击共用一份纯算术模型，游戏测试可在服务端检查。发车钟下方左侧为可选的阵营栏，
 * 右侧为站点式列表，其间是页眉固定的车票。浏览时已选身份留在按钮上方，抽签后结果放到列表之前。整体居中并限制最大尺寸，避免长行。
 */
public final class SelfSelectLayout {
    /** Minimum stop and roster heights. / 站点与成员行的最小高度。 */
    public static final int ROW = 17;
    public static final int MEMBER_ROW = 12;
    public static final int LINE = 10;
    public static final int HEADER = 26;
    public static final int BUTTON = 20;
    /** Two ticket notches, padding and the arrow. / 票口、留白和箭头。 */
    public static final int BUTTON_MARGINS = 18;
    public static final int INPUT = 16;
    public static final int HEAD_HEIGHT = 16;
    private static final int HEAD_SPACE = HEAD_HEIGHT + 2;
    private static final int LAUNCHER = 16;
    private static final int KEY_WIDTH = 12;
    public static final int LABEL = 14;
    /** Minimum space for the roster title before a range or a pop. / 名单标题和行号范围或表情之间的保留宽度。 */
    public static final int ROSTER_TITLE = 32;
    public static final int BANNER = 32;
    public static final int SHORT_BANNER = 24;
    public static final int SCROLLBAR = 5;
    public static final int SHEET_MARGINS = 18;
    public static final int NAME_INSET = 13;
    public static final int NAME_MARGIN = 2;
    public static final int PICK_MARK = 9;
    public static final int MATE_MARK = 13;
    public static final int MARK_GAP = 2;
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
     * how many lines the pick or result needs, how many members the roster lists, and all rows including headings.
     * 决定几何的输入：窗口尺寸、是否有“选这个”按钮、是否有阵营栏、选择或抽签结果所需的行数，名单列出的阵营成员数，以及含标题的总行数。
     */
    public record Spec(int width, int height, boolean picking, Seat seat, int noteLines, int members, int rows) {
        public boolean faction() {
            return seat.signals();
        }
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

    /** The heading travels with short chats. The footer and scroll region stay fixed.
     * 短对话的标题随消息移动，底栏与滚动区域固定。 */
    public record Conversation(Rect heading, int top, int lineHeight, int messageGap) {
    }

    /**
     * The button exists only while picking. The optional note gets up to noteLines lines. All three factions
     * have a launcher. Only named teams have text input. / 仅自选时有按钮。可选说明最多显示 noteLines 行。三个阵营都有表情入口，
     * 只有显示人名的阵营能打字。
     */
    public record Frame(Rect bounds, Rect header, Rect column, @Nullable Rect listLabel, Rect listView,
                        int rows, int rowHeight, @Nullable Rect pickButton,
                        @Nullable Rect note, int noteLines, Rect reader, Rect banner, Rect sheet, @Nullable Rect faction,
                        @Nullable Rect rosterLabel, @Nullable Rect roster, int memberHeight, @Nullable Rect chatLabel,
                        @Nullable Rect chatLog, @Nullable Rect chatInput, @Nullable Rect launcher) {
        /** The key cap and face form one button. / 键帽和表情图标可一起点击。 */
        public @Nullable Rect launcherKey() {
            return launcher == null ? null : new Rect(launcher.x() - KEY_WIDTH - 1, launcher.y(), KEY_WIDTH, INPUT);
        }

        public boolean overLauncher(double x, double y) {
            return launcher != null && x >= (chatInput == null ? faction.x() : launcherKey().x())
                    && x < launcher.right() && y >= launcher.y() && y < launcher.bottom();
        }

        /** Voice doesn't change the deal or the footer. Take one strip from the log only while anyone speaks.
         * 语音不改变发牌或底栏位置。有人开麦时才从聊天记录底部借一行。 */
        public @Nullable Rect heads(boolean speaking) {
            return speaking && chatInput != null
                    ? new Rect(chatLog.x(), chatLog.bottom() - HEAD_HEIGHT, chatLog.width(), HEAD_HEIGHT) : null;
        }

        public @Nullable Rect log(boolean speaking) {
            return speaking && chatInput != null
                    ? new Rect(chatLog.x(), chatLog.y(), chatLog.width(), Math.max(1, chatLog.height() - HEAD_SPACE))
                    : chatLog;
        }

        /** Keep all twelve targets fixed when a mic opens. The caption below the keys takes the extra room in silence.
         * 麦克风开关不挪动十二个点击目标。安静时把多出的空间留给下方说明。 */
        public @Nullable Picker picker(boolean speaking) {
            if (launcher == null) {
                return null;
            }
            Rect log = log(speaking);
            int w = (log.width() - (log.width() < 128 ? 4 : 8)) / Picker.COLUMNS;
            int bottom = log(true).bottom();
            // Use the former chat heading too. At minimum height 109 px remain even above open microphones.
            // 表情盘也使用原聊天标题的位置。最小高度下，即使有人开麦，上方仍保有 109 像素。
            int available = Math.min(136, bottom - roster.bottom());
            int pad = available < 120 ? 2 : 3;
            int h = clamp((available - 3 * pad - 3 * LINE) / Picker.ROWS, 27, 32);
            int top = bottom - available + pad;
            Rect grid = new Rect(log.x() + (log.width() - w * Picker.COLUMNS) / 2, top, w * Picker.COLUMNS, h * Picker.ROWS);
            Rect panel = new Rect(log.x(), top - pad, log.width(), log.bottom() - top + pad);
            Rect caption = new Rect(grid.x(), grid.bottom() + pad, grid.width(), panel.bottom() - grid.bottom() - 2 * pad);
            return new Picker(panel, grid, caption);
        }

        /** Only the single-section offer pins its heading. The other lists have several inline headings.
         * 自选名单只有一组，固定标题；其他列表的多组标题留在各自的行内。 */
        public int firstRow() {
            return listLabel == null ? 0 : 1;
        }

        public int listHeight() {
            return Math.max(0, rows - firstRow()) * rowHeight;
        }

        public int measure() {
            return Math.max(24, sheet.width() - SHEET_MARGINS);
        }

        /** Fixed clock room even when the seconds change from 10 to 09. / 秒数从 10 到 09 也不挪动两侧文字。 */
        public Rect clock() {
            return new Rect(header.x() + (header.width() - 56) / 2, header.y(), 56, 21);
        }

        /** Anchor to the hovered column's outer edge. Long tips can use the paper below the promotion.
         * 提示贴来源栏的外缘，过宽时只借用晋升说明下方的纸面，不跨到对侧栏。宽高含内边距。 */
        public Rect tooltip(int mouseX, int mouseY, int width, int height, int promotionLines) {
            boolean team = faction != null && faction.contains(mouseX, mouseY);
            Rect side = team ? faction : column;
            int w = clamp(width, 1, team ? reader.right() - side.x() : side.right() - reader.x());
            int x = team ? side.x() : side.right() - w;
            int top = w > side.width() ? page(promotionLines).text().y() : side.y();
            int bottom = team ? chatLog.bottom() : pickButton == null ? side.bottom() : pickButton.y() - 4;
            // A short offer can put the button high up. Use the other side of it if that gives a wider tip room.
            // 短名单的按钮位置较高，上方放不下宽提示时可借用下方的空间。
            if (!team && pickButton != null && height > bottom - top
                    && side.bottom() - pickButton.bottom() - 4 > bottom - top) {
                top = Math.max(top, pickButton.bottom() + 4);
                bottom = side.bottom();
            }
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
            // Keep the drag target away from the stops. The text retains its measure and 3 px of clearance.
            // 拖动热区放在远离站点的一侧，正文宽度不变，与热区仍相隔 3 像素。
            Rect track = new Rect(sheet.x() + 2, y, SCROLLBAR, height);
            return new Page(notice, new Rect(track.right() + 3, y, measure(), height), track);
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
        int listWidth = clamp(width * 22 / 100, spec.faction() ? 68 : 80, 160);
        int factionWidth = spec.faction() ? clamp(width * 28 / 100, 88, 214) : 0;
        int readerWidth = Math.max(1, width - listWidth - factionWidth - gap * (spec.faction() ? 2 : 1));
        int readerX = spec.faction() ? x + factionWidth + gap : x;
        Rect reader = new Rect(readerX, bodyY, readerWidth, bodyHeight);
        Rect column = new Rect(reader.right() + gap, bodyY, listWidth, bodyHeight);
        int bannerHeight = spec.height() < 300 ? SHORT_BANNER : BANNER;
        Rect banner = new Rect(reader.x(), bodyY, readerWidth, bannerHeight);
        Rect sheet = new Rect(reader.x(), banner.bottom(), readerWidth, Math.max(1, bodyHeight - bannerHeight));

        // A pick acknowledgement never moves a control. Reserve the larger hint, then spend spare room on the
        // stops before leaving space below the ticket. No wheel or drag position can leave half a stop visible.
        // 回传选择不挪动控件。先预留较高的提示，再用余量放宽站距，剩余留白在车票下方。滚轮与拖动均只显示完整站点。
        boolean picking = spec.picking();
        Rect listLabel = picking ? new Rect(column.x(), bodyY, listWidth, LABEL) : null;
        int head = picking ? LABEL : 0;
        int available = bodyHeight - head - (picking ? BUTTON : 0) - 4;
        int minimum = (picking ? MIN_LIST_ROWS - 1 : MIN_LIST_ROWS) * ROW;
        int lines = clamp(spec.noteLines(), 0, Math.max(0, (available - minimum - 2 * NOTE_PAD) / LINE));
        int noteHeight = lines > 0 ? lines * LINE + 2 * NOTE_PAD : 0;
        int room = available - noteHeight;
        int count = Math.max(1, spec.rows() - (picking ? 1 : 0));
        int preferred = spec.height() < 300 ? 20 : 24;
        int rowHeight = clamp(room / count, ROW, picking ? preferred : preferred - 2);
        int slots = clamp(room / rowHeight, 1, count);
        int listY = bodyY + head + (!picking && lines > 0 ? noteHeight + 4 : 0);
        Rect listView = new Rect(column.x(), listY, listWidth, slots * rowHeight);
        int space = clamp(room - listView.height() + 2, 2, gap * 2);
        int noteY = picking ? listView.bottom() + space : bodyY;
        Rect note = lines > 0 ? new Rect(column.x(), noteY, listWidth, noteHeight) : null;
        Rect pickButton = picking ? new Rect(column.x(), noteY + noteHeight + 2, listWidth, BUTTON) : null;

        if (!spec.faction()) {
            return new Frame(bounds, header, column, listLabel, listView, spec.rows(), rowHeight, pickButton,
                    note, lines, reader, banner, sheet, null, null, null, 0, null, null, null, null);
        }
        Rect faction = new Rect(x, bodyY, factionWidth, bodyHeight);
        // Lay out the footer first. Only its top constrains the log, irrespective of the controls it holds.
        // 先从底部排控件。聊天区只依赖底栏上沿，与具体控件无关。
        int footerTop = faction.bottom() - INPUT;
        Rect launcher = new Rect(faction.right() - LAUNCHER, footerTop, LAUNCHER, INPUT);
        Rect chatInput = spec.seat().talks()
                ? new Rect(x, footerTop, launcher.x() - KEY_WIDTH - 4 - x, INPUT) : null;
        int logBottom = footerTop - 3;
        // Bound the roster in whole rows: at 427x240 three people and eleven lines of chat fit together.
        // 名单按整行限高：427x240 下三名成员与十一行聊天可以同时显示。
        int shared = logBottom - bodyY - 2 * LABEL - 3;
        int rosterRoom = Math.min(shared - MIN_LOG_LINES * LINE, shared / 2);
        int memberHeight = clamp(rosterRoom / Math.max(1, spec.members()), MEMBER_ROW, 18);
        int limit = Math.max(1, rosterRoom / memberHeight);
        int rosterHeight = clamp(spec.members(), 1, limit) * memberHeight;
        Rect rosterLabel = new Rect(x, bodyY, factionWidth, LABEL);
        Rect roster = new Rect(x, rosterLabel.bottom(), factionWidth, rosterHeight);
        Rect chatLabel = new Rect(x, roster.bottom() + 3, factionWidth, LABEL);
        Rect chatLog = new Rect(x, chatLabel.bottom(), factionWidth, Math.max(1, logBottom - chatLabel.bottom()));
        return new Frame(bounds, header, column, listLabel, listView, spec.rows(), rowHeight, pickButton,
                note, lines, reader, banner, sheet, faction, rosterLabel, roster, memberHeight, chatLabel, chatLog, chatInput, launcher);
    }

    // ================================================================ list rows / 列表行

    public static int maxListScroll(Frame frame) {
        return Math.max(0, frame.listHeight() - frame.listView().height());
    }

    // Keep sub-row wheel deltas in the scroll offset. Drawing and hit testing round it to the same stop.
    // 滚动量保留不足一行的滚轮增量，绘制和点击判定取整到同一站。
    private static int skipped(Frame frame, int scroll) {
        return Math.round(scroll / (float) frame.rowHeight());
    }

    /** Row {@code index} at {@code scroll}, not clipped to the list view. / 第 {@code index} 行在 {@code scroll} 下的位置，未按列表视口裁剪。 */
    public static Rect row(Frame frame, int index, int scroll) {
        Rect view = frame.listView();
        if (index == 0 && frame.listLabel() != null) {
            return frame.listLabel();
        }
        int offset = index - frame.firstRow() - skipped(frame, scroll);
        return new Rect(view.x(), view.y() + offset * frame.rowHeight(), view.width(), frame.rowHeight());
    }

    /**
     * Right edge of the rows: the list view's, less the scrollbar's gutter when the list scrolls.
     * 各行的右缘：列表视口的右缘；列表可滚动时再减去滚动条的槽宽。
     */
    public static int rowRight(Frame frame) {
        return frame.listView().right() - (maxListScroll(frame) > 0 ? SCROLLBAR : 0);
    }

    /** The scrollbar's gutter of the list, null when the list does not scroll. / 列表滚动条的槽；列表不可滚动时为 null。 */
    public static @Nullable Rect listScrollbar(Frame frame) {
        Rect view = frame.listView();
        return maxListScroll(frame) > 0
                ? new Rect(view.right() - SCROLLBAR, view.y(), SCROLLBAR, view.height()) : null;
    }

    /**
     * Width left for a row's name: from after the station marker to the row's right edge, less the badges
     * ({@code chipWidth}, 0 for none) and its gap.
     * 留给行内名字的宽度：自站点标记之后到行右缘，再减去徽记（{@code chipWidth}，没有则为 0）及其间隔。
     */
    public static int nameRoom(Frame frame, int chipWidth) {
        return Math.max(0, rowRight(frame) - NAME_MARGIN - (chipWidth > 0 ? chipWidth + MARK_GAP : 0)
                - (frame.listView().x() + NAME_INSET));
    }

    /**
     * The row under the pointer, -1 for none; only the part of a row inside the list view counts, and the scrollbar's
     * gutter belongs to no row. 指针下的行，没有则为 -1；只有位于列表视口内的部分才算，滚动条的槽不属于任何行。
     */
    public static int rowAt(Frame frame, int scroll, double mouseX, double mouseY) {
        Rect view = frame.listView();
        if (!view.contains(mouseX, mouseY) || mouseX >= rowRight(frame)) {
            return -1;
        }
        int index = frame.firstRow() + skipped(frame, scroll) + ((int) mouseY - view.y()) / frame.rowHeight();
        return index >= frame.firstRow() && index < frame.rows() ? index : -1;
    }

    /** The scroll nearest to {@code scroll} that shows row {@code index} whole. / 距 {@code scroll} 最近且能完整显示第 {@code index} 行的滚动量。 */
    public static int reveal(Frame frame, int index, int scroll) {
        int top = (index - frame.firstRow()) * frame.rowHeight();
        int next = scroll;
        if (top < next) {
            next = top;
        } else if (top + frame.rowHeight() > next + frame.listView().height()) {
            next = top + frame.rowHeight() - frame.listView().height();
        }
        return clamp(next, 0, maxListScroll(frame));
    }

    /**
     * The list's scroll after a sync. The row being read is brought back into view when the sync moved it (another
     * index: a re-deal reordered the offer), replaced it, or changed the view's size; otherwise the player's own
     * scrolling is left alone, so a faction member's pick does not pull the list back.
     * 一次同步之后列表的滚动量。同步让正在阅读的行换了位置（下标变了：重新发牌打乱了名单）、换了内容，或改变了视口大小时，把该行
     * 带回视口内；其余情况不动玩家自己的滚动，因此阵营成员的一次选择不会把列表拉回去。
     */
    public static int settle(@Nullable Frame before, Frame after, int selectedBefore, int selected,
                             boolean subjectChanged, int scroll) {
        boolean reveal = selected >= 0 && (subjectChanged || selected != selectedBefore || before == null
                || before.listView().height() != after.listView().height() || before.rowHeight() != after.rowHeight()
                || before.firstRow() != after.firstRow());
        return reveal ? reveal(after, selected, scroll) : clamp(scroll, 0, maxListScroll(after));
    }

    /**
     * The list's scroll that puts the middle of its scrollbar thumb ({@code thumb} px tall) under the pointer.
     * 让列表滚动条滑块（高 {@code thumb} 像素）的中点位于指针处的滚动量。
     */
    public static int listScrollAt(Frame frame, int thumb, double mouseY) {
        Rect view = frame.listView();
        double fraction = (mouseY - view.y() - thumb / 2.0) / Math.max(1, view.height() - thumb);
        return (int) Math.round(Math.max(0, Math.min(1, fraction)) * maxListScroll(frame));
    }

    // ================================================================ faction column / 阵营栏

    public static int maxRosterScroll(Frame frame, int members) {
        return frame.roster() == null ? 0 : Math.max(0, members * frame.memberHeight() - frame.roster().height());
    }

    /** Both side scrollbars sit on the outside, clear of the paper. / 两侧栏的滚动条都靠外，远离纸面。 */
    public static @Nullable Rect rosterScrollbar(Frame frame, int members) {
        Rect view = frame.roster();
        return maxRosterScroll(frame, members) > 0
                ? new Rect(view.x(), view.y(), SCROLLBAR, view.height()) : null;
    }

    /** Roster row {@code index} at {@code scroll}, not clipped. / 名单第 {@code index} 行在 {@code scroll} 下的位置，未裁剪。 */
    public static Rect member(Frame frame, int index, int scroll) {
        Rect view = frame.roster();
        int height = frame.memberHeight();
        return new Rect(view.x(), view.y() + index * height - scroll, view.width(), height);
    }

    /** Short statuses lend room to long names. A long status still leaves the name legible.
     * 短状态给长名字让位，长状态也留出读名字的空间。 */
    public static Cells cells(Frame frame, int members, Rect row, int statusWidth) {
        int start = row.x() + (maxRosterScroll(frame, members) > 0 ? SCROLLBAR : 0);
        int end = row.right() - 2;
        int width = clamp(statusWidth, 1, (end - start) * 3 / 5);
        return new Cells(new Rect(start + 2, row.y(), end - width - start - 5, row.height()),
                new Rect(end - width, row.y(), width, row.height()));
    }

    /** The atlas reads across four columns. Hit testing excludes the border and the caption.
     * 图集按四列逐行排列。外框和说明不接受点击。 */
    public record Picker(Rect panel, Rect grid, Rect caption) {
        public static final int COLUMNS = 4;
        public static final int ROWS = 3;

        /** Keep both sides clear for the focus ring, even at 320 px. / 320 像素宽的窗口也给焦点框留出两侧。 */
        public int labelWidth() {
            return grid.width() / COLUMNS - 2;
        }

        public Rect label(int id) {
            Rect cell = cell(id);
            int y = cell.y() + (cell.height() - 25) / 2 + 17;
            return new Rect(cell.x() + 1, y, labelWidth(), 8);
        }

        public Rect cell(int id) {
            int w = grid.width() / COLUMNS;
            int h = grid.height() / ROWS;
            return new Rect(grid.x() + id % COLUMNS * w, grid.y() + id / COLUMNS * h, w, h);
        }

        public int at(double x, double y) {
            if (!grid.contains(x, y)) {
                return -1;
            }
            return ((int) y - grid.y()) / (grid.height() / ROWS) * COLUMNS
                    + ((int) x - grid.x()) / (grid.width() / COLUMNS);
        }

        public static int move(int id, int dx, int dy) {
            return Math.floorMod(id / COLUMNS + dy, ROWS) * COLUMNS + Math.floorMod(id % COLUMNS + dx, COLUMNS);
        }
    }

    /** When the log or tray reaches the roster, borrow only the rule next to its heading.
     * 记录或表情盘顶到名单时，只借用标题旁的横线位置。 */
    public static Rect popSpace(Frame frame, int ceilingOfLog) {
        Rect side = frame.faction();
        int top = frame.roster().bottom() + 2;
        int height = ceilingOfLog - top - 2;
        if (height < 28) {
            return new Rect(side.x() + ROSTER_TITLE, side.y(), side.width() - ROSTER_TITLE, LABEL);
        }
        return new Rect(side.x(), top, side.width(), height);
    }

    /** A burst shares the free space without touching a row. / 连发表情均分空位，避开名单各行。 */
    public static Rect pop(Rect space, int index, int count) {
        int columns = Math.min(count, (int) Math.ceil(Math.sqrt((double) count * space.width() / space.height())));
        int rows = (count + columns - 1) / columns;
        int w = Math.max(1, Math.min(80, space.width() / columns));
        int h = Math.max(1, Math.min(68, space.height() / rows));
        int row = index / columns;
        int across = Math.min(columns, count - row * columns);
        int x = space.x() + (space.width() - w * across) / 2 + index % columns * w;
        int y = space.bottom() - (rows - row) * h;
        return new Rect(x, y, w, h);
    }

    /** Whole chat lines the log shows at once. / 聊天记录一次能完整显示的行数。 */
    public static int chatLines(@Nullable Rect log) {
        return log == null ? 0 : Math.max(1, log.height() / LINE);
    }

    /**
     * Grow upwards from the bottom of the log. Spend spare pixels on separation between messages, then on leading.
     * 从消息区底部向上排聊天，余量先给消息间隔，再给行距。
     */
    public static Conversation conversation(Rect log, int lines, int breaks) {
        int count = clamp(lines, 1, chatLines(log));
        int spare = log.height() - count * LINE;
        int gap = breaks == 0 ? 0 : clamp(spare / breaks, 0, 3);
        int step = LINE + clamp((spare - breaks * gap) / count, 0, 2);
        int top = log.bottom() - count * step - breaks * gap;
        return new Conversation(new Rect(log.x(), top - LABEL, log.width(), LABEL), top, step, gap);
    }

    /** How many lines the chat log can be scrolled back from its newest line. / 聊天记录从最新一行最多可回滚的行数。 */
    public static int maxChatScroll(Rect log, int lines) {
        return Math.max(0, lines - chatLines(log));
    }

    static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
