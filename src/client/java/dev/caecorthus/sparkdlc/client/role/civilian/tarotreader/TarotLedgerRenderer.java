package dev.caecorthus.sparkdlc.client.role.civilian.tarotreader;

import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import dev.caecorthus.sparkdlc.SparkDlcFactions;
import dev.caecorthus.sparkdlc.client.hud.TarotDivinationHudRenderer;
import dev.caecorthus.sparkdlc.client.role.civilian.tarotreader.TarotLedgerEntries.Entry;
import dev.caecorthus.sparkdlc.client.role.civilian.tarotreader.TarotLedgerEntries.Section;
import dev.caecorthus.sparkdlc.client.role.civilian.tarotreader.TarotLedgerLayout.Block;
import dev.caecorthus.sparkdlc.client.role.civilian.tarotreader.TarotLedgerLayout.Content;
import dev.caecorthus.sparkdlc.client.role.civilian.tarotreader.TarotLedgerLayout.Footer;
import dev.caecorthus.sparkdlc.client.role.civilian.tarotreader.TarotLedgerLayout.Hit;
import dev.caecorthus.sparkdlc.client.role.civilian.tarotreader.TarotLedgerLayout.HitKind;
import dev.caecorthus.sparkdlc.client.role.civilian.tarotreader.TarotLedgerLayout.Panel;
import dev.caecorthus.sparkdlc.client.role.civilian.tarotreader.TarotLedgerLayout.Rect;
import dev.caecorthus.sparkdlc.client.role.civilian.tarotreader.TarotLedgerLayout.RunningHead;
import dev.caecorthus.sparkdlc.client.role.civilian.tarotreader.TarotLedgerLayout.TitleBar;
import dev.caecorthus.sparkdlc.net.OpenTarotDivinationSelectorS2CPacket;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

/**
 * Draws {@link TarotDivinationSelectorScreen}'s reading cloth from one {@link View} of the screen state per frame. It keeps
 * the labels and colours built for one {@code init()} but no input or session state: selecting, scrolling and the
 * paid submission stay in the screen. Leak guard: the only per-row marks are the self tag and the stamps from this
 * reader's own {@link TarotReadingLog}.
 * 按界面每帧提供的 {@link View} 绘制 {@link TarotDivinationSelectorScreen} 的占卜桌布。它保存一次 {@code init()}
 * 生成的文字与颜色，但不持有输入或会话状态：选中、滚动与付费提交仍由界面处理。防泄露：唯一的逐行标记是“你”标签与
 * 本人 {@link TarotReadingLog} 中的印记。
 */
final class TarotLedgerRenderer {
    private static final String ESC_LABEL = "Esc";
    private static final int TOOLTIP_Z = 400;

    private final TextRenderer textRenderer;
    private final TitleBar bar;
    private final String heading;
    private final int headingScale;
    private final int headingEnd;
    private final List<Rect> tabs;
    private final int forfeitWidth;
    private final int divineWidth;
    private final int escWidth;
    private final String empty;
    private final int emptyX;
    private final String noMatchHint;
    private final int hintX;
    private final Map<Section, Header> headers = new EnumMap<>(Section.class);
    private final List<Cell> cells = new ArrayList<>();
    private @Nullable Content measured;
    private @Nullable TarotReadingLog.Reading newest;
    private String matchCount = "";
    private int countX;
    private @Nullable FooterLine line;
    private Hit lastHover = Hit.NONE;
    private int lastAge;
    private boolean lastArmed;
    private @Nullable Tooltip tooltip;
    private final int mode;
    private final boolean identity;
    private final Panel panel;
    private final int totalCount;
    private final Map<Section, Integer> sectionColors = new EnumMap<>(Section.class);
    private final String paidLabel;
    private final String placeholder;
    private final String selfTag;
    private final int selfTagWidth;
    private final Text forfeit;
    private final Text divine;

    /**
     * Built by every {@code init()}: the panel and the roster size stay fixed until the next one.
     * 由每次 {@code init()} 构建：面板与名单大小在下次 init 之前保持不变。
     */
    TarotLedgerRenderer(TextRenderer textRenderer, Text title, int mode, Panel panel, int totalCount) {
        this.textRenderer = textRenderer;
        this.mode = mode;
        this.identity = mode == OpenTarotDivinationSelectorS2CPacket.MODE_IDENTITY;
        this.panel = panel;
        this.totalCount = totalCount;

        sectionColors.put(Section.CIVILIAN, TarotDivinationHudRenderer.factionColor(FactionIds.CIVILIAN));
        sectionColors.put(Section.KILLER, TarotDivinationHudRenderer.factionColor(FactionIds.KILLER));
        sectionColors.put(Section.NEUTRAL, TarotDivinationHudRenderer.factionColor(FactionIds.NEUTRAL));
        sectionColors.put(Section.WITCH, TarotDivinationHudRenderer.factionColor(SparkDlcFactions.WITCH));
        sectionColors.put(Section.JIAHAO, TarotDivinationHudRenderer.factionColor(SparkDlcFactions.JIAHAO));
        sectionColors.put(Section.SPECIAL, TarotTablePaint.SPECIAL & 0xFFFFFF);

        // No amount after "Paid": the price actually paid is not sent to the client (see TarotLedgerLayout.titleBar).
        // “已付”后不写金额：实际成交价不会下发到客户端（见 TarotLedgerLayout.titleBar）。
        paidLabel = Text.translatable("screen.sparkdlc.tarot.paid").getString();
        placeholder = ellipsize(TarotLedgerText.searchPrompt(identity).getString(), panel.placeholderWidth());
        selfTag = Text.translatable("screen.sparkdlc.tarot.self").getString();
        selfTagWidth = textRenderer.getWidth(selfTag);
        forfeit = Text.translatable("screen.sparkdlc.tarot.forfeit");
        divine = Text.translatable("screen.sparkdlc.tarot.divine");
        sectionColors.replaceAll((section, rgb) -> TarotTablePaint.suitColor(rgb));
        tabs = panel.tabs();
        bar = TarotLedgerLayout.titleBar(panel, textRenderer.getWidth(paidLabel));
        headingScale = textRenderer.getWidth(title) * 2 <= bar.titleMaxWidth() - 8 ? 2 : 1;
        heading = ellipsize(title.getString(), (bar.titleMaxWidth() - 8) / headingScale);
        headingEnd = bar.titleX() + textRenderer.getWidth(heading) * headingScale;
        forfeitWidth = textRenderer.getWidth(forfeit);
        divineWidth = textRenderer.getWidth(divine);
        escWidth = textRenderer.getWidth(ESC_LABEL);
        Text emptyLabel = totalCount == 0 ? Text.translatable("screen.sparkdlc.tarot.empty")
                : TarotLedgerText.noMatch(identity);
        empty = ellipsize(emptyLabel.getString(), panel.listWidth());
        emptyX = panel.centerX() - textRenderer.getWidth(empty) / 2;
        noMatchHint = ellipsize(Text.translatable("screen.sparkdlc.tarot.none.hint").getString(), panel.listWidth());
        hintX = panel.centerX() - textRenderer.getWidth(noMatchHint) / 2;
    }

    /** The input path and renderer share the same measured button and question.
     * 输入和绘制共用同一份按钮与问句布局。 */
    Footer footer(@Nullable Entry selected) {
        return footerLine(selected).footer();
    }

    private FooterLine footerLine(@Nullable Entry selected) {
        if (line == null || line.entry() != selected) {
            Text text = selected == null ? TarotLedgerText.hint(identity)
                    : TarotLedgerText.question(identity, selected.label());
            int width = textRenderer.getWidth(text);
            Footer footer = TarotLedgerLayout.footer(panel, escWidth, forfeitWidth, width, selected != null, divineWidth);
            OrderedText message = selected != null && footer.messageEllipsized()
                    ? TarotLedgerText.fitQuestion(textRenderer, identity, selected.label(), footer.messageMaxWidth())
                    : text.asOrderedText();
            line = new FooterLine(selected, footer, message, textRenderer.getWidth(message));
        }
        return line;
    }

    void draw(DrawContext c, View v) {
        TarotReadingLog.Reading latest = TarotDivinationClientState.readingLog().newest().orElse(null);
        if (v.content() != measured || latest != newest) {
            measure(v);
            measured = v.content();
            newest = latest;
            lastHover = Hit.NONE;
            tooltip = null;
        }
        drawChrome(c, v);
        drawList(c, v);
        drawFooter(c, v, footerLine(v.selected()));
    }

    /**
     * Positions at scroll zero. Filtering changes the grid contents, a received reading can change the room for
     * a name. Pointer movement and scrolling change neither.
     * 位置按滚动为零计算。筛选改变内容，收到占卜结果可能改变名称可用宽度。悬停和滚动均不影响二者。
     */
    private void measure(View v) {
        matchCount = v.cells().size() + "/" + totalCount;
        countX = panel.countRight() - textRenderer.getWidth(matchCount);
        headers.clear();
        for (Block block : v.content().blocks()) {
            Section section = block.section();
            String count = TarotLedgerText.count(identity, block.count()).getString();
            int right = panel.headerRight() - textRenderer.getWidth(count);
            String label = ellipsize(TarotLedgerText.sectionLabel(section).getString(),
                    right - panel.headerLabelX() - 6);
            int color = sectionColors.getOrDefault(section, TarotTablePaint.GOLD);
            headers.put(section, new Header(label, count, right, color));
        }
        cells.clear();
        for (int i = 0; i < v.cells().size(); i++) {
            Entry entry = v.cells().get(i);
            Rect rect = TarotLedgerLayout.cell(panel, v.content(), i, 0);
            TarotReadingLog.Reading reading = TarotDivinationClientState.readingLog()
                    .latest(mode, entry.target()).orElse(null);
            int room = TarotLedgerLayout.nameMaxWidth(rect.width(), entry.self() ? selfTagWidth : 0, reading != null);
            String name = ellipsize(entry.label(), room);
            int tag = rect.x() + TarotLedgerLayout.CELL_TEXT_X + textRenderer.getWidth(name)
                    + TarotLedgerLayout.TRAIL_GAP;
            int stamp = tag + (entry.self() ? selfTagWidth + TarotLedgerLayout.TRAIL_GAP : 0);
            int tint = identity ? InventoryCardPaint.mix(TarotLedgerPaint.gemCore(entry.rgb()), TarotTablePaint.TEXT,
                    0.25D) : TarotTablePaint.GOLD;
            cells.add(new Cell(entry, rect, name, tag, stamp, tint, reading));
        }
    }

    private void drawChrome(DrawContext c, View v) {
        Hit hover = v.hover();
        Section active = TarotLedgerLayout.activeSection(v.content(), v.scroll());
        InventoryCardPaint.batch(c, () -> {
            TarotTablePaint.cloth(c, panel);
            TarotTablePaint.search(c, panel, v.searchFocused(), !v.query().isEmpty(), hover.kind() == HitKind.CLEAR);
            TarotTablePaint.coin(c, bar.paidX() - 12, bar.titleY());
            if (panel.windowWidth() == 0) {
                TarotDivinationHudRenderer.drawIcon(c, bar.iconX(), bar.iconY());
            } else {
                TarotTablePaint.suit(c, Section.SPECIAL, bar.iconX(), bar.iconY() + 1, TarotTablePaint.GOLD);
            }
            for (int i = 0; i < tabs.size(); i++) {
                Section section = TarotLedgerLayout.TAB_SECTIONS.get(i);
                TarotTablePaint.tab(c, tabs.get(i), section, sectionColors.get(section), headers.containsKey(section),
                        section == active, hover.kind() == HitKind.TAB && hover.section() == section);
            }
        });
        TarotTablePaint.spread(c, panel, headingEnd, bar.paidX(), v.selected() != null);
        MatrixStack matrices = c.getMatrices();
        matrices.push();
        matrices.translate(bar.titleX(), bar.titleY() - (headingScale - 1) * 4, 0);
        matrices.scale(headingScale, headingScale, 1.0F);
        c.drawText(textRenderer, heading, 0, 0, TarotTablePaint.PAPER, false);
        matrices.pop();
        c.drawText(textRenderer, paidLabel, bar.paidX(), bar.titleY(), TarotTablePaint.GOLD, false);
        if (v.query().isEmpty()) {
            int shift = v.searchFocused() ? TarotLedgerLayout.PLACEHOLDER_FOCUS_SHIFT : 0;
            c.drawText(textRenderer, placeholder, panel.fieldX() + shift, panel.fieldY(), TarotTablePaint.MUTED, false);
        } else {
            c.drawText(textRenderer, matchCount, countX, panel.fieldY(), TarotTablePaint.MUTED, false);
        }
    }

    private void drawList(DrawContext c, View v) {
        Rect view = panel.viewport();
        c.enableScissor(view.x(), view.y(), view.right(), view.bottom());
        try {
            if (cells.isEmpty()) {
                drawEmpty(c);
            } else {
                drawRows(c, v);
                drawOverlay(c, v);
            }
        } finally {
            c.disableScissor();
        }
    }

    private void drawRows(DrawContext c, View v) {
        int top = panel.viewTop() + v.scroll();
        int bottom = panel.viewBottom() + v.scroll();
        MatrixStack matrices = c.getMatrices();
        matrices.push();
        matrices.translate(0, -v.scroll(), 0);
        // Fill batches flush by layer. All glyphs follow the fills. / 批次按层提交，全部文字在填充之后绘制。
        InventoryCardPaint.batch(c, () -> {
            for (Block block : v.content().blocks()) {
                int y = TarotLedgerLayout.headerY(panel, block, 0);
                if (y >= top && y < bottom) {
                    headerBacking(c, block, y);
                }
            }
            for (int i = 0; i < cells.size(); i++) {
                Cell cell = cells.get(i);
                Rect rect = cell.rect();
                if (rect.y() >= bottom) {
                    break;
                }
                if (rect.bottom() <= top) {
                    continue;
                }
                boolean selected = v.isSelected(cell.entry());
                TarotTablePaint.row(c, rect, selected, i == v.hover().cell(), cell.tint(), !identity);
                TarotReadingLog.Reading reading = cell.reading();
                if (reading != null) {
                    TarotTablePaint.stamp(c, cell.stampX(), rect.y() + TarotLedgerLayout.STAMP_Y,
                            mode, reading.positive());
                }
            }
        });
        for (Block block : v.content().blocks()) {
            int y = TarotLedgerLayout.headerY(panel, block, 0);
            if (y >= top && y < bottom) {
                headerText(c, block, y);
            }
        }
        for (int i = 0; i < cells.size(); i++) {
            Cell cell = cells.get(i);
            Rect rect = cell.rect();
            if (rect.y() >= bottom) {
                break;
            }
            if (rect.bottom() <= top) {
                continue;
            }
            boolean selected = v.isSelected(cell.entry());
            int y = rect.y() + TarotLedgerLayout.CELL_TEXT_Y;
            c.drawText(textRenderer, cell.name(), rect.x() + TarotLedgerLayout.CELL_TEXT_X, y,
                    selected ? TarotTablePaint.INK : TarotTablePaint.TEXT, false);
            if (cell.entry().self()) {
                c.drawText(textRenderer, selfTag, cell.tagX(), y,
                        selected ? TarotTablePaint.INK : TarotTablePaint.GOLD, false);
            }
        }
        matrices.pop();
    }

    private void headerBacking(DrawContext c, Block block, int y) {
        int color = headers.get(block.section()).color();
        TarotTablePaint.header(c, panel, block.section(), y, color, identity);
    }

    private void headerText(DrawContext c, Block block, int y) {
        Header header = headers.get(block.section());
        int baseline = y + TarotLedgerLayout.HEADER_LABEL_Y;
        c.drawText(textRenderer, header.label(), panel.headerLabelX(), baseline, header.color(), false);
        c.drawText(textRenderer, header.count(), header.countX(), baseline, TarotTablePaint.MUTED, false);
    }

    /**
     * The scissored running head sits above the cells' +0.03 text layer, including while being pushed out.
     * 裁剪内的置顶标题始终高于单元格 +0.03 的文字层，直到被下一区推出。
     */
    private void drawOverlay(DrawContext c, View v) {
        Content content = v.content();
        RunningHead head = TarotLedgerLayout.runningHead(panel, content, v.scroll()).orElse(null);
        Rect thumb = TarotLedgerLayout.thumb(panel, content, v.scroll()).orElse(null);
        if (head == null && thumb == null) {
            return;
        }
        MatrixStack matrices = c.getMatrices();
        matrices.push();
        matrices.translate(0, 0, 1);
        InventoryCardPaint.batch(c, () -> {
            if (head != null) {
                headerBacking(c, head.block(), head.y());
            }
            if (thumb != null) {
                boolean hot = v.dragging() || v.hover().kind() == HitKind.GUTTER;
                TarotTablePaint.track(c, panel, content, v.scroll(), head);
                if (identity) {
                    for (Block block : content.blocks()) {
                        int y = TarotLedgerLayout.tickY(panel.viewTop(), panel.viewHeight(), content.height(),
                                block.headerY());
                        TarotTablePaint.tick(c, thumb.x(), y, headers.get(block.section()).color());
                    }
                }
                TarotTablePaint.thumb(c, thumb, hot);
            }
        });
        if (head != null) {
            headerText(c, head.block(), head.y());
        }
        matrices.pop();
    }

    private void drawEmpty(DrawContext c) {
        int y = panel.centerY();
        if (totalCount > 0) {
            InventoryCardPaint.batch(c, () -> TarotTablePaint.magnifier(c, panel.centerX() - 4, y - 21,
                    TarotTablePaint.GOLD));
            c.drawText(textRenderer, noMatchHint, hintX, y + 11, TarotTablePaint.MUTED, false);
        }
        c.drawText(textRenderer, empty, emptyX, y - 4, TarotTablePaint.TEXT, false);
    }

    private void drawFooter(DrawContext c, View v, FooterLine line) {
        Footer footer = line.footer();
        Rect keycap = footer.keycap();
        Rect button = footer.button();
        Entry entry = v.selected();
        boolean enabled = entry != null && !v.submitted();
        boolean hot = v.hover().kind() == HitKind.BUTTON;
        int width = line.width();
        InventoryCardPaint.batch(c, () -> {
            TarotTablePaint.footer(c, keycap, button, enabled, hot);
            if (footer.messageShown() && entry != null) {
                TarotTablePaint.mark(c, footer.markX(width), footer.markY(), TarotTablePaint.GOLD, !identity);
            }
        });
        c.drawText(textRenderer, ESC_LABEL, footer.keyLabelX(), footer.textY(), TarotTablePaint.TEXT, false);
        if (footer.forfeitShown()) {
            c.drawText(textRenderer, forfeit, footer.forfeitX(), footer.textY(), TarotTablePaint.MUTED, false);
        }
        if (footer.messageShown()) {
            c.drawText(textRenderer, line.message(), footer.messageX(width), footer.textY(),
                    entry == null ? TarotTablePaint.MUTED : TarotTablePaint.TEXT, false);
        }
        c.drawText(textRenderer, divine, footer.buttonLabelX(), footer.textY(),
                enabled ? TarotTablePaint.INK : TarotTablePaint.MUTED, false);
    }

    /** Cache wrapped lines until the target, arming state, or age shown in whole minutes changes.
     * 缓存换行结果，直到目标、确认状态或显示的整分钟数变化。 */
    void drawTooltip(DrawContext c, View v) {
        Hit hover = v.hover();
        if (hover.kind() != HitKind.CELL && hover.kind() != HitKind.TAB) {
            return;
        }
        Cell cell = hover.kind() == HitKind.CELL ? cells.get(hover.cell()) : null;
        boolean armed = cell != null && v.armed() && v.isSelected(cell.entry());
        int age = cell == null || cell.reading() == null ? 0
                : TarotReadingLog.minutesAgo(Util.getMeasuringTimeMs(), cell.reading().receivedAtMs());
        if (!hover.equals(lastHover) || armed != lastArmed || age != lastAge) {
            lastHover = hover;
            lastArmed = armed;
            lastAge = age;
            List<Text> lines = cell == null
                    ? List.of(TarotLedgerText.sectionLabel(hover.section()),
                            TarotLedgerText.count(identity, v.content().block(hover.section()).count()))
                    : TarotLedgerText.cellTooltip(cell.entry(), cell.reading(), !cell.name().equals(cell.entry().label()),
                            armed);
            tooltip = lines.isEmpty() ? null : wrap(lines);
        }
        if (tooltip == null) {
            return;
        }
        Rect anchor = cell == null ? tabs.get(TarotLedgerLayout.TAB_SECTIONS.indexOf(hover.section()))
                : TarotLedgerLayout.nameAnchor(TarotLedgerLayout.cell(panel, v.content(), hover.cell(), v.scroll()));
        Rect box = TarotLedgerLayout.tooltip(panel, anchor, tooltip.width(), tooltip.height());
        MatrixStack matrices = c.getMatrices();
        matrices.push();
        matrices.translate(0, 0, TOOLTIP_Z);
        InventoryCardPaint.batch(c, () -> TarotTablePaint.tooltip(c, box));
        for (int i = 0; i < tooltip.pieces().size(); i++) {
            c.drawText(textRenderer, tooltip.pieces().get(i), box.x(), box.y() + TarotLedgerLayout.tooltipLineY(i),
                    i < tooltip.firstLines() ? TarotTablePaint.TEXT : TarotTablePaint.MUTED, false);
        }
        matrices.pop();
    }

    private Tooltip wrap(List<Text> lines) {
        int max = TarotLedgerLayout.tooltipMaxWidth(panel);
        List<OrderedText> pieces = new ArrayList<>(textRenderer.wrapLines(lines.getFirst(), max));
        int firstLines = pieces.size();
        for (int i = 1; i < lines.size(); i++) {
            pieces.addAll(textRenderer.wrapLines(lines.get(i), max));
        }
        int width = 0;
        for (OrderedText piece : pieces) {
            width = Math.max(width, textRenderer.getWidth(piece));
        }
        return new Tooltip(pieces, firstLines, width, TarotLedgerLayout.tooltipHeight(pieces.size()));
    }

    private String ellipsize(String text, int maxWidth) {
        return TarotDivinationHudRenderer.fit(textRenderer, text, maxWidth);
    }

    private record Tooltip(List<OrderedText> pieces, int firstLines, int width, int height) {
    }

    private record Header(String label, String count, int countX, int color) {
    }

    private record FooterLine(@Nullable Entry entry, Footer footer, OrderedText message, int width) {
    }

    private record Cell(Entry entry, Rect rect, String name, int tagX, int stampX, int tint,
                        @Nullable TarotReadingLog.Reading reading) {
    }

    /** Only a click or arrow key arms the selection. / 只有单击或方向键会确认选中项。 */
    record View(Content content, List<Entry> cells, String query, @Nullable Entry selected, boolean armed,
                Hit hover, int scroll, boolean dragging, boolean submitted, boolean searchFocused) {
        boolean isSelected(Entry entry) {
            return selected != null && selected.target().equals(entry.target());
        }
    }
}
