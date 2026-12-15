package dev.caecorthus.sparkdlc.client.guidebook.ui;

import static dev.caecorthus.sparkdlc.guidebook.decor.GuidePalette.*;

import dev.caecorthus.sparkdlc.client.guidebook.render.GuidebookContentRenderer.Ornament;
import dev.caecorthus.sparkdlc.client.guidebook.render.GuidebookContentRenderer.RenderedLine;
import dev.caecorthus.sparkdlc.client.guidebook.render.GuidebookContentRenderer;
import dev.caecorthus.sparkdlc.client.guidebook.ui.decor.DrawContextSink;
import dev.caecorthus.sparkdlc.guidebook.GuidebookLayout.Region;
import dev.caecorthus.sparkdlc.guidebook.decor.GuidePrint;
import dev.caecorthus.sparkdlc.guidebook.decor.PixelSink;
import dev.caecorthus.sparkdlc.guidebook.decor.Plates;
import java.util.List;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * Stateless reader. The screen owns the fixed band. Inside the viewport, the title shares the chapter plate's
 * space and scrolls with the article. The same header height drives layout, hit testing and scroll bounds.
 * 无状态阅读器。固定标题带由界面管理，视口内标题与扉画共享空间，随文章一起滚动。排版、命中与滚动边界共用页眉高度。
 */
public final class ReaderPainter {
    /** Plain title and rule when decorations are off. 关闭点缀时的标题与分隔线。 */
    public static final int HEADER_HEIGHT = 35;
    /** Past the title baseline the band becomes the running head. 标题滚出后标题带显示页眉。 */
    public static final int RUNNING_HEAD_SCROLL = 26;
    public static final int PLATE_TOP = 8;
    public static final int PLATE_BLOCK = PLATE_TOP + Plates.HEIGHT + Plates.MARGIN + 8;
    /** Height the closing wax seal adds under the body when the page is decorated. 落款火漆在正文后增加的高度。 */
    public static final int SEAL_BLOCK = 30;
    private static final int TITLE_X = 14;
    private static final String HEAD_SEPARATOR = " \u203A ";

    private ReaderPainter() {
    }

    /**
     * Sheet geometry for a reader frame r: P = (r.x+5, r.y+22, r.w-10, r.h-27).
     * 由阅读器外框 r 推出的纸张几何：P = (r.x+5, r.y+22, r.w-10, r.h-27)。
     */
    public record Sheet(int x, int y, int width, int height) {
        public static Sheet of(Region reader) {
            return new Sheet(reader.x() + 5, reader.y() + 22, reader.width() - 10, reader.height() - 27);
        }

        public int right() {
            return x + width;
        }

        public int bottom() {
            return y + height;
        }

        /** Text column left edge tx0 = P.x + 11. 文字栏左缘。 */
        public int textLeft() {
            return x + 11;
        }

        /** Text column right edge tx1 = P.right - 11. 文字栏右缘。 */
        public int textRight() {
            return right() - 11;
        }

        /** Measure W = tx1 - tx0 (368 for a 400 px reader); pass it to GuidebookContentRenderer.layout. 版心宽度。 */
        public int measure() {
            return textRight() - textLeft();
        }

        /** Scissored scroll viewport = sheet interior (P.x+2, P.y+2)..(P.r-2, P.b-2). 滚动视口即纸张内侧。 */
        public Region viewport() {
            return new Region(x + 2, y + 2, width - 4, height - 4);
        }

        /** Scrollbar gutter x = tx1 + 5. 滚动条槽横坐标。 */
        public int gutterX() {
            return textRight() + 5;
        }

        /** Thumb drag hit, separate from the text area. 滑块拖动热区，与文字区分开。 */
        public Region scrollHit() {
            return new Region(gutterX() - 1, y + 2, 5, height - 4);
        }
    }

    /**
     * Fit once per layout. Separate the caption from the title on the stub, so the mark never shrinks a name.
     * A long name uses up to two 1x lines. A plain page keeps the mark on its title line.
     * 每次排版只测量一次。票根上的获得标记另起一行，长标题可占两行原字号。无扉画时标记与标题同行。
     */
    public record PageHeader(OrderedText title, int titleWidth, @Nullable OrderedText second, int secondWidth,
                             boolean doubleTitle, int gemRgb, boolean marked, @Nullable OrderedText chipLabel,
                             int chipWidth) {
        public static PageHeader fit(TextRenderer f, String title, int gemRgb, boolean marked, String chipLabel,
                                     int measure, boolean plate) {
            int room = plate ? Plates.stub(measure) - 10 : measure - TITLE_X;
            int titleWidth = f.getWidth(title);
            int chipWidth = marked ? f.getWidth(chipLabel) + 15 : 0;
            boolean full = marked && chipWidth <= room - (plate ? 0 : 2 * titleWidth + 6);
            if (marked && !full) {
                chipWidth = 11;
            }
            if (!plate && marked) {
                room -= chipWidth + 6;
            }
            boolean big = 2 * titleWidth <= room;
            OrderedText first;
            OrderedText second = null;
            if (plate && titleWidth > room) {
                List<OrderedText> lines = f.wrapLines(Text.literal(title), room);
                first = lines.getFirst();
                if (lines.size() == 2) {
                    second = lines.get(1);
                } else if (lines.size() > 2) {
                    // Use the full line before breaking a long translation mid-word. 长译名先用满一行再拆词。
                    int split = title.offsetByCodePoints(0, 1);
                    while (split < title.length()) {
                        int next = title.offsetByCodePoints(split, 1);
                        if (f.getWidth(title.substring(0, next)) > room) break;
                        split = next;
                    }
                    first = plain(title.substring(0, split).stripTrailing());
                    second = plain(ExpressPaint.ellipsize(f, title.substring(split).stripLeading(), room));
                }
            } else {
                first = plain(ExpressPaint.ellipsize(f, title, room));
            }
            return new PageHeader(first, f.getWidth(first), second, second == null ? 0 : f.getWidth(second),
                    big, gemRgb & 0xFFFFFF, marked, full ? plain(chipLabel) : null, chipWidth);
        }
    }

    /** Close × hit box on the reader band (x+w-18, y+4, 14, 14). 阅读器标题带上的关闭热区。 */
    public static Region closeBox(Region reader) {
        return new Region(reader.right() - 18, reader.y() + 4, 14, 14);
    }

    /**
     * Band text laid out once per article (spec §5.3): the crumb, the right-aligned source ending at x+w-22, and the
     * running-head title (ellipsized to crumbMax - 8, drawn after the 5x5 gem). {@code crumbMax} is the room left of
     * the source - 8, or left of the close box - 4.
     * 每篇正文只排版一次的标题带文字：路径、右对齐止于 x+w-22 的来源、页眉标题（截断到 crumbMax - 8，绘于 5x5 宝石之后）。
     * crumbMax 为来源左侧减 8（无来源时为关闭热区左侧减 4）的可用宽度。
     */
    public record Band(@Nullable OrderedText crumb, @Nullable OrderedText source, int sourceWidth,
                       OrderedText headTitle, int headTitleWidth, String title, int gemRgb, int crumbMax) {
        public static Band fit(TextRenderer f, Region reader, String crumb, @Nullable String source, String title,
                               int gemRgb) {
            int box = reader.right() - 18;
            String shownSource = source == null ? "" : ExpressPaint.ellipsize(f, source, reader.width() / 2);
            int sourceWidth = f.getWidth(shownSource);
            int crumbMax = (shownSource.isEmpty() ? box - 4 : box - 4 - sourceWidth - 8) - (reader.x() + 7);
            String head = ExpressPaint.ellipsize(f, title, crumbMax - 8);
            return new Band(crumb.isEmpty() ? null : plain(ExpressPaint.ellipsize(f, crumb, crumbMax)),
                    shownSource.isEmpty() ? null : plain(shownSource), sourceWidth, plain(head), f.getWidth(head),
                    title, gemRgb & 0xFFFFFF, crumbMax);
        }

        /** Hover box of the source label (tooltip "来源：%s"). 来源文字的悬停区域。 */
        public Region sourceHit(Region reader) {
            return new Region(reader.right() - 22 - sourceWidth, reader.y() + 3, source == null ? 0 : sourceWidth, 16);
        }

        /** The running head's section label, ellipsized to the room after " › "; null when it does not fit or only
         * repeats the title ({@link #runningLabel}). 页眉中分节标题按 “ › ” 之后的剩余宽度截断；放不下或与标题重复时为 null。 */
        public @Nullable OrderedText section(TextRenderer f, @Nullable Text section) {
            String label = runningLabel(section, title);
            if (label == null || headTitleWidth + 20 >= crumbMax) {
                return null;
            }
            int room = crumbMax - 8 - headTitleWidth - f.getWidth(HEAD_SEPARATOR);
            return plain(ExpressPaint.ellipsize(f, label, room));
        }
    }

    /**
     * Section part of the running head, or null. Skill pages open with a section named after the page itself
     * (魔女因子, 死亡射线), so a label equal to the title is dropped: the band reads "◆ 魔女因子" and then
     * "◆ 魔女因子 › 持有者", never "◆ 魔女因子 › 魔女因子".
     * 页眉的分节部分，可能为 null。技能页以与页面同名的分节开头（魔女因子、死亡射线），分节名与标题相同时页眉只显示标题，
     * 即先显示“◆ 魔女因子”，再显示“◆ 魔女因子 › 持有者”，避免“魔女因子 › 魔女因子”。
     */
    static @Nullable String runningLabel(@Nullable Text section, String title) {
        if (section == null) {
            return null;
        }
        String label = section.getString();
        return label.strip().equals(title.strip()) ? null : label;
    }

    /** Faction and category give way to the current title and section while reading.
     * 阵营与类别在滚动后换成当前标题与分节。 */
    public static void band(DrawContext c, TextRenderer f, Region reader, Band band, boolean running,
                            @Nullable OrderedText section, boolean closeHover) {
        int x = reader.x();
        int y = reader.y();
        Region close = closeBox(reader);
        PixelSink sink = new DrawContextSink(c);
        GuidePrint.control(sink, close, closeHover, true);
        ExpressPaint.close7(c, close.x() + 4, close.y() + 4, TEXT);
        if (band.source() != null) {
            c.drawText(f, band.source(), reader.right() - 22 - band.sourceWidth(), y + 7, MUTED, false);
        }
        if (running) {
            GuidePrint.jewel(sink, x + 7, y + 9, band.gemRgb());
            c.drawText(f, band.headTitle(), x + 15, y + 7, MINT, false);
            if (section != null) {
                int end = x + 15 + band.headTitleWidth();
                c.drawText(f, HEAD_SEPARATOR, end, y + 7, FAINT, false);
                c.drawText(f, section, end + f.getWidth(HEAD_SEPARATOR), y + 7, MUTED, false);
            }
        } else if (band.crumb() != null) {
            c.drawText(f, band.crumb(), x + 7, y + 7, MINT, false);
        }
    }

    private static OrderedText plain(String text) {
        return OrderedText.styledForwardsVisitedString(text, Style.EMPTY);
    }

    /** Height of a ticket or a plain title. 有无扉画时的页眉高度。 */
    public static int headerHeight(boolean plate) {
        return plate ? PLATE_BLOCK : HEADER_HEIGHT;
    }

    /** Scroll past which the band shows the running head. 超过后标题带显示页眉的滚动量。 */
    public static int runningHeadScroll(boolean plate) {
        return plate ? PLATE_TOP + 35 : RUNNING_HEAD_SCROLL;
    }

    /**
     * Total scroll height includes the optional seal. 滚动内容总高度包含可选的落款火漆。
     *
     * @param plate the page is decorated: a chapter plate with the title and a closing seal under the body
     *              / 页面带点缀：标题在扉画内，正文下方有落款火漆
     */
    public static int contentHeight(GuidebookContentRenderer.Layout body, boolean plate) {
        return headerHeight(plate) + body.displayHeight() + (plate ? SEAL_BLOCK : 0);
    }

    /** Content y where the body ends and the closing seal's block begins. 正文结束、落款火漆区开始的内容坐标。 */
    public static int bodyEnd(GuidebookContentRenderer.Layout body, boolean plate) {
        return headerHeight(plate) + body.displayHeight();
    }

    public static int maxScroll(Sheet sheet, GuidebookContentRenderer.Layout body, boolean plate) {
        return Math.max(0, contentHeight(body, plate) - sheet.viewport().height());
    }

    /** Running-head section: null until the header rule has scrolled away, then the last section with its row top
     * at or above scroll + 6. 页眉的当前分节：标题线滚出前为 null，之后为行顶不低于 scroll + 6 的最后一个分节。 */
    public static @Nullable Text currentSection(GuidebookContentRenderer.Layout body, int scroll, boolean plate) {
        return scroll > runningHeadScroll(plate) ? body.sectionAt(scroll + 6 - headerHeight(plate)) : null;
    }

    /** Frame and sheet under the band, with a pair of binding clips. 标题带下的外框与纸张，左侧两枚装订扣。 */
    public static void frame(DrawContext c, Region reader, boolean trim, boolean bound) {
        PixelSink sink = new DrawContextSink(c);
        GuidePrint.frame(sink, reader, true, trim);
        if (trim && bound) {
            GuidePrint.binding(sink, reader.x(), reader.y() + reader.height() / 3);
            GuidePrint.binding(sink, reader.x(), reader.bottom() - reader.height() / 3);
        }
    }

    /**
     * Scrolled content: header + body inside the viewport scissor, then 8 px PAPER fades (z+1) and the paper
     * scrollbar (z+2, because the fades write depth) when the content overflows.
     * 滚动内容：在视口裁剪内绘制页眉与正文；内容溢出时再绘制 8 像素纸色渐隐（z+1）与纸面滚动条（z+2，因为渐隐会写入深度）。
     *
     * @param plate       a chapter plate occupies the first {@link #PLATE_BLOCK} content pixels (drawn by the caller
     *                    before this), sharing its space with the title
     *                    / 扉画占据内容最上方 PLATE_BLOCK 像素，与标题共享高度
     * @param hoveredDemo the demo button under the pointer, drawn lit / 指针下的演示按钮，以点亮状态绘制
     * @param sourceLit   the pointer is on the closing "查看源码" button / 指针位于末尾的“查看源码”按钮上
     */
    public static void content(DrawContext c, TextRenderer f, Sheet s, PageHeader header,
                               GuidebookContentRenderer.Layout body, int scroll, boolean thumbHot, boolean plate,
                               @Nullable GuidebookContentRenderer.Demo hoveredDemo, boolean sourceLit) {
        Region view = s.viewport();
        int originY = view.y() - scroll;
        c.enableScissor(view.x(), view.y(), view.right(), view.bottom());
        if (scroll < headerHeight(plate)) {
            pageHeader(c, f, header, s.textLeft(), s.textRight(), originY, plate);
        }
        body(c, f, body, s.textLeft(), originY + headerHeight(plate), view.y(), view.bottom(), hoveredDemo,
                sourceLit);
        c.disableScissor();
        int total = contentHeight(body, plate);
        if (total <= view.height()) {
            return;
        }
        if (scroll > 0) {
            ExpressPaint.fadeTop(c, view.x(), view.y(), view.right(), PAPER & 0xFFFFFF);
        }
        if (scroll < total - view.height()) {
            ExpressPaint.fadeBottom(c, view.x(), view.bottom(), view.right(), PAPER & 0xFFFFFF);
        }
        int track = view.height() - 4;
        int thumb = ExpressPaint.thumbSize(track, view.height(), total);
        int thumbY = ExpressPaint.thumbOffset(view.y() + 2, track, thumb, scroll, view.height(), total);
        c.getMatrices().push();
        c.getMatrices().translate(0, 0, 2);
        GuidePrint.scroll(new DrawContextSink(c), s.gutterX(), view.y() + 2, track, thumbY, thumb, thumbHot, true);
        c.getMatrices().pop();
    }

    /** Title, then a small punched mark for entries observed this round. 标题与本局获得标记。 */
    private static void pageHeader(DrawContext c, TextRenderer f, PageHeader h, int left, int right, int y,
                                   boolean plate) {
        PixelSink sink = new DrawContextSink(c);
        int cx = left + Plates.stub(right - left) / 2;
        int x = plate ? cx - h.titleWidth() * (h.doubleTitle() ? 2 : 1) / 2 : left + TITLE_X;
        int top = y + (plate ? PLATE_TOP + 20 : 8);
        int ink = plate ? TEXT : INK;
        if (!plate) {
            GuidePrint.jewel(sink, left + 2, y + 14, h.gemRgb());
            c.fill(left, y + 28, right, y + 29, INK_RULE);
        }
        if (h.doubleTitle()) {
            c.getMatrices().push();
            c.getMatrices().translate(x, top, 0);
            c.getMatrices().scale(2, 2, 1);
            c.drawText(f, h.title(), 0, 0, ink, false);
            c.getMatrices().pop();
        } else {
            c.drawText(f, h.title(), x, top + (h.second() == null ? 4 : 0), ink, false);
            if (h.second() != null) {
                c.drawText(f, h.second(), cx - h.secondWidth() / 2, top + 10, ink, false);
            }
        }
        if (h.marked()) {
            int chipX = plate ? cx - h.chipWidth() / 2 : right - h.chipWidth();
            int chipY = y + (plate ? PLATE_TOP + 41 : 10);
            GuidePrint.cut(sink, chipX, chipY, h.chipWidth(), 12, GOLD);
            ExpressPaint.star(c, chipX + 2, chipY + 2, NIGHT);
            if (h.chipLabel() != null) {
                c.drawText(f, h.chipLabel(), chipX + 12, chipY + 2, NIGHT, false);
            }
        } else if (plate) {
            int line = y + PLATE_TOP + 46;
            c.fill(cx - 20, line, cx - 5, line + 1, MUTED);
            GuidePrint.jewel(sink, cx - 2, line - 2, h.gemRgb());
            c.fill(cx + 6, line, cx + 21, line + 1, MUTED);
        }
    }

    /**
     * Laid body lines and ornaments with body origin (tx0, bodyTop); rows entirely outside [clipTop, clipBottom)
     * are skipped (the caller's scissor still clips partial rows). Text is INK without shadow; runs carry their tones.
     * 以 (tx0, bodyTop) 为正文原点绘制排版行与装饰；完全位于 [clipTop, clipBottom) 之外的行被跳过（部分可见的行由调用方裁剪）。
     */
    public static void body(DrawContext c, TextRenderer f, GuidebookContentRenderer.Layout body, int tx0, int bodyTop,
                            int clipTop, int clipBottom, @Nullable GuidebookContentRenderer.Demo hoveredDemo) {
        body(c, f, body, tx0, bodyTop, clipTop, clipBottom, hoveredDemo, false);
    }

    /** @param sourceLit the pointer is on the closing "查看源码" button / 指针位于末尾的“查看源码”按钮上 */
    public static void body(DrawContext c, TextRenderer f, GuidebookContentRenderer.Layout body, int tx0, int bodyTop,
                            int clipTop, int clipBottom, @Nullable GuidebookContentRenderer.Demo hoveredDemo,
                            boolean sourceLit) {
        float scale = body.scale();
        if (scale != 1.0F) {
            // Laid in units of 1/scale GUI pixels: draw them magnified about the body origin, clipping in units.
            // 按 1/scale GUI 像素的单位排版：以正文原点为基准放大绘制，裁剪范围也换算成单位。
            c.getMatrices().push();
            c.getMatrices().translate(tx0, bodyTop, 0);
            c.getMatrices().scale(scale, scale, 1);
            bodyAt(c, f, body, 0, 0, (int) Math.floor((clipTop - bodyTop) / scale),
                    (int) Math.ceil((clipBottom - bodyTop) / scale), hoveredDemo, sourceLit);
            c.getMatrices().pop();
            return;
        }
        bodyAt(c, f, body, tx0, bodyTop, clipTop, clipBottom, hoveredDemo, sourceLit);
    }

    private static void bodyAt(DrawContext c, TextRenderer f, GuidebookContentRenderer.Layout body, int tx0,
                               int bodyTop, int clipTop, int clipBottom,
                               @Nullable GuidebookContentRenderer.Demo hoveredDemo, boolean sourceLit) {
        PixelSink sink = new DrawContextSink(c);
        for (Ornament ornament : body.ornaments()) {
            int top = bodyTop + ornament.y() - 2;
            if (top + ornament.height() + 4 <= clipTop || top >= clipBottom) {
                continue;
            }
            boolean lit = ornament.kind() == Ornament.Kind.SOURCE ? sourceLit
                    : hoveredDemo != null && ornament.kind() == Ornament.Kind.DEMO && ornament.y() == hoveredDemo.y();
            ornament(c, sink, ornament, tx0, bodyTop, lit);
        }
        for (RenderedLine line : body.lines()) {
            int y = bodyTop + line.y();
            if (y + f.fontHeight <= clipTop || y >= clipBottom) {
                continue;
            }
            c.drawText(f, line.text(), tx0 + line.indent(), y, INK, false);
        }
    }

    private static void ornament(DrawContext c, PixelSink sink, Ornament o, int tx0, int bodyTop, boolean lit) {
        int x = tx0 + o.x();
        int y = bodyTop + o.y();
        int cx = x + o.width() / 2;
        switch (o.kind()) {
            case SECTION_MARK -> GuidePrint.station(sink, x + 1, y, o.color());
            case SECTION_RULE -> c.fill(x, y, x + o.width(), y + o.height(), o.color());
            case BULLET -> c.fill(x - 1, y + 1, x + 3, y + 2, o.color());
            case QUOTE_RULE -> {
                c.fill(cx - 14, y, cx - 3, y + 1, o.color());
                ExpressPaint.diamond(c, cx - 2, y - 2, INK_FAINT);
                c.fill(cx + 4, y, cx + 15, y + 1, o.color());
            }
            case CALLOUT -> {
                c.fill(x, y, x + o.width(), y + o.height(), o.color());
                c.fill(x, y, x + 2, y + o.height(), o.color() == CALLOUT ? TEAL : MINT);
            }
            case DIVIDER -> {
                c.fill(cx - Math.min(48, o.width() / 2), y + 2, cx - 6, y + 3, o.color());
                c.fill(cx + 7, y + 2, cx + Math.min(49, o.width() / 2), y + 3, o.color());
                ExpressPaint.diamondOutline(c, cx - 2, y, TEAL);
                c.fill(cx - 10, y + 2, cx - 8, y + 3, TEAL);
                c.fill(cx + 9, y + 2, cx + 11, y + 3, TEAL);
            }
            case TAILPIECE -> {
                ExpressPaint.diamond(c, cx - 2, y, o.color());
                c.fill(cx - 8, y + 2, cx - 6, y + 3, o.color());
                c.fill(cx + 7, y + 2, cx + 9, y + 3, o.color());
            }
            case DEMO, SOURCE -> {
                // The whole strip is clickable. The typesetter supplies the label, the drawer reverses its ink.
                // 整条均可点击。文字由排版器提供，抽屉使用亮色字。
                boolean source = o.kind() == Ornament.Kind.SOURCE;
                GuidePrint.action(sink, x, y, o.width(), o.height(), source, lit, o.color() != TEAL);
                if (source) {
                    ExpressPaint.codeMark(c, x + 4, y + 7, MINT);
                } else {
                    ExpressPaint.play(c, x + 9, y + 7, GOLD);
                }
            }
        }
    }

    /** Height of the frontispiece block, book top to diamond bottom. 扉页内容块高度（书本顶边到菱形底边）。 */
    public static final int FRONTISPIECE_HEIGHT = 109;

    /**
     * Frontispiece for the standalone screen with nothing selected (spec §5.7, m6): 2x book, title (2x, or 1x when
     * it does not fit), double rule, select hint, key hint and a brass diamond. The block starts at 28 % of the sheet,
     * raised when needed so it ends 4 px inside the paper; on sheets too short even for that (forced GUI scale,
     * height below ~160) the diamond and then the key hint are dropped, and the rest is clipped to the paper.
     * 独立界面未选中条目时的扉页：2 倍书本、标题（放不下时 1 倍）、双线、选择提示、按键提示与黄铜菱形。内容块从纸张 28%
     * 处开始，必要时上移，使其止于纸张内 4 像素；纸张矮到仍放不下时（强制 GUI 缩放、高度低于约 160）依次省略菱形与按键提示，
     * 其余内容裁剪在纸张内。
     *
     * @param plate the player's chapter plate sits at the top of the sheet, so the block starts below it
     *              / 纸页顶部有玩家的扉画时，内容块从其下方开始
     */
    public static void frontispiece(DrawContext c, TextRenderer f, Sheet s, OrderedText title, OrderedText selectEntry,
                                    OrderedText keysHint, boolean plate) {
        int cx = (s.x() + s.right()) / 2;
        int top = s.y() + Math.max(plate ? PLATE_BLOCK + 2 : 4,
                Math.min(Math.round(s.height() * 0.28f), s.height() - FRONTISPIECE_HEIGHT - 4));
        int limit = s.bottom() - 2;
        Region view = s.viewport();
        c.enableScissor(view.x(), view.y(), view.right(), view.bottom());
        c.draw(() -> {
            for (int i = 0; i < 3; i++) {
                int reach = 61 - i * 11;
                int y = top + 12 + i * 4;
                c.fill(cx - reach, y, cx - 22, y + 2, TEAL);
                c.fill(cx + 22, y, cx + reach, y + 2, TEAL);
            }
        });
        ExpressPaint.bookIcon2x(c, cx - 16, top);
        int titleWidth = f.getWidth(title);
        if (2 * titleWidth <= s.width() - 32) {
            c.getMatrices().push();
            c.getMatrices().translate(cx - titleWidth, top + 40, 0);
            c.getMatrices().scale(2, 2, 1); // exact 2x only / 仅允许精确 2 倍
            c.drawText(f, title, 0, 0, INK, false);
            c.getMatrices().pop();
        } else {
            c.drawText(f, title, cx - titleWidth / 2, top + 44, INK, false);
        }
        c.fill(cx - 60, top + 62, cx + 60, top + 63, INK_RULE);
        c.fill(cx - 60, top + 64, cx + 60, top + 65, INK_RULE_SOFT);
        c.drawText(f, selectEntry, cx - f.getWidth(selectEntry) / 2, top + 72, INK, false);
        if (top + 96 <= limit) {
            c.drawText(f, keysHint, cx - f.getWidth(keysHint) / 2, top + 88, INK_MUTED, false);
        }
        if (top + FRONTISPIECE_HEIGHT <= limit) {
            ExpressPaint.diamondOutline(c, cx - 2, top + 104, TEAL);
        }
        c.disableScissor();
    }
}
