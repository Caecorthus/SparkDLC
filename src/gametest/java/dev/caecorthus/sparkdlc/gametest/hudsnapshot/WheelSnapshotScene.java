package dev.caecorthus.sparkdlc.gametest.hudsnapshot;

import dev.caecorthus.sparkdlc.client.hotbar.HotbarWheel;
import dev.caecorthus.sparkdlc.client.hotbar.HotbarWheelSession;
import dev.caecorthus.sparkdlc.role.civilian.bear.BearItems;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.index.WatheItems;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.player.PlayerInventory;

/**
 * One picture of {@code ./gradlew runHudSnapshot -PhudSnapshotMode=wheel}: the hotbar wheel
 * ({@code client.hotbar.HotbarWheel}) as the real client draws it, opened by holding its key and aimed through its own
 * look hook ({@link HotbarWheel#onLook}), as a held key and a moved mouse would. Every scene has the same staged hotbar
 * ({@link #HOTBAR}: seven items, two empty slots, slot {@link #IN_HAND} in hand) and differs only in where the pointer
 * goes and whether letting go of the key picks. {@code -PhudSnapshotCases=a,b} picks scenes by name.
 * {@code ./gradlew runHudSnapshot -PhudSnapshotMode=wheel} 的一张图片：真实客户端绘制的快捷栏轮盘（{@code client.hotbar.HotbarWheel}），
 * 通过按住其按键打开，并经由它自己的视角钩子（{@link HotbarWheel#onLook}）瞄准，与按住按键、移动鼠标的效果相同。每个场景的
 * 快捷栏布置都相同（{@link #HOTBAR}：七件物品、两个空槽，手中为 {@link #IN_HAND} 号槽），区别只在指针指向哪里、松开按键时是否选中。
 * {@code -PhudSnapshotCases=a,b} 按名字选取场景。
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
    AIM_GUI_2("wheel_aim@2", 5, false, 2);

    /** The slot in hand when every scene starts. / 每个场景开始时手中的槽位。 */
    static final int IN_HAND = 2;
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

    private final String fileName;
    private final int aimSlot;
    private final boolean picks;
    private final int guiScale;

    WheelSnapshotScene(String fileName, int aimSlot, boolean picks, int guiScale) {
        this.fileName = fileName;
        this.aimSlot = aimSlot;
        this.picks = picks;
        this.guiScale = guiScale;
    }

    String fileName() {
        return fileName;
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
     * One aim, in the screen axes {@link HotbarWheel#onLook} takes (y down): slot {@code i} of 9 lies {@code i * 40}
     * degrees clockwise from twelve o'clock. Checked against the session's own segment rule, so a change of the wheel's
     * layout fails the run with its reason instead of shooting the wrong segment.
     * 一次瞄准，采用 {@link HotbarWheel#onLook} 所用的屏幕坐标（y 向下）：9 格中的第 {@code i} 格位于自 12 点起顺时针
     * {@code i * 40} 度处。用会话自己的分格规则核对，轮盘布局变化时运行会带着原因失败，而不是拍到错误的格。
     */
    double[] aim() {
        int slots = PlayerInventory.getHotbarSize();
        double angle = Math.toRadians(aimSlot * 360.0 / slots);
        double dx = AIM_LENGTH * Math.sin(angle);
        double dy = -AIM_LENGTH * Math.cos(angle);
        int segment = HotbarWheelSession.segmentAt(HotbarWheelSession.clockwiseAngle(dx, dy), slots);
        if (segment != aimSlot) {
            throw new IllegalStateException(fileName + ": the aim at slot " + aimSlot + " falls in segment " + segment);
        }
        return new double[] {dx, dy};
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
