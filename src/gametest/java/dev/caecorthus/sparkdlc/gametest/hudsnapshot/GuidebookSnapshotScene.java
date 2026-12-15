package dev.caecorthus.sparkdlc.gametest.hudsnapshot;

import dev.caecorthus.sparkdlc.client.config.SparkDlcClientSettings;
import dev.caecorthus.sparkdlc.client.guidebook.GuidebookClientState;
import dev.caecorthus.sparkdlc.client.guidebook.GuidebookResources;
import dev.caecorthus.sparkdlc.client.guidebook.GuidebookScreen;
import dev.caecorthus.sparkdlc.client.guidebook.render.GuidebookContentRenderer;
import dev.caecorthus.sparkdlc.client.guidebook.source.GuidebookSources;
import dev.caecorthus.sparkdlc.client.guidebook.ui.DirectoryPainter;
import dev.caecorthus.sparkdlc.client.guidebook.ui.ReaderPainter;
import dev.caecorthus.sparkdlc.client.guidebook.ui.decor.PlateArtLoader;
import dev.caecorthus.sparkdlc.client.ponder.PonderSupport;
import dev.caecorthus.sparkdlc.config.SparkDlcClientConfig.GuidebookDecor;
import dev.caecorthus.sparkdlc.config.SparkDlcClientConfig.GuidebookTextSize;
import dev.caecorthus.sparkdlc.guidebook.GuidebookEntry;
import dev.caecorthus.sparkdlc.guidebook.GuidebookLayout;
import dev.caecorthus.sparkdlc.guidebook.GuidebookNavigation;
import dev.caecorthus.sparkdlc.guidebook.GuidebookSessionState;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.index.WatheItems;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.TextFieldWidget;
import org.lwjgl.glfw.GLFW;

/**
 * One full-window picture of the real guide or Wathe inventory. Every scene starts with the same round seed and
 * observed role, even when selected on its own. GUI scale 3 has the plain name and scale 2 adds @2.
 * 真实指南或 Wathe 背包的一张整窗截图。每个场景都从相同的对局种子与已观察身份开始，单独选择也一样。
 * GUI 缩放 3 使用原名，缩放 2 加上 @2。
 */
record GuidebookSnapshotScene(Page page, int scale) {
    enum Page {
        KILLER("wathe:killer"),
        CIVILIAN("sparkdlc:judge"),
        WITCH("sparkdlc:grand_witch"),
        TRAIT("sparkdlc:cautious"),
        BASICS("sparkdlc:guide/basics"),
        FALLBACK("sparkdlc:noa"),
        SEARCH(WITCH.entryId),
        SOURCE(WITCH.entryId),
        // A civilian: the drawer keeps clear of the shop row, and a killer's thirteen entries leave it no room.
        // 用平民：抽屉要避开商店栏，杀手的十三件商品不给它留位置。
        DRAWER("wathe:civilian");

        final String entryId;

        Page(String entryId) {
            this.entryId = entryId;
        }
    }

    private String fileName() {
        return "guidebook_" + page.name().toLowerCase(Locale.ROOT)
                + (scale == HudSnapshotRunDirectory.GUI_SCALE ? "" : "@" + scale);
    }

    /** Like the wheel, use inventory cases for the same scaled sizes on Retina displays.
     * 与轮盘一样用背包用例，让高密度屏幕也得到相同的缩放后尺寸。 */
    HudSnapshotCase hudCase() {
        HudSnapshotCase plain = HudSnapshotCase.plain(fileName(), drawer() ? WatheRoles.CIVILIAN : WatheRoles.KILLER);
        HudSnapshotInventory inventory = HudSnapshotInventory.builder()
                .slot(0, () -> WatheItems.KNIFE).slot(1, () -> WatheItems.LOCKPICK).balance(250).build();
        return new HudSnapshotCase(plain.name(), plain.role(), plain.mood(), plain.tasks(), plain.healthMode(),
                plain.health(), plain.psycho(), inventory, scale, plain.conditions());
    }

    boolean drawer() {
        return page == Page.DRAWER;
    }

    /** Reset only the throwaway client's in-memory state before either screen opens.
     * 打开任一界面前仅重置一次性客户端的内存状态。 */
    void prepare(MinecraftClient client) {
        SparkDlcClientSettings.setGuidebookDecor(GuidebookDecor.MEDIUM);
        SparkDlcClientSettings.setGuidebookFoliage(true);
        SparkDlcClientSettings.setGuidebookTextSize(GuidebookTextSize.STANDARD);
        GuidebookSessionState session = GuidebookClientState.session();
        session.startRound(0x5EED);
        GuidebookClientState.tick(client);
        String staged = drawer() ? Page.DRAWER.entryId : Page.KILLER.entryId;
        if (!staged.equals(session.currentRoleId().orElse(null))) {
            throw new IllegalStateException(fileName() + ": the guide has not observed the staged role " + staged);
        }
    }

    GuidebookScreen open(MinecraftClient client) {
        var catalog = GuidebookResources.catalog(client);
        GuidebookEntry entry = catalog.find(page.entryId).orElseThrow(
                () -> new IllegalStateException(fileName() + ": missing guide entry " + page.entryId));
        if ((page == Page.KILLER && PlateArtLoader.forEntry(entry.id()).isEmpty())
                || (page == Page.FALLBACK && PlateArtLoader.forEntry(entry.id()).isPresent())) {
            throw new IllegalStateException(fileName() + ": unexpected chapter plate for " + entry.id());
        }

        // The killer is the real first opening. For other entries restore the branch as after browsing to it.
        // 杀手页走真正的首次打开流程。其他条目则恢复浏览过该条目后的分支状态。
        GuidebookSessionState session = GuidebookClientState.session();
        if (page != Page.KILLER) {
            session.consumeFirstOpenTarget(catalog);
            session.rememberSelection(entry.tab(), entry.id());
            String group = GuidebookNavigation.groupsFor(entry).getFirst();
            session.rememberExpandedNodes(Set.of("root:" + group.substring(0, group.indexOf('.')), "group:" + group));
        }
        GuidebookScreen screen = new GuidebookScreen(null);
        client.setScreen(screen);
        if (!screen.isArticleOpen() || !entry.id().equals(session.selectedEntryId().orElse(null))) {
            throw new IllegalStateException(fileName() + ": page did not open");
        }
        var frames = GuidebookLayout.frames(false, screen.width, screen.height, List.of(), true, false, false, 0);
        if (page == Page.SEARCH) {
            var toggle = DirectoryPainter.searchToggle(frames.directory(), frames.closeInDirectory());
            click(screen, toggle.x() + toggle.width() / 2, toggle.y() + toggle.height() / 2);
            String query = "魔女";
            for (char character : query.toCharArray()) {
                screen.charTyped(character, 0);
            }
            if (screen.children().stream().noneMatch(child -> child instanceof TextFieldWidget field
                    && field.visible && field.isFocused() && query.equals(field.getText()))) {
                throw new IllegalStateException(fileName() + ": query did not reach the search field");
            }
        } else if (page == Page.SOURCE) {
            openSource(client, screen, entry, ReaderPainter.Sheet.of(frames.reader()));
        }
        return screen;
    }

    /**
     * End aligns the seal with the viewport bottom. Measure the distance back to the button on the last page
     * with the real typesetter. Home in the viewer leaves the article at the end, so a missed click fails the run.
     * End 让火漆与视口底边对齐。用实际排版器量出末页按钮距底边的距离。源码视图里的 Home 不会将正文滚回开头，
     * 因此点击落空时运行会失败。
     */
    private void openSource(MinecraftClient client, GuidebookScreen screen, GuidebookEntry entry,
            ReaderPainter.Sheet sheet) {
        var files = GuidebookSources.files(entry.id());
        if (files.isEmpty() || GuidebookSources.text(files.getFirst()) == null) {
            throw new IllegalStateException(fileName() + ": missing bundled source for " + entry.id());
        }
        var chinese = GuidebookResources.chineseTranslations(client);
        var body = GuidebookContentRenderer.layout(entry.pages().getLast(), client.textRenderer, sheet.measure(),
                chinese::get, PonderSupport::canPlay, chinese.get("guidebook.sparkdlc.source.view"));
        press(screen, GLFW.GLFW_KEY_END);
        int bottom = GuidebookClientState.session().rightScroll();
        int buttonY = sheet.viewport().bottom() - ReaderPainter.SEAL_BLOCK - (body.height() - body.sourceButtonY());
        click(screen, sheet.textLeft() + sheet.measure() / 2, buttonY + GuidebookContentRenderer.DEMO_HEIGHT / 2);
        press(screen, GLFW.GLFW_KEY_HOME);
        if (bottom == 0 || GuidebookClientState.session().rightScroll() != bottom) {
            throw new IllegalStateException(fileName() + ": source view did not take Home");
        }
    }

    private static void click(GuidebookScreen screen, int x, int y) {
        screen.mouseClicked(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        screen.mouseReleased(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }

    private static void press(GuidebookScreen screen, int key) {
        int scanCode = GLFW.glfwGetKeyScancode(key);
        screen.keyPressed(key, scanCode, 0);
        screen.keyReleased(key, scanCode, 0);
    }

    /** Comma-separated scene names in request order, or all at both scales. / 依次选择逗号分隔的场景名，留空则两种缩放全拍。 */
    static List<GuidebookSnapshotScene> select(String names) {
        Map<String, GuidebookSnapshotScene> scenes = new LinkedHashMap<>();
        for (int scale : List.of(HudSnapshotRunDirectory.GUI_SCALE, 2)) {
            for (Page page : Page.values()) {
                var scene = new GuidebookSnapshotScene(page, scale);
                scenes.put(scene.fileName(), scene);
            }
        }
        if (names == null || names.isBlank()) {
            return List.copyOf(scenes.values());
        }
        Set<GuidebookSnapshotScene> selected = new LinkedHashSet<>();
        for (String name : names.split(",")) {
            if (name.isBlank()) {
                continue;
            }
            var scene = scenes.get(name.trim());
            if (scene == null) {
                throw new IllegalArgumentException("unknown guidebook scene '" + name + "'; known scenes: "
                        + scenes.keySet());
            }
            selected.add(scene);
        }
        if (selected.isEmpty()) {
            throw new IllegalArgumentException("no guidebook scene selected; known scenes: " + scenes.keySet());
        }
        return List.copyOf(selected);
    }
}
