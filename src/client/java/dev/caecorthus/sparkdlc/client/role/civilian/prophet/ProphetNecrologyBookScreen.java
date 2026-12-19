package dev.caecorthus.sparkdlc.client.role.civilian.prophet;

import dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetLayout.Book;
import dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetLayout.Rect;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetDeathCauseGroup;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetPlayerComponent.NecrologyEntry;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetPlayerComponent.ProphecyRecord;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.PageTurnWidget;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.MutableText;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.text.Texts;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Read-only Necrology. Names follow discovery order (✦ for solved prophecies). Prophecies show suspects,
 * "no killer" or excluded causes. Only the reader's synced component supplies rows. Nothing is sent.
 * 只读亡者名录。「名录」按发现顺序排列（预言已揭晓者带 ✦），「预言」列出嫌疑人、无人行凶或已排除的死因。
 * 只读取同步给阅读者的组件，不向服务端发送任何内容。
 */
public final class ProphetNecrologyBookScreen extends Screen {
    public enum Tab {
        NAMES,
        PROPHECIES
    }

    private static final String KEY = "gui.sparkdlc.prophet_necrology.";

    private ProphetLayout layout;
    private ProphetNecrologyPaint paint;
    private ButtonWidget done;
    private Tab tab;
    private int namesPage;
    private int propheciesPage;
    private List<List<List<OrderedText>>> namePages = List.of(List.of());
    private List<List<List<OrderedText>>> prophecyPages = List.of(List.of());
    private @Nullable List<NecrologyEntry> builtNecrology;
    private @Nullable Map<UUID, ProphecyRecord> builtProphecies;
    private @Nullable PageTurnWidget nextPage;
    private @Nullable PageTurnWidget previousPage;
    private @Nullable ButtonWidget namesTabButton;
    private @Nullable ButtonWidget propheciesTabButton;

    public ProphetNecrologyBookScreen(Tab initialTab) {
        super(Text.translatable("item.sparkdlc.prophet_necrology"));
        this.tab = initialTab;
    }

    /**
     * Opens on the Names tab after the server's empty authorization packet; the client re-checks eligibility too.
     * 收到服务端的空授权包后在「名录」页打开；客户端同样会再次检查资格。
     */
    public static void open(MinecraftClient client) {
        if (client.player == null || !isEligible(client.player)) {
            return;
        }
        client.setScreen(new ProphetNecrologyBookScreen(Tab.NAMES));
    }

    /**
     * A living, playing, non-spectating participant of an active round on a confirmed server, whatever the role
     * (owner 2026-12-01: the Necrology opens for whoever holds it; the server's use gate reads no role either).
     * 已确认服务器上、进行中的对局里存活且非旁观的参与者，不论职业（所有者 2026-12-01：亡者名录为任何持有者打开；
     * 服务端的使用判定同样不读取职业）。
     */
    public static boolean isEligible(@Nullable PlayerEntity player) {
        if (!SparkDlcServerConnection.isConfirmedServer() || player == null) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        // ACTIVE only, like the Prophecy gate: STOPPING already ends the round for the reader.
        // 与预言门禁一致只认 ACTIVE：STOPPING 时本局对阅读者而言已结束。
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(player)
                && !GameFunctions.isPlayerSpectatingOrCreative(player);
    }

    @Override
    protected void init() {
        layout = Book.of(width, height);
        Text names = Text.translatable(KEY + "tab.names");
        Text prophecies = Text.translatable(KEY + "tab.prophecies");
        paint = new ProphetNecrologyPaint(layout, textRenderer, title, names, prophecies);
        // Vanilla owns input, focus, narration and sounds. / 原版负责输入、焦点、旁白与音效。
        namesTabButton = button(names, Book.NAMES, button -> selectTab(Tab.NAMES));
        propheciesTabButton = button(prophecies, Book.PROPHECIES, button -> selectTab(Tab.PROPHECIES));
        done = button(ScreenTexts.DONE, Book.DONE, button -> close());
        nextPage = arrow(Book.NEXT, true);
        previousPage = arrow(Book.PREVIOUS, false);
        // Re-wrap after a resize. / 窗口尺寸变化后重新换行。
        builtNecrology = null;
        builtProphecies = null;
        refresh();
    }

    /** Vanilla updates hover narration in render. The folio paints all faces together.
     * 原版在 render 中更新悬停旁白，册页统一绘制按钮外观。 */
    private static final class BookButton extends ButtonWidget {
        BookButton(Rect r, Text label, PressAction action) {
            super(r.x(), r.y(), r.w(), r.h(), label, action, DEFAULT_NARRATION_SUPPLIER);
        }

        @Override
        protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        }
    }

    private ButtonWidget button(Text label, Rect area, ButtonWidget.PressAction action) {
        return addDrawableChild(new BookButton(layout.screen(area), label, action));
    }

    private PageTurnWidget arrow(Rect area, boolean next) {
        Rect r = layout.screen(area);
        PageTurnWidget arrow = new PageTurnWidget(r.x(), r.y(), next, button -> turnPage(next ? 1 : -1), true) {
            @Override
            public void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
            }
        };
        arrow.setDimensions(r.w(), r.h());
        return addDrawableChild(arrow);
    }

    @Override
    public void tick() {
        super.tick();
        if (client == null) {
            return;
        }
        // Auto-close once the local player is no longer an eligible reader in a running round.
        // 本地玩家不再是本局有效的阅读者时自动关闭。
        if (client.player == null || !isEligible(client.player)) {
            close();
            return;
        }
        refresh();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (super.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_PAGE_UP) {
            turnPage(-1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_PAGE_DOWN) {
            turnPage(1);
            return true;
        }
        return false;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        ProphetPaint.scrim(context, width, height);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        List<List<List<OrderedText>>> pages = tab == Tab.NAMES ? namePages : prophecyPages;
        paint.draw(context, tab, pages.get(currentPage()), layout.localX(mouseX), layout.localY(mouseY), focusArea());
    }

    private @Nullable Rect focusArea() {
        if (namesTabButton != null && namesTabButton.isFocused()) {
            return Book.NAMES;
        }
        if (propheciesTabButton != null && propheciesTabButton.isFocused()) {
            return Book.PROPHECIES;
        }
        if (nextPage != null && nextPage.isFocused()) {
            return Book.NEXT;
        }
        if (previousPage != null && previousPage.isFocused()) {
            return Book.PREVIOUS;
        }
        return done.isFocused() ? Book.DONE : null;
    }

    private void selectTab(Tab next) {
        tab = next;
        refresh();
    }

    private void turnPage(int delta) {
        if (tab == Tab.NAMES) {
            namesPage = Math.clamp((long) namesPage + delta, 0, namePages.size() - 1);
        } else {
            propheciesPage = Math.clamp((long) propheciesPage + delta, 0, prophecyPages.size() - 1);
        }
        refresh();
    }

    /** Rebuilds pages only when the owner component's synced records change. / 仅在所有者组件同步的记录变化时重建书页。 */
    private void refresh() {
        if (client != null && client.player != null) {
            ProphetPlayerComponent component = ProphetPlayerComponent.KEY.get(client.player);
            List<NecrologyEntry> necrology = component.necrology();
            Map<UUID, ProphecyRecord> prophecies = component.prophecies();
            if (!necrology.equals(builtNecrology) || !prophecies.equals(builtProphecies)) {
                builtNecrology = necrology;
                builtProphecies = prophecies;
                namePages = paginate(ProphetNecrologyPages.nameRows(necrology, prophecies).stream()
                        .map(this::wrapName)
                        .toList());
                prophecyPages = paginate(ProphetNecrologyPages.prophecyRows(prophecies).stream()
                        .flatMap(row -> wrapProphecy(row).stream())
                        .toList());
            }
        }
        namesPage = Math.clamp(namesPage, 0, namePages.size() - 1);
        propheciesPage = Math.clamp(propheciesPage, 0, prophecyPages.size() - 1);
        int page = currentPage();
        int count = pageCount();
        paint.pageNumber(page, count);
        if (nextPage != null) {
            nextPage.visible = page < count - 1;
        }
        if (previousPage != null) {
            previousPage.visible = page > 0;
        }
        if (namesTabButton != null) {
            namesTabButton.active = tab != Tab.NAMES;
        }
        if (propheciesTabButton != null) {
            propheciesTabButton.active = tab != Tab.PROPHECIES;
        }
    }

    private static List<List<List<OrderedText>>> paginate(List<List<OrderedText>> rows) {
        return ProphetNecrologyPages.paginate(
                rows, List::size, ProphetNecrologyPages.MAX_PAGE_LINES, ProphetNecrologyPages.ROW_GAP_LINES);
    }

    private List<OrderedText> wrapName(ProphetNecrologyPages.NameRow row) {
        MutableText text = Text.translatable(KEY + "names.entry", row.number(), row.name());
        if (row.solved()) {
            text.append(Text.literal(" "))
                    .append(Text.translatable(KEY + "names.solved")
                            .styled(style -> style.withColor(ProphetNecrologyPaint.GOLD_INK)));
        }
        return wrap(text);
    }

    private List<List<OrderedText>> wrapProphecy(ProphetNecrologyPages.ProphecyRow row) {
        List<OrderedText> heading = wrap(Text.literal(row.victimName()));
        Text outcome = switch (row.outcome()) {
            case REVEALED_KILLER -> Text.translatable(KEY + "prophecy.killer",
                            row.killerName() == null ? "?" : row.killerName())
                    .styled(style -> style.withColor(ProphetNecrologyPaint.GOLD_INK));
            case NO_KILLER -> Text.translatable(KEY + "prophecy.no_killer")
                    .styled(style -> style.withColor(ProphetNecrologyPaint.GOLD_INK));
            case PENDING -> row.excluded().isEmpty()
                    ? Text.translatable(KEY + "prophecy.pending").styled(style -> style.withColor(ProphetPaint.DIM))
                    : Text.translatable(KEY + "prophecy.excluded", excludedCauses(row.excluded()))
                            .styled(style -> style.withColor(ProphetPaint.DIM));
        };
        // Pagination keeps rows whole. Repeat the victim on each page of a long suspect list.
        // 分页不会拆行，长名单每一页都要带上死者姓名。
        List<OrderedText> details = wrap(outcome);
        int capacity = Math.max(1, ProphetNecrologyPages.MAX_PAGE_LINES - heading.size());
        List<List<OrderedText>> rows = new ArrayList<>();
        for (int i = 0; i < details.size(); i += capacity) {
            List<OrderedText> lines = new ArrayList<>(heading);
            lines.addAll(details.subList(i, Math.min(i + capacity, details.size())));
            rows.add(lines);
        }
        return rows;
    }

    private static Text excludedCauses(List<ProphetDeathCauseGroup> groups) {
        List<Text> names = new ArrayList<>(groups.size());
        for (ProphetDeathCauseGroup group : groups) {
            names.add(Text.translatable(group.translationKey()));
        }
        return Texts.join(names, Text.translatable(KEY + "separator"));
    }

    private List<OrderedText> wrap(Text text) {
        return List.copyOf(textRenderer.wrapLines(text, Book.TEXT.w()));
    }

    private int currentPage() {
        return tab == Tab.NAMES ? namesPage : propheciesPage;
    }

    private int pageCount() {
        return Math.max(1, (tab == Tab.NAMES ? namePages : prophecyPages).size());
    }
}
