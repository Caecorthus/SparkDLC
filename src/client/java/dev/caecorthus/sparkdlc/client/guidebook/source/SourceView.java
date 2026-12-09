package dev.caecorthus.sparkdlc.client.guidebook.source;

import dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPaint;
import dev.caecorthus.sparkdlc.client.guidebook.ui.SourcePainter;
import dev.caecorthus.sparkdlc.guidebook.GuidebookLayout.Region;
import dev.caecorthus.sparkdlc.guidebook.source.JavaHighlighter;
import dev.caecorthus.sparkdlc.guidebook.source.SourceFile;
import dev.caecorthus.sparkdlc.guidebook.source.SourceGrid;
import dev.caecorthus.sparkdlc.guidebook.source.SourceOrigin;
import dev.caecorthus.sparkdlc.guidebook.source.SourceViewLayout;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * State and input of the guidebook's source view: which file of the entry is shown, both scroll offsets, the open
 * file list and the thumb drag. One per guide screen; {@code GuidebookScreen} decides when the view is open and hands
 * it the reader's sheet area with every call. A file is highlighted and laid on its grid the first time it is shown
 * and kept for the life of the screen.
 * 指南书源码视图的状态与输入：当前显示条目的哪个文件、两个方向的滚动量、是否打开文件列表，以及滑块拖动。每个指南界面一个；
 * 何时打开由 {@code GuidebookScreen} 决定，每次调用都传入正文纸张区域。文件在第一次显示时高亮并铺到网格上，之后在界面存续
 * 期间一直保留。
 */
public final class SourceView {
    /** What a click did. 一次点击的结果。 */
    public enum Click {
        /** Outside the view. 在视图之外。 */
        OUTSIDE,
        HANDLED,
        /** "返回正文": the screen leaves the view. 由界面退出源码视图。 */
        BACK
    }

    private static final String ORIGIN_SELF = "sparkdlc";
    private static final String ELLIPSIS = "\u2026";
    private static final int WHEEL_LINES = 3;
    private static final int WHEEL_COLUMNS = 8;

    private final TextRenderer font;
    private final SourcePainter.Glyphs glyphs;
    private final OrderedText backLabel;
    private final int backWidth;
    private final Text backTip;
    private final Text previousTip;
    private final Text nextTip;
    private final Text filesTip;
    private final OrderedText missingLine;
    /** Highlighted files; empty = the text is not in the bundle. 已高亮的文件；空值表示包内没有该文本。 */
    private final Map<SourceFile, Optional<SourceGrid>> grids = new HashMap<>();

    private List<SourceFile> files = List.of();
    private List<SourcePainter.PickRow> pickRows = List.of();
    private int widestPickRow;
    private int index;
    private int scrollX;
    private int scrollY;
    private boolean pickerOpen;
    private int pickerScroll;
    private boolean dragging;
    private Frame frame;

    /** @param translate resolves a lang key to the guide's (always Chinese) wording / 把语言键解析为指南使用的（始终为中文）文字 */
    public SourceView(TextRenderer font, Function<String, String> translate) {
        this.font = font;
        this.glyphs = new SourcePainter.Glyphs(font);
        String back = translate.apply("guidebook.sparkdlc.source.back");
        this.backLabel = plain(back);
        this.backWidth = font.getWidth(back);
        this.backTip = Text.literal(back);
        this.previousTip = Text.literal(translate.apply("guidebook.sparkdlc.source.previous"));
        this.nextTip = Text.literal(translate.apply("guidebook.sparkdlc.source.next"));
        this.filesTip = Text.literal(translate.apply("guidebook.sparkdlc.source.files"));
        this.missingLine = plain(translate.apply("guidebook.sparkdlc.source.missing"));
    }

    /**
     * The files of the article now open. The same list keeps the current file and its scroll (a re-layout); another
     * list starts at its first file.
     * 当前打开的正文对应的文件。列表不变时保留当前文件与滚动位置（仅重新排版）；换了列表则从第一个文件开始。
     */
    public void files(List<SourceFile> next) {
        frame = null;
        if (next.equals(files)) {
            return;
        }
        files = List.copyOf(next);
        List<SourcePainter.PickRow> rows = new ArrayList<>(files.size());
        widestPickRow = 0;
        for (SourceFile file : files) {
            String tag = originTag(file);
            int tagWidth = tag == null ? 0 : font.getWidth(tag);
            rows.add(new SourcePainter.PickRow(plain(file.fileName()), tag == null ? null : plain(tag), tagWidth));
            widestPickRow = Math.max(widestPickRow,
                    4 + font.getWidth(file.fileName()) + (tag == null ? 0 : 10 + tagWidth) + 8);
        }
        pickRows = List.copyOf(rows);
        reset();
    }

    /** Back to the first file, top left, list closed: the view is entered afresh. 回到第一个文件的左上角并关闭列表：重新进入视图。 */
    public void reset() {
        index = 0;
        scrollX = 0;
        scrollY = 0;
        pickerOpen = false;
        pickerScroll = 0;
        dragging = false;
        frame = null;
    }

    /** Drop every highlighted file (the bundle was reloaded). 丢弃全部已高亮的文件（源码包已重载）。 */
    public void forget() {
        grids.clear();
        frame = null;
    }

    public int fileIndex() {
        return index;
    }

    /** File name of the file shown, "" when the entry has none. 当前文件名；条目没有文件时为空串。 */
    public String fileName() {
        return files.isEmpty() ? "" : files.get(index).fileName();
    }

    /**
     * Draws the view over {@code area} and returns the tooltip of the control under the pointer, if any.
     * 在 area 上绘制视图，并返回指针下控件的提示（没有则为 null）。
     */
    public @Nullable Text render(DrawContext context, Region area, int mouseX, int mouseY) {
        Frame f = frame(area);
        if (f == null) {
            return null;
        }
        SourceViewLayout layout = f.layout();
        SourceViewLayout.Strip strip = f.strip();
        boolean overPicker = pickerOpen && f.picker().box().contains(mouseX, mouseY);
        boolean backHover = !overPicker && strip.back().contains(mouseX, mouseY);
        boolean tabHover = !overPicker && strip.tab().contains(mouseX, mouseY);
        boolean previousHover = !overPicker && strip.previous().contains(mouseX, mouseY);
        boolean nextHover = !overPicker && strip.next().contains(mouseX, mouseY);
        boolean thumbHot = dragging || !overPicker && layout.track().contains(mouseX, mouseY);
        SourcePainter.Hover hover = new SourcePainter.Hover(backHover, tabHover, previousHover, nextHover, thumbHot);
        boolean pickable = files.size() > 1;
        context.draw(() -> SourcePainter.panel(context, font, layout, strip, f.chrome(), hover, pickable, pickerOpen,
                index > 0, index < files.size() - 1));
        SourceGrid grid = f.grid();
        if (grid == null) {
            context.draw(() -> SourcePainter.missing(context, font, layout, missingLine));
        } else {
            context.draw(() -> SourcePainter.code(context, glyphs, layout, grid, scrollX, scrollY, thumbHot));
        }
        if (pickerOpen) {
            int hovered = f.picker().rowAt(mouseX, mouseY, pickerScroll, files.size());
            // Above the code: glyphs sit slightly in front of fills of the same depth. 抬到代码之上：同一深度下文字略高于色块。
            context.getMatrices().push();
            context.getMatrices().translate(0, 0, 5);
            context.draw(() -> SourcePainter.picker(context, font, f.picker(), pickRows, pickerScroll, index,
                    hovered));
            context.getMatrices().pop();
            return null;
        }
        if (backHover && !strip.backLabel()) {
            return backTip;
        }
        if (tabHover && pickable) {
            return filesTip;
        }
        if (previousHover && index > 0) {
            return previousTip;
        }
        if (nextHover && index < files.size() - 1) {
            return nextTip;
        }
        return null;
    }

    public Click mouseClicked(Region area, double mouseX, double mouseY) {
        Frame f = frame(area);
        if (f == null) {
            return Click.OUTSIDE;
        }
        SourceViewLayout.Strip strip = f.strip();
        if (pickerOpen) {
            // The list is modal: a click picks a file or only closes it. 列表是模态的：点击要么选中文件，要么只关闭列表。
            int row = f.picker().rowAt(mouseX, mouseY, pickerScroll, files.size());
            pickerOpen = false;
            if (row >= 0) {
                show(row);
            }
            return Click.HANDLED;
        }
        if (!f.layout().panel().contains(mouseX, mouseY)) {
            return Click.OUTSIDE;
        }
        if (strip.back().contains(mouseX, mouseY)) {
            return Click.BACK;
        }
        if (strip.tab().contains(mouseX, mouseY)) {
            if (files.size() > 1) {
                pickerOpen = true;
                // Open with the current file in sight. 打开时让当前文件可见。
                pickerScroll = Math.max(0, Math.min(f.picker().maxScroll(files.size()),
                        index - f.picker().rows() / 2));
            }
        } else if (strip.previous().contains(mouseX, mouseY)) {
            show(index - 1);
        } else if (strip.next().contains(mouseX, mouseY)) {
            show(index + 1);
        } else if (f.grid() != null && f.layout().track().contains(mouseX, mouseY)
                && f.layout().maxScrollY(f.grid().lineCount()) > 0) {
            dragging = true;
            scrollY = f.layout().scrollForThumb(mouseY, f.grid().lineCount());
        }
        return Click.HANDLED;
    }

    /** True while the vertical thumb is being dragged. 正在拖动纵向滑块时为真。 */
    public boolean mouseDragged(Region area, double mouseY) {
        Frame f = frame(area);
        if (!dragging || f == null || f.grid() == null) {
            return false;
        }
        scrollY = f.layout().scrollForThumb(mouseY, f.grid().lineCount());
        return true;
    }

    public boolean mouseReleased() {
        boolean was = dragging;
        dragging = false;
        return was;
    }

    /**
     * Wheel over the view: vertical by default, horizontal with Shift or a horizontal wheel; over the open file list
     * it scrolls the list.
     * 视图上的滚轮：默认纵向，按住 Shift 或使用横向滚轮时为横向；指针在打开的文件列表上时滚动列表。
     */
    public void mouseScrolled(Region area, double mouseX, double mouseY, double horizontal, double vertical,
                              boolean shift) {
        Frame f = frame(area);
        if (f == null) {
            return;
        }
        if (pickerOpen) {
            if (f.picker().box().contains(mouseX, mouseY)) {
                pickerScroll = clamp(pickerScroll - (int) Math.signum(vertical), f.picker().maxScroll(files.size()));
            }
            return;
        }
        if (f.grid() == null) {
            return;
        }
        double across = horizontal + (shift ? vertical : 0);
        double down = shift ? 0 : vertical;
        scrollY = clamp(scrollY - (int) Math.round(down * WHEEL_LINES * SourceViewLayout.LINE),
                f.layout().maxScrollY(f.grid().lineCount()));
        scrollX = clamp(scrollX - (int) Math.round(across * WHEEL_COLUMNS * SourceViewLayout.CELL),
                f.layout().maxScrollX(f.grid().columns()));
    }

    /**
     * Page Up / Page Down / Home / End scroll; Left / Right and {@code [} / {@code ]} switch file. Escape is the
     * screen's: see {@link #closePicker()}.
     * Page Up / Page Down / Home / End 滚动；左右方向键与 {@code [} / {@code ]} 切换文件。Escape 由界面处理，见 closePicker()。
     */
    public boolean keyPressed(Region area, int key) {
        Frame f = frame(area);
        if (f == null) {
            return false;
        }
        switch (key) {
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_LEFT_BRACKET -> show(index - 1);
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_RIGHT_BRACKET -> show(index + 1);
            case GLFW.GLFW_KEY_PAGE_UP, GLFW.GLFW_KEY_PAGE_DOWN, GLFW.GLFW_KEY_HOME, GLFW.GLFW_KEY_END -> {
                if (f.grid() != null) {
                    int max = f.layout().maxScrollY(f.grid().lineCount());
                    int page = Math.max(SourceViewLayout.LINE, f.layout().code().height() - SourceViewLayout.LINE);
                    scrollY = switch (key) {
                        case GLFW.GLFW_KEY_PAGE_UP -> clamp(scrollY - page, max);
                        case GLFW.GLFW_KEY_PAGE_DOWN -> clamp(scrollY + page, max);
                        case GLFW.GLFW_KEY_HOME -> 0;
                        default -> max;
                    };
                    if (key == GLFW.GLFW_KEY_HOME) {
                        scrollX = 0;
                    }
                }
            }
            default -> {
                return false;
            }
        }
        pickerOpen = false;
        return true;
    }

    /** Closes the file list; false when it was not open (Escape then leaves the view). 关闭文件列表；本来就没打开时返回 false（此时 Escape 退出视图）。 */
    public boolean closePicker() {
        boolean was = pickerOpen;
        pickerOpen = false;
        return was;
    }

    private void show(int file) {
        if (file < 0 || file >= files.size() || file == index) {
            return;
        }
        index = file;
        scrollX = 0;
        scrollY = 0;
        dragging = false;
        frame = null;
    }

    /** Layout and fitted text for the area and file, rebuilt only when either changes; scroll is clamped here.
     * 当前区域与文件的布局和排好的文字，仅在二者之一变化时重建；滚动量在这里限制范围。 */
    private @Nullable Frame frame(Region area) {
        if (files.isEmpty()) {
            return null;
        }
        Frame f = frame;
        if (f == null || !f.area().equals(area)) {
            f = frame = build(area);
        }
        SourceGrid grid = f.grid();
        scrollY = grid == null ? 0 : clamp(scrollY, f.layout().maxScrollY(grid.lineCount()));
        scrollX = grid == null ? 0 : clamp(scrollX, f.layout().maxScrollX(grid.columns()));
        pickerScroll = clamp(pickerScroll, f.picker().maxScroll(files.size()));
        return f;
    }

    private Frame build(Region area) {
        SourceFile file = files.get(index);
        SourceGrid grid = grids.computeIfAbsent(file, key -> {
            String text = GuidebookSources.text(key);
            return text == null ? Optional.empty()
                    : Optional.of(SourceGrid.of(JavaHighlighter.highlight(text), glyphs::columns));
        }).orElse(null);
        SourceViewLayout layout = SourceViewLayout.of(area, grid == null ? 0 : grid.lineCount());
        String name = file.fileName();
        String tag = originTag(file);
        String count = (index + 1) + " / " + files.size();
        int nameWidth = font.getWidth(name);
        int tagWidth = tag == null ? 0 : 6 + font.getWidth(tag);
        SourceViewLayout.Strip strip = SourceViewLayout.Strip.fit(layout.strip(), backWidth, nameWidth + tagWidth,
                font.getWidth(count));
        if (strip.nameRoom() < nameWidth + tagWidth) {
            // The name outranks the origin tag; the status line still names the origin. 文件名比出处标记重要；状态行仍会写明出处。
            tag = null;
            name = ExpressPaint.ellipsize(font, name, strip.nameRoom());
            nameWidth = font.getWidth(name);
        }
        SourcePainter.Chrome chrome = new SourcePainter.Chrome(backLabel, plain(name), nameWidth,
                tag == null ? null : plain(tag), !ORIGIN_SELF.equals(file.origin()), plain(count),
                OrderedText.styledForwardsVisitedString(
                        status(file, layout.status().width() - 2 * SourcePainter.STATUS_INSET),
                        SourcePainter.CODE_FONT));
        return new Frame(area, layout, strip, chrome, grid,
                SourceViewLayout.Picker.fit(layout, strip.tab(), files.size(), widestPickRow));
    }

    /** The origin's name for an upstream file, null for this mod's own. 上游文件的出处名；本模组自己的文件为 null。 */
    private static @Nullable String originTag(SourceFile file) {
        if (ORIGIN_SELF.equals(file.origin())) {
            return null;
        }
        SourceOrigin origin = GuidebookSources.origin(file.origin());
        return origin == null ? file.origin() : origin.name();
    }

    /**
     * "name version · licence · path". When it does not fit, the path loses leading folders ("…/role/Foo.java")
     * before anything is cut from the end.
     * “名称 版本 · 许可证 · 路径”。放不下时先去掉路径开头的目录（“…/role/Foo.java”），仍放不下才从末尾截断。
     */
    private String status(SourceFile file, int room) {
        SourceOrigin origin = GuidebookSources.origin(file.origin());
        String head = origin == null ? "" : origin.name() + " " + origin.version() + " · " + origin.license()
                + " · ";
        String path = file.path();
        String line = head + path;
        while (codeWidth(line) > room) {
            int slash = path.indexOf('/', path.startsWith(ELLIPSIS + "/") ? 2 : 0);
            if (slash < 0) {
                while (!line.isEmpty() && codeWidth(line + ELLIPSIS) > room) {
                    line = line.substring(0, line.length() - 1);
                }
                return line.isEmpty() ? line : line + ELLIPSIS;
            }
            path = ELLIPSIS + path.substring(slash);
            line = head + path;
        }
        return line;
    }

    /** Width of chrome text set in the code font (proportional there, unlike the grid). 以代码字体排的界面文字宽度（此处按比例字宽，不走网格）。 */
    private int codeWidth(String text) {
        return font.getWidth(Text.literal(text).setStyle(SourcePainter.CODE_FONT));
    }

    private static int clamp(int value, int max) {
        return Math.max(0, Math.min(max, value));
    }

    private static OrderedText plain(String text) {
        return OrderedText.styledForwardsVisitedString(text, Style.EMPTY);
    }

    /** @param grid null when the file's text is missing / 文件文本缺失时为 null */
    private record Frame(Region area, SourceViewLayout layout, SourceViewLayout.Strip strip,
                         SourcePainter.Chrome chrome, @Nullable SourceGrid grid, SourceViewLayout.Picker picker) {
    }
}
