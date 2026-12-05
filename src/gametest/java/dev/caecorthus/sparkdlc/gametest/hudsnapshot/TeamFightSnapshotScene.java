package dev.caecorthus.sparkdlc.gametest.hudsnapshot;

import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetLayout;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetModel;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetScreen;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutLayout;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutModel;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutScreen;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorPiece;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSet;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GearItem;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunCatalog;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunSlot;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.OpenArmorSetsS2CPayload;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.OpenLoadoutS2CPayload;
import dev.doctor4t.wathe.api.WatheRoles;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.glfw.GLFW;

/**
 * One picture of {@code ./gradlew runHudSnapshot -PhudSnapshotMode=teamfight}: one of the two team fight screens (the
 * loadout screen and the administrator's armor-set editor) as the real client draws it, whole window. A scene builds
 * the screen from made-up server data ({@link TeamFightSnapshotData}), and after it was opened {@link #drive drives} it
 * into its state through the screen's own mouse and keyboard handling, at coordinates taken from the screens' layout
 * classes, the way a player's input would arrive; {@link #notStaged} then reads the screen's model to make sure the
 * input did what the scene is named after. {@code -PhudSnapshotCases=a,b} picks scenes by name, and a name ending in
 * {@code *} is a prefix ({@code 'tf_armor*'}).
 * {@code ./gradlew runHudSnapshot -PhudSnapshotMode=teamfight} 的一张图片：真实客户端绘制的两个团队战界面之一（配装界面与管理员的
 * 护甲套编辑界面），整窗。场景用编造的服务端数据（{@link TeamFightSnapshotData}）构建界面，界面打开后通过其自身的鼠标与键盘处理
 * 把它{@link #drive 驱动}到所需状态，坐标取自界面的布局类，与玩家输入到达的方式相同；随后 {@link #notStaged} 读取界面的模型，
 * 确认输入确实造成了场景名所说的状态。{@code -PhudSnapshotCases=a,b} 按名字选取场景，以 {@code *} 结尾的名字按前缀匹配
 * （{@code 'tf_armor*'}）。
 */
enum TeamFightSnapshotScene {
    /** The primary tab as the screen opens: the M4A1 with four attachments. / 界面打开时的主武器标签：装了四个配件的 M4A1。 */
    LOADOUT_PRIMARY("tf_loadout_primary"),
    /** The scope slot of the primary clicked: its attachment list. / 点击主武器的瞄具槽：该槽的配件列表。 */
    LOADOUT_ATTACHMENTS("tf_loadout_attachments"),
    /** The secondary tab: pistols only, so no filter chips. / 副武器标签：只有手枪，因此没有筛选标签。 */
    LOADOUT_SECONDARY("tf_loadout_secondary"),
    /** The gear tab, two more items ticked by clicks. / 随身装备标签，再点击勾选两项。 */
    LOADOUT_GEAR("tf_loadout_gear"),
    /** The armor tab, the long-named set picked by a click. / 护甲标签，点击选中名称很长的那一套。 */
    LOADOUT_ARMOR("tf_loadout_armor"),
    /** No catalog and no armor sets: the "TACZ is not installed" lines. / 没有目录也没有护甲套：「未安装 TACZ」的说明。 */
    LOADOUT_EMPTY("tf_loadout_empty"),
    /** The same, on the armor tab: the "no armor sets" lines. / 同上，位于护甲标签：「没有护甲套」的说明。 */
    LOADOUT_EMPTY_ARMOR("tf_loadout_empty_armor"),
    /** The editor, the second set selected by a click. / 编辑界面，点击选中第二套。 */
    ARMOR_SETS("tf_armor_sets"),
    /** The item picker of the first set's chest place, a search word typed. / 第一套胸部位置的物品选择器，已输入搜索词。 */
    ARMOR_PICKER("tf_armor_picker"),
    /** No sets yet. / 尚无任何套装。 */
    ARMOR_EMPTY("tf_armor_empty"),
    /**
     * A new set given the first set's name: the red reason, both rows marked, Save blocked.
     * 新建一套并起了与第一套相同的名字：红色原因、两行都被标记、保存被禁用。
     */
    ARMOR_INVALID("tf_armor_invalid"),
    /** In English: other label widths. / 英文版：标签宽度不同。 */
    LOADOUT_PRIMARY_EN("tf_loadout_primary_en", LOADOUT_PRIMARY, 2, "en_us"),
    ARMOR_SETS_EN("tf_armor_sets_en", ARMOR_SETS, 2, "en_us"),
    /**
     * At GUI scale 3 (427x240 scaled, what vanilla's automatic scale gives a 1280x720 window, and the largest scale
     * the option takes there): the 420x250 sheet does not fit and is drawn at about 0.93.
     * GUI 缩放 3（缩放后 427x240，即原版自动缩放给 1280x720 窗口的值，也是该窗口下选项允许的最大缩放）：420x250 的图纸放不下，
     * 按约 0.93 倍绘制。
     */
    LOADOUT_PRIMARY_SHRUNK("tf_loadout_primary@3", LOADOUT_PRIMARY, 3, HudSnapshotRunDirectory.LANGUAGE),
    ARMOR_SETS_SHRUNK("tf_armor_sets@3", ARMOR_SETS, 3, HudSnapshotRunDirectory.LANGUAGE);

    /** Typed into the picker's search box; matches ids, so it works in every language. / 输入选择器搜索框的词；按 id 匹配，各语言通用。 */
    private static final String SEARCH_WORD = "iron";
    /** The gear the gear scene ends with: the loadout's two and the two clicked. / 随身装备场景最终携带的装备：配装原有两项加点击的两项。 */
    private static final List<GearItem> CARRIED_GEAR = List.of(GearItem.KNIFE, GearItem.M67, GearItem.LOCKPICK,
            GearItem.STATIC_ROPE);

    private final String fileName;
    /** The scene whose state this one shows at another scale or language, or null for itself. / 本场景以另一缩放或语言呈现的场景；为自身时为 null。 */
    private final TeamFightSnapshotScene staged;
    private final int guiScale;
    private final String language;

    /**
     * A scene of its own, in the run's language at GUI scale 2: 640x360 scaled, where the sheet is drawn 1:1.
     * 独立的场景，使用本次运行的语言与 GUI 缩放 2：缩放后 640x360，图纸按 1:1 绘制。
     */
    TeamFightSnapshotScene(String fileName) {
        this(fileName, null, 2, HudSnapshotRunDirectory.LANGUAGE);
    }

    TeamFightSnapshotScene(String fileName, TeamFightSnapshotScene staged, int guiScale, String language) {
        this.fileName = fileName;
        this.staged = staged;
        this.guiScale = guiScale;
        this.language = language;
    }

    String fileName() {
        return fileName;
    }

    private TeamFightSnapshotScene staged() {
        return staged == null ? this : staged;
    }

    /**
     * The local player's state for the scene (a civilian of the faked round, nothing else), carrying the scene's GUI
     * scale and language, which {@code HudSnapshotClient.startCase} applies. The scale is the plain option value, as
     * for a HUD case.
     * 该场景中本地玩家的状态（伪造对局里的平民，别无其他），带有场景的 GUI 缩放与语言，由 {@code HudSnapshotClient.startCase} 应用。
     * 缩放是普通的选项值，与 HUD 用例相同。
     */
    HudSnapshotCase hudCase() {
        HudSnapshotCase plain = HudSnapshotCase.plain(fileName, WatheRoles.CIVILIAN);
        return new HudSnapshotCase(plain.name(), plain.role(), plain.mood(), plain.tasks(), plain.healthMode(),
                plain.health(), plain.psycho(), plain.inventory(), guiScale, plain.conditions(), plain.spectators(),
                language);
    }

    /**
     * What still keeps the scene's screen from being opened, or null: no screen up, and the scene's GUI scale and
     * language in effect.
     * 还有什么妨碍打开该场景的界面；没有则为 null：没有界面处于打开状态，且场景的 GUI 缩放与语言已生效。
     */
    String notReady(MinecraftClient client) {
        if (client.player == null || client.world == null) {
            return "no player";
        }
        List<String> missing = new ArrayList<>();
        if (client.getOverlay() != null || client.currentScreen != null) {
            missing.add("a screen is up");
        }
        if (client.getWindow().getScaleFactor() != guiScale) {
            missing.add("GUI scale is " + client.getWindow().getScaleFactor() + ", not " + guiScale);
        }
        if (!client.getLanguageManager().getLanguage().equals(language)) {
            missing.add("language is " + client.getLanguageManager().getLanguage());
        }
        return missing.isEmpty() ? null : String.join("; ", missing);
    }

    /** A fresh screen for the scene, as the server's open payload would make it. / 该场景的新界面，与服务端打开数据包所创建的一样。 */
    Screen screen() {
        return switch (staged()) {
            case LOADOUT_EMPTY, LOADOUT_EMPTY_ARMOR ->
                    new LoadoutScreen(new OpenLoadoutS2CPayload(GunCatalog.EMPTY, List.of(), Loadout.EMPTY));
            case ARMOR_EMPTY -> new ArmorSetScreen(new OpenArmorSetsS2CPayload(List.of()));
            case ARMOR_SETS, ARMOR_PICKER, ARMOR_INVALID ->
                    new ArmorSetScreen(new OpenArmorSetsS2CPayload(TeamFightSnapshotData.armorSets()));
            default -> new LoadoutScreen(new OpenLoadoutS2CPayload(TeamFightSnapshotData.catalog(),
                    TeamFightSnapshotData.armorSets(), TeamFightSnapshotData.loadout()));
        };
    }

    /**
     * The scene's input on its open screen: left clicks in the middle of a layout rect, and typed characters. Nothing
     * here presses Confirm or Save, so no payload leaves the client.
     * 该场景在已打开界面上的输入：在布局矩形正中的左键点击，以及输入的字符。这里不会按下确认或保存，因此没有数据包离开客户端。
     */
    void drive(Screen screen) {
        switch (staged()) {
            case LOADOUT_ATTACHMENTS -> click(screen, LoadoutLayout.slot(GunSlot.SCOPE.ordinal()));
            case LOADOUT_SECONDARY -> click(screen, LoadoutLayout.tab(LoadoutModel.Section.SECONDARY.ordinal()));
            case LOADOUT_GEAR -> {
                click(screen, LoadoutLayout.tab(LoadoutModel.Section.GEAR.ordinal()));
                // The gear list has one row per GearItem, in order, below no chips. / 随身装备列表按顺序每个 GearItem 一行，上方没有筛选标签。
                LoadoutLayout.Rect viewport = LoadoutLayout.viewport(0);
                click(screen, LoadoutLayout.row(viewport, GearItem.LOCKPICK.ordinal(), 0));
                click(screen, LoadoutLayout.row(viewport, GearItem.STATIC_ROPE.ordinal(), 0));
            }
            case LOADOUT_ARMOR -> {
                click(screen, LoadoutLayout.tab(LoadoutModel.Section.ARMOR.ordinal()));
                // Row 0 is "no armor set", so the second set is row 2. / 第 0 行是「不选护甲套」，因此第二套在第 2 行。
                click(screen, LoadoutLayout.row(LoadoutLayout.viewport(0), 2, 0));
            }
            case LOADOUT_EMPTY_ARMOR -> click(screen, LoadoutLayout.tab(LoadoutModel.Section.ARMOR.ordinal()));
            case ARMOR_SETS -> click(screen, ArmorSetLayout.listRow(1, 0));
            case ARMOR_PICKER -> {
                // Opening the picker focuses its search box. / 打开选择器时其搜索框获得焦点。
                click(screen, ArmorSetLayout.placeRow(ArmorPiece.CHEST));
                type(screen, SEARCH_WORD);
            }
            case ARMOR_INVALID -> {
                // "+ New set" focuses the name box with the default name selected, so typing replaces it.
                // 「+ 新建套装」让名称框获得焦点并全选默认名称，因此输入会替换它。
                click(screen, ArmorSetLayout.newButton());
                type(screen, TeamFightSnapshotData.FIRST_SET);
            }
            default -> {
                // The screen is shot as it opens. / 界面按打开时的样子拍摄。
            }
        }
    }

    /**
     * What of the scene's state the screen's model does not show, or null. The model is the screen's private field,
     * read by name from here because the screens expose nothing of it (and need not, for the game).
     * 界面的模型没有呈现该场景状态的哪些部分；全部呈现时为 null。模型是界面的私有字段，这里按名称读取，因为界面不对外暴露它
     * （对游戏而言也无需暴露）。
     */
    String notStaged(Screen screen) {
        Object model;
        try {
            Field field = screen.getClass().getDeclaredField("model");
            field.setAccessible(true);
            model = field.get(screen);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            return "the model of " + screen.getClass().getSimpleName() + " could not be read: " + exception;
        }
        List<String> wrong = new ArrayList<>();
        if (model instanceof LoadoutModel loadout) {
            loadoutNotStaged(loadout, wrong);
        } else if (model instanceof ArmorSetModel armor) {
            armorNotStaged(armor, wrong);
        } else {
            wrong.add("unexpected model " + model);
        }
        return wrong.isEmpty() ? null : String.join("; ", wrong);
    }

    private void loadoutNotStaged(LoadoutModel model, List<String> wrong) {
        LoadoutModel.Section section = switch (staged()) {
            case LOADOUT_SECONDARY -> LoadoutModel.Section.SECONDARY;
            case LOADOUT_GEAR -> LoadoutModel.Section.GEAR;
            case LOADOUT_ARMOR, LOADOUT_EMPTY_ARMOR -> LoadoutModel.Section.ARMOR;
            default -> LoadoutModel.Section.PRIMARY;
        };
        if (model.section() != section) {
            wrong.add("section is " + model.section());
        }
        switch (staged()) {
            case LOADOUT_PRIMARY -> {
                if (model.view() != LoadoutModel.View.GUNS || model.attachedCount(LoadoutModel.Section.PRIMARY)
                        != TeamFightSnapshotData.PRIMARY_ATTACHMENTS) {
                    wrong.add("view is " + model.view() + " with " + model.attachedCount(LoadoutModel.Section.PRIMARY)
                            + " primary attachments");
                }
            }
            case LOADOUT_ATTACHMENTS -> {
                if (model.editing() != GunSlot.SCOPE
                        || model.entries().size() != TeamFightSnapshotData.PRIMARY_SCOPE_ROWS) {
                    wrong.add("editing " + model.editing() + " with " + model.entries().size() + " rows");
                }
            }
            case LOADOUT_SECONDARY -> {
                if (model.selectedGun(LoadoutModel.Section.SECONDARY) == null) {
                    wrong.add("no secondary gun");
                }
            }
            case LOADOUT_GEAR -> {
                if (!model.carriedGear().equals(CARRIED_GEAR)) {
                    wrong.add("carried gear is " + model.carriedGear());
                }
            }
            case LOADOUT_ARMOR -> {
                ArmorSet set = model.armorSet();
                if (set == null || !set.name().equals(TeamFightSnapshotData.LONG_SET)) {
                    wrong.add("armor set is " + (set == null ? null : set.name()));
                }
            }
            case LOADOUT_EMPTY, LOADOUT_EMPTY_ARMOR -> {
                if (model.hasGuns() || !model.armorSets().isEmpty() || !model.entries().isEmpty()) {
                    wrong.add("the catalog or the armor sets are not empty");
                }
            }
            default -> wrong.add("not a loadout scene");
        }
    }

    private void armorNotStaged(ArmorSetModel model, List<String> wrong) {
        String state = model.size() + " set(s), selected " + model.selected() + ", picking " + model.picking()
                + ", search '" + model.search() + "', names valid " + model.namesValid();
        boolean matches = switch (staged()) {
            case ARMOR_SETS -> model.size() == 3 && model.selected() == 1 && model.picking() == null
                    && model.namesValid();
            case ARMOR_PICKER -> model.size() == 3 && model.selected() == 0 && model.picking() == ArmorPiece.CHEST
                    && model.search().equals(SEARCH_WORD);
            case ARMOR_EMPTY -> model.size() == 0 && !model.hasSelection();
            case ARMOR_INVALID -> model.size() == 4 && model.selected() == 3 && model.picking() == null
                    && model.problem(0) == ArmorSetModel.NameProblem.DUPLICATE
                    && model.problem(3) == ArmorSetModel.NameProblem.DUPLICATE;
            default -> false;
        };
        if (!matches) {
            wrong.add(state);
        }
    }

    /**
     * One left click (press and release) in the middle of a panel-local rect of the loadout screen, mapped to screen
     * coordinates the way the screen's own layout maps them back.
     * 在配装界面某个面板局部矩形的正中左键点击一次（按下与松开），按界面自身布局换算回来的方式换算为屏幕坐标。
     */
    private static void click(Screen screen, LoadoutLayout.Rect rect) {
        LoadoutLayout layout = LoadoutLayout.of(screen.width, screen.height);
        click(screen, layout.originX() + (rect.x() + rect.w() / 2.0) * layout.scale(),
                layout.originY() + (rect.y() + rect.h() / 2.0) * layout.scale());
    }

    /** The same on the armor-set editor. / 同上，用于护甲套编辑界面。 */
    private static void click(Screen screen, ArmorSetLayout.Rect rect) {
        ArmorSetLayout layout = ArmorSetLayout.of(screen.width, screen.height);
        click(screen, layout.originX() + (rect.x() + rect.w() / 2.0) * layout.scale(),
                layout.originY() + (rect.y() + rect.h() / 2.0) * layout.scale());
    }

    private static void click(Screen screen, double x, double y) {
        screen.mouseClicked(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        screen.mouseReleased(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }

    /** Characters to the screen's focused text box. / 把字符送入界面中获得焦点的文本框。 */
    private static void type(Screen screen, String text) {
        for (int index = 0; index < text.length(); index++) {
            screen.charTyped(text.charAt(index), 0);
        }
    }

    /**
     * The scenes named by a comma-separated list, in the list's order; blank selects every scene, and a name ending in
     * {@code *} every scene whose name starts with the rest. An unknown name, or a prefix that matches nothing, is an
     * error that lists the known ones.
     * 逗号分隔列表所点名的场景，按列表顺序；留空则选择全部场景，以 {@code *} 结尾的名字选择名字以其余部分开头的全部场景。未知的名字
     * 或没有匹配的前缀是错误，错误信息会列出已知的名字。
     */
    static List<TeamFightSnapshotScene> select(String names) {
        if (names == null || names.isBlank()) {
            return List.of(values());
        }
        Map<String, TeamFightSnapshotScene> byName = new LinkedHashMap<>();
        for (TeamFightSnapshotScene scene : values()) {
            byName.put(scene.fileName, scene);
        }
        List<TeamFightSnapshotScene> selected = new ArrayList<>();
        for (String name : names.split(",")) {
            String trimmed = name.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (trimmed.endsWith("*")) {
                String prefix = trimmed.substring(0, trimmed.length() - 1);
                boolean any = false;
                for (TeamFightSnapshotScene scene : values()) {
                    if (scene.fileName.startsWith(prefix)) {
                        any = true;
                        if (!selected.contains(scene)) {
                            selected.add(scene);
                        }
                    }
                }
                if (!any) {
                    throw new IllegalArgumentException("no team fight scene starts with '" + prefix
                            + "'; known scenes: " + byName.keySet());
                }
                continue;
            }
            TeamFightSnapshotScene scene = byName.get(trimmed);
            if (scene == null) {
                throw new IllegalArgumentException("unknown team fight scene '" + trimmed + "'; known scenes: "
                        + byName.keySet());
            }
            if (!selected.contains(scene)) {
                selected.add(scene);
            }
        }
        if (selected.isEmpty()) {
            throw new IllegalArgumentException("no team fight scene selected by '" + names + "'; known scenes: "
                    + byName.keySet());
        }
        return selected;
    }
}
