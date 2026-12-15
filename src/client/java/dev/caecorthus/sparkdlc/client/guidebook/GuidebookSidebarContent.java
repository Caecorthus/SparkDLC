package dev.caecorthus.sparkdlc.client.guidebook;

import dev.caecorthus.sparkdlc.client.guidebook.render.CjkLineBreaker;
import dev.caecorthus.sparkdlc.client.guidebook.render.GuidebookContentRenderer;
import dev.caecorthus.sparkdlc.client.guidebook.render.GuidebookContentRenderer.Layout;
import dev.caecorthus.sparkdlc.client.guidebook.render.GuidebookContentRenderer.Ornament;
import dev.caecorthus.sparkdlc.client.guidebook.render.GuidebookContentRenderer.RenderedLine;
import dev.caecorthus.sparkdlc.client.guidebook.ui.ReaderPainter;
import dev.caecorthus.sparkdlc.client.ponder.PonderSupport;
import dev.caecorthus.sparkdlc.guidebook.GuidebookLayout.Region;
import dev.caecorthus.sparkdlc.guidebook.GuidebookPanelState;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookBlock;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookBlockType;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookPage;
import dev.caecorthus.sparkdlc.guidebook.decor.GuidePalette;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/** Authored guide text on the dark sidebar, with its semantic colour families and chapter folds intact.
 * 暗底侧栏沿用指南原文、语义色彩与章节结构；居中指南仍使用原排版结果。
 */
final class GuidebookSidebarContent {
    record Section(String id, int index, int y, int height, boolean folded) { }
    record Content(Layout body, List<Section> sections) { }

    private GuidebookSidebarContent() { }

    static Content layout(String roleId, List<GuidebookBlock> blocks, TextRenderer font, int width,
                          Function<String, String> translate, GuidebookPanelState state) {
        return layout(roleId, blocks, font, width, translate, state, true);
    }

    static Content layout(String roleId, List<GuidebookBlock> blocks, TextRenderer font, int width,
                          Function<String, String> translate, GuidebookPanelState state, boolean foldSections) {
        List<GuidebookBlock> visible = new ArrayList<>();
        List<Boolean> folded = new ArrayList<>();
        boolean hidden = false;
        for (GuidebookBlock block : blocks) {
            if (block.type() == GuidebookBlockType.SECTION) {
                int index = folded.size();
                hidden = foldSections && state.sectionFolded(roleId + "/" + index, index);
                folded.add(hidden);
                visible.add(block);
            } else if (!hidden) visible.add(block);
        }
        Layout original = GuidebookContentRenderer.layout(new GuidebookPage(visible), font, width, translate, PonderSupport::canPlay);
        List<Section> sections = new ArrayList<>();
        for (Ornament ornament : original.ornaments()) {
            if (ornament.kind() != Ornament.Kind.SECTION_MARK) continue;
            int index = sections.size();
            int y = ornament.y() - GuidebookContentRenderer.SECTION_MARK_OFFSET;
            // Use the actual CJK-wrapped row for clicks, including a second or third line of the heading.
            // 标题热区直接采用中日韩断行后的整行高度，包含标题折出的第二、第三行。
            sections.add(new Section(roleId + "/" + index, index, y, ornament.height(), folded.get(index)));
        }
        List<RenderedLine> lines = original.lines().stream().map(line -> {
            List<CjkLineBreaker.Cell> cells = new ArrayList<>();
            line.text().accept((index, style, point) -> {
                int colour = style.getColor() == null ? GuidePalette.INK : 0xFF000000 | style.getColor().getRgb();
                cells.add(new CjkLineBreaker.Cell(point, style.withColor(darkColour(colour) & 0xFFFFFF)));
                return true;
            });
            return new RenderedLine(CjkLineBreaker.toOrderedText(cells), line.indent(), line.y());
        }).toList();
        // A folding row puts its +/- in the mark's slot. Long headings keep the whole text measure.
        // 折叠行用分节符号的位置显示加减号，长标题仍可使用整栏文字宽度。
        List<Ornament> ornaments = original.ornaments().stream()
                .filter(o -> !foldSections || o.kind() != Ornament.Kind.SECTION_MARK)
                .map(o -> new Ornament(o.kind(), o.x(), o.y(), o.width(), o.height(),
                        o.kind() == Ornament.Kind.CALLOUT ? 0x2085E3CB : darkColour(o.color()), o.label())).toList();
        return new Content(new Layout(lines, ornaments, original.height(), original.demos()), List.copyOf(sections));
    }

    static void scrollbar(DrawContext context, ReaderPainter.Sheet sheet, Region view, int height, int scroll) {
        if (height <= view.height() || view.height() <= 0) return;
        int thumb = Math.min(view.height(), Math.max(12, view.height() * view.height() / height));
        int top = view.y() + (view.height() - thumb) * scroll / (height - view.height());
        int x = sheet.measure() <= 40 ? sheet.textRight() + 1 : view.right() - 2;
        context.fill(x, top, x + 1, top + thumb, GuidePalette.MINT);
    }

    /** Keep authored hues and the guide's green/red/blue/purple/gold hierarchy readable on the night-blue backing.
     * 保留作者自定色及绿、红、蓝、紫、金的语义层次，仅适配暗底亮度。
     */
    static int darkColour(int colour) {
        if (colour == GuidePalette.INK) return GuidePalette.TEXT;
        if (colour == GuidePalette.INK_MUTED) return GuidePalette.MUTED;
        if (colour == GuidePalette.TEAL) return GuidePalette.MINT;
        if (colour == GuidePalette.P_GOOD) return 0xFFABED9B;
        if (colour == GuidePalette.P_DANGER) return 0xFFFF9A9A;
        if (colour == GuidePalette.P_INFO) return 0xFF9FCEFF;
        if (colour == GuidePalette.P_ITEM) return 0xFFDCB7FF;
        if (colour == GuidePalette.P_MONEY) return GuidePalette.GOLD;
        if (colour == GuidePalette.INK_RULE || colour == GuidePalette.INK_RULE_SOFT) return 0x6085E3CB;
        int r = (colour >> 16) & 255, g = (colour >> 8) & 255, b = colour & 255;
        if (r * 0.2126 + g * 0.7152 + b * 0.0722 < 145) {
            r = (r + 255) / 2;
            g = (g + 255) / 2;
            b = (b + 255) / 2;
        }
        return (colour & 0xFF000000) | r << 16 | g << 8 | b;
    }
}
