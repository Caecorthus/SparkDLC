package dev.caecorthus.sparkdlc.client.guidebook;

import dev.caecorthus.sparkdlc.client.guidebook.render.GuidebookContentRenderer;
import dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPaint;
import dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette;
import dev.caecorthus.sparkdlc.client.guidebook.ui.ReaderPainter;
import dev.caecorthus.sparkdlc.guidebook.GuidebookCatalog;
import dev.caecorthus.sparkdlc.guidebook.GuidebookEntry;
import dev.caecorthus.sparkdlc.guidebook.GuidebookInventoryLayout;
import dev.caecorthus.sparkdlc.guidebook.GuidebookLayout.Region;
import dev.caecorthus.sparkdlc.guidebook.GuidebookPanelState;
import dev.caecorthus.sparkdlc.guidebook.GuidebookTab;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookBlock;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookBlockType;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookRun;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookTone;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.resource.language.TranslationStorage;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

/** The left drawer's round-trait page; the original right-hand trait card is untouched.
 * 左侧抽屉的本局词条页；右侧原天赋卡继续沿用自身逻辑。
 */
final class GuidebookSidebarTraits {
    private Key key;
    private List<Card> cards = List.of();
    private final List<Hit> hits = new ArrayList<>();
    private int scroll;
    private int contentHeight;

    int size() { return cards.size(); }
    void clearHits() { hits.clear(); }
    void scroll(double vertical) { scroll = Math.max(0, scroll - (int) (vertical * 24)); }

    void prepare(GuidebookCatalog catalog, TranslationStorage translations, TextRenderer font, int measure,
                 Set<String> observed, GuidebookPanelState state, Function<String, String> translate) {
        Key next = new Key(catalog, translations, font, measure, List.copyOf(observed));
        if (next.equals(key)) return;
        if (key == null || !key.traits().equals(next.traits())) scroll = 0;
        key = next;
        cards = catalog.entries().stream().filter(e -> e.tab() == GuidebookTab.TRAIT && observed.contains(e.id()))
                .map(entry -> card(entry, font, measure, translate, state)).toList();
    }

    private Card card(GuidebookEntry entry, TextRenderer font, int measure,
                      Function<String, String> translate, GuidebookPanelState state) {
        List<GuidebookBlock> blocks = new ArrayList<>();
        if (entry.pages().isEmpty()) {
            List<String> keys = entry.pageKeys().isEmpty() ? List.of(entry.summaryKey()) : entry.pageKeys();
            for (String translation : keys) blocks.add(new GuidebookBlock(GuidebookBlockType.PARAGRAPH,
                    List.of(GuidebookRun.translated(translation, false, false, GuidebookTone.DEFAULT))));
        } else for (var page : entry.pages()) {
            if (!blocks.isEmpty()) blocks.add(new GuidebookBlock(GuidebookBlockType.SPACER, List.of()));
            blocks.addAll(page.blocks());
        }
        var body = GuidebookSidebarContent.layout(entry.id(), blocks, font, measure, translate, state, false).body();
        var title = font.wrapLines(Text.literal(translate.apply(entry.nameKey())), Math.max(1, measure - 32));
        int headerHeight = Math.max(24, title.size() * (font.fontHeight + 2) + 12);
        return new Card(entry.id(), entry.color(), title, headerHeight, body);
    }

    void draw(DrawContext context, TextRenderer font, ReaderPainter.Sheet sheet, GuidebookPanelState state,
              double mouseX, double mouseY, double zoom, boolean interactive) {
        Region view = sheet.viewport();
        hits.clear();
        contentHeight = 8;
        for (int i = 0; i < cards.size(); i++) {
            Card card = cards.get(i);
            contentHeight += card.headerHeight() + 8;
            if (!state.traitDescriptionFolded(card.id(), i)) contentHeight += card.body().height() + 8;
        }
        scroll = Math.max(0, Math.min(scroll, Math.max(0, contentHeight - view.height())));
        context.enableScissor(view.x(), view.y(), view.right(), view.bottom());
        try {
            context.draw(() -> {
                if (cards.isEmpty()) {
                    int y = view.y() + 8;
                    for (var line : font.wrapLines(Text.translatable("guidebook.sparkdlc.inventory.no_traits"), sheet.measure())) {
                        context.drawText(font, line, sheet.textLeft(), y, ExpressPalette.MUTED, false);
                        y += 12;
                    }
                }
                int y = view.y() + 4 - scroll;
                for (int index = 0; index < cards.size(); index++) {
                    Card card = cards.get(index);
                    boolean folded = state.traitDescriptionFolded(card.id(), index);
                    Region row = new Region(sheet.textLeft(), y, sheet.measure(), card.headerHeight());
                    int top = Math.max(view.y(), row.y()), bottom = Math.min(view.bottom(), row.bottom());
                    if (interactive && bottom > top) hits.add(new Hit(card.id(), index,
                            GuidebookInventoryLayout.screen(new Region(row.x(), top, row.width(), bottom - top), zoom)));
                    if (row.contains(mouseX, mouseY)) context.fill(row.x(), row.y(), row.right(), row.bottom(), 0x16FFBF49);
                    if (row.bottom() > view.y() && row.y() < view.bottom()) {
                        ExpressPaint.gem2x(context, row.x(), row.y() + 6, card.colour());
                        for (int j = 0; j < card.title().size(); j++) context.drawText(font, card.title().get(j),
                                row.x() + 17, row.y() + 7 + j * (font.fontHeight + 2), ExpressPalette.TEXT_HI, false);
                        int x = row.right() - 8, cy = row.y() + 11;
                        context.fill(x, cy, x + 7, cy + 1, ExpressPalette.BRASS_HI);
                        if (folded) context.fill(x + 3, cy - 3, x + 4, cy + 4, ExpressPalette.BRASS_HI);
                        context.fill(row.x(), row.bottom() - 1, row.right(), row.bottom(), 0x35C5A244);
                    }
                    y += card.headerHeight() + 4;
                    if (!folded) {
                        ReaderPainter.body(context, font, card.body(), sheet.textLeft(), y, view.y(), view.bottom(), null);
                        y += card.body().height() + 8;
                    }
                    y += 4;
                }
                if (contentHeight > view.height()) {
                    int thumb = Math.max(12, view.height() * view.height() / contentHeight);
                    int top = view.y() + (view.height() - thumb) * scroll / Math.max(1, contentHeight - view.height());
                    context.fill(view.right() - 2, top, view.right() - 1, top + thumb, 0xB0C5A244);
                }
            });
        } finally {
            context.disableScissor();
        }
    }

    boolean click(double x, double y, GuidebookPanelState state) {
        for (Hit hit : hits) if (hit.bounds().contains(x, y)) {
            state.toggleTraitDescription(hit.id(), hit.index());
            return true;
        }
        return false;
    }

    private record Card(String id, int colour, List<OrderedText> title, int headerHeight,
                        GuidebookContentRenderer.Layout body) { }
    private record Hit(String id, int index, Region bounds) { }
    private record Key(GuidebookCatalog catalog, TranslationStorage translations, TextRenderer font,
                       int width, List<String> traits) { }
}
