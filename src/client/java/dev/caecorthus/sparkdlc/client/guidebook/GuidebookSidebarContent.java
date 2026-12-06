package dev.caecorthus.sparkdlc.client.guidebook;

import dev.caecorthus.sparkdlc.client.guidebook.render.CjkLineBreaker;
import dev.caecorthus.sparkdlc.client.guidebook.render.GuidebookContentRenderer;
import dev.caecorthus.sparkdlc.client.guidebook.render.GuidebookContentRenderer.Layout;
import dev.caecorthus.sparkdlc.client.guidebook.render.GuidebookContentRenderer.Ornament;
import dev.caecorthus.sparkdlc.client.guidebook.render.GuidebookContentRenderer.RenderedLine;
import dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette;
import dev.caecorthus.sparkdlc.client.ponder.PonderSupport;
import dev.caecorthus.sparkdlc.guidebook.GuidebookPanelState;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookBlock;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookBlockType;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookPage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.font.TextRenderer;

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
            int height = Math.max(15, font.wrapLines(ornament.label(), Math.max(1, width - 9)).size()
                    * GuidebookContentRenderer.LINE_HEIGHT + 3);
            sections.add(new Section(roleId + "/" + index, index, y, height, folded.get(index)));
        }
        List<RenderedLine> lines = original.lines().stream().map(line -> {
            List<CjkLineBreaker.Cell> cells = new ArrayList<>();
            line.text().accept((index, style, point) -> {
                int colour = style.getColor() == null ? ExpressPalette.INK : 0xFF000000 | style.getColor().getRgb();
                cells.add(new CjkLineBreaker.Cell(point, style.withColor(darkColour(colour) & 0xFFFFFF)));
                return true;
            });
            return new RenderedLine(CjkLineBreaker.toOrderedText(cells), line.indent(), line.y());
        }).toList();
        List<Ornament> ornaments = original.ornaments().stream().map(o -> new Ornament(o.kind(), o.x(), o.y(),
                o.kind() == Ornament.Kind.SECTION_RULE ? Math.max(0, Math.min(o.width(), width - 14 - o.x())) : o.width(),
                o.height(), o.kind() == Ornament.Kind.CALLOUT ? 0x18C5A244 : darkColour(o.color()), o.label()))
                .filter(o -> o.width() > 0).toList();
        return new Content(new Layout(lines, ornaments, original.height(), original.demos()), List.copyOf(sections));
    }

    /** Keep authored hues and the guide's green/red/blue/purple/gold hierarchy readable on mahogany.
     * 保留作者自定色及绿、红、蓝、紫、金的语义层次，仅适配暗底亮度。
     */
    static int darkColour(int colour) {
        if (colour == ExpressPalette.INK) return ExpressPalette.TEXT;
        if (colour == ExpressPalette.INK_MUTED) return ExpressPalette.MUTED;
        if (colour == ExpressPalette.P_GOOD) return ExpressPalette.READY_TEXT;
        if (colour == ExpressPalette.P_DANGER) return ExpressPalette.ALERT_TEXT;
        if (colour == ExpressPalette.P_INFO) return 0xFF9ABCEE;
        if (colour == ExpressPalette.P_ITEM) return ExpressPalette.MANA;
        if (colour == ExpressPalette.P_MONEY) return ExpressPalette.COIN;
        if (colour == ExpressPalette.INK_RULE || colour == ExpressPalette.INK_RULE_SOFT) return 0x50C5A244;
        int r = (colour >> 16) & 255, g = (colour >> 8) & 255, b = colour & 255;
        if (r * 0.2126 + g * 0.7152 + b * 0.0722 < 145) {
            r = (r + 255) / 2;
            g = (g + 255) / 2;
            b = (b + 255) / 2;
        }
        return (colour & 0xFF000000) | r << 16 | g << 8 | b;
    }
}
