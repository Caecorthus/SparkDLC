package dev.caecorthus.sparkdlc.gametest.hudsnapshot;

import dev.caecorthus.sparkdlc.client.hotbar.HotbarWheel;
import dev.caecorthus.sparkdlc.client.hotbar.HotbarWheelEditScreen;
import dev.caecorthus.sparkdlc.client.hotbar.HotbarWheelSession;
import dev.caecorthus.sparkdlc.config.SparkDlcClientConfig;
import dev.caecorthus.sparkdlc.role.civilian.bear.BearItems;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.index.WatheItems;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.PlayerInventory;
import org.lwjgl.glfw.GLFW;

/**
 * One picture of {@code ./gradlew runHudSnapshot -PhudSnapshotMode=wheel}: the hotbar wheel
 * ({@code client.hotbar.HotbarWheel}) as the real client draws it, opened by holding its key and aimed through its own
 * look hook ({@link HotbarWheel#onLook}), as a held key and a moved mouse would. Every scene has the same staged hotbar
 * ({@link #HOTBAR}: seven items, two empty slots, slot {@link #IN_HAND} in hand) and differs only in the wheel positions
 * in force ({@link #bindings}), where the pointer goes and whether letting go of the key picks. The editor scenes open
 * the wheel editor ({@link HotbarWheelEditScreen}) in the world instead of holding the key. {@code -PhudSnapshotCases=a,b}
 * picks scenes by name.
 * {@code ./gradlew runHudSnapshot -PhudSnapshotMode=wheel} 的一张图片：真实客户端绘制的快捷栏轮盘（{@code client.hotbar.HotbarWheel}），
 * 通过按住其按键打开，并经由它自己的视角钩子（{@link HotbarWheel#onLook}）瞄准，与按住按键、移动鼠标的效果相同。每个场景的
 * 快捷栏布置都相同（{@link #HOTBAR}：七件物品、两个空槽，手中为 {@link #IN_HAND} 号槽），区别只在生效的轮盘位置设定
 * （{@link #bindings}）、指针指向哪里、松开按键时是否选中。编辑界面场景不按轮盘键，而是在世界中打开轮盘编辑界面
 * （{@link HotbarWheelEditScreen}）。{@code -PhudSnapshotCases=a,b} 按名字选取场景。
 */
enum WheelSnapshotScene {
    /** Just opened, the pointer in the dead zone: nothing highlighted, the hub names the item in hand. / 刚打开，指针在死区内。 */
    IDLE("wheel_idle", -1, false, HudSnapshotRunDirectory.GUI_SCALE),
    /** Aimed at slot 5, the M32A1: highlighted, its name in the hub. / 瞄准 5 号槽（M32A1）：高亮，中心显示其名字。 */
    AIM("wheel_aim", 5, false, HudSnapshotRunDirectory.GUI_SCALE),
    /** Aimed at the empty slot 7: the hub shows 空手. / 瞄准空的 7 号槽：中心显示“空手”。 */
    AIM_EMPTY("wheel_aim_empty", 7, false, HudSnapshotRunDirectory.GUI_SCALE),
    /**
     * Aimed at slot 6, then the key let go: the pick reaches vanilla as a hotbar key press, and the picture shows the
     * hotbar after it. / 瞄准 6 号槽后松开按键：选择以快捷栏数字键按下的形式交给原版，图片显示之后的快捷栏。
     */
    PICK("wheel_pick", 6, true, HudSnapshotRunDirectory.GUI_SCALE),
    /** {@code wheel_aim} at GUI scale 2 (640x360 scaled). / GUI 缩放 2（缩放后 640x360）下的 {@code wheel_aim}。 */
    AIM_GUI_2("wheel_aim@2", 5, false, 2),
    /**
     * Only four positions bound ({@link #customBindings}: slots 0, 5, 2, 6), so the wheel has four larger segments;
     * aimed at slot 5, now segment 1 of 4, to the right.
     * 只绑定四个位置（{@link #customBindings}：0、5、2、6 号槽），轮盘因此只有四个更大的格；瞄准 5 号槽，此时它是 4 格中的
     * 第 1 格，在右侧。
     */
    CUSTOM_AIM("wheel_custom_aim", customBindings(), 5, false),
    /**
     * The same four positions, aimed at slot 6 (segment 3 of 4, to the left) and the key let go: fails the run unless
     * slot 6 ends up in hand. / 同样四个位置，瞄准 6 号槽（4 格中的第 3 格，在左侧）后松开按键：6 号槽没有到手中时运行失败。
     */
    CUSTOM_PICK("wheel_custom_pick", customBindings(), 6, true),
    /**
     * Only one position bound ({@link #singleBinding}: slot 5): the wheel is one closed ring with no gap, aimed at it.
     * 只绑定一个位置（{@link #singleBinding}：5 号槽）：轮盘是一整圈没有缝隙的闭合圆环，并瞄准它。
     */
    SINGLE_AIM("wheel_single_aim", singleBinding(), 5, false),
    /**
     * The wheel editor opened in the world on the default positions, position 0 selected.
     * 在世界中以默认位置打开的轮盘编辑界面，选中位置 0。
     */
    EDITOR("wheel_editor", Editor.OPEN),
    /**
     * The editor after two key presses ({@link #edit}): slot {@link #EDIT_SLOT}'s hotbar key on the selected position
     * 0, then Delete on position 1, where the key moved the selection. Fails the run unless the settings then hold
     * {@link #editedBindings}.
     * 编辑界面按下两个键之后（{@link #edit}）：在选中的位置 0 上按 {@link #EDIT_SLOT} 号槽的快捷栏数字键，再在按键把选择移到的
     * 位置 1 上按 Delete。之后设置不等于 {@link #editedBindings} 时运行失败。
     */
    EDITOR_BOUND("wheel_editor_bound", Editor.EDIT);

    /** The slot in hand when every scene starts. / 每个场景开始时手中的槽位。 */
    static final int IN_HAND = 2;
    /** The hotbar slot whose key {@link #EDITOR_BOUND} presses in the editor. / {@link #EDITOR_BOUND} 在编辑界面中按下其数字键的槽位。 */
    static final int EDIT_SLOT = 3;
    /**
     * Look-delta length of one aim: past the session's dead zone ({@link HotbarWheelSession#DEAD_ZONE}), under its
     * reach. / 一次瞄准的视角位移长度：超过会话的死区，低于其最远距离。
     */
    private static final double AIM_LENGTH = 40.0;
    private static final String KEY_ID = "key.sparkdlc.hotbar_wheel";

    /**
     * The hotbar of every scene: weapons and tools of Wathe and SparkDLC, a stack of three (slot 4), a worn helmet with
     * its durability bar (slot 8), slots 3 and 7 empty. Staged on the server like an inventory case's.
     * 每个场景的快捷栏：Wathe 与 SparkDLC 的武器和工具，一叠三个（4 号槽），一顶带耐久条的磨损头盔（8 号槽），3 号与 7 号槽为空。
     * 与背包用例一样在服务端布置。
     */
    static final HudSnapshotInventory HOTBAR = HudSnapshotInventory.builder()
            .slot(0, () -> WatheItems.KNIFE)
            .slot(1, () -> WatheItems.REVOLVER)
            .slot(2, () -> WatheItems.LOCKPICK)
            .slot(4, () -> BearItems.SMOKE_ROUND, 3, 0)
            .slot(5, () -> BearItems.M32A1)
            .slot(6, () -> WatheItems.CROWBAR)
            .slot(8, () -> BearItems.RYS_T, 1, 25)
            .build();

    private static KeyBinding wheelKey;

    /** What a scene does with the wheel editor. / 场景对轮盘编辑界面做什么。 */
    private enum Editor {
        /** Not opened: the scene holds the wheel key. / 不打开：场景按住轮盘键。 */
        NONE,
        /** Opened and shot. / 打开后拍摄。 */
        OPEN,
        /**
         * Opened, edited by key presses ({@link WheelSnapshotScene#edit}), checked and shot.
         * 打开，用按键编辑（{@link WheelSnapshotScene#edit}），检查后拍摄。
         */
        EDIT
    }

    private final String fileName;
    private final int[] bindings;
    private final int aimSlot;
    private final boolean picks;
    private final int guiScale;
    private final Editor editor;

    /** A wheel scene on the default positions. / 使用默认位置的轮盘场景。 */
    WheelSnapshotScene(String fileName, int aimSlot, boolean picks, int guiScale) {
        this(fileName, SparkDlcClientConfig.defaultHotbarWheelSlots(), aimSlot, picks, guiScale, Editor.NONE);
    }

    /** A wheel scene on other positions, at the usual GUI scale. / 使用其他位置、常规 GUI 缩放的轮盘场景。 */
    WheelSnapshotScene(String fileName, int[] bindings, int aimSlot, boolean picks) {
        this(fileName, bindings, aimSlot, picks, HudSnapshotRunDirectory.GUI_SCALE, Editor.NONE);
    }

    /** An editor scene, which starts on the default positions. / 编辑界面场景，从默认位置开始。 */
    WheelSnapshotScene(String fileName, Editor editor) {
        this(fileName, SparkDlcClientConfig.defaultHotbarWheelSlots(), -1, false, HudSnapshotRunDirectory.GUI_SCALE,
                editor);
    }

    WheelSnapshotScene(String fileName, int[] bindings, int aimSlot, boolean picks, int guiScale, Editor editor) {
        this.fileName = fileName;
        this.bindings = bindings;
        this.aimSlot = aimSlot;
        this.picks = picks;
        this.guiScale = guiScale;
        this.editor = editor;
    }

    String fileName() {
        return fileName;
    }

    /**
     * The wheel positions in force when the scene starts ({@code SparkDlcClientSettings.hotbarWheelSlots}), clockwise
     * from twelve o'clock: the hotbar slot each picks, or -1. Every scene sets its own, so neither the scene before nor
     * a {@code config/sparkdlc.json} left in the run directory by an earlier run changes its picture. A copy.
     * 场景开始时生效的轮盘位置（{@code SparkDlcClientSettings.hotbarWheelSlots}），自 12 点起顺时针：每个位置选的快捷栏槽位，或 -1。
     * 每个场景都设置自己的位置，因此前一个场景、以及更早的运行留在运行目录里的 {@code config/sparkdlc.json} 都不会改变它的图片。
     * 返回副本。
     */
    int[] bindings() {
        return bindings.clone();
    }

    /** Whether the scene opens the wheel editor instead of holding the wheel key. / 场景是否打开轮盘编辑界面而不是按住轮盘键。 */
    boolean opensEditor() {
        return editor != Editor.NONE;
    }

    /** Whether the scene edits in the open editor ({@link #edit}) before its picture. / 场景是否在拍摄前在编辑界面中编辑。 */
    boolean editsInEditor() {
        return editor == Editor.EDIT;
    }

    /** The slot the pointer is aimed at, or -1 for none. / 指针瞄准的槽位；不瞄准则为 -1。 */
    int aimSlot() {
        return aimSlot;
    }

    /** Whether the key is let go with the aim on {@link #aimSlot}, picking it. / 是否在瞄准 {@link #aimSlot} 时松开按键以选中它。 */
    boolean picks() {
        return picks;
    }

    /**
     * The local player's state: a civilian with full health and no tasks, holding {@link #HOTBAR}. As an inventory
     * case, so the GUI scale means a scaled size of the 1280x720 window (427x240 at 3, 640x360 at 2) on any display
     * density, and the readiness check compares the hotbar too.
     * 本地玩家的状态：满血、无任务的平民，持有 {@link #HOTBAR}。作为背包用例，因此 GUI 缩放在任何显示密度下都指 1280x720 窗口的
     * 缩放后尺寸（3 时 427x240，2 时 640x360），就绪检查也会比对快捷栏。
     */
    HudSnapshotCase hudCase() {
        HudSnapshotCase plain = HudSnapshotCase.plain(fileName, WatheRoles.CIVILIAN);
        return new HudSnapshotCase(fileName, plain.role(), plain.mood(), plain.tasks(), plain.healthMode(),
                plain.health(), plain.psycho(), HOTBAR, guiScale, plain.conditions());
    }

    /**
     * One aim, in the screen axes {@link HotbarWheel#onLook} takes (y down): segment {@code i} of {@code n} lies
     * {@code i * 360 / n} degrees clockwise from twelve o'clock (on the default positions slot {@code i} is segment
     * {@code i} of 9, {@code i * 40} degrees). Checked against the session's own segment rule, so a change of the
     * wheel's layout fails the run with its reason instead of shooting the wrong segment.
     * 一次瞄准，采用 {@link HotbarWheel#onLook} 所用的屏幕坐标（y 向下）：{@code n} 格中的第 {@code i} 格位于自 12 点起顺时针
     * {@code i * 360 / n} 度处（默认位置下第 {@code i} 号槽是 9 格中的第 {@code i} 格，即 {@code i * 40} 度）。用会话自己的分格规则
     * 核对，轮盘布局变化时运行会带着原因失败，而不是拍到错误的格。
     */
    double[] aim() {
        int[] segments = segments();
        int segment = -1;
        for (int i = 0; i < segments.length; i++) {
            if (segments[i] == aimSlot) {
                segment = i;
                break;
            }
        }
        if (segment < 0) {
            throw new IllegalStateException(fileName + ": slot " + aimSlot + " is not on the wheel "
                    + Arrays.toString(segments));
        }
        double angle = Math.toRadians(segment * 360.0 / segments.length);
        double dx = AIM_LENGTH * Math.sin(angle);
        double dy = -AIM_LENGTH * Math.cos(angle);
        int hit = HotbarWheelSession.segmentAt(HotbarWheelSession.clockwiseAngle(dx, dy), segments.length);
        if (hit != segment) {
            throw new IllegalStateException(fileName + ": the aim at slot " + aimSlot + " (segment " + segment + " of "
                    + segments.length + ") falls in segment " + hit);
        }
        return new double[] {dx, dy};
    }

    /**
     * The wheel in play on {@link #bindings}: the slots of the bound positions, in position order, empty positions left
     * out. Worked out here from the rule rather than by the feature's own code, so the pictures check the rule.
     * {@link #bindings} 下游戏中的轮盘：已绑定位置的槽位按位置顺序排列，去掉空位置。按规则在这里算出，而不是调用功能自己的代码，
     * 因此图片检验的是规则本身。
     */
    int[] segments() {
        return Arrays.stream(bindings).filter(slot -> slot >= 0 && slot < PlayerInventory.getHotbarSize()).toArray();
    }

    /**
     * Four of the nine positions bound, the others empty: positions 0, 2, 4 and 6 pick slots 0, 5, 2 and 6.
     * 九个位置中只绑定四个，其余为空：位置 0、2、4、6 分别选 0、5、2、6 号槽。
     */
    private static int[] customBindings() {
        return new int[] {0, -1, 5, -1, 2, -1, 6, -1, -1};
    }

    private static int[] singleBinding() {
        return new int[] {-1, -1, -1, -1, 5, -1, -1, -1, -1};
    }

    /**
     * The positions {@link #edit} must leave from the default ones: slot 3 at position 0 and slot 0 swapped to slot 3's
     * old position 3, then position 1 emptied.
     * {@link #edit} 从默认位置出发必须得到的结果：3 号槽到位置 0，0 号槽换到 3 号槽原来的位置 3，然后位置 1 被清空。
     */
    static int[] editedBindings() {
        return new int[] {EDIT_SLOT, -1, 2, 0, 4, 5, 6, 7, 8};
    }

    /**
     * The edit of {@link #EDITOR_BOUND}, through the editor's own key handling as the keyboard would send it (press,
     * then release): the key vanilla's hotbar binding of {@link #EDIT_SLOT} is bound to (the run's options keep the
     * default, 4), then Delete.
     * {@link #EDITOR_BOUND} 的编辑，像键盘一样经由编辑界面自己的按键处理发送（按下再松开）：原版 {@link #EDIT_SLOT} 号槽快捷栏
     * 绑定所绑的按键（本次运行的选项保持默认的 4），然后是 Delete。
     *
     * @return the keys pressed and whether the editor took each, for the log / 按下的键以及编辑界面是否接受，用于日志
     * @throws IllegalStateException when that hotbar binding is not on a keyboard key / 该快捷栏绑定不在键盘按键上时
     */
    static String edit(MinecraftClient client, Screen editor) {
        InputUtil.Key slotKey = KeyBindingHelper.getBoundKeyOf(client.options.hotbarKeys[EDIT_SLOT]);
        if (slotKey.getCategory() != InputUtil.Type.KEYSYM) {
            throw new IllegalStateException("the hotbar key of slot " + EDIT_SLOT + " is bound to "
                    + slotKey.getTranslationKey() + ", not to a keyboard key");
        }
        boolean bound = press(editor, slotKey.getCode());
        boolean emptied = press(editor, GLFW.GLFW_KEY_DELETE);
        return slotKey.getTranslationKey() + (bound ? "" : " (not taken)") + ", then Delete"
                + (emptied ? "" : " (not taken)");
    }

    private static boolean press(Screen screen, int keyCode) {
        int scanCode = GLFW.glfwGetKeyScancode(keyCode);
        boolean taken = screen.keyPressed(keyCode, scanCode, 0);
        screen.keyReleased(keyCode, scanCode, 0);
        return taken;
    }

    /**
     * Holds or lets go of the wheel key, as the keyboard would. The wheel reads it at the start of the next client tick.
     * 像键盘一样按住或松开轮盘键。轮盘在下一个客户端 tick 开始时读取它。
     */
    static void holdKey(MinecraftClient client, boolean held) {
        key(client).setPressed(held);
    }

    /**
     * The wheel's key binding, found by its translation key among the options' keys (it is private to the feature).
     * 轮盘的按键绑定，按翻译键在选项的全部按键中查找（它是该功能的私有成员）。
     */
    private static KeyBinding key(MinecraftClient client) {
        if (wheelKey == null) {
            for (KeyBinding binding : client.options.allKeys) {
                if (binding.getTranslationKey().equals(KEY_ID)) {
                    wheelKey = binding;
                    break;
                }
            }
            if (wheelKey == null) {
                throw new IllegalStateException("no key binding '" + KEY_ID + "' among the options' keys");
            }
        }
        return wheelKey;
    }

    /**
     * The scenes named by a comma-separated list, in the list's order; blank selects every scene.
     * 逗号分隔列表所点名的场景，按列表顺序；留空则选择全部场景。
     */
    static List<WheelSnapshotScene> select(String names) {
        if (names == null || names.isBlank()) {
            return List.of(values());
        }
        Map<String, WheelSnapshotScene> byName = new LinkedHashMap<>();
        for (WheelSnapshotScene scene : values()) {
            byName.put(scene.fileName, scene);
        }
        List<WheelSnapshotScene> selected = new ArrayList<>();
        for (String name : names.split(",")) {
            String trimmed = name.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            WheelSnapshotScene scene = byName.get(trimmed);
            if (scene == null) {
                throw new IllegalArgumentException("unknown wheel scene '" + trimmed + "'; known scenes: "
                        + byName.keySet());
            }
            if (!selected.contains(scene)) {
                selected.add(scene);
            }
        }
        if (selected.isEmpty()) {
            throw new IllegalArgumentException("no wheel scene selected by '" + names + "'; known scenes: "
                    + byName.keySet());
        }
        return selected;
    }
}
