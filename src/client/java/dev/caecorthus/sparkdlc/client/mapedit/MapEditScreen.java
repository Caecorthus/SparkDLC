package dev.caecorthus.sparkdlc.client.mapedit;

import dev.caecorthus.sparkdlc.mapedit.MapEditConfig;
import dev.caecorthus.sparkdlc.mapedit.MapEditSpawnPoint;
import dev.caecorthus.sparkdlc.mapedit.MapEditValidation;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditMapListS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditWorkspaceActionC2SPacket;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Floating-island map workbench (the dark "atrium" direction): the live world fills the whole window,
 * a compact action capsule floats centered at the top of wide windows, and the object hierarchy and
 * the property inspector float as two islands over the scene. The bottom edge carries no persistent
 * pill or chips — the capsule pill summarizes state, errors and validation problems read in full
 * inside the inspector, and preview and the environment simulation live in the more menu — so the
 * scene's bottom edge belongs to the world like everywhere else outside the drawn rectangles.
 * Narrow windows collapse the islands into an explicit objects drawer and a bottom-anchored inspector
 * sheet behind one two-row toolbar band; the drawer and the sheet are mutually exclusive. Selecting
 * a room point shows exactly that point's XYZ/Yaw/Pitch fields plus teleport, capture, pick and
 * delete actions with a short room summary — the full point list lives only in the object tree.
 * F7 hides every floating layer in place without leaving the editing session, resetting inputs,
 * scroll positions or the selection; the point preview keeps its own independent toggle. The object
 * tree of a live map session never mixes in public-lobby configuration: the shared lobby is its own
 * group and exists only outside a session, reachable during one through the more menu's entry, which
 * leaves the session first. Existing network, persistence, collaboration and capture flows remain
 * owned by their existing client-state APIs.
 * 浮屿地图工作台（暗色"浮屿"方向）：真实世界整屏铺开，宽窗顶部居中悬浮紧凑操作胶囊，对象树与属性检查器
 * 作为两座浮岛悬于场景之上。底边不再有常驻胶囊或小片——状态摘要在胶囊药丸，错误与校验问题的完整文字在
 * 检查器内，点位预览与环境运行收进更多菜单——场景底边与其它绘制矩形之外的位置一样属于世界。窄窗把两岛
 * 收进显式对象抽屉与底部锚定的检查底片，共用一条两行工具带，抽屉与底片互斥。选中落点时检查器只显示该落点
 * 的 XYZ/Yaw/Pitch 与传送/采用/取点/删除操作及房间摘要——完整落点清单只存在于对象树。F7 就地隐藏全部浮层，
 * 不退出编辑会话、不重置输入/滚动/选点；点位预览保持独立开关。活跃地图会话的对象树绝不混入公共大厅配置：
 * 共享大厅是独立分组且只在无会话时存在，会话内经更多菜单入口先离开会话再管理。网络、持久化、协作与取点
 * 流程仍由既有客户端状态 API 持有。
 */
public final class MapEditScreen extends Screen {
    private static final String KEY = "screen.sparkdlc.mapedit.";
    // The user's final palette decision: purely neutral charcoal levels with zero blue or warm tint
    // (Slate's own palette carried a warm cast), one soft brass accent reserved for small emphasis —
    // selection markers, focus rings, the primary action. Surface, hover and active stay plain neutral
    // grey; danger red and success green keep only their semantics. Every panel surface is fully
    // opaque so the bright sky can never bleed a blue cast through it — only the modal dim (black
    // alpha 160) and shadows keep transparency. / 用户最终颜色决策：纯中性炭黑明度、无蓝无暖偏色
    // （Slate 原色带暖偏），唯一柔和黄铜 accent 只用于小面积强调；surface/hover/active 为纯中性灰；
    // 危险红与成功绿只保留语义。所有面板表面全不透明，亮天空绝不透色染蓝——只有模态压暗与阴影保留透明。
    private static final int BG = 0xFF161616, EDGE = 0xFF333333, EDGE_STRONG = 0xFF454545, TEXT = 0xFFECEAE4;
    // Distinct module surfaces inside the islands: cards on the surface level, recessed groups on bg2.
    // 浮岛内可辨的模块表面：卡片用 surface 层，内凹分组用 bg2 层。
    private static final int MODULE_POSE = 0xFF222222, MODULE_ACTIONS = 0xFF1B1B1B, MODULE_ROOM = 0xFF2A2A2A;
    private static final int SURFACE = 0xFF222222, SURFACE_HOVER = 0xFF2A2A2A, SURFACE_ACTIVE = 0xFF323232;
    private static final int MUTED = 0xFFA19F97, DIM = 0xFF6E6C66;
    // Brass emphasis (the same BRASS_HI the guide and info cards use); primary fills pair it with
    // near-black ink for contrast. / 黄铜强调（与指南/信息卡同 BRASS_HI）；主要填充配近黑文字保证对比。
    private static final int ACCENT = 0xFFC5A244, ACCENT_HOVER = 0xFFD3B26A, ACCENT_INK = 0xFF141414;
    private static final int DANGER_BG = 0x30E5484D;
    private static final int WARN = 0xFFE0A458, ERROR = 0xFFE5484D, GREEN = 0xFF5CB176;
    private static final int ROW_HOVER = 0x902A2A2A, ROW_SELECTED = SURFACE_ACTIVE;
    // Fully opaque surfaces: translucency would let the bright sky bleed a blue cast through the
    // neutral greys — only shadows and the modal dim keep any transparency. / 表面全不透明：
    // 半透明会让亮天空透出蓝色偏色——只有阴影与模态压暗保留透明。
    private static final int STRIP = 0xFF161616, DIALOG_BG = 0xFF1B1B1B, FIELD = 0xFF1B1B1B;
    private static final int LINE = 11, ROW_H = 20;
    // The one selection-marker rule of every list row (tree, overlay, menu): a 2 px accent bar at the
    // row's left edge, then at least 6 px of clear space before any content — icons, labels and counts
    // never touch the marker. Rows that own a fold chevron in the left strip are the structural
    // exception: the glyph is the strip's content and those rows are never selectable, so the marker
    // never exists beside them. / 所有列表行（对象树、覆盖层、菜单）统一的选中标记规则：行左缘 2px
    // accent 竖条，之后至少 6px 净空间再到任何内容——图标、标签与数量绝不贴近标记。左条由折叠箭头
    // 占据的行是结构性例外：箭头即左条内容且这些行永不可选中，其旁根本不会出现标记。
    private static final int SELECT_BAR_W = 2, SELECT_BAR_GAP = 6;
    private static final int MAX_TYPE_ROWS = 512;
    private static final Map<String, View> VIEWS = new HashMap<>();
    private static final SimpleDateFormat SAVED_AT_FORMAT = new SimpleDateFormat("HH:mm", Locale.ROOT);
    private static @Nullable MapEditScreen cached;

    // Panel/overlay fold states survive closing the tools; they are preferences, not session data. / 面板折叠状态是偏好。
    private static final boolean[] GROUP_OPEN = {true, true, true};
    private static final String[] GROUP_KEYS = {"library.group.recent", "library.group.collaborating", "library.group.all"};
    private static String searchQuery = "";
    private static boolean statsTypesOpen;

    /** What the inspector currently edits; null shows the browser of everything selectable. / 检查器当前编辑的对象。 */
    private sealed interface Selection {
        record RoomSel(int room) implements Selection { }
        record SpawnSel(int room, int spawn) implements Selection { }
        record FieldSel(MapEditPickTarget target) implements Selection { }
    }

    /** Per-map remembered view: the selection and the panel scroll, so returning to a map restores context. / 每图记忆的视图。 */
    private record View(@Nullable Selection selection, double scroll) { }

    /**
     * One clickable row in content coordinates; {@code inline} is a right-aligned secondary value.
     * {@code icon} is a small vector glyph drawn inside the row's own rectangle; {@code hint} is the
     * tooltip shown on hover after Slate's 350 ms delay — mandatory for icon-only rows, automatic for
     * rows whose text ended up ellipsized. / 一行可点击内容：inline 为右对齐次要值；icon 为行内小矢量
     * 图标；hint 为 hover tooltip——纯图标行必有，文字被省略的行自动带上完整文本。
     */
    private record Row(int y, int h, Text text, @Nullable Text inline, String action, boolean selected, int x, int w,
                       @Nullable MapEditIcons.Icon icon, @Nullable Text hint) {
        Row(int y, int h, Text text, @Nullable Text inline, String action, boolean selected, int x, int w) {
            this(y, h, text, inline, action, selected, x, w, null, null);
        }

        Row withIcon(MapEditIcons.Icon icon, Text hint) {
            return new Row(y, h, text, inline, action, selected, x, w, icon, hint);
        }
    }

    /**
     * The per-room fold memory of one map, pure and testable: two explicit bit sets plus the implicit
     * rule — without either mark, a room is open exactly when it is the relevant one (the selection's
     * room or the first room). An explicit collapse always wins over the implicit rule; explicit
     * expansion is sticky until the user folds the room again. / 单图的房间折叠记忆，纯逻辑可测：
     * 两个显式位集加一条隐式规则——无显式标记时，只有相关房间（选中所在房间或第一个房间）展开；
     * 显式折叠恒优先于隐式规则，显式展开保持到用户再次折叠。
     */
    public static final class RoomFolds {
        private final java.util.BitSet expanded = new java.util.BitSet();
        private final java.util.BitSet collapsed = new java.util.BitSet();

        /** The implicit openness rule: explicit marks win, otherwise only the relevant room is open. /
         * 隐式展开规则：显式标记优先，否则只有相关房间展开。 */
        public static boolean openness(boolean explicitExpanded, boolean explicitCollapsed, boolean relevant) {
            if (explicitExpanded) return true;
            if (explicitCollapsed) return false;
            return relevant;
        }

        public boolean expanded(int index, int relevant) {
            return openness(expanded.get(index), collapsed.get(index), index == relevant);
        }

        /** Pins the room open — used when navigation points at it so its rows actually show. / 钉为展开。 */
        public void expand(int index) {
            collapsed.clear(index);
            expanded.set(index);
        }

        /** Flips the room: open rooms collapse, everything else opens. / 翻转折叠。 */
        public void toggle(int index, int relevant) {
            if (expanded(index, relevant)) {
                expanded.clear(index);
                collapsed.set(index);
            } else {
                expand(index);
            }
        }

        /**
         * Remaps the memory after the room at {@code removed} was deleted: rooms after it shift down one
         * index together with their fold state. / 删除某房间后重排记忆：其后房间的折叠状态随之下移。
         */
        public static void shiftAfterRemoval(java.util.BitSet bits, int removed) {
            java.util.BitSet next = new java.util.BitSet();
            for (int i = bits.nextSetBit(0); i >= 0; i = bits.nextSetBit(i + 1)) {
                if (i < removed) next.set(i);
                else if (i > removed) next.set(i - 1);
            }
            bits.clear();
            bits.or(next);
        }

        public void removeRoom(int removed) {
            shiftAfterRemoval(expanded, removed);
            shiftAfterRemoval(collapsed, removed);
        }

        /** Conservative pruning: bits beyond the room count refer to nothing and are dropped. / 保守清理越界位。 */
        public void prune(int roomCount) {
            for (java.util.BitSet bits : new java.util.BitSet[]{expanded, collapsed}) {
                for (int i = bits.nextSetBit(Math.max(0, roomCount)); i >= 0; i = bits.nextSetBit(i + 1)) bits.clear(i);
            }
        }
    }

    /** Per-map fold memory, keyed exactly like {@link #VIEWS}. / 每图折叠记忆。 */
    private static final Map<String, RoomFolds> ROOM_FOLDS = new HashMap<>();

    /** One plain caption line in content coordinates. / 一行说明文字。 */
    private record Caption(int y, Text text, int color, int x, int w) { }

    /** A functional group inside scrolling content, painted below its own controls. / 滚动内容中的功能分组，绘制于自身控件下方。 */
    private record Section(int y, int h, int color) { }

    /** A text input's position inside scrolling content. / 文本输入在滚动内容中的位置。 */
    private record Control(Input input, int x, int y, int w) { }

    private @Nullable Identifier boundMap;
    private @Nullable Selection selection;
    // panelOpen carries the narrow inspector sheet: on wide windows the island is always open, on narrow
    // ones this flag is exactly what the "inspect" entry toggles. / panelOpen 承载窄窗检查底片可见性。
    private boolean panelOpen = true, formEdited, bound;
    // Narrow objects drawer visibility. Pure presentation: it never touches the session, the inputs,
    // the scroll positions or the selection. / 窄窗对象抽屉可见性：纯表现状态。
    private boolean navOpen;
    // All motion lives in one container following Slate Core 1.1.0's verified parameters; hit tests
    // and native input placement reuse exactly the frame values these channels produce. /
    // 全部动效集中在一个容器内，参数对齐 Slate Core 1.1.0 实测；命中检测与原生输入框放置复用同帧值。
    private final MapEditSlateMotion slateMotion = new MapEditSlateMotion();
    // Frame-coherent motion cache: advanced once per render, consumed by both drawing and hit tests.
    // 帧一致的动效缓存：每帧渲染推进一次，绘制与命中共用。
    private double frameDelta;
    /** Scales the alpha channel of a packed ARGB color by an entrance fade without touching its hue. /
     * 按入场淡入比例缩放 ARGB 颜色的透明通道，色相不变。 */
    private static int faded(int color, double progress) {
        return MapEditSlateMotion.scaledAlpha(color, Math.min(1, Math.max(0.35, progress)));
    }
    private @Nullable String overlay;
    private boolean recoveryDismissed, autoOpened;
    private double scroll, libraryScroll, statsScroll, maintenanceScroll, manageScroll, moreScroll;
    private @Nullable String inputError;
    private final List<Caption> captions = new ArrayList<>();
    private final List<Section> panelSections = new ArrayList<>(), treeSections = new ArrayList<>();
    private final List<Caption> treeCaptions = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private final List<Control> controls = new ArrayList<>();
    private final List<Input> numbers = new ArrayList<>();
    private @Nullable Input roomName, capacity;
    private @Nullable MapEditPickTarget target;
    private int contentHeight;
    private @Nullable String lastPanelPage;
    private List<MapEditValidation.Problem> problems = List.of();
    // Toolbar: fixed rows in screen coordinates, recomputed every rebuild. / 工具条：屏幕坐标的固定行。
    private final List<Row> toolbarRows = new ArrayList<>();
    private int toolbarRowCount = 1;
    private final List<Row> treeRows = new ArrayList<>();
    private double treeScroll;
    private int treeContentHeight;
    private int expandedPointTop = -1;
    private int expandedPointBottom = -1;
    private boolean revealSelection;
    /**
     * Form values stashed per object identity. Inputs are keyed by short labels shared across every object of
     * the same kind — "X" belongs to a dozen pose editors, the capacity label to every room — so preserving
     * typing by label alone would pour one object's invalid input into the next object the user opens. The
     * stash key is the selection identity instead: leaving a room keeps its uncommitted text for the return
     * trip, and the next object starts from its own stash or the server values, never from a stranger's.
     * 按对象身份 stash 的表单值。输入框按短标签命名且同类对象共享标签——单按标签保留会把一个对象的非法输入
     * 倒进用户打开的下一个对象。stash 以选中身份为键。
     */
    private record FormSnapshot(Map<String, String> values) { }
    private final Map<String, FormSnapshot> formStash = new HashMap<>();
    private @Nullable String lastFormIdentity;

    /** The identity the visible form belongs to: the map plus the exact selection. / 当前表单所属身份。 */
    private String formIdentity() {
        String map = viewKey(boundMap);
        if (selection instanceof Selection.RoomSel room) return map + "|room:" + room.room();
        if (selection instanceof Selection.SpawnSel spawn) return map + "|spawn:" + spawn.room() + ":" + spawn.spawn();
        if (selection instanceof Selection.FieldSel field) return map + "|field:" + field.target().fieldKey();
        return map + "|browser";
    }
    // Dialogs: confirmation, recovery and the typed retirement confirmation. / 弹层：确认、恢复提示与输入确认的退役。
    private @Nullable Runnable pendingAction;
    private @Nullable Text confirmation;
    // Set when the public-lobby entry had to leave a map session first: the ready area selects itself
    // once the close actually clears the session. / 公共大厅入口需要先离开地图会话时置位；
    // 会话真正结束后自动选中准备区。
    private boolean lobbyAreaAfterClose;
    private int confirmationKind;
    private boolean recoveryDialog;
    private final List<Row> dialogRows = new ArrayList<>();
    private @Nullable Input retireInput;
    private List<Identifier> retirementTargets = List.of();
    // Set while the dialog asks for the confirmation of a source that changed after its template was captured.
    // 弹层在为"模板捕获后有改动的源世界"索要确认语时非空。
    private @Nullable String retirementAcknowledgement;
    private boolean maintenanceCompletedExpanded, maintenanceLegacyExpanded = true;
    // The library search box shares the input surface: it rides the overlay's fractional entrance like
    // every other field. / 图库搜索框共用输入表面：与其他输入框一样随覆盖层小数入场移动。
    private @Nullable Input searchField;
    // Library rows in overlay content coordinates. / 图库行（覆盖层内容坐标）。
    private final List<Row> libraryRows = new ArrayList<>();
    private int libraryHeight;
    private final List<Row> overlayRows = new ArrayList<>();
    private final List<Caption> overlayCaptions = new ArrayList<>();
    private int overlayContentHeight;
    // Statistics type icons: an authoritative ItemStack per row, or the generic cube mark for blocks
    // without an item form. Audit contract: this map is named statsRowIcons. / 统计类型图标：
    // 每行权威 ItemStack，无物品形态的方块用通用立方体标记。审计契约字段名 statsRowIcons。
    private final Map<Row, net.minecraft.item.ItemStack> statsRowIcons = new java.util.IdentityHashMap<>();
    private final java.util.Set<Row> statsCubeRows = new java.util.HashSet<>();
    // Tooltip state: content, the tick it first hovered, and a 350 ms delay before it shows. /
    // tooltip 状态：内容、首次悬停帧、350ms 延迟。
    private @Nullable List<Text> tooltipLines;
    private long tooltipSince;
    private @Nullable Object tooltipKey;
    private long frameTick, lastFrameNanos;
    private double canvasZoom = 1.0;
    private @Nullable String draggedScrollZone;
    private double draggedScrollOffset;
    private long lastStatsRequest;

    public MapEditScreen() {
        super(tr("title"));
        cached = this;
        inputError = MapEditClientState.takeOpenError();
        bindMap();
    }

    public static MapEditScreen reopen() { return cached == null ? new MapEditScreen() : cached; }
    public static void clearView() { cached = null; VIEWS.clear(); ROOM_FOLDS.clear(); }
    public static void clearCachedScreen() { cached = null; }
    private MapEditDrawerLayout geometry() { return MapEditDrawerLayout.of(width, height); }
    private static Text tr(String key, Object... args) { return Text.translatable(KEY + key, args); }
    private static String viewKey(@Nullable Identifier id) { return id == null ? "$lobby" : id.toString(); }

    // ------------------------------------------------------------- room fold state (audit contract: roomExpanded is read-only for it)

    private RoomFolds folds() {
        return ROOM_FOLDS.computeIfAbsent(viewKey(boundMap), ignored -> new RoomFolds());
    }

    private int roomCount(@Nullable NbtCompound config) {
        return config == null ? 0 : MapEditConfig.rooms(config).size();
    }

    /** The room the tree treats as relevant without any explicit fold marks: the selection's own room,
     * or the first room when nothing room-bound is selected. / 无显式标记时的相关房间。 */
    private int relevantRoom() {
        if (selection instanceof Selection.RoomSel room) return room.room();
        if (selection instanceof Selection.SpawnSel spawn) return spawn.room();
        return 0;
    }

    /** Whether room {@code index} currently shows its spawn rows — the audit reads this exact contract. /
     * 房间当前是否显示其落点行——审计读取的正是这个契约。 */
    private boolean roomExpanded(int index) {
        return folds().expanded(index, relevantRoom());
    }

    /** The current visual offset of a chrome zone, shared by drawing and hit tests: toolbar/scene/tree/
     * panel/overlay/dialog. Zones without animation return exactly 0,0. / 界面区域当前帧的视觉偏移，
     * 绘制与命中共用；无动画区域恒为 0,0。 */
    private double[] visualOffset(String zone) {
        return switch (zone) {
            case "overlay" -> {
                if (overlay == null) yield new double[]{0, 0};
                if (overlayClosing) yield new double[]{0, overlayCloseMotion.get() * 4};
                double progress = "more".equals(overlay) ? slateMotion.menuOpen().get()
                        : slateMotion.entries().progress("overlay");
                double slide = "more".equals(overlay) ? 4 : 6;
                yield new double[]{0, (1 - progress) * slide};
            }
            case "dialog" -> new double[]{0, (1 - slateMotion.dialogOpen().get()) * 10};
            case "toolbar", "tree", "panel" ->
                    new double[]{0, (1 - slateMotion.entries().progress(zone)) * 6};
            default -> new double[]{0, 0};
        };
    }

    // ------------------------------------------------------------- binding and construction

    private void bindMap() {
        Identifier next = MapEditClientState.sessionMap();
        if (bound && Objects.equals(boundMap, next)) return;
        if (bound) remember();
        boundMap = next;
        bound = true;
        View saved = VIEWS.getOrDefault(viewKey(next), new View(null, 0));
        selection = saved.selection();
        scroll = saved.scroll();
        recoveryDismissed = false;
        autoOpened = false;
        formEdited = false;
    }

    private void remember() {
        VIEWS.put(viewKey(boundMap), new View(selection, scroll));
    }

    @Override
    protected void init() {
        canvasZoom = MapEditDrawContext.guiZoom();
        width = (int) Math.ceil(width * canvasZoom);
        height = (int) Math.ceil(height * canvasZoom);
        lastFrameNanos = 0;
        draggedScrollZone = null;
        MapEditClientState.authorizeEditor();
        if (!Objects.equals(boundMap, MapEditClientState.sessionMap())) bindMap();
        rebuildPreservingInputs();
    }

    private void rebuildPreservingInputs() {
        boolean edited = formEdited;
        String identityBefore = lastFormIdentity;
        String focused = getFocused() instanceof Input input ? input.getMessage().getString() : null;
        int cursor = getFocused() instanceof Input input ? input.getCursor() : 0;
        boolean searchFocused = searchField != null && searchField.isFocused();
        int searchCursor = searchField == null ? 0 : searchField.getCursor();
        if (searchField != null) searchQuery = searchField.getText();
        rebuild();
        if (pendingAction != null) return;
        // Restoration is scoped to the object the inputs describe: the same object (a resize, a state echo)
        // gets its live typing back; a different object gets its own stash or the server values, and the
        // dirty flag never migrates between objects. / 恢复按对象身份隔离：同对象恢复现场输入，异对象恢复
        // 自己的 stash 或服务端值，脏标记绝不跨对象迁移。
        boolean sameIdentity = Objects.equals(identityBefore, formIdentity());
        FormSnapshot stash = formStash.get(formIdentity());
        Map<String, String> restore = stash == null ? Map.of() : stash.values();
        if (!sameIdentity && stash == null) inputError = null;
        for (var child : children()) if (child instanceof Input input && input != searchField && input != retireInput) {
            String name = input.getMessage().getString();
            if (restore.containsKey(name)) input.setText(restore.get(name));
            if (input.visible && name.equals(focused) && sameIdentity) {
                setFocused(input);
                input.setFocused(true);
                input.setCursor(Math.min(cursor, input.getText().length()), false);
            }
        }
        if (searchFocused && searchField != null && searchField.visible) {
            searchField.setFocused(true);
            setFocused(searchField);
            searchField.setCursor(Math.min(searchCursor, searchField.getText().length()), false);
        }
        formEdited = sameIdentity ? edited : stash != null;
    }

    private int panelLeft() { return geometry().inspectorLeft() + 10; }
    private int panelRight() { return geometry().inspectorRight() - 10; }
    private int panelWidth() { return Math.max(96, panelRight() - panelLeft()); }
    /** The full inspector content height including its 16 px header and trailing padding — the value
     * sizing, hit tests and scrolling all share. / 含头部与收尾内边距的完整内容高度。 */
    private int panelFullHeight() { return contentHeight + 20; }
    // The scrolling viewport of the inspector rows: inside the island below its header on wide windows,
    // inside the bottom sheet below its header on narrow ones. The geometry grows with the measured
    // content height, so these edges are recomputed after every rebuild. / 检查器行内容的实际滚动视口。
    private int panelTop() { return geometry().inspectorTopFor(panelFullHeight()) + 22; }
    private int panelBottom() { return geometry().inspectorBottomFor(panelFullHeight()) - 4; }

    // ------------------------------------------------------------- visibility and chrome hit contract

    /** True when the object tree surface is currently visible: always on wide windows, only while the
     * explicit objects drawer is open on narrow ones. / 对象树表面当前是否真实可见。 */
    private boolean treeVisible() {
        return !geometry().narrow() || navOpen;
    }

    /** True when the inspector surface is currently visible: always on wide windows, only while the
     * bottom sheet is open on narrow ones. / 检查器表面当前是否真实可见。 */
    private boolean inspectorVisible() {
        return !geometry().narrow() || panelOpen;
    }

    /**
     * True when the point is currently covered by interactive chrome: the capsule or the narrow toolbar
     * band, a visible island or sheet, or a modal overlay or dialog. This is the exact same geometry the
     * renderer draws; anything outside it is world, even on narrow windows — a tap beside an open drawer
     * or sheet dismisses the layer and still picks in the world. There is no bottom notice pill or scene
     * chip row anymore, so the bottom edge is world like everywhere else outside the drawn rectangles.
     * 当前真实界面遮挡命中：胶囊或窄窗工具带、可见的浮岛或底片、模态覆盖层或弹层。与绘制几何完全一致；
     * 之外的一切都是世界——窄窗上在展开的抽屉或底片旁点击会收起该层，同时仍在世界中取点。底部不再存在
     * 常驻提示胶囊或场景小片，底边与其它绘制矩形之外的位置一样属于世界。
     */
    private boolean chromeHit(double x, double y) { return chromeHitCanvas(x * canvasZoom, y * canvasZoom); }

    private boolean chromeHitCanvas(double x, double y) {
        MapEditDrawerLayout layout = geometry();
        if (pendingAction != null) return true;
        if (overlay != null) return true;
        if (layout.toolbarHit(toolbarRowCount, x, y - visualOffset("toolbar")[1])) return true;
        if (treeVisible() && layout.treeHit(treeContentHeight + 28, x, y - visualOffset("tree")[1])) return true;
        if (inspectorVisible() && (layout.inspectorHit(panelFullHeight(), x, y - visualOffset("panel")[1])
                || layout.sheetTabHit(panelFullHeight(), x, y - visualOffset("panel")[1]))) return true;
        // Only the real drawn rectangles count — an open narrow drawer or sheet never inflates this into
        // a whole-window hit. / 只有真实绘制矩形计入——展开的窄窗抽屉或底片绝不把这里膨胀成全窗命中。
        return false;
    }

    private void rebuild() {
        // Stash the live form under the identity it was built for — the selection may already have moved on,
        // so the current selection must never decide where these values belong. / 按构建时的身份 stash 表单。
        if (lastFormIdentity != null) {
            Map<String, String> live = new HashMap<>();
            for (var child : children()) if (child instanceof Input input && child != retireInput && child != searchField) live.put(input.getMessage().getString(), input.getText());
            // An overlay or confirmation has no object inputs to snapshot. Keep the cached
            // object form until that form is actually rebuilt, committed or discarded.
            if (!live.isEmpty()) {
                if (formEdited) formStash.put(lastFormIdentity, new FormSnapshot(live));
                else formStash.remove(lastFormIdentity);
            }
        }
        setFocused(null);
        clearChildren();
        captions.clear();
        panelSections.clear();
        treeSections.clear();
        treeCaptions.clear();
        rows.clear();
        controls.clear();
        overlayRows.clear();
        overlayCaptions.clear();
        toolbarRows.clear();
        treeRows.clear();
        expandedPointTop = expandedPointBottom = -1;
        dialogRows.clear();
        numbers.clear();
        libraryRows.clear();
        roomName = capacity = null;
        retireInput = null;
        target = null;
        if (pendingAction != null) {
            buildDialog();
            positionRetireInput();
            return;
        }
        NbtCompound config = MapEditClientState.working();
        problems = config == null ? List.of() : MapEditValidation.validate(config);
        validateSelection(config);
        if (!autoOpened && MapEditClientState.hasSession() && !MapEditClientState.busy()) {
            autoOpened = true;
        }
        buildToolbar();
        treeContentHeight = buildBrowser(config, 0);
        buildPanel(config);
        buildOverlay();
        // Entrances replay only on a first build or a real page switch — never on server echoes,
        // workspace refreshes or scroll changes, which all rebuild with the same page identity. /
        // 入场只在首次构建或真实切页时重播——服务端回包、工作区刷新与滚动都以相同页面身份重建，绝不重播。
        for (String zone : new String[]{"toolbar", "tree", "overlay"}) slateMotion.entries().ensure(zone);
        String page = formIdentity();
        if (!page.equals(lastPanelPage)) {
            slateMotion.entries().reset("panel");
            slateMotion.entries().ensure("panel");
            lastPanelPage = page;
        }
        lastFormIdentity = formIdentity();
        treeScroll = Math.max(0, Math.min(treeScroll, maxTreeScroll()));
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
        overlayScroll(Math.max(0, Math.min(overlayScroll(), maxOverlayScroll())));
        // Rebuilds reposition content, so scroll channels re-snap to the clamped positions — eased
        // wheel travel is a pure presentation detail that must never survive a content rearrangement.
        // 重建会重排内容，滚动通道重新定格到收敛位置——缓动是表现细节，绝不在内容重排后残留。
        syncScrollChannels();
        if (revealSelection && expandedPointTop >= 0) {
            int viewHeight = panelBottom() - panelTop();
            if (expandedPointTop < scroll || expandedPointBottom > scroll + viewHeight) {
                scroll = Math.min(maxScroll(), expandedPointTop);
                syncScrollChannels();
            }
        }
        revealSelection = false;
        positionInputs();
        MapEditClientState.setPreviewFocus(target != null ? target
                : selection instanceof Selection.RoomSel room ? new MapEditPickTarget.RoomSpawn(room.room(), -1) : null);
    }

    /** Drop selections whose object no longer exists — a merge may have removed the room or the spawn. / 对象消失时降级选中。 */
    private void validateSelection(@Nullable NbtCompound config) {
        if (selection instanceof Selection.RoomSel room) {
            if (config == null || MapEditConfig.room(config, room.room()) == null) selection = null;
        } else if (selection instanceof Selection.SpawnSel spawn) {
            var room = config == null ? null : MapEditConfig.room(config, spawn.room());
            if (room == null) selection = null;
            else if (spawn.spawn() >= room.spawnPoints().size()) selection = new Selection.RoomSel(spawn.room());
        } else if (selection instanceof Selection.FieldSel field) {
            if (field.target().scope() == MapEditPickTarget.Scope.MAP && config == null) selection = null;
        }
    }

    // ------------------------------------------------------------- toolbar

    /** The map title's share of the strip: generous at wide windows, capped so it can never starve the rest. / 地图标题预算。 */
    private int toolbarTitleBudget(int maxWidth) {
        return Math.min(120, Math.max(48, maxWidth / 3));
    }

    private Text toolbarTitle(boolean session) {
        if (!session) return tr("drawer.maps");
        String name = MapEditClientState.sessionDisplayName();
        // Narrow windows afford a smaller identity budget between the entries. / 窄窗入口之间的身份预算更小。
        int budget = toolbarTitleBudget(geometry().narrow() ? Math.max(30, width - 130) : width - 20);
        String trimmed = textRenderer.trimToWidth(name, budget);
        return Text.literal(trimmed.equals(name) ? name : trimmed + "…");
    }

    /** True while a lobby scope selection is invalid — the same fact the retired bottom pill carried. /
     * 大厅选区当前无效——原底部胶囊承载的同一事实。 */
    private boolean badLobby() {
        return selection instanceof Selection.FieldSel field
                && field.target().scope() == MapEditPickTarget.Scope.LOBBY && MapEditClientState.lobby() != null
                && !MapEditValidation.isValidLobbyReadyArea(MapEditConfig.readLobbyReadyArea(MapEditClientState.lobby()));
    }

    /**
     * The single state summary of the action capsule: in-flight work first, then invalid input, then
     * validation problems, then the dirty chain (unsaved input or draft, unpublished draft, fully
     * synced). This is the only place this summary exists — there is no bottom pill anymore, and the
     * discard statistics ride as their own transient line in the draft management overlay instead of
     * floating over the world. / 操作胶囊的唯一状态摘要：在途工作优先，然后非法输入、校验问题，
     * 最后是脏状态链。此摘要是唯一存在——底部胶囊已移除，丢弃统计改为草稿管理覆盖层内的一行。
     */
    private Text statusPillText() {
        if (MapEditClientState.resetPending() || MapEditClientState.workspaceResetting()) return tr("reset.pending");
        if (MapEditClientState.savePending()) return tr("drawer.saving");
        if (MapEditClientState.discardPending()) return tr("drawer.discarding");
        if (MapEditClientState.closing()) return tr("drawer.returning");
        if (MapEditClientState.opening()) return tr("workbench.loading");
        if (MapEditClientState.publishing()) return tr("drawer.publishing");
        if (inputError != null || badLobby()) return tr("atrium.status.input_error");
        if (!problems.isEmpty()) return tr("workbench.problems", problems.size());
        boolean hasDraft = MapEditClientState.workspaceHasDraftChanges();
        if (unsaved() || MapEditClientState.workspaceUnsaved()) return tr("atrium.unsaved");
        if (hasDraft) return tr("atrium.unpublished");
        return tr("atrium.saved");
    }

    /** The severity colour of the state summary, mirroring exactly the branches of {@link #statusPillText}. / 状态摘要的严重级颜色。 */
    private int statusPillInk() {
        if (inputError != null || badLobby() || !problems.isEmpty()) return ERROR;
        if (unsaved() || MapEditClientState.workspaceUnsaved()) return WARN;
        if (MapEditClientState.workspaceHasDraftChanges()) return ACCENT;
        return GREEN;
    }

    /** The pill is clickable exactly when it summarizes something with a destination: invalid input
     * opens the inspector, problems jump to the first offender. / 药丸只在摘要有可定位目标时可点。 */
    private boolean statusPillClickable() {
        return inputError != null || badLobby() || !problems.isEmpty();
    }

    private void buildToolbar() {
        MapEditDrawerLayout layout = geometry();
        toolbarRowCount = layout.narrow() ? 2 : 1;
        boolean idle = !MapEditClientState.busy() && !MapEditClientState.savePending()
                && !MapEditClientState.resetPending() && !MapEditClientState.workspaceResetting();
        boolean publishReady = idle && MapEditClientState.hasSession() && !MapEditClientState.publishing() && problems.isEmpty();
        // The capsule pill carries the whole state summary; when it names a problem or an invalid input
        // it is clickable and jumps there. The full error text is never crammed into the strip — it lives
        // in the inspector and in the pill's tooltip. / 胶囊药丸承载完整状态摘要；指出问题或非法输入时可点击
        // 跳转。完整错误文字绝不挤进工具带——它留在检查器与药丸 tooltip 中。
        Text pillText = statusPillText();
        String pillAction = statusPillClickable() ? "statusPill" : "noop";
        if (layout.narrow()) {
            // Two fixed rows: explicit objects/inspect entries with the map identity and the more menu on
            // the first, the state pill with hide, save and publish on the second. Row geometry comes
            // from the layout record so hit and draw share it. / 窄窗两行固定工具带：对象/检查显式入口、
            // 地图身份与更多菜单在第一行，状态药丸、收起、保存与发布在第二行。
            int row0 = layout.rowTop(toolbarRowCount, 0);
            int row1 = layout.rowTop(toolbarRowCount, 1);
            toolbarRows.add(new Row(row0, 18, tr("atrium.objects"), null, "objects", navOpen, 4, 40));
            toolbarRows.add(new Row(row0, 18, toolbarTitle(MapEditClientState.hasSession()), null, "library", false, 48, Math.max(30, width - 124)));
            toolbarRows.add(new Row(row0, 18, tr("atrium.inspect"), null, "inspect", panelOpen, width - 72, 40));
            toolbarRows.add(new Row(row0, 18, Text.empty(), null, "mapMenu", "more".equals(overlay), width - 30, 26)
                    .withIcon(MapEditIcons.Icon.MORE, tr("atrium.more")));
            toolbarRows.add(new Row(row1, 18, pillText, null, pillAction, false, 4, 52)
                    .withIcon(null, inputError != null ? Text.literal(inputError) : null));
            // The fold slot is a real glyph now: no bare keycap text anywhere in the chrome. /
            // 收起槽位改为真实图标：界面内不再有裸键名文本。
            toolbarRows.add(new Row(row1, 18, Text.empty(), null, "hide", false, 62, 28)
                    .withIcon(MapEditIcons.Icon.EYE_OFF, tr("atrium.hide_hint", drawerKeyName())));
            // The primary save action keeps its complete short label at every width; the fuller name
            // and the shortcut live in the tooltip. / 主动作保存保持完整短标签；完整名称与快捷键在 tooltip。
            toolbarRows.add(new Row(row1, 18, tr("drawer.save"), null, idle ? "save" : "noop", false, width - 100, 44)
                    .withIcon(null, tr("atrium.save_hint")));
            toolbarRows.add(new Row(row1, 18, tr("workbench.publish_short"), null, publishReady ? "publish" : "noop", true, width - 52, 48));
        } else {
            // One centered capsule: state pill, save, publish, more, hide — every slot keeps a fixed
            // rectangle inside the fixed capsule, so nothing migrates when state text changes. /
            // 居中胶囊：状态药丸、保存、发布、更多、收起——固定胶囊内固定槽位。
            int top = layout.rowTop(toolbarRowCount, 0);
            int left = layout.capsuleLeft() + 4;
            toolbarRows.add(new Row(top, 18, pillText, null, pillAction, false, left, 60)
                    .withIcon(null, inputError != null ? Text.literal(inputError) : null));
            toolbarRows.add(new Row(top, 18, tr("drawer.save"), null, idle ? "save" : "noop", false, left + 64, 56)
                    .withIcon(MapEditIcons.Icon.SAVE, tr("atrium.save_hint")));
            toolbarRows.add(new Row(top, 18, tr("workbench.publish_short"), null, publishReady ? "publish" : "noop", true, left + 124, 56)
                    .withIcon(MapEditIcons.Icon.PUBLISH, tr("workbench.publish_short")));
            toolbarRows.add(new Row(top, 18, Text.empty(), null, "mapMenu", "more".equals(overlay), left + 184, 28)
                    .withIcon(MapEditIcons.Icon.MORE, tr("atrium.more")));
            // The trailing slot is the fold: one step back into the world, never the lobby exit —
            // leaving the session lives only at the end of the more menu. The glyph is the eye-with-slash;
            // the shortcut lives in its tooltip. / 末尾槽位是收起：一步回到世界。图标为带斜线眼睛，快捷键在 tooltip 中。
            toolbarRows.add(new Row(top, 18, Text.empty(), null, "hide", false, left + 216, 24)
                    .withIcon(MapEditIcons.Icon.EYE_OFF, tr("atrium.hide_hint", drawerKeyName())));
        }
        // Preview and simulation no longer float over the scene's bottom edge: preview is a viewing
        // tool of the more menu, the environment simulation lives in the menu's advanced group. /
        // 点位与模拟不再悬在场景底边：预览归更多菜单的查看工具，环境模拟归菜单高级组。
    }

    /** The localized name of the rebindable fold key for tooltips. / 可重绑定收起键的本地化名称。 */
    private static Text drawerKeyName() {
        var minecraft = net.minecraft.client.MinecraftClient.getInstance();
        if (minecraft != null && minecraft.options != null) {
            for (var binding : minecraft.options.allKeys) {
                if ("key.sparkdlc.mapedit_drawer".equals(binding.getTranslationKey())) return binding.getBoundKeyLocalizedText();
            }
        }
        return Text.literal("F7");
    }

    // ------------------------------------------------------------- contextual panel

    private void buildPanel(@Nullable NbtCompound config) {
        int y = 0;
        // The complete input error leads the inspector it belongs to: wrapped in full, never trimmed
        // into half a sentence. The capsule pill only carries the short "invalid input" summary. /
        // 完整输入错误在所属检查器开头展示：整句换行，绝不裁成半句。胶囊药丸只带"输入无效"短摘要。
        if (inputError != null) y = panelCaptionBlock(y, inputError, ERROR);
        if (selection instanceof Selection.SpawnSel selected && config != null) {
            var room = MapEditConfig.room(config, selected.room());
            if (room != null) y = buildSpawnInspector(selected.room(), selected.spawn(), room, y);
        } else if (selection instanceof Selection.RoomSel selected && config != null) {
            var room = MapEditConfig.room(config, selected.room());
            if (room != null) y = buildRoomInspector(selected.room(), room, y);
        } else if (selection instanceof Selection.FieldSel field) {
            target = field.target();
            y = target.areaPick() ? buildAreaInspector((MapEditPickTarget.Area) target, y)
                    : buildPoseInspector(target, tr("field." + target.fieldKey()), y, false);
        } else {
            y = buildMapInspector(config, y);
        }
        contentHeight = y + 4;
    }

    /** Keep titles and inset controls inside a visibly distinct section surface. / 让标题与内嵌控件落在独立可辨的模块表面内。 */
    private int sectionStart(int y, Text title) {
        caption(y + 6, title, TEXT, panelLeft(), panelWidth());
        return y + 18;
    }

    private int sectionEnd(int start, int contentBottom, int color) {
        int bottom = contentBottom + 6;
        panelSections.add(new Section(start, bottom - start, color));
        return bottom + 8;
    }

    /** A full multi-line caption inside the panel: complete text wrapped to the column width, never
     * trimmed into half a sentence. Returns the cursor below the block. / 检查器内的完整多行说明：
     * 按列宽换行展示完整文字，绝不裁成半句。返回块下游标。 */
    private int panelCaptionBlock(int y, String text, int color) {
        String remaining = text;
        while (!remaining.isEmpty()) {
            String line = textRenderer.trimToWidth(remaining, panelWidth());
            if (line.isEmpty()) break;
            caption(y, Text.literal(line), color, panelLeft(), panelWidth());
            remaining = remaining.substring(line.length()).stripLeading();
            y += LINE;
        }
        return y + 3;
    }

    private int buildMapInspector(@Nullable NbtCompound config, int y) {
        int x = panelLeft(), w = panelWidth();
        int start = y;
        y = sectionStart(y, tr("atrium.section.map"));
        if (config == null) {
            caption(y, tr("drawer.choose_map"), MUTED, x, w); y += LINE + 7;
            rows.add(row(y, tr("drawer.maps"), null, "mapLibrary", false));
            return sectionEnd(start, y + ROW_H, MODULE_ACTIONS);
        }
        caption(y, Text.literal(MapEditClientState.sessionDisplayName()), TEXT, x, w); y += LINE + 5;
        caption(y, tr("state.published"), MUTED, x, w); y += LINE + 3;
        caption(y, tr(MapEditClientState.workspaceHasDraftChanges() ? "workbench.draft_present" : "workbench.draft_clean"),
                MapEditClientState.workspaceHasDraftChanges() ? ACCENT : GREEN, x, w); y += LINE + 8;
        var entry = MapEditClientState.sessionMap() == null ? null : MapEditClientState.mapEntry(MapEditClientState.sessionMap());
        if (entry != null && entry.info().contains("voteClosed", NbtElement.BYTE_TYPE)) {
            boolean closed = entry.info().getBoolean("voteClosed");
            caption(y, tr(closed ? "control.closed" : "control.open"), closed ? MUTED : GREEN, x, w); y += LINE + 4;
            rows.add(row(y, tr(closed ? "control.enable" : "control.disable"), null,
                    MapEditClientState.voteControlPending() ? "noop" : "voteToggle:" + entry.mapId(), false)); y += ROW_H + 6;
        }
        rows.add(row(y, tr("workbench.versions"), null, "mapVersions", false));
        y = sectionEnd(start, y + ROW_H, MODULE_ROOM);

        // Every validation problem in full, one clickable row each: the capsule pill only summarizes
        // the count, this list is where the complete readable sentences live. Clicking one jumps to
        // the offending object exactly like the retired bottom pill did. / 全部校验问题的完整列表，
        // 每个一行可点击：顶部胶囊药丸只做计数摘要，完整可读句子在这里。点击跳转到问题对象，
        // 与已移除的底部胶囊行为一致。
        if (!problems.isEmpty()) {
            start = y;
            y = sectionStart(y, tr("atrium.section.problems"));
            for (MapEditValidation.Problem problem : problems) {
                rows.add(row(y, Text.literal(describeProblem(problem)), null, "problem:" + problems.indexOf(problem), false));
                y += ROW_H;
            }
            y = sectionEnd(start, y, MODULE_ACTIONS);
        }

        start = y;
        y = sectionStart(y, tr("workbench.map_statistics"));
        NbtCompound stats = MapEditClientState.workspaceStats();
        if (stats == null) {
            caption(y, tr("stats.loading"), MUTED, x, w); y += LINE + 4;
        } else {
            caption(y, tr("workbench.non_air", stats.getLong("nonAir")), MUTED, x, w); y += LINE + 3;
            caption(y, tr("workbench.chunk_count", stats.getInt("chunks")), MUTED, x, w); y += LINE + 5;
        }
        rows.add(row(y, tr("workbench.statistics_details"), null, "mapStats", false)); y += ROW_H + 4;
        rows.add(row(y, tr("workbench.map_files"), null, "mapFiles", false));
        return sectionEnd(start, y + ROW_H, MODULE_ACTIONS);
    }

    private int buildBrowser(@Nullable NbtCompound config, int y) {
        int left = geometry().treeLeft() + 10, w = geometry().treeWidth() - 20;
        int start = y;
        treeCaptions.add(new Caption(y + 6, tr("atrium.section.map"), TEXT, left, w));
        y += 18;
        treeRows.add(new Row(y, ROW_H, tr("workbench.map_properties"), null, "select:map", selection == null, left, w)
                .withIcon(MapEditIcons.Icon.MAP, tr("workbench.map_properties")));
        y += ROW_H;
        if (config != null) {
            int roomCount = roomCount(config);
            // The spectator anchor is always a real target; the fallback start position only exists for
            // room-less maps — with rooms it is inert configuration and stays out of the working tree.
            // 旁观出生点恒为真实目标；备用出生点仅无房间地图使用——有房间时它是惰性配置，不进工作树。
            String[] fields = roomCount == 0 ? new String[]{"playArea", "spawnPos", "spectatorSpawnPos"}
                    : new String[]{"playArea", "spectatorSpawnPos"};
            for (String field : fields) {
                boolean area = field.endsWith("Area");
                treeRows.add(new Row(y, ROW_H, tr("field." + field), null, "select:" + field,
                        selection instanceof Selection.FieldSel f && f.target().fieldKey().equals(field), left, w)
                        .withIcon(area ? MapEditIcons.Icon.AREA : MapEditIcons.Icon.PIN, tr("field." + field)));
                y += ROW_H;
            }
        }
        treeSections.add(new Section(start, y + 6 - start, MODULE_ACTIONS));
        y += 14;
        // The public lobby is its own group — and it only exists outside a map editing session. A live
        // session tree never shows or edits lobby configuration: the reach-over was what made the public
        // ready area look like part of the current map. During a session the more menu carries the entry,
        // which leaves the session first. / 公共大厅是独立分组——且只在无地图编辑会话时存在。活跃会话的
        // 对象树绝不显示或编辑大厅配置：正是这种越界让公共准备区看似当前地图的一部分。会话内大厅入口
        // 在更多菜单中，先离开会话再管理。
        boolean lobbyScope = !MapEditClientState.hasSession() && MapEditClientState.lobby() != null;
        if (lobbyScope) {
            start = y;
            treeCaptions.add(new Caption(y + 6, tr("atrium.section.lobby"), TEXT, left, w));
            y += 18;
            treeRows.add(new Row(y, ROW_H, tr("field.readyArea"), null, "select:readyArea",
                    selection instanceof Selection.FieldSel f && f.target().equals(MapEditPickTarget.lobbyReadyArea()), left, w)
                    .withIcon(MapEditIcons.Icon.AREA, tr("field.readyArea")));
            y += ROW_H;
            treeSections.add(new Section(start, y + 6 - start, MODULE_ACTIONS));
            y += 14;
        }
        if (config == null) return y;

        start = y;
        treeCaptions.add(new Caption(y + 6, tr("atrium.section.rooms"), TEXT, left, w));
        y += 18;
        var rooms = MapEditConfig.rooms(config);
        // Conservative pruning of the fold memory: bits beyond the room count belong to nothing. /
        // 折叠记忆的保守清理：越界位不属于任何房间。
        folds().prune(rooms.size());
        int relevant = relevantRoom();
        for (int i = 0; i < rooms.size(); i++) {
            var room = rooms.get(i);
            String name = room.name() == null || room.name().isBlank() ? tr("panel.object.room", i + 1).getString() : room.name();
            boolean open = folds().expanded(i, relevant);
            // The fold chevron is its own disjoint row on the left strip: hit, hover and the rotating
            // glyph all live inside exactly this rectangle, never inside the room name's. /
            // 折叠箭头是左侧独立的行：命中、悬停与旋转字形都严格在自己的矩形内，与房间名不重叠。
            treeRows.add(new Row(y, ROW_H, Text.empty(), null, "toggleRoom:" + i, false, left, 16)
                    .withIcon(null, tr(open ? "atrium.room_collapse" : "atrium.room_expand")));
            int count = room.spawnPoints().size();
            boolean selectedRoom = selection instanceof Selection.RoomSel r && r.room() == i;
            treeRows.add(new Row(y, ROW_H, Text.literal(name),
                    count > 0 ? Text.literal(Integer.toString(count)) : null, "select:room:" + i,
                    selectedRoom, left + 16, w - 16).withIcon(MapEditIcons.Icon.ROOM, Text.literal(name)));
            y += ROW_H;
            if (open) {
                // Spawn rows exist only while their parent room is expanded; folding never touches the
                // configuration, the inputs, the selection or the scroll. / 落点行只在父房间展开时存在；
                // 折叠不动配置、输入、选中或滚动。
                for (int j = 0; j < count; j++) {
                    treeRows.add(new Row(y, ROW_H, tr("rooms.spawn", j + 1), null, "select:spawn:" + i + ":" + j,
                            selection instanceof Selection.SpawnSel s && s.room() == i && s.spawn() == j, left + 24, w - 24)
                            .withIcon(MapEditIcons.Icon.PIN, tr("rooms.spawn", j + 1)));
                    y += ROW_H;
                }
            }
            y += 4;
        }
        treeRows.add(new Row(y, ROW_H, tr("rooms.add_room"), null, "addRoom", false, left + 16, w - 16));
        y += ROW_H;
        treeSections.add(new Section(start, y + 6 - start, MODULE_ROOM));
        return y + 6;
    }

    private int buildRoomInspector(int roomIndex, MapEditConfig.Room room, int y) {
        int x = panelLeft(), w = panelWidth();
        int start = y;
        y = sectionStart(y, tr("atrium.section.room"));
        int capacityWidth = Math.min(44, w / 3), nameWidth = w - capacityWidth - 6;
        caption(y, tr("workbench.room_name"), MUTED, x, nameWidth);
        caption(y, tr("workbench.capacity_short"), MUTED, x + nameWidth + 6, capacityWidth);
        roomName = input(x, y + LINE, nameWidth, room.name() == null ? "" : room.name(), tr("workbench.room_name"));
        capacity = input(x + nameWidth + 6, y + LINE, capacityWidth, Integer.toString(room.maxPlayers()), tr("workbench.capacity"));
        y = sectionEnd(start, y + 34, MODULE_ROOM);

        start = y;
        y = sectionStart(y, tr("atrium.section.points"));
        caption(y, tr("workbench.points", room.spawnPoints().size()), TEXT, x, w);
        y += LINE + 6;
        if (room.spawnPoints().isEmpty()) { caption(y, tr("panel.room.empty"), MUTED, x, w); y += LINE + 4; }
        y = buildRoomActions(roomIndex, y);
        y = sectionEnd(start, y, MODULE_ACTIONS);

        start = y;
        y = sectionStart(y, tr("atrium.section.danger"));
        rows.add(row(y, tr("panel.remove_room"), null, "removeRoom:" + roomIndex, false));
        return sectionEnd(start, y + ROW_H, MODULE_ACTIONS);
    }

    /** Paired add actions keep the room module compact and each target explicit. / 成对新增动作保持房间模块紧凑且目标明确。 */
    private int buildRoomActions(int roomIndex, int y) {
        boolean pickable = canPick(false);
        int half = (panelWidth() - 4) / 2;
        rows.add(new Row(y, ROW_H, tr("atrium.add_here"), null, pickable ? "addSpawnHere:" + roomIndex : "noop", false, panelLeft(), half));
        rows.add(new Row(y, ROW_H, tr("atrium.add_pick"), null, pickable ? "addSpawnPick:" + roomIndex : "noop", false,
                panelLeft() + half + 4, panelWidth() - half - 4));
        return y + ROW_H;
    }

    /** A point is grouped into pose, actions and its owning room; siblings stay in the object list.
     * / 单点分为姿态、操作、所属房间三个模块；兄弟落点只留在对象清单。 */
    private int buildSpawnInspector(int roomIndex, int spawnIndex, MapEditConfig.Room room, int y) {
        target = new MapEditPickTarget.RoomSpawn(roomIndex, spawnIndex);
        expandedPointTop = y;
        int start = y;
        y = sectionStart(y, tr("atrium.section.pose"));
        y = buildNumericRows(target, y, false);
        y = sectionEnd(start, y, MODULE_POSE);

        start = y;
        y = sectionStart(y, tr("atrium.section.point_actions"));
        int half = (panelWidth() - 4) / 2;
        int x = panelLeft(), w = panelWidth();
        rows.add(new Row(y, ROW_H, tr("panel.teleport_here"), null, canNavigate() ? "teleport" : "noop", false, x, half));
        rows.add(new Row(y, ROW_H, tr("panel.remove_spawn"), null, "removeSpawn", false, x + half + 4, w - half - 4));
        y += ROW_H + 4;
        boolean pickable = canPick(false);
        rows.add(new Row(y, ROW_H, tr("panel.capture_here"), null, pickable ? "captureHere" : "noop", false, x, half));
        rows.add(new Row(y, ROW_H, tr("workbench.pick_short"), null, pickable ? "pick" : "noop", false, x + half + 4, w - half - 4));
        y = sectionEnd(start, y + ROW_H, MODULE_ACTIONS);

        start = y;
        y = sectionStart(y, tr("atrium.section.room"));
        caption(y, tr("rooms.capacity", room.maxPlayers(), room.spawnPoints().size()), MUTED, x, w);
        y += LINE + 6;
        y = buildRoomActions(roomIndex, y);
        y = sectionEnd(start, y, MODULE_ROOM);
        expandedPointBottom = y;
        return y;
    }

    private int buildPoseInspector(MapEditPickTarget poseTarget, Text title, int y, boolean roomSpawn) {
        int start = y;
        y = sectionStart(y, tr("atrium.section.pose"));
        y = buildNumericRows(poseTarget, y, false);
        y = sectionEnd(start, y, MODULE_POSE);

        start = y;
        y = sectionStart(y, tr("atrium.section.point_actions"));
        rows.add(row(y, tr("panel.teleport_here"), null, canNavigate() ? "teleport" : "noop", false));
        y += ROW_H + 4;
        boolean pickable = canPick(poseTarget.scope() == MapEditPickTarget.Scope.LOBBY);
        rows.add(row(y, tr("panel.capture_here"), null, pickable ? "captureHere" : "noop", false));
        y += ROW_H + 4;
        rows.add(row(y, tr("workbench.pick_short"), null, pickable ? "pick" : "noop", false));
        return sectionEnd(start, y + ROW_H, MODULE_ACTIONS);
    }

    private int buildAreaInspector(MapEditPickTarget.Area area, int y) {
        int start = y;
        y = sectionStart(y, tr("atrium.section.bounds"));
        y = buildNumericRows(area, y, true);
        caption(y, tr("workbench.area_hint"), MUTED, panelLeft(), panelWidth());
        y = sectionEnd(start, y + LINE, MODULE_POSE);

        start = y;
        y = sectionStart(y, tr("atrium.section.area_actions"));
        rows.add(row(y, tr("pick_area"), null, canPick(area.scope() == MapEditPickTarget.Scope.LOBBY) ? "pick" : "noop", false));
        return sectionEnd(start, y + ROW_H, MODULE_ACTIONS);
    }

    /**
     * The numeric rows of a pose or area editor. Every vertical position derives from the shared form
     * layout — label band plus input height plus real gaps — so the cursor this returns is provably
     * below the last input's bottom edge and a hint or caption placed there can never overlap the
     * second row of inputs. / 姿态或区域编辑器的数值行。所有纵向位置由共享表单几何推导——标签行带
     * 加输入框高加真实间距——因此返回的游标可证明位于末行输入框底边之下，放在那里的提示或说明
     * 绝不会与第二行输入框交叠。
     */
    private int buildNumericRows(MapEditPickTarget numericTarget, int y, boolean area) {
        int x = panelLeft(), w = panelWidth();
        double[] value = values(numericTarget);
        String[] labels = area ? new String[]{"min X", "min Y", "min Z", "max X", "max Y", "max Z"}
                : new String[]{"X", "Y", "Z", "Yaw", "Pitch"};
        int columnWidth = MapEditDrawerLayout.coordinateWidth(w);
        MapEditFormLayout form = MapEditFormLayout.STANDARD;
        for (int i = 0; i < labels.length; i++) {
            int group = i / 3, column = i % 3;
            boolean angle = !area && i >= 3;
            int cellWidth = angle ? (w - 4) / 2 : columnWidth;
            int cellX = angle ? x + (i - 3) * (cellWidth + 4) : MapEditDrawerLayout.coordinateX(x, columnWidth, column);
            int top = form.rowTop(y, group);
            caption(top, Text.literal(labels[i]), DIM, cellX, cellWidth);
            numbers.add(input(cellX, form.inputTop(y, group), cellWidth, value == null ? "" : decimal(value[i]), Text.literal(labels[i])));
        }
        return form.rowsBottom(y, (labels.length + 2) / 3);
    }

    private Row row(int y, Text text, @Nullable Text inline, String action, boolean selected) {
        return new Row(y, ROW_H, text, inline, action, selected, panelLeft(), panelWidth());
    }

    private void caption(int y, Text text, int color, int x, int w) {
        captions.add(new Caption(y, text, color, x, w));
    }

    private Input input(int x, int y, int w, String value, Text label) {
        Input input = new Input(x, y, w, label);
        input.setMaxLength(96);
        input.setText(value);
        input.appliedValue = value;
        input.setChangedListener(ignored -> formEdited = true);
        controls.add(new Control(addDrawableChild(input), x, y, w));
        return input;
    }

    private double @Nullable [] values(MapEditPickTarget selected) {
        NbtCompound config = MapEditClientState.working();
        if (selected instanceof MapEditPickTarget.Area area) {
            Box b = area.scope() == MapEditPickTarget.Scope.LOBBY
                    ? MapEditClientState.lobby() == null ? null : MapEditConfig.readLobbyReadyArea(MapEditClientState.lobby())
                    : config == null ? null : MapEditConfig.readBox(config, area.variablesKey());
            return b == null ? null : new double[]{b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ};
        }
        if (selected instanceof MapEditPickTarget.Pos pos && config != null) {
            var p = MapEditConfig.readOrientedPos(config, pos.variablesKey());
            return p == null ? null : new double[]{p.x(), p.y(), p.z(), p.yaw(), p.pitch()};
        }
        if (selected instanceof MapEditPickTarget.RoomSpawn spawn && config != null) {
            var r = MapEditConfig.room(config, spawn.roomIndex());
            if (r != null && spawn.spawnIndex() >= 0 && spawn.spawnIndex() < r.spawnPoints().size()) {
                var p = r.spawnPoints().get(spawn.spawnIndex());
                return new double[]{p.x(), p.y(), p.z(), p.yaw(), p.pitch()};
            }
        }
        return null;
    }

    private boolean flushForm() {
        if (!formEdited) return true;
        try {
            int max = capacity == null ? 0 : Integer.parseInt(capacity.getText().trim());
            if (capacity != null && max < 0) throw new NumberFormatException();
            NbtCompound config = MapEditClientState.working();
            boolean area = target instanceof MapEditPickTarget.Area;
            int expected = target == null ? 0 : area ? 6 : 5;
            if (target != null && numbers.size() == expected && expected > 0) {
                double[] value = new double[numbers.size()];
                for (int i = 0; i < value.length; i++) {
                    value[i] = Double.parseDouble(numbers.get(i).getText().trim());
                    if (!Double.isFinite(value[i]) || Math.abs(value[i]) > 30_000_000) throw new NumberFormatException();
                }
                if (target instanceof MapEditPickTarget.Area areaTarget) {
                    Box box = new Box(value[0], value[1], value[2], value[3], value[4], value[5]);
                    if (!MapEditValidation.hasVolume(box) || areaTarget.scope() == MapEditPickTarget.Scope.LOBBY
                            && !MapEditValidation.isValidLobbyReadyArea(box)) throw new NumberFormatException();
                    if (areaTarget.scope() == MapEditPickTarget.Scope.LOBBY && MapEditClientState.lobby() != null) {
                        MapEditConfig.writeLobbyReadyArea(MapEditClientState.lobby(), box);
                        MapEditClientState.markLobbyDirty();
                    } else if (config != null) {
                        MapEditConfig.writeBox(config, areaTarget.variablesKey(), box);
                        MapEditClientState.markDirty();
                    }
                } else if (config != null) {
                    if (Math.abs(value[4]) > 90) throw new NumberFormatException();
                    if (target instanceof MapEditPickTarget.Pos pos) {
                        MapEditConfig.writeOrientedPos(config, pos.variablesKey(),
                                new MapEditConfig.OrientedPos(value[0], value[1], value[2], (float) value[3], (float) value[4]));
                        MapEditClientState.markDirty();
                    } else if (target instanceof MapEditPickTarget.RoomSpawn spawn) {
                        var old = MapEditConfig.room(config, spawn.roomIndex());
                        if (old == null || spawn.spawnIndex() >= old.spawnPoints().size()) throw new NumberFormatException();
                        List<MapEditSpawnPoint> points = new ArrayList<>(old.spawnPoints());
                        points.set(spawn.spawnIndex(), new MapEditSpawnPoint(value[0], value[1], value[2], (float) value[3], (float) value[4]));
                        replaceRoom(spawn.roomIndex(), new MapEditConfig.Room(points, old.maxPlayers(), old.name()));
                    }
                }
            }
            int roomIndex = selection instanceof Selection.RoomSel selected ? selected.room()
                    : selection instanceof Selection.SpawnSel selected ? selected.room() : -1;
            if (roomName != null && capacity != null && config != null && roomIndex >= 0) {
                var old = MapEditConfig.room(config, roomIndex);
                if (old != null && (old.maxPlayers() != max || !Objects.equals(old.name() == null ? "" : old.name(), roomName.getText().trim())))
                    replaceRoom(roomIndex, new MapEditConfig.Room(old.spawnPoints(), max, roomName.getText().trim()));
            }
            formEdited = false;
            for (Control control : controls) control.input().appliedValue = control.input().getText();
            formStash.remove(formIdentity());
            inputError = null;
            problems = config == null ? List.of() : MapEditValidation.validate(config);
            return true;
        } catch (NumberFormatException error) {
            inputError = tr("workbench.invalid_number").getString();
            return false;
        }
    }

    private void replaceRoom(int index, MapEditConfig.Room replacement) {
        NbtCompound config = MapEditClientState.working();
        if (config == null) return;
        List<MapEditConfig.Room> rooms = new ArrayList<>(MapEditConfig.rooms(config));
        if (index < 0 || index >= rooms.size()) return;
        rooms.set(index, replacement);
        MapEditConfig.writeRooms(config, rooms);
        MapEditClientState.markDirty();
    }

    private boolean unsaved() { return formEdited || MapEditClientState.dirty() || MapEditClientState.lobbyDirty(); }

    private boolean canPick(boolean lobbyScope) {
        return client != null && client.world != null && !MapEditClientState.busy() && (lobbyScope
                ? MapEditClientState.lobby() != null && client.world.getRegistryKey() == net.minecraft.world.World.OVERWORLD
                : MapEditClientState.inSessionWorld(client.world.getRegistryKey()));
    }

    private boolean canNavigate() {
        return client != null && client.world != null && MapEditClientState.hasSession() && !MapEditClientState.busy()
                && MapEditClientState.inSessionWorld(client.world.getRegistryKey());
    }

    // ------------------------------------------------------------- overlays (library / stats / maintenance / manage)

    private void buildOverlay() {
        searchField = null;
        // The height is recomputed per overlay every rebuild: switching panels must never inherit the previous
        // one's scroll bounds. / 高度每次重建按当前覆盖层重算：切换面板绝不继承上一个的滚动范围。
        overlayContentHeight = 0;
        if (overlay == null) return;
        switch (overlay) {
            case "library" -> buildLibraryOverlay();
            case "stats" -> buildStatsOverlay();
            case "maintenance" -> buildMaintenanceOverlay();
            case "manage" -> buildManageOverlay();
            case "more" -> buildMoreOverlay();
            case "voting" -> buildVotingOverlay();
            case "point" -> { overlayRow(0, tr("panel.remove_spawn"), "removeSelectedPoint"); overlayContentHeight = ROW_H + 4; }
            default -> { }
        }
    }

    private int overlayX() { return geometry().overlayLeft() + 8; }
    private int overlayW() { return geometry().overlayWidth() - 16; }
    /** Content top below the overlay header (the title row and, for the library, the search box). / 覆盖层内容顶边。 */
    private int overlayContentTop() { return geometry().overlayTop(toolbarRowCount) + 20 + ("library".equals(overlay) ? 20 : 0); }
    private int overlayViewBottom() { return geometry().overlayBottom(toolbarRowCount) - 6; }

    private void overlayRow(int y, Text text, String action) {
        overlayRows.add(new Row(y, ROW_H, text, null, action, false, overlayX(), overlayW()));
    }

    private void overlayCaption(int y, Text text, int color) {
        overlayCaptions.add(new Caption(y, text, color, overlayX(), overlayW()));
    }

    private void buildLibraryOverlay() {
        MapEditDrawerLayout layout = geometry();
        int x = overlayX();
        searchField = new Input(x, layout.overlayTop(toolbarRowCount) + 22, overlayW(), 16, tr("library.search"));
        searchField.inputZone = "overlay";
        searchField.formErrorRing = false;
        searchField.setMaxLength(64);
        searchField.setText(searchQuery);
        searchField.setPlaceholder(Text.translatable(KEY + "library.search_hint").styled(style -> style.withColor(DIM)));
        searchField.setChangedListener(value -> {
            if (Objects.equals(searchQuery, value)) return;
            searchQuery = value;
            libraryScroll = 0;
            rebuildPreservingInputs();
        });
        addDrawableChild(searchField);
        List<MapEditMapListS2CPacket.Entry> entries = MapEditClientState.maps();
        String query = searchQuery.trim().toLowerCase(Locale.ROOT);
        List<MapEditMapListS2CPacket.Entry> filtered = new ArrayList<>();
        for (var entry : entries) {
            if (!query.isEmpty() && !entry.displayName().toLowerCase(Locale.ROOT).contains(query)
                    && !entry.mapId().toString().contains(query)) continue;
            filtered.add(entry);
        }
        List<MapEditMapListS2CPacket.Entry> recent = new ArrayList<>();
        for (Identifier id : MapEditClientState.recentlyOpened()) {
            for (var entry : filtered) if (entry.mapId().equals(id) && !recent.contains(entry)) recent.add(entry);
        }
        List<MapEditMapListS2CPacket.Entry> collaborating = new ArrayList<>();
        List<MapEditMapListS2CPacket.Entry> all = new ArrayList<>();
        java.util.Comparator<MapEditMapListS2CPacket.Entry> byName = (a, b) -> {
            int byDisplay = a.displayName().compareToIgnoreCase(b.displayName());
            return byDisplay != 0 ? byDisplay : a.mapId().toString().compareTo(b.mapId().toString());
        };
        for (var entry : filtered) {
            if (!entry.editors().isEmpty()) collaborating.add(entry);
            all.add(entry);
        }
        collaborating.sort(byName);
        all.sort(byName);
        int y = 0;
        // Every map stays in the master list; the state markers ride on the row, so a published map with draft
        // differences shows both facts instead of being filed under exactly one group. / 每张图都留在总表；
        // 状态标记随行显示，已发布且草稿有差异的地图同时呈现两个事实，而不是被归入互斥的一组。
        y = libraryGroup(y, 0, recent);
        y = libraryGroup(y, 1, collaborating);
        y = libraryGroup(y, 2, all);
        // The server sends at most one packet's worth of maps; say how many it left out instead of showing a
        // list that silently ends. / 服务端至多发送一个包装得下的地图；如实说明省略了多少，而不是让列表无声地结束。
        if (MapEditClientState.mapsOmitted() > 0) {
            overlayCaption(y + 2, tr("library.more", MapEditClientState.mapsOmitted()), MUTED);
            y += LINE + 4;
        }
        libraryHeight = y;
        if (entries.isEmpty()) overlayCaption(4, tr("library.empty"), MUTED);
        else if (filtered.isEmpty()) overlayCaption(4, tr("library.no_match"), MUTED);
    }

    private int libraryGroup(int y, int group, List<MapEditMapListS2CPacket.Entry> entries) {
        if (entries.isEmpty()) return y;
        boolean open = GROUP_OPEN[group];
        // Group headers fold with the same rotating chevron treatment as rooms, drawn per action
        // prefix in the renderer. / 分组头与房间同一套旋转箭头处理，渲染器按 action 前缀绘制。
        overlayRows.add(new Row(y, ROW_H, tr(GROUP_KEYS[group]),
                null, "libraryGroup:" + group, false, overlayX(), overlayW())
                .withIcon(null, tr(open ? "atrium.room_collapse" : "atrium.room_expand")));
        y += ROW_H;
        if (!open) return y;
        for (var entry : entries) {
            StringBuilder marks = new StringBuilder();
            if (entry.info().getBoolean("voteClosed")) marks.append('[').append(tr("control.closed_short").getString()).append(']');
            if (entry.info().getList("importMissing", NbtElement.STRING_TYPE).size() > 0) marks.append('[').append(tr("control.needs_setup").getString()).append(']');
            if (MapEditClientState.entryHasDraftChanges(entry.info())) {
                marks.append('[').append(tr("library.mark.draft").getString()).append(']');
            }
            if (entry.info().getBoolean("recovery")) {
                marks.append('[').append(tr("library.mark.recovery").getString()).append(']');
            }
            String name = (entry.editors().isEmpty() ? "" : "● ") + entry.displayName()
                    + (marks.isEmpty() ? "" : " " + marks);
            boolean selectedEntry = entry.mapId().equals(MapEditClientState.sessionMap());
            // One hit zone and one renderer own the centered name/id block. / 名称和ID由同一绘制器居中，整个条目一个命中区。
            libraryRows.add(new Row(y, ROW_H + 10, Text.literal(name), null, "library:" + entry.mapId(), selectedEntry,
                    overlayX() + 8, overlayW() - 16));
            y += ROW_H + 14;
        }
        return y + 2;
    }

    private void buildStatsOverlay() {
        int y = 4;
        statsRowIcons.clear();
        statsCubeRows.clear();
        NbtCompound stats = MapEditClientState.workspaceStats();
        String error = MapEditClientState.workspaceStatsError();
        if (!MapEditClientState.hasSession()) {
            overlayCaption(y, tr("stats.no_session"), DIM);
            y += LINE;
        } else {
            // The error is its own visible line; the last completed snapshot stays below it so a failed
            // rescan never blanks the user's numbers. / 错误独立成行；最近完成的快照保留在下方，
            // 重扫失败绝不清空用户已有的数字。
            if (error != null) {
                overlayCaption(y, tr("stats.error", error), ERROR);
                y += LINE;
            } else if (stats == null) {
                overlayCaption(y, tr(MapEditClientState.workspaceStatsLoading() ? "stats.loading" : "stats.pending"), MUTED);
                y += LINE;
            }
            if (stats != null) {
                overlayCaption(y, tr("stats.total", stats.getLong("total")), TEXT);
                y += LINE;
                overlayCaption(y, tr("stats.detail", stats.getLong("nonAir"), stats.getLong("blockEntities"),
                        stats.getLong("chunks"), stats.getInt("types")), MUTED);
                y += LINE;
                String scope = stats.getString("scope");
                Text scopeText = scope.isEmpty() ? Text.empty() : tr("stats.scope." + scope);
                if (!scope.isEmpty() && scopeText.getString().equals("stats.scope." + scope)) scopeText = Text.literal(scope);
                overlayCaption(y, scopeText, DIM);
                y += LINE;
                // A snapshot the workspace outgrew is marked honestly instead of being wiped or silently
                // re-scanned. / 工作区已变化的快照明确标注为旧结果，而非抹掉或静默重扫。
                if (MapEditClientState.workspaceStatsStale()) {
                    overlayCaption(y, tr("stats.stale"), WARN);
                    y += LINE;
                }
            }
            if (MapEditClientState.workspaceSavedAt() > 0) {
                overlayCaption(y, tr("stats.saved", SAVED_AT_FORMAT.format(new Date(MapEditClientState.workspaceSavedAt())),
                        MapEditClientState.workspaceSavedBy()), DIM);
                y += LINE;
            }
            if (stats != null && stats.contains("counts", NbtElement.LIST_TYPE)) {
                y += 3;
                NbtList counts = stats.getList("counts", NbtElement.COMPOUND_TYPE);
                overlayRows.add(new Row(y, ROW_H, tr("stats.types", counts.size()), null, "statsTypes", false,
                        overlayX(), overlayW()).withIcon(null, tr(statsTypesOpen ? "atrium.room_collapse" : "atrium.room_expand")));
                y += ROW_H;
                if (statsTypesOpen) {
                    int rowsShown = Math.min(counts.size(), MAX_TYPE_ROWS);
                    for (int i = 0; i < rowsShown; i++) {
                        NbtCompound type = counts.getCompound(i);
                        String id = type.getString("id");
                        Text name = blockName(id);
                        // Icon, name and count share one hover row; the count rides right-aligned as the
                        // inline value, the tooltip carries name and full registry id. /
                        // 图标、名称与数量共用同一 hover 行；数量右对齐，tooltip 带名称与完整注册 id。
                        Row row = new Row(y, 18, name, Text.literal(Long.toString(type.getLong("count"))),
                                "statsType:" + i, false, overlayX() + 8, overlayW() - 8,
                                null, name.copy().append(Text.literal("\n" + id)));
                        net.minecraft.item.ItemStack stack = statsIconFor(id);
                        if (stack.isEmpty()) statsCubeRows.add(row);
                        else statsRowIcons.put(row, stack);
                        overlayRows.add(row);
                        y += 18;
                    }
                    if (counts.size() > MAX_TYPE_ROWS) {
                        overlayCaption(y, tr("stats.more_types", counts.size() - MAX_TYPE_ROWS), DIM);
                        y += LINE;
                    }
                }
            }
        }
        y += 4;
        // The rescan stays visible but honestly disabled while a scan is in flight. / 扫描在途时重扫保留但诚实禁用。
        overlayRow(y, tr("stats.rescan"), MapEditClientState.workspaceStatsLoading() ? "noop" : "rescan");
        overlayContentHeight = y + ROW_H + 4;
    }

    /** The authoritative item form of a scanned block id: its own item when one exists, buckets for the
     * two fluids, empty for everything without an item form — the caller paints the generic cube mark
     * for those. / 扫描方块 id 的权威物品形态：有对应物品用自身物品，流体用水桶/岩浆桶，
     * 其余无物品形态的返回空——调用方为它们绘制通用立方体标记。 */
    private static net.minecraft.item.ItemStack statsIconFor(String id) {
        try {
            Identifier identifier = Identifier.of(id);
            var block = net.minecraft.registry.Registries.BLOCK.getOrEmpty(identifier);
            if (block.isPresent()) {
                var item = block.get().asItem();
                if (item != net.minecraft.item.Items.AIR) return new net.minecraft.item.ItemStack(item);
                if (block.get() == net.minecraft.block.Blocks.WATER) return new net.minecraft.item.ItemStack(net.minecraft.item.Items.WATER_BUCKET);
                if (block.get() == net.minecraft.block.Blocks.LAVA) return new net.minecraft.item.ItemStack(net.minecraft.item.Items.LAVA_BUCKET);
            }
        } catch (RuntimeException invalid) {
            // A malformed or unknown id falls through to the cube mark. / 非法或未知 id 回退到立方体标记。
        }
        return net.minecraft.item.ItemStack.EMPTY;
    }

    /** The localized block name for a registry id, falling back to the shortened id for unknown entries. / 方块本地化名称。 */
    private static Text blockName(String id) {
        try {
            var block = net.minecraft.registry.Registries.BLOCK.getOrEmpty(Identifier.of(id));
            if (block.isPresent()) return block.get().getName();
        } catch (RuntimeException invalid) {
            // A malformed or unknown id falls through to the shortened raw form. / 非法或未知 id 回退到原始形式。
        }
        return Text.literal(id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id);
    }

    private int overlayParagraph(int y, Text text, int color) {
        String remaining = text.getString();
        while (!remaining.isEmpty()) {
            String line = textRenderer.trimToWidth(remaining, overlayW());
            if (line.isEmpty()) break;
            overlayCaption(y, Text.literal(line), color);
            remaining = remaining.substring(line.length()).stripLeading();
            y += LINE;
        }
        return y;
    }

    private void buildMaintenanceOverlay() {
        int y = 4;
        y = overlayParagraph(y, tr("import.title"), TEXT) + 4;
        for (String key : new String[]{"import.path", "import.folder", "import.ready", "import.setup"})
            y = overlayParagraph(y, tr(key), MUTED) + 2;
        boolean busy = MapEditClientState.maintenanceBusy();
        if (!busy) {
            overlayRow(y, tr("maintenance.scan"), "maintenanceScan"); y += ROW_H;
            overlayRow(y, tr("maintenance.refresh_sources"), "maintenanceRefreshSources"); y += ROW_H + 5;
        } else { overlayCaption(y, tr("maintenance.queued_hint"), ACCENT); y += LINE + 5; }
        var sources = MapEditClientState.maintenanceSources();
        if (MapEditClientState.maintenanceCatalogError() != null)
            y = overlayParagraph(y, Text.literal(MapEditClientState.maintenanceCatalogError()), ERROR) + 3;
        if (MapEditClientState.maintenanceCatalogKnown()) {
            long bytes = sources.stream().mapToLong(entry -> entry.info().getLong("sourceBytes")).sum();
            y = overlayParagraph(y, tr("maintenance.directory_total", sources.size(), maintenanceBytes(bytes)), TEXT) + 3;
        }
        y = overlayParagraph(y, tr("maintenance.template_only"), MUTED) + 4;
        var selected = MapEditClientState.retirementSelection();
        var candidates = sources.stream().filter(entry -> MapEditClientState.sourceSelectable(entry.mapId())).toList();
        var completed = sources.stream().filter(entry -> MapEditClientState.sourceRetired(entry.mapId())).toList();
        var legacy = sources.stream().filter(entry -> MapEditClientState.sourceUnmapped(entry.mapId())).toList();
        overlayCaption(y, tr("maintenance.pending_count", candidates.size()), TEXT); y += LINE;
        overlayCaption(y, tr("maintenance.selected", selected.size(), MapEditClientState.MaintenanceBatch.MAX_TARGETS), DIM); y += LINE + 2;
        if (!busy && !candidates.isEmpty()) {
            overlayRow(y, tr("maintenance.select_all"), "maintenanceSelectAll"); y += ROW_H;
            overlayRow(y, tr("maintenance.clear_selection"), "maintenanceClearSelection"); y += ROW_H + 3;
        }
        for (var entry : candidates) y = maintenanceSourceRow(y, entry, true);
        if (candidates.isEmpty()) { y = overlayParagraph(y,
                tr(MapEditClientState.maintenanceCatalogKnown() ? "maintenance.no_pending" : "maintenance.catalog_waiting"), MUTED) + 4; }
        if (!completed.isEmpty()) {
            overlayRows.add(new Row(y, ROW_H, tr("maintenance.completed_count", completed.size()), null,
                    "maintenanceCompleted", maintenanceCompletedExpanded, overlayX(), overlayW())); y += ROW_H + 2;
            if (maintenanceCompletedExpanded) {
                y = overlayParagraph(y, tr("maintenance.completed_hint"), MUTED) + 2;
                for (var entry : completed) y = maintenanceSourceRow(y, entry, false);
            }
        }
        if (!legacy.isEmpty()) {
            overlayRows.add(new Row(y, ROW_H, tr("maintenance.legacy_count", legacy.size()), null,
                    "maintenanceLegacy", maintenanceLegacyExpanded, overlayX(), overlayW())); y += ROW_H + 2;
            if (maintenanceLegacyExpanded) {
                y = overlayParagraph(y, tr("maintenance.legacy_hint"), MUTED) + 2;
                for (var entry : legacy) y = maintenanceSourceRow(y, entry, false);
            }
        }
        var batch = MapEditClientState.retirementBatch();
        if (!batch.targets().isEmpty()) {
            overlayCaption(y, tr("maintenance.progress", batch.completed(), batch.targets().size(), batch.failedTargets().size()), TEXT);
            y += LINE + 4;
        }
        Identifier target = MapEditClientState.maintenanceMap();
        overlayCaption(y, tr("maintenance.target", target.toString()), DIM); y += LINE + 2;
        NbtCompound info = MapEditClientState.maintenanceInfo();
        if (info != null) {
            String state = info.getString("state");
            if (!state.isEmpty()) { overlayCaption(y, tr("maintenance.state", state), TEXT); y += LINE; }
            if (info.getBoolean("alreadyCleaned")) y = overlayParagraph(y, tr("maintenance.already_done"), ACCENT);
            else if ("retire".equals(info.getString("operation")) && "done".equals(state)) {
                overlayCaption(y, tr("maintenance.reclaimed", info.getInt("files"), info.getLong("bytes")), TEXT); y += LINE;
            } else if (info.contains("bytes", NbtElement.LONG_TYPE)) {
                overlayCaption(y, tr("maintenance.bytes", info.getLong("bytes")), TEXT); y += LINE;
            }
            if (info.contains("scan", NbtElement.COMPOUND_TYPE)) {
                NbtCompound scan = info.getCompound("scan");
                y = overlayParagraph(y, tr("maintenance.scan_counts", scan.getInt("scanned"), scan.getInt("imported"),
                        scan.getInt("failed"), scan.getInt("queued")), MUTED);
            }
            // Whether the source files are still what the template was captured from. / 源文件是否仍是模板取材时的样子。
            String sourceCheck = info.getString("sourceCheck");
            if (sourceCheck.equals("changed")) y = overlayParagraph(y, tr("maintenance.source_changed", info.getInt("sourceFiles")), ERROR);
            else if (sourceCheck.equals("unverifiable")) y = overlayParagraph(y, tr("maintenance.source_unverifiable", info.getInt("sourceFiles")), ERROR);
            NbtList reasons = info.getList("reasons", NbtElement.STRING_TYPE);
            for (int i = 0; i < reasons.size(); i++) {
                String reason = reasons.getString(i);
                // The two source findings are already stated above with their file count. / 这两条已在上方带文件数说明。
                if (reason.startsWith("already_retired:") || reason.startsWith("source_changed:") || reason.startsWith("source_unverifiable:")) continue;
                y = overlayParagraph(y, maintenanceReason(reason), MUTED);
            }
        }
        y += 4;
        if (!busy) {
            if (MapEditClientState.maintenanceSource(target) != null) {
                overlayRow(y, tr("maintenance.inspect"), "maintenanceInspect"); y += ROW_H;
            }
            // The plain confirmation cannot delete a changed or uncheckable source; this row asks for the other one.
            // 纯确认语删不掉有改动或无法核对的源世界；这一行索要另一种确认语。
            if (info != null && info.contains("sourceConfirmation", NbtElement.STRING_TYPE) && MapEditClientState.sourceSelectable(target)) {
                overlayRow(y, tr(info.getString("sourceCheck").equals("changed") ? "maintenance.retire_changed" : "maintenance.retire_unverified",
                        info.getInt("sourceFiles")), "maintenanceRetireAcknowledged");
                y += ROW_H;
            }
            if (!selected.isEmpty() || MapEditClientState.sourceSelectable(target)) {
                overlayRow(y, selected.isEmpty() ? tr("maintenance.retire") : tr("maintenance.retire_selected", selected.size()), "maintenanceRetire");
                y += ROW_H;
            } else if (MapEditClientState.sourceRetired(target)) y = overlayParagraph(y, tr("maintenance.already_done"), MUTED);
            var retries = batch.failedTargets().stream().filter(MapEditClientState::sourceSelectable).toList();
            if (!retries.isEmpty()) { overlayRow(y, tr("maintenance.retry_failed", retries.size()), "maintenanceRetry"); y += ROW_H; }
        }
        overlayContentHeight = y + 4;
    }

    private int maintenanceSourceRow(int y, MapEditMapListS2CPacket.Entry entry, boolean selectable) {
        Identifier id = entry.mapId();
        boolean chosen = MapEditClientState.retirementSelection().contains(id);
        if (selectable) overlayRows.add(new Row(y, ROW_H, Text.literal(chosen ? "●" : "○"), null,
                MapEditClientState.maintenanceBusy() ? "noop" : "maintenanceSelect:" + id, chosen, overlayX(), 24));
        int inset = selectable ? 26 : 0;
        overlayRows.add(new Row(y, ROW_H, Text.literal(entry.displayName()), null, "maintenanceTarget:" + id,
                id.equals(MapEditClientState.maintenanceMap()), overlayX() + inset, overlayW() - inset));
        y += ROW_H;
        if (entry.info().contains("sourceBytes", NbtElement.LONG_TYPE)) {
            y = overlayParagraph(y, tr("maintenance.source_size", id.toString(), maintenanceBytes(entry.info().getLong("sourceBytes"))), MUTED);
        }
        NbtCompound result = MapEditClientState.retirementBatch().result(id);
        if (result != null) {
            String state = result.getString("state");
            if (result.getBoolean("alreadyCleaned")) return overlayParagraph(y, tr("maintenance.already_done"), MUTED);
            if ("done".equals(state)) return overlayParagraph(y,
                    tr("maintenance.reclaimed", result.getInt("files"), result.getLong("bytes")), ACCENT);
            y = overlayParagraph(y, tr("maintenance.status." + state), MUTED);
            if ("blocked".equals(state)) {
                NbtList reasons = result.getList("reasons", NbtElement.STRING_TYPE);
                for (int i = 0; i < Math.min(result.getInt("blockingCount"), reasons.size()); i++)
                    y = overlayParagraph(y, maintenanceReason(reasons.getString(i)), MUTED);
            } else if ("failed".equals(state)) y = overlayParagraph(y, Text.literal(result.getString("message")), ERROR);
        }
        String problem = entry.info().getString("sourceProblem");
        if (!problem.isEmpty()) y = overlayParagraph(y, maintenanceReason(problem), MUTED);
        return y + 2;
    }

    private static String maintenanceBytes(long bytes) {
        if (bytes >= 1L << 30) return String.format(Locale.ROOT, "%.2f GiB", bytes / (double) (1L << 30));
        if (bytes >= 1L << 20) return String.format(Locale.ROOT, "%.2f MiB", bytes / (double) (1L << 20));
        if (bytes >= 1024) return String.format(Locale.ROOT, "%.1f KiB", bytes / 1024.0);
        return bytes + " B";
    }

    private Text maintenanceReason(String reason) {
        String code = reason.contains(":") ? reason.substring(0, reason.indexOf(':')) : reason;
        return switch (code) {
            case "vanilla_dimension", "players_in_source", "template_capture_in_flight", "publish_in_flight",
                    "import_in_pipeline", "snapshot_in_flight", "template_missing", "retirement_in_flight",
                    "source_changed", "source_unverifiable", "source_verified" -> tr("maintenance.reason." + code);
            default -> Text.literal(reason);
        };
    }
    private void buildVotingOverlay() {
        int y = 0;
        overlayCaption(y, tr("control.next_vote"), DIM); y += LINE + 8;
        if (MapEditClientState.voteControlError() != null) {
        for (String reason : MapEditClientState.voteControlError().split("; ")) {
            overlayCaption(y, Text.literal(reason), ERROR); y += LINE;
        }
            y += 5;
        }
        if (MapEditClientState.voteControlPending()) { overlayCaption(y, tr("control.pending"), ACCENT); y += LINE + 5; }
        for (var entry : MapEditClientState.maps()) {
            boolean closed = entry.info().getBoolean("voteClosed");
            boolean known = entry.info().contains("voteClosed", NbtElement.BYTE_TYPE);
            overlayRow(y, tr(closed ? "control.enable_map" : "control.disable_map", entry.displayName()),
                    known && !MapEditClientState.voteControlPending() ? "voteToggle:" + entry.mapId() : "noop");
            y += ROW_H + 2;
            overlayCaption(y, tr(closed ? "control.closed" : "control.open"), closed ? DIM : GREEN);
            y += LINE + 8;
        }
        overlayContentHeight = y;
    }

    private void buildMoreOverlay() {
        // The compact menu of the capsule: map-level panels first, then the viewing tools, then the
        // advanced environment group with its explanation, the lobby entry and exit last. Preview and
        // the environment simulation live here at every window size — nothing floats over the world's
        // bottom edge anymore. / 胶囊的紧凑菜单：地图级面板在前，然后是查看工具、带说明的高级环境组、
        // 大厅入口，退出在最后。点位预览与环境运行在任何窗口尺寸都在这里——世界底边不再有悬浮小片。
        overlayRow(0, tr("drawer.maps"), "moreAction:library");
        overlayRow(ROW_H + 6, tr("workbench.versions"), "moreAction:manage");
        overlayRow((ROW_H + 6) * 2, tr("control.title"), "moreAction:voting");
        overlayRow((ROW_H + 6) * 3, tr("workbench.map_files"), "moreAction:maintenance");
        int y = (ROW_H + 6) * 4 + 4;
        overlayCaption(y, tr("atrium.section.view"), DIM);
        y += LINE + 3;
        Text previewState = tr(MapEditClientState.previewEnabled() ? "atrium.state.on" : "atrium.state.off");
        overlayRow(y, tr("atrium.preview").copy().append(" · ").append(previewState), "moreAction:preview");
        y += ROW_H + 8;
        // The environment simulation is an advanced, low-frequency tool: it keeps its own group with a
        // one-line explanation of exactly what it unfreezes, and enabling it still asks for confirmation.
        // 环境运行是高级低频工具：独占一组并附一行说明——精确写出它恢复的内容；开启仍需确认。
        overlayCaption(y, tr("atrium.section.advanced"), DIM);
        y += LINE + 3;
        Text simState = tr(MapEditClientState.simulating() ? "atrium.state.on" : "atrium.state.off");
        overlayRow(y, tr("atrium.simulation").copy().append(" · ").append(simState),
                MapEditClientState.hasSession() ? "moreAction:simulation" : "noop");
        y += ROW_H + 3;
        y = overlayParagraph(y, tr("atrium.simulation_explain"), DIM) + 8;
        // The public ready area belongs to the shared lobby, never to the map being edited — so its
        // management entry lives here, and inside a session it leaves the session first. /
        // 公共准备区属于共享大厅而非正在编辑的地图——其管理入口在这里，会话内先离开会话。
        if (MapEditClientState.lobby() != null) {
            overlayRow(y, tr("field.readyArea"), "moreAction:publicLobby");
            y += ROW_H + 6;
        }
        overlayRow(y, tr("atrium.hide").copy().append(" · F7"), "moreAction:hide");
        y += ROW_H + 6;
        overlayRow(y, tr("footer.lobby"), "moreAction:lobby");
        overlayContentHeight = y + ROW_H + 4;
    }


    /** The draft-management overlay: the coexisting state facts first, the destructive actions after. / 草稿管理覆盖层。 */
    private void buildManageOverlay() {
        int y = 4;
        boolean known = MapEditClientState.workspaceKnown();
        if (!known) {
            overlayCaption(y, tr("state.unknown"), DIM);
            y += LINE;
        } else {
            overlayCaption(y, tr("state.published"), TEXT);
            y += LINE;
            overlayCaption(y, tr(MapEditClientState.workspaceHasDraftChanges() ? "state.draft_changes" : "state.draft_clean"),
                    MapEditClientState.workspaceHasDraftChanges() ? ACCENT : MUTED);
            y += LINE;
            int mine = MapEditClientState.workspaceMine();
            overlayCaption(y, mine > 0 || MapEditClientState.workspaceOthers() > 0
                    ? tr("state.unsaved_mine", mine, MapEditClientState.workspaceOthers()) : tr("state.no_unsaved"),
                    mine > 0 ? ACCENT : MUTED);
            y += LINE;
            overlayCaption(y, tr(MapEditClientState.workspaceRecovery() ? "state.recovery" : "state.no_recovery"),
                    MapEditClientState.workspaceRecovery() ? ACCENT : MUTED);
            y += LINE;
            if (MapEditClientState.workspaceResetting() || MapEditClientState.resetPending()) {
                overlayCaption(y, tr("reset.pending"), ACCENT);
                y += LINE;
            }
            // The discard statistics read as one transient line here, inside the panel that owns
            // discarding — they no longer float over the world's bottom edge. / 丢弃统计作为一行
            // 短暂信息留在丢弃操作所属的覆盖层内——不再悬浮于世界底边。
            if (MapEditClientState.lastDiscarded() > 0 || MapEditClientState.lastDiscardSkipped() > 0) {
                overlayCaption(y, tr("drawer.discard_result", MapEditClientState.lastDiscarded(),
                        MapEditClientState.lastDiscardSkipped()), MUTED);
                y += LINE;
            }
        }
        y += 4;
        boolean blocked = !MapEditClientState.hasSession() || MapEditClientState.busy()
                || MapEditClientState.resetPending() || MapEditClientState.workspaceResetting();
        if (!blocked) {
            if (MapEditClientState.workspaceMine() > 0 || unsaved()) {
                overlayRow(y, tr("manage.discard_mine"), "discardMine");
                y += ROW_H;
                // Only what the editor did by hand is on their undo list; say so where the choice is made, so
                // nobody expects a /fill to come back out. / 只有编辑者亲手做的事在其撤销列表上；在做选择的地方
                // 说清楚，免得有人以为 /fill 也会被撤回。
                y = overlayParagraph(y + 1, tr("manage.discard_scope"), MUTED) + 3;
            }
            if (MapEditClientState.workspaceRecovery()) {
                overlayRow(y, tr("recovery.restore"), "recoverRestore");
                y += ROW_H;
                overlayRow(y, tr("recovery.delete"), "recoverDelete");
                y += ROW_H;
            }
            boolean alone = MapEditClientState.editors().size() <= 1;
            boolean idle = !MapEditClientState.workspaceSaving() && !MapEditClientState.savePending()
                    && !MapEditClientState.publishing();
            if (alone && idle) {
                overlayRow(y, tr("manage.reset"), "resetPublished");
                y += ROW_H;
            } else if (!alone) {
                overlayCaption(y, tr("manage.reset_blocked_multi"), DIM);
                y += LINE;
            }
        }
        overlayContentHeight = y + 4;
    }

    // ------------------------------------------------------------- scrolling

    private int maxScroll() {
        return Math.max(0, contentHeight - (panelBottom() - panelTop()));
    }

    private double overlayScroll() {
        return switch (overlay == null ? "" : overlay) {
            case "library" -> libraryScroll;
            case "stats" -> statsScroll;
            case "maintenance" -> maintenanceScroll;
            case "more" -> moreScroll;
            default -> manageScroll;
        };
    }

    private void overlayScroll(double value) {
        switch (overlay == null ? "" : overlay) {
            case "library" -> libraryScroll = value;
            case "stats" -> statsScroll = value;
            case "maintenance" -> maintenanceScroll = value;
            case "more" -> moreScroll = value;
            default -> manageScroll = value;
        };
    }

    private int overlayContentHeight() {
        return "library".equals(overlay) ? libraryHeight : overlayContentHeight;
    }

    private int maxOverlayScroll() {
        return Math.max(0, overlayContentHeight() - (overlayViewBottom() - overlayContentTop()));
    }


    private void positionInputs() {
        int top = panelTop();
        int bottom = panelBottom();
        // Native inputs take integer positions: the integer part of the zone offset and of the scroll
        // lands here, and each input's renderer carries the remaining fraction through the same matrix
        // translation the content uses, so box, text and rows never separate. /
        // 原生输入框取整数坐标：区域偏移与滚动的整数部分落在这里，剩余小数由每个输入框的渲染器
        // 经同一份矩阵平移承载，框、文字与行内容绝不分离。
        double panelOff = zoneOffsetY("panel");
        int dy = (int) Math.floor(MapEditSlateMotion.contentOffset(panelOff, scroll));
        for (Control control : controls) {
            var widget = control.input();
            if (!inspectorVisible()) {
                // Inputs of a collapsed narrow sheet are invisible but keep every character — folding the
                // layer never resets the form. / 收起的窄窗底片内输入框不可见，但字符全部保留——收起绝不重置表单。
                widget.visible = false;
                continue;
            }
            int y = top + control.y() + dy;
            widget.setX(control.x());
            widget.setY(y);
            // Fully inside the viewport or not at all: a half-clipped input suggests typing into a void.
            // 完全在视口内才可见：半个输入框暗示着往虚空里打字。
            double visualY = top + control.y() + MapEditSlateMotion.contentOffset(panelOff, scroll);
            widget.visible = overlay == null && visualY >= top + panelOff && visualY + widget.getHeight() <= bottom + panelOff;
        }
        if (searchField != null) {
            int overlayInt = (int) Math.floor(zoneOffsetY("overlay"));
            searchField.setY(geometry().overlayTop(toolbarRowCount) + 22 + overlayInt);
        }
        if (retireInput != null) positionRetireInput();
    }

    // ------------------------------------------------------------- rendering

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // The world stays visible: no blur, no dim, only the floating chrome paints over it. / 世界保持可见。
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        // Screen-space world labels first: the projection supplies only the anchor, the chrome paints
        // over them. They stay outside the chrome batch because they belong to the world layer. /
        // 屏幕空间世界标签先绘制：投影只提供锚点，界面在其上覆盖。它们在界面批次之外，属于世界层。
        MapEditWorldRenderer.renderLabels(context);
        // The whole frame body — chrome, inputs, tooltip — runs inside one managed GUI batch: fills
        // coalesce natively and the batch flushes itself at scissor changes and at the frame boundary.
        // 整个帧主体——界面、输入框、tooltip——在一个受管 GUI 批次内运行：填充原生合并，
        // 批次在剪裁变化与帧边界自动 flush。
        DrawContext canvas = canvasZoom == 1 ? context : new MapEditDrawContext(context, canvasZoom);
        MapEditSurface.batch(canvas, () -> renderFrame(canvas, (int) Math.round(mouseX * canvasZoom),
                (int) Math.round(mouseY * canvasZoom), delta));
    }

    private void renderFrame(DrawContext context, int mouseX, int mouseY, float delta) {
        maybeScanStats();
        // Motion advances exactly once per frame, before anything reads it: drawing, hit tests and the
        // native input placement of this frame all share these values. / 动效每帧推进一次且先于一切读取。
        frameTick++;
        long frameNow = System.nanoTime();
        // Screen delta is a tick interpolation fraction, not elapsed frame time. / Screen参数是刻插值比例，不是帧耗时。
        frameDelta = lastFrameNanos == 0 ? 0 : Math.min(0.1, Math.max(0, frameNow - lastFrameNanos) / 1_000_000_000.0);
        lastFrameNanos = frameNow;
        slateMotion.advance(frameDelta);
        overlayCloseMotion.advance(frameDelta);
        dialogCloseMotion.advance(frameDelta);
        slateMotion.hovers().beginFrame();
        advanceScroll(frameDelta);
        tooltipLines = null;
        if (pendingAction != null) {
            renderChrome(context, mouseX, mouseY, delta, true);
            renderDialog(context, mouseX, mouseY);
            for (var child : children()) if (child instanceof net.minecraft.client.gui.Drawable drawable) {
                drawable.render(context, mouseX, mouseY, delta);
            }
            renderTooltip(context, mouseX, mouseY);
            // The exits finish only after a fully transparent frame drew — rebuilding mid-render
            // would blank the rest of the frame. / 退场只在完全透明的帧绘完后结束。
            finishOverlayClose();
            finishDialogClose();
            return;
        }
        renderChrome(context, mouseX, mouseY, delta, false);
        for (var child : children()) if (child instanceof net.minecraft.client.gui.Drawable drawable) {
            drawable.render(context, mouseX, mouseY, delta);
        }
        renderTooltip(context, mouseX, mouseY);
        finishOverlayClose();
        finishDialogClose();
    }

    /** Delayed, softly fading Slate-style hint with bounded wrapping and neutral surfaces. / 延迟并轻淡入的Slate式提示，限定换行宽度与中性表面。 */
    private void renderTooltip(DrawContext context, int mouseX, int mouseY) {
        slateMotion.hovers().endFrame();
        if (tooltipLines == null || tooltipLines.isEmpty()) {
            tooltipKey = null;
            return;
        }
        double progress = (System.nanoTime() - tooltipSince - 350_000_000L) / 90_000_000.0;
        if (progress <= 0) return;
        double alpha = MapEditSlateMotion.easeOutCubic(progress);
        int limit = Math.max(20, Math.min(220, width - 16));
        var lines = new ArrayList<net.minecraft.text.OrderedText>();
        for (Text text : tooltipLines) lines.addAll(textRenderer.wrapLines(text, limit));
        int textWidth = lines.stream().mapToInt(textRenderer::getWidth).max().orElse(0);
        int boxWidth = textWidth + 10;
        int boxHeight = Math.min(height - 8, lines.size() * (textRenderer.fontHeight + 2) + 8);
        int x = mouseX + 10;
        if (x + boxWidth > width - 4) x = mouseX - boxWidth - 8;
        x = Math.max(4, Math.min(x, width - boxWidth - 4));
        int y = Math.max(4, Math.min(mouseY - 6, height - boxHeight - 4));
        context.getMatrices().push();
        context.getMatrices().translate(0, 0, 400);
        rounded(context, x + 1, y + 2, boxWidth, boxHeight, 3, MapEditSlateMotion.scaledAlpha(0x66000000, alpha));
        rounded(context, x, y, boxWidth, boxHeight, 3, MapEditSlateMotion.scaledAlpha(SURFACE, alpha));
        MapEditSurface.stroke(context, x, y, boxWidth, boxHeight, 3, MapEditSlateMotion.scaledAlpha(EDGE_STRONG, alpha));
        context.enableScissor(x + 4, y + 3, x + boxWidth - 4, y + boxHeight - 3);
        int lineY = y + 4;
        for (var line : lines) {
            if (lineY + textRenderer.fontHeight > y + boxHeight - 3) break;
            drawStableText(context, line, x + 5, lineY, MapEditSlateMotion.scaledAlpha(TEXT, alpha), false);
            lineY += textRenderer.fontHeight + 2;
        }
        context.disableScissor();
        context.getMatrices().pop();
    }

    /** Registers tooltip content for the row hovered this frame; the clock restarts whenever the
     * hovered row identity changes. / 为本帧悬停行登记 tooltip 内容。 */
    private void offerTooltip(Object key, List<Text> lines) {
        if (!java.util.Objects.equals(tooltipKey, key)) {
            tooltipKey = key;
            tooltipSince = System.nanoTime();
        }
        tooltipLines = lines;
    }

    private void offerTooltip(Object key, Text line) {
        offerTooltip(key, java.util.List.of(line));
    }

    // ------------------------------------------------------------- scrolling (Slate 180 ms OUT_CUBIC, drag snaps)

    private final MapEditSlateMotion.Anim treeScrollChannel = MapEditSlateMotion.Anim.of(0, 180);
    private final MapEditSlateMotion.Anim panelScrollChannel = MapEditSlateMotion.Anim.of(0, 180);
    private final MapEditSlateMotion.Anim overlayScrollChannel = MapEditSlateMotion.Anim.of(0, 180);

    private MapEditSlateMotion.Anim scrollChannel(String zone) {
        return switch (zone) {
            case "tree" -> treeScrollChannel;
            case "panel" -> panelScrollChannel;
            default -> overlayScrollChannel;
        };
    }

    private void writeScroll(String zone, double value) {
        switch (zone) {
            case "tree" -> treeScroll = value;
            case "panel" -> scroll = value;
            default -> overlayScroll(value);
        }
    }

    private double readScroll(String zone) {
        return switch (zone) {
            case "tree" -> treeScroll;
            case "panel" -> scroll;
            default -> overlayScroll();
        };
    }

    /**
     * The one shared entry of every scroll movement — the audit's drag path included. The wheel eases
     * over 180 ms OUT_CUBIC; the scrollbar drag snaps instantly. / 所有滚动移动的唯一入口：滚轮 180ms
     * 缓动，拖条瞬时落位。
     */
    private void scrollTo(String zone, double value, boolean instant) {
        double max = zone.equals("tree") ? maxTreeScroll() : zone.equals("panel") ? maxScroll() : maxOverlayScroll();
        double clamped = Math.max(0, Math.min(max, value));
        MapEditSlateMotion.Anim channel = scrollChannel(zone);
        if (instant) {
            channel.snap(clamped);
            writeScroll(zone, clamped);
        } else {
            channel.set(clamped);
        }
    }

        /** Scrollbar paint and its eight-pixel hit target share one current-frame rail. / 滚动条绘制与八像素命中共用当前帧轨道。 */
        private record ScrollRail(int x, int top, int height, int thumbTop, int thumbHeight, double maximum) { }

        /**
         * The rail in content space — the same space the zone translation paints in. Hit tests convert
         * the pointer into this space by subtracting the zone's fractional offset, and the renderer
         * draws it inside the zone push, so the dragging thumb and its target are one continuous position.
         * 内容空间中的滚动轨道——与区域平移绘制同一空间。命中检测把指针减去区域小数偏移换算进来，
         * 渲染在区域压栈内绘制，拖动中的滑块与其目标是一个连续位置。
         */
        private @Nullable ScrollRail scrollbar(String zone) {
            int right, top, bottom, content;
            double value, maximum;
            if (zone.equals("tree")) {
                if (!treeVisible() || overlay != null) return null;
                right = geometry().treeRight(); top = treeTop(); bottom = treeBottom();
                content = treeContentHeight; value = treeScroll; maximum = maxTreeScroll();
            } else if (zone.equals("panel")) {
                if (!inspectorVisible() || overlay != null) return null;
                right = geometry().inspectorRight(); top = panelTop(); bottom = panelBottom();
                content = contentHeight; value = scroll; maximum = maxScroll();
            } else {
                if (overlay == null || overlayClosing) return null;
                right = geometry().overlayRight(); top = overlayContentTop(); bottom = overlayViewBottom();
                content = overlayContentHeight(); value = overlayScroll(); maximum = maxOverlayScroll();
            }
            if (maximum <= 0 || bottom <= top) return null;
            int track = bottom - top;
            int thumb = Math.min(track, Math.max(10, track * track / Math.max(1, content)));
            int thumbTop = top + (int) (value / maximum * (track - thumb));
            return new ScrollRail(right - 6, top, track, thumbTop, thumb, maximum);
        }

        private void renderScrollbar(DrawContext context, String zone) {
            ScrollRail rail = scrollbar(zone);
            if (rail == null) return;
            MapEditSurface.fill(context, rail.x(), rail.thumbTop(), 4, rail.thumbHeight(), 2,
                    zone.equals(draggedScrollZone) ? ACCENT : EDGE_STRONG);
        }

        private boolean startScrollDrag(double x, double y) {
            for (String zone : overlay != null ? new String[]{"overlay"} : new String[]{"tree", "panel"}) {
                ScrollRail rail = scrollbar(zone);
                if (rail == null) continue;
                double contentY = y - zoneOffsetY(zone);
                if (x < rail.x() - 2 || x >= rail.x() + 6 || contentY < rail.top() || contentY >= rail.top() + rail.height()) continue;
                draggedScrollZone = zone;
                draggedScrollOffset = contentY >= rail.thumbTop() && contentY < rail.thumbTop() + rail.thumbHeight()
                        ? contentY - rail.thumbTop() : rail.thumbHeight() / 2.0;
                dragScroll(y);
                return true;
            }
            return false;
        }

        private void dragScroll(double y) {
            if (draggedScrollZone == null) return;
            ScrollRail rail = scrollbar(draggedScrollZone);
            if (rail == null) { draggedScrollZone = null; return; }
            double contentY = y - zoneOffsetY(draggedScrollZone);
            double travel = Math.max(1, rail.height() - rail.thumbHeight());
            scrollTo(draggedScrollZone, (contentY - draggedScrollOffset - rail.top()) / travel * rail.maximum(), true);
        }

        @Override public boolean mouseDragged(double x, double y, int button, double deltaX, double deltaY) {
            x *= canvasZoom; y *= canvasZoom; deltaX *= canvasZoom; deltaY *= canvasZoom;
            if (button == 0 && draggedScrollZone != null) { dragScroll(y); return true; }
            return super.mouseDragged(x, y, button, deltaX, deltaY);
        }

        @Override public boolean mouseReleased(double x, double y, int button) {
            x *= canvasZoom; y *= canvasZoom;
            if (button == 0 && draggedScrollZone != null) { draggedScrollZone = null; return true; }
            return super.mouseReleased(x, y, button);
        }

    /** Mirrors the eased channel values into the real scroll fields once per frame. / 每帧把缓动值写回真实滚动字段。 */
    private void advanceScroll(double deltaSeconds) {
        for (String zone : new String[]{"tree", "panel", "overlay"}) {
            MapEditSlateMotion.Anim channel = scrollChannel(zone);
            channel.advance(deltaSeconds);
            if (channel.active() || channel.get() != readScroll(zone)) writeScroll(zone, channel.get());
        }
        positionInputs();
    }

    /** Resets every scroll channel after a rebuild clamped the positions. / 重建收敛后同步滚动通道。 */
    private void syncScrollChannels() {
        treeScrollChannel.snap(treeScroll);
        panelScrollChannel.snap(scroll);
        overlayScrollChannel.snap(overlayScroll());
    }

    /**
     * Pushes one zone translation: the fractional entrance offset of {@code zone}, shared by every fill,
     * glyph and scissor the zone paints this frame. DrawContext's scissor is matrix-agnostic screen
     * space, so scissored content inside the zone must compensate through {@link #zoneOffsetY}.
     * 压入一个区域平移：{@code zone} 当前帧的小数入场偏移，区域内每个填充、字形与剪刀共用。
     * DrawContext 的剪刀是与矩阵无关的屏幕空间，区域内被裁剪的内容必须经 {@link #zoneOffsetY} 补偿。
     */
    private void pushZone(DrawContext context, String zone) {
        context.getMatrices().push();
        context.getMatrices().translate(0, (float) visualOffset(zone)[1], 0);
    }

    private void popZone(DrawContext context) {
        context.getMatrices().pop();
    }

    /** The zone's current fractional vertical offset as a double — the value hit tests subtract. /
     * 区域当前的小数纵向偏移——命中检测减去的正是它。 */
    private double zoneOffsetY(String zone) {
        return visualOffset(zone)[1];
    }

    /** Map the complete content transform before the shared zoom wrapper maps the clip. / 裁剪补偿完整内容变换，再由共用缩放包装换算。 */
    private void enableZoneScissor(DrawContext context, String zone, int x0, int y0, int x1, int y1) {
        var matrix = context.getMatrices().peek().getPositionMatrix();
        double dx = matrix.m30() / matrix.m00(), dy = matrix.m31() / matrix.m11();
        context.enableScissor((int) Math.floor(x0 + dx), (int) Math.floor(y0 + dy),
                (int) Math.ceil(x1 + dx), (int) Math.ceil(y1 + dy));
    }

    private void renderChrome(DrawContext context, int mouseX, int mouseY, float delta, boolean dimOnly) {
        MapEditDrawerLayout layout = geometry();
        pushZone(context, "toolbar");
        if (layout.narrow()) {
            context.fill(0, 0, width, MapEditDrawerLayout.NARROW_BAR_HEIGHT, STRIP);
            context.fill(0, MapEditDrawerLayout.NARROW_BAR_HEIGHT, width, MapEditDrawerLayout.NARROW_BAR_HEIGHT + 1, EDGE);
        } else {
            // Slate clamps its radius at 0..4: the capsule keeps a 4 px corner, the islands 3. /
            // Slate 圆角钳制在 0..4：胶囊 4px，浮岛 3px。
            rounded(context, layout.capsuleLeft(), layout.capsuleTop(), layout.capsuleWidth(), MapEditDrawerLayout.CAPSULE_HEIGHT, 4, STRIP);
            hairline(context, layout.capsuleLeft(), layout.capsuleTop(), layout.capsuleWidth(), MapEditDrawerLayout.CAPSULE_HEIGHT, 4);
        }
        // The rows draw at their content-space coordinates under the zone translation; hover arrives in
        // the same space by subtracting the exact fractional offset. / 行在区域平移下按内容坐标绘制；
        // hover 减去同一个精确小数偏移进入同一空间。
        double toolbarOff = zoneOffsetY("toolbar");
        for (Row row : toolbarRows) drawButton(context, row, row.y(), mouseX, mouseY - toolbarOff, !dimOnly, "toolbar");
        popZone(context);
        if (treeVisible()) renderTree(context, layout, dimOnly ? -1 : mouseX, dimOnly ? -1 : mouseY);
        if (inspectorVisible()) renderPanel(context, layout, dimOnly ? -1 : mouseX, dimOnly ? -1 : mouseY);
        if (!dimOnly && overlay != null) renderOverlay(context, layout, mouseX, mouseY);
    }

    /** A continuous, screen-pixel-sized rounded outline. / 连续且按屏幕像素覆盖的圆角细描边。 */
    private static void hairline(DrawContext context, int x, int y, int width, int height, int radius) {
        MapEditSurface.stroke(context, x, y, width, height, radius, EDGE);
    }

    private static void rounded(DrawContext context, int x, int y, int width, int height, int radius, int color) {
        MapEditSurface.fill(context, x, y, width, height, radius, color);
    }

    /** The vanilla text widget keeps its editing behavior; only these owned fields suppress shadows. */
    public static boolean ownsInput(Object widget) { return widget instanceof Input; }

    /**
     * One interactive button row. Background, icon and text are clipped to exactly the row's own
     * rectangle; the icon+text group centers as one unit; hover eases over Slate's 140 ms channel and
     * an ellipsized label automatically offers its full text as a tooltip. The mouse position arrives
     * in the row's content space (the caller subtracts the zone's fractional offset), so hover matches
     * the matrix-translated drawing exactly. / 一个可交互按钮行：背景、图标与文字严格裁剪在行自身矩形内；
     * 图标+文字作为整体居中；hover 走 Slate 140ms 通道，被省略的标签自动把完整文本作为 tooltip 提供。
     * 鼠标位置以行内容空间传入（调用方减去区域小数偏移），hover 与矩阵平移的绘制严格一致。
     */
    private void drawButton(DrawContext context, Row row, int y, double mouseX, double mouseY, boolean interactive, String zone) {
        boolean enabled = !row.action().equals("noop");
        boolean hover = interactive && enabled && mouseX >= row.x() && mouseX < row.x() + row.w()
                && mouseY >= y && mouseY < y + row.h();
        String key = zone + "|" + row.action();
        if (interactive && enabled) slateMotion.hovers().target(key, hover);
        double hoverT = slateMotion.hovers().value(key);
        // Slate's press channel: 90 ms eased. The button dims and sinks as the channel travels and
        // recovers the same way — a quick tap still flashes the feedback because the release retargets
        // from the current value instead of cutting it off. / Slate press 通道 90ms 缓动：
        // 按钮随通道行进而压暗下沉并以同样方式恢复——快速点按因释放从当前值续走而仍闪现反馈。
        boolean pressed = hover && client != null && client.getWindow() != null && org.lwjgl.glfw.GLFW.glfwGetMouseButton(
                client.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        String pressKey = "press|" + key;
        if (interactive && enabled) slateMotion.hovers().target(pressKey, pressed, 90);
        double pressT = slateMotion.hovers().value(pressKey);
        boolean primary = "publish".equals(row.action());
        boolean soft = "save".equals(row.action());
        boolean danger = row.action().equals("removeSpawn") || row.action().startsWith("removeRoom:")
                || row.action().equals("removeSelectedPoint") || row.action().equals("maintenanceRetire")
                || row.action().equals("maintenanceRetireAcknowledged");
        boolean moduleAction = rows.contains(row) && row.inline() == null;
        // The state pill: the one text-only slot of the capsule, in idle or clickable form. Its ink is
        // the severity of the state it summarizes, computed by the toolbar builder — never reparsed
        // from the rendered text. / 状态药丸：胶囊唯一的纯文字槽位，分静态与可点两种。墨色是所摘要状态
        // 的严重级，由工具条构建器算出——绝不从渲染文本反推。
        boolean pill = toolbarRows.contains(row) && ("noop".equals(row.action()) || "statusPill".equals(row.action()))
                && (row.w() == 60 || row.w() == 52);
        // Press feedback: the content slides down one eased pixel and the fill darkens by 12%. /
        // 按下反馈：内容下移一个缓动像素、填充压暗 12%。
        float pressDy = (float) pressT;
        double dimT = pressT * 0.12;
        int fill;
        boolean fillDrawn = true;
        if (primary) {
            fill = MapEditSlateMotion.mix(ACCENT, ACCENT_HOVER, hoverT);
            if (!enabled) fill = SURFACE_ACTIVE;
        } else if (danger) {
            // Destructive actions keep their red meaning before hover: a translucent danger fill that
            // solidifies toward the real red. / 危险动作悬停前即辨认：半透明红底向实红渐变。
            fill = MapEditSlateMotion.mix(DANGER_BG, 0xFFE5484D, hoverT * 0.55);
        } else if (soft) {
            fill = MapEditSlateMotion.mix(SURFACE, SURFACE_HOVER, hoverT);
        } else if (moduleAction) {
            fill = MapEditSlateMotion.mix(enabled ? SURFACE : MODULE_ACTIONS, SURFACE_HOVER, hoverT);
        } else if (!pill && (row.selected() || hoverT > 0.01)) {
            fill = row.selected() ? ROW_SELECTED : MapEditSlateMotion.mix(0x002A2A2A, ROW_HOVER, hoverT);
        } else {
            fillDrawn = false;
            fill = 0;
        }
        if (fillDrawn) {
            if (dimT > 0) fill = MapEditSlateMotion.mix(fill, 0xFF000000, dimT);
            rounded(context, row.x(), y, row.w(), row.h(), 3, fill);
        }
        // The glyph+text group centers as a unit; long labels ellipsize inside whatever space remains
        // after the icon, never before measuring it. / 图标+文字组整体居中；长标签在图标之后剩余空间内省略。
        String text = row.text().getString();
        int iconSize = row.icon() != null ? 9 : 0;
        int iconGap = iconSize > 0 && !text.isEmpty() ? 4 : 0;
        int padding = 6;
        int textSpace = Math.max(0, row.w() - padding * 2 - iconSize - iconGap);
        boolean ellipsized = false;
        if (!text.isEmpty() && textRenderer.getWidth(text) > textSpace) {
            int ellipsisWidth = textRenderer.getWidth("…");
            text = textSpace > ellipsisWidth ? textRenderer.trimToWidth(text, textSpace - ellipsisWidth) + "…" : "";
            ellipsized = true;
        }
        int contentWidth = iconSize + iconGap + (text.isEmpty() ? 0 : textRenderer.getWidth(text));
        int groupX = MapEditDrawerLayout.buttonTextX(row.x(), row.w(), contentWidth);
        // Icon-only rows center exactly; rows with text center the combined group. / 纯图标行精确居中。
        int ink;
        if (pill) {
            // The state pill paints no background of its own; its colour carries the state severity. / 状态药丸不画底，颜色承载状态严重级。
            ink = statusPillInk();
        } else if (primary) ink = enabled ? ACCENT_INK : DIM;
        else if (danger) ink = MapEditSlateMotion.mix(ERROR, ACCENT_INK, hoverT);
        else if (soft) ink = enabled ? ACCENT : DIM;
        else ink = !enabled ? DIM : moduleAction || row.selected() ? TEXT : MapEditSlateMotion.mix(MUTED, TEXT, hoverT);
        enableZoneScissor(context, zone, row.x(), y, row.x() + row.w(), y + row.h());
        // Icon and text share the same fractional press offset through one matrix translation, so the
        // group sinks as a unit instead of rounding apart. / 图标与文字经同一矩阵平移共享小数按下偏移，
        // 作为整体下沉而非分别取整错位。
        context.getMatrices().push();
        context.getMatrices().translate(0, pressDy, 0);
        int cursor = groupX;
        if (row.icon() != null) {
            MapEditIcons.draw(context, row.icon(), cursor, y + (row.h() - 9) / 2f, 9, ink);
            cursor += iconSize + iconGap;
        }
        if (!text.isEmpty()) {
            int textY = MapEditDrawerLayout.buttonTextY(y, row.h(), textRenderer.fontHeight) + 1;
            drawStableText(context, text, cursor, textY, ink, false);
        }
        context.getMatrices().pop();
        context.disableScissor();
        if (interactive && hover) {
            if (row.hint() != null) offerTooltip(row, row.hint());
            else if (ellipsized && !row.text().getString().isEmpty()) offerTooltip(row, row.text());
        }
    }

    // The scrolling viewport of the object rows inside the tree island or the narrow drawer: below the
    // map identity header, inset from the surface edges. / 对象行在对象树浮岛或窄窗抽屉内的实际滚动视口。
    private int treeTop() { return geometry().treeTop() + 24; }
    private int treeBottom() { return geometry().treeBottomFor(treeContentHeight + 28) - 4; }
    private int maxTreeScroll() { return Math.max(0, treeContentHeight - (treeBottom() - treeTop())); }

    /** The rectangle of the small library-switch button in the tree header. / 树头部切换小按钮的矩形。 */
    private int[] navSwitchRect() {
        MapEditDrawerLayout layout = geometry();
        return new int[]{layout.treeRight() - 34, layout.treeTop() + 4, 30, 14};
    }

    private void renderTree(DrawContext context, MapEditDrawerLayout layout, int mouseX, int mouseY) {
        double off = zoneOffsetY("tree");
        // The whole island — surface, header, rows, scrollbar — paints inside one zone translation, so
        // the entrance slides with real fractional pixels instead of snapping between integer steps. /
        // 整个浮岛——表面、头部、行、滚动条——在同一个区域平移内绘制，入场以真实小数像素滑动，
        // 不再在整数阶梯间跳变。
        pushZone(context, "tree");
        int left = layout.treeLeft(), right = layout.treeRight(), top = layout.treeTop(),
                bottom = layout.treeBottomFor(treeContentHeight + 28);
        double fade = slateMotion.entries().progress("tree");
        rounded(context, left, top, right - left, bottom - top, 3, faded(BG, fade));
        hairline(context, left, top, right - left, bottom - top, 3);
        // The header carries the map identity and the library switch, exactly like the prototype island. /
        // 头部承载地图身份与切换入口。
        drawText(context, toolbarTitle(MapEditClientState.hasSession()), left + 8, top + 8, MapEditSlateMotion.scaledAlpha(TEXT, fade), right - left - 50);
        int[] sw = navSwitchRect();
        boolean switchHover = overlay == null && mouseX >= sw[0] && mouseX < sw[0] + sw[2]
                && mouseY - off >= sw[1] && mouseY - off < sw[1] + sw[3];
        slateMotion.hovers().target("tree|switch", switchHover);
        double switchT = slateMotion.hovers().value("tree|switch");
        rounded(context, sw[0], sw[1], sw[2], sw[3], 3, MapEditSlateMotion.mix(SURFACE, SURFACE_HOVER, switchT));
        // The switch label shares the button centering rule: measured glyph width centered inside its
        // real rectangle in both languages, clipped to the button itself. / 切换文字与按钮同一居中规则：
        // 两种语言都按实际字形宽度在真实矩形内居中，按按钮自身裁剪。
        String switchText = tr("atrium.switch").getString();
        enableZoneScissor(context, "tree", sw[0] + 1, sw[1], sw[0] + sw[2] - 1, sw[1] + sw[3]);
        drawStableText(context, switchText, MapEditDrawerLayout.buttonTextX(sw[0], sw[2], textRenderer.getWidth(switchText)),
                MapEditDrawerLayout.buttonTextY(sw[1], sw[3], textRenderer.fontHeight) + 1, MapEditSlateMotion.mix(MUTED, TEXT, switchT), false);
        context.disableScissor();
        if (switchHover) offerTooltip("treeSwitch", tr("workbench.library"));
        context.fill(left + 5, top + 21, right - 5, top + 22, 0x14333333);
        int viewTop = treeTop(), viewBottom = treeBottom();
        enableZoneScissor(context, "tree", left + 2, viewTop, right - 2, viewBottom);
        context.getMatrices().push();
        context.getMatrices().translate(0, (float) -treeScroll, 0);
        for (Section section : treeSections) {
            double y = viewTop + section.y() - treeScroll;
            if (y < viewBottom && y + section.h() > viewTop)
                rounded(context, left + 4, viewTop + section.y(), right - left - 8, section.h() + 1, 3, faded(section.color(), fade));
        }
        int rowIndex = 0;
        for (Row row : treeRows) {
            // Row positions keep the scroll fraction: hits subtract the same fractional scroll and zone
            // offset, so the painted row and its hit area are one continuous position, not two integer
            // approximations of it. / 行位置保留滚动小数：命中减去同一个小数滚动与区域偏移，
            // 绘制行与其命中区是同一个连续位置，而不是它的两个整数近似。
            double y = viewTop + row.y() - treeScroll;
            if (y + row.h() < viewTop || y >= viewBottom) continue;
            int iy = viewTop + row.y();
            boolean hover = overlay == null && mouseX >= row.x() && mouseX < row.x() + row.w()
                    && mouseY - off >= y && mouseY - off < y + row.h();
            boolean interactive = overlay == null && !row.action().equals("noop");
            String key = "tree|" + row.action();
            if (interactive) slateMotion.hovers().target(key, hover);
            double hoverT = slateMotion.hovers().value(key);
            double alpha = Math.min(fade, slateMotion.entries().rowProgress("tree", rowIndex++));
            boolean chevron = row.action().startsWith("toggleRoom:");
            if (row.selected() || hoverT > 0.01) {
                int fillColor = row.selected() ? ROW_SELECTED
                        : MapEditSlateMotion.mix(0x002A2A2A, ROW_HOVER, hoverT);
                rounded(context, row.x(), iy, row.w(), row.h(), 3, MapEditSlateMotion.scaledAlpha(fillColor, alpha));
            }
            // Slate's selection mark: a 2 px accent bar on the selected row's left edge. /
            // Slate 选中标记：行左缘 2px accent 竖条。
            if (row.selected()) context.fill(row.x(), iy + 4, row.x() + 2, iy + row.h() - 4,
                    MapEditSlateMotion.scaledAlpha(ACCENT, alpha));
            if (chevron) {
                int roomIndex = Integer.parseInt(row.action().substring("toggleRoom:".length()));
                double rotation = slateMotion.chevrons().value(row.action(), roomExpanded(roomIndex));
                MapEditIcons.drawChevron(context, row.x() + 3, iy + (row.h() - 10) / 2f, 10, rotation,
                        MapEditSlateMotion.scaledAlpha(MapEditSlateMotion.mix(DIM, TEXT, hoverT), alpha));
                if (hover && row.hint() != null) offerTooltip(row, row.hint());
                continue;
            }
            int ink = MapEditSlateMotion.scaledAlpha(row.selected() ? TEXT : MapEditSlateMotion.mix(MUTED, TEXT, hoverT), alpha);
            // The one content-inset rule of every list row: the 2 px selection bar plus a gap of at
            // least 6 px, so icons, labels and counts never touch the marker. Chevron rows are the
            // exception by construction — their glyph owns the left strip and those rows are never
            // selectable. / 所有列表行统一的内容内缩规则：2px 选中条加至少 6px 间距，图标、标签与数量
            // 绝不贴近标记。折叠行是结构性例外——箭头独占左条且该类行永不可选中。
            int contentX = row.x() + SELECT_BAR_W + SELECT_BAR_GAP;
            int iconX = contentX;
            int textX = row.icon() != null ? contentX + 14 : contentX;
            if (row.icon() != null) MapEditIcons.draw(context, row.icon(), iconX, iy + (row.h() - 9) / 2f, 9, ink);
            // Text and count live in strictly separate regions of the same row rectangle: the count's
            // zone is carved out first, the label ellipsizes inside what remains and everything is
            // scissored to the row itself — a long room name can never reach into the count or the
            // hover edge. / 文字与数量在同一行矩形内严格分区：先划出其数量区，标签在剩余空间内省略，
            // 一切按行自身矩形裁剪——长房间名绝不可能压到数量或越出 hover 边。
            int countWidth = row.inline() == null ? 0 : textRenderer.getWidth(row.inline().getString());
            int countX = row.x() + row.w() - countWidth - 6;
            int textRight = row.inline() == null ? row.x() + row.w() - 3 : countX - 4;
            int textSpace = Math.max(0, textRight - textX);
            String text = row.text().getString();
            boolean ellipsized = false;
            if (textRenderer.getWidth(text) > textSpace) {
                int ellipsisWidth = textRenderer.getWidth("…");
                text = textSpace > ellipsisWidth ? textRenderer.trimToWidth(text, textSpace - ellipsisWidth) + "…" : "";
                ellipsized = true;
            }
            int textY = MapEditDrawerLayout.buttonTextY(iy, row.h(), textRenderer.fontHeight) + 1;
            if (!text.isEmpty()) {
                enableZoneScissor(context, "tree", textX, iy, Math.max(textX, textRight), iy + row.h());
                drawStableText(context, text, textX, textY, ink, false);
                // DrawContext pops the inner clip and restores the parent viewport automatically.
                // DrawContext弹出内层剪裁时会自动恢复父视口，无需再次压栈。
                context.disableScissor();
            }
            if (row.inline() != null) {
                enableZoneScissor(context, "tree", countX, iy, row.x() + row.w(), iy + row.h());
                drawStableText(context, row.inline().getString(), countX, textY,
                        MapEditSlateMotion.scaledAlpha(DIM, alpha), false);
                context.disableScissor();
                // Fold-group treatment: a short rule bridges the label and the count when room allows. /
                // 折叠组处理：空间允许时标签与数量之间以短细线衔接。
                int ruleStart = textX + textRenderer.getWidth(text) + 4;
                int ruleEnd = countX - 6;
                if (ruleEnd - ruleStart > 6) context.fill(ruleStart, textY + 4, ruleEnd, textY + 5,
                        MapEditSlateMotion.scaledAlpha(EDGE_STRONG, alpha * 0.6));
            }
            if (hover) {
                if (row.hint() != null) offerTooltip(row, row.hint());
                else if (ellipsized) offerTooltip(row, row.text());
            }
        }
        for (Caption caption : treeCaptions) {
            double y = viewTop + caption.y() - treeScroll;
            if (y >= viewTop - LINE && y < viewBottom)
                drawText(context, caption.text(), caption.x(), viewTop + caption.y(), MapEditSlateMotion.scaledAlpha(caption.color(), fade), caption.w());
        }
        context.getMatrices().pop();
        context.disableScissor();
        renderScrollbar(context, "tree");
        popZone(context);
    }


    private void renderPanel(DrawContext context, MapEditDrawerLayout layout, int mouseX, int mouseY) {
        double off = zoneOffsetY("panel");
        pushZone(context, "panel");
        double fade = slateMotion.entries().progress("panel");
        int left = layout.inspectorLeft(), right = layout.inspectorRight();
        int top = layout.inspectorTopFor(panelFullHeight()), bottom = layout.inspectorBottomFor(panelFullHeight());
        if (layout.narrow()) {
            // The collapse tab floats above the sheet's top edge, carrying the same eye-slash glyph as
            // every other fold entry. / 收起小舌浮在底片顶边上方，与其他折叠入口同一个带斜线眼睛图标。
            int tabX = layout.sheetTabLeft(), tabY = layout.sheetTabTop(panelFullHeight());
            boolean tabHover = mouseX >= tabX && mouseX < tabX + 48 && mouseY - off >= tabY && mouseY - off < tabY + MapEditDrawerLayout.SHEET_TAB_HEIGHT + 2;
            rounded(context, tabX, tabY, 48, MapEditDrawerLayout.SHEET_TAB_HEIGHT + 4, 3, STRIP);
            hairline(context, tabX, tabY, 48, MapEditDrawerLayout.SHEET_TAB_HEIGHT + 4, 3);
            MapEditIcons.draw(context, MapEditIcons.Icon.EYE_OFF, tabX + 19.5f, tabY + 3.5f, 9, tabHover ? TEXT : DIM);
            if (tabHover && overlay == null) offerTooltip("sheetTab", tr("atrium.collapse"));
        }
        rounded(context, left, top, right - left, bottom - top, 3, faded(BG, fade));
        hairline(context, left, top, right - left, bottom - top, 3);
        drawText(context, panelTitle(), left + 7, top + 7, MapEditSlateMotion.scaledAlpha(TEXT, fade), right - left - 14);
        context.fill(left + 5, top + 19, right - 5, top + 20, 0x14333333);
        int viewTop = panelTop(), viewBottom = panelBottom();
        enableZoneScissor(context, "panel", left + 2, viewTop, right - 2, viewBottom);
        context.getMatrices().push();
        context.getMatrices().translate(0, (float) -scroll, 0);
        for (Section section : panelSections) {
            double y = viewTop + section.y() - scroll;
            if (y < viewBottom && y + section.h() > viewTop)
                rounded(context, panelLeft() - 4, viewTop + section.y(), panelWidth() + 8, section.h() + 1, 3, faded(section.color(), fade));
        }
        double hoverY = mouseY - off + scroll;
        for (Row row : rows) {
            double y = viewTop + row.y() - scroll;
            if (y + row.h() < viewTop || y >= viewBottom) continue;
            drawButton(context, row, viewTop + row.y(), mouseX, hoverY, overlay == null && pendingAction == null, "panel");
        }
        for (Caption line : captions) {
            double y = viewTop + line.y() - scroll;
            if (y >= viewTop - LINE && y < viewBottom)
                drawText(context, line.text(), line.x(), viewTop + line.y(), MapEditSlateMotion.scaledAlpha(line.color(), fade), line.w());
        }
        context.getMatrices().pop();
        context.disableScissor();
        renderScrollbar(context, "panel");
        popZone(context);
    }

    private Text panelTitle() {
        if (selection instanceof Selection.SpawnSel spawn) {
            // The spawn inspector header reads "room / point N" like the prototype. / 落点检查器标题为"房间 / 落点 N"。
            var config = MapEditClientState.working();
            var room = config == null ? null : MapEditConfig.room(config, spawn.room());
            Text roomName = room != null && room.name() != null && !room.name().isBlank()
                    ? Text.literal(room.name()) : tr("panel.object.room", spawn.room() + 1);
            return roomName.copy().append(" / ").append(tr("rooms.spawn", spawn.spawn() + 1));
        }
        if (selection instanceof Selection.RoomSel roomSel) {
            var config = MapEditClientState.working();
            var room = config == null ? null : MapEditConfig.room(config, roomSel.room());
            return room != null && room.name() != null && !room.name().isBlank() ? Text.literal(room.name()) : tr("panel.object.room", roomSel.room() + 1);
        }
        if (selection instanceof Selection.FieldSel field) return tr("field." + field.target().fieldKey());
        return tr("workbench.map_properties");
    }

    private void renderOverlay(DrawContext context, MapEditDrawerLayout layout, int mouseX, int mouseY) {
        double off = zoneOffsetY("overlay");
        double fade = overlayClosing ? 1 - overlayCloseMotion.get()
                : "more".equals(overlay) ? slateMotion.menuOpen().get() : slateMotion.entries().progress("overlay");
        // Modal overlays dim the whole scene edge to edge at Slate's alpha-160 black, fading in with
        // the panel; nothing behind them stays interactive. The dim is screen-wide and stays outside
        // the zone translation. / 模态覆盖层按 Slate 的 alpha160 黑色压暗全屏并随面板淡入，
        // 其背后不再可交互。压暗覆盖全屏，保持在区域平移之外。
        int dimAlpha = (int) (0xA0 * Math.min(1, fade));
        context.fill(0, 0, width, height, (dimAlpha << 24));
        pushZone(context, "overlay");
        int left = layout.overlayLeft(), right = layout.overlayRight();
        int top = layout.overlayTop(toolbarRowCount), bottom = layout.overlayBottom(toolbarRowCount);
        rounded(context, left, top, right - left, bottom - top, 3, MapEditSlateMotion.scaledAlpha(DIALOG_BG, Math.max(0.35, fade)));
        hairline(context, left, top, right - left, bottom - top, 3);
        drawText(context, overlayTitle(), left + 8, top + 7, TEXT, right - left - 32);
        // The close control is the same vector cross everywhere, never a font glyph. /
        // 关闭控件统一为矢量叉，绝不用字体字形。
        boolean closeHover = mouseX >= right - 20 && mouseX < right - 4 && mouseY - off >= top + 2 && mouseY - off < top + 19;
        slateMotion.hovers().target("overlay|close", closeHover);
        double closeT = slateMotion.hovers().value("overlay|close");
        if (closeT > 0) rounded(context, right - 20, top + 2, 16, 16, 3, MapEditSlateMotion.scaledAlpha(ROW_HOVER, closeT));
        MapEditIcons.draw(context, MapEditIcons.Icon.CLOSE, right - 16.5f, top + 5.5f, 9, MapEditSlateMotion.mix(DIM, TEXT, closeT));
        if (closeHover) offerTooltip("overlayClose", tr("atrium.close"));
        int viewTop = overlayContentTop(), viewBottom = overlayViewBottom();
        double scrolled = overlayScroll();
        enableZoneScissor(context, "overlay", left + 2, viewTop, right - 2, viewBottom);
        context.getMatrices().push();
        context.getMatrices().translate(0, (float) -scrolled, 0);
        for (Caption line : overlayCaptions) {
            double y = viewTop + line.y() - scrolled;
            if (y >= viewTop - LINE && y < viewBottom)
                drawText(context, line.text(), line.x(), viewTop + line.y(), MapEditSlateMotion.scaledAlpha(line.color(), fade), line.w());
        }
        int rowIndex = 0;
        for (Row row : allOverlayRows()) {
            double y = viewTop + row.y() - scrolled;
            if (y + row.h() < viewTop || y >= viewBottom) continue;
            int iy = viewTop + row.y();
            double alpha = Math.min(fade, slateMotion.entries().rowProgress("overlay", rowIndex++));
            boolean hover = mouseX >= row.x() && mouseX < row.x() + row.w() && mouseY - off >= y && mouseY - off < y + row.h();
            boolean disabled = row.action().equals("noop");
            String key = "overlay|" + row.action();
            if (!disabled) slateMotion.hovers().target(key, hover);
            double hoverT = slateMotion.hovers().value(key);
            if (row.selected() || hoverT > 0.01) {
                int fillColor = row.selected() ? ROW_SELECTED : MapEditSlateMotion.mix(0x002A2A2A, ROW_HOVER, hoverT);
                rounded(context, row.x(), iy, row.w(), row.h(), 3, MapEditSlateMotion.scaledAlpha(fillColor, alpha));
            }
            if (row.selected()) context.fill(row.x(), iy + 4, row.x() + SELECT_BAR_W, iy + row.h() - 4,
                    MapEditSlateMotion.scaledAlpha(ACCENT, alpha));
            int ink = MapEditSlateMotion.scaledAlpha(disabled ? DIM : row.selected() ? TEXT : MapEditSlateMotion.mix(MUTED, TEXT, hoverT), alpha);
            // The fold chevron of a group header rotates inside the row's own left strip, exactly like
            // the room headers of the object tree. / 分组头的折叠箭头在行自身左条内旋转，与对象树一致。
            boolean chevronRow = row.action().startsWith("libraryGroup:") || row.action().equals("statsTypes");
            int contentX = row.x() + SELECT_BAR_W + SELECT_BAR_GAP;
            int textX = contentX;
            if (chevronRow) {
                boolean open = row.action().equals("statsTypes") ? statsTypesOpen
                        : GROUP_OPEN[Integer.parseInt(row.action().substring("libraryGroup:".length()))];
                double rotation = slateMotion.chevrons().value(row.action(), open);
                MapEditIcons.drawChevron(context, row.x() + 3, iy + (row.h() - 10) / 2f, 10, rotation, ink);
                textX = row.x() + 16;
            } else if (row.icon() != null) {
                MapEditIcons.draw(context, row.icon(), contentX, iy + (row.h() - 9) / 2f, 9, ink);
                textX = contentX + 14;
            }
            // Statistics type rows paint their authoritative item icon first; the generic cube mark
            // covers blocks without an item form. / 统计类型行先绘制权威物品图标；无物品形态的方块用通用立方体。
            boolean statRow = row.action().startsWith("statsType:");
            if (statRow) {
                var stack = statsRowIcons.get(row);
                if (stack != null) context.drawItem(stack, contentX - 2, iy + 1);
                else if (statsCubeRows.contains(row)) MapEditIcons.draw(context, MapEditIcons.Icon.CUBE, contentX + 1.5f, iy + 4.5f, 9, ink);
                textX = contentX + 14;
            }
            int toggleReserve = row.action().startsWith("voteToggle:") ? 28 : 0;
            int inlineWidth = row.inline() == null ? 0 : textRenderer.getWidth(row.inline().getString()) + 8;
            int textSpace = row.w() - (textX - row.x()) - 4 - toggleReserve - inlineWidth;
            String text = row.text().getString();
            boolean ellipsized = false;
            if (textRenderer.getWidth(text) > Math.max(0, textSpace)) {
                int ellipsisWidth = textRenderer.getWidth("…");
                text = textSpace > ellipsisWidth ? textRenderer.trimToWidth(text, textSpace - ellipsisWidth) + "…" : "";
                ellipsized = true;
            }
            boolean libraryEntry = row.action().startsWith("library:");
            int textY = libraryEntry ? MapEditDrawerLayout.twoLineTextY(iy, row.h(), textRenderer.fontHeight)
                    : MapEditDrawerLayout.buttonTextY(iy, row.h(), textRenderer.fontHeight) + 1;
            if (!text.isEmpty()) drawStableText(context, text, textX, textY, ink, false);
            if (libraryEntry) drawText(context, Text.literal(row.action().substring("library:".length())), textX,
                    textY + textRenderer.fontHeight + 2, MapEditSlateMotion.scaledAlpha(DIM, alpha), textSpace);
            if (row.inline() != null) {
                // The count column right-aligns inside the same hover row. / 数量列在同一 hover 行内右对齐。
                String count = row.inline().getString();
                drawStableText(context, count, row.x() + row.w() - textRenderer.getWidth(count) - 4 - toggleReserve,
                        textY, MapEditSlateMotion.scaledAlpha(DIM, alpha), false);
            }
            if (row.action().startsWith("voteToggle:")) {
                var entry = MapEditClientState.mapEntry(Identifier.of(row.action().substring("voteToggle:".length())));
                boolean enabled = entry != null && !entry.info().getBoolean("voteClosed");
                int sx = row.x() + row.w() - 24;
                rounded(context, sx, iy + 4, 22, 12, 3, enabled ? ACCENT : FIELD);
                rounded(context, sx + (enabled ? 12 : 2), iy + 6, 8, 8, 2, enabled ? ACCENT_INK : MUTED);
            }
            if (hover) {
                if (row.hint() != null) {
                    // The statistics hint carries a newline-separated second line: the full registry id. /
                    // 统计提示含换行的第二行：完整注册 id。
                    String raw = row.hint().getString();
                    int split = raw.indexOf('\n');
                    if (split >= 0) offerTooltip(row, java.util.List.of(Text.literal(raw.substring(0, split)), Text.literal(raw.substring(split + 1))));
                    else offerTooltip(row, row.hint());
                } else if (ellipsized && !row.text().getString().isEmpty()) offerTooltip(row, row.text());
            }
        }
        context.getMatrices().pop();
        context.disableScissor();
        renderScrollbar(context, "overlay");
        popZone(context);
    }

    private List<Row> allOverlayRows() {
        if ("library".equals(overlay)) {
            List<Row> all = new ArrayList<>(overlayRows);
            all.addAll(libraryRows);
            return all;
        }
        return overlayRows;
    }

    private Text overlayTitle() {
        return switch (overlay == null ? "" : overlay) {
            case "library" -> tr("workbench.library");
            case "stats" -> tr("workbench.map_statistics");
            case "maintenance" -> tr("workbench.map_files");
            case "more" -> tr("workbench.map_menu_title");
            case "voting" -> tr("control.title");
            case "point" -> tr("workbench.point_actions_title");
            default -> tr("workbench.versions");
        };
    }

    // ------------------------------------------------------------- dialogs

    private void confirm(Text message, Runnable action, int kind) {
        confirmation = message;
        pendingAction = action;
        confirmationKind = kind;
        recoveryDialog = false;
        startDialogMotion();
        rebuild();
    }

    /** The dialog's entrance: 200 ms OUT_BACK rising 10 px over a 160 ms fading backdrop. /
     * 弹层入场：200ms OUT_BACK 上浮 10px，遮罩 160ms 淡入。 */
    private void startDialogMotion() {
        slateMotion.dialogOpen().snap(0);
        slateMotion.dialogOpen().set(1);
        slateMotion.backdrop().snap(0);
        slateMotion.backdrop().set(1);
    }

    private void openRecoveryDialog() {
        recoveryDialog = true;
        pendingAction = () -> { };
        confirmation = tr("recovery.message");
        confirmationKind = 3;
        startDialogMotion();
        rebuild();
    }

    private int dialogWidth() {
        return Math.min(300, width - 32);
    }

    private int dialogX() {
        return (width - dialogWidth()) / 2;
    }

    private int dialogY() {
        return Math.max(geometry().overlayTop(toolbarRowCount) + 8, (height - 150) / 2);
    }

    private void buildDialog() {
        dialogRows.clear();
        int x = dialogX() + 10;
        int w = dialogWidth() - 20;
        int y = dialogY() + 46;
        if (recoveryDialog) {
            dialogRows.add(new Row(y, 16, tr("recovery.restore"), null, "dialog:restore", false, x, w));
            dialogRows.add(new Row(y + 20, 16, tr("recovery.delete"), null, "dialog:deleteRecovery", false, x, w));
            dialogRows.add(new Row(y + 40, 16, tr("recovery.later"), null, "dialog:cancel", false, x, w));
            return;
        }
        if (confirmationKind == 4) {
            // The typed retirement confirmation: the input sits between the message and the rows; the confirm row
            // activates only when the typed word matches. / 输入确认的退役弹层：输入框在消息与行之间。
            dialogRows.add(new Row(y + 26, 16, tr("workbench.confirm"), null, "dialog:confirm", false, x, w));
            dialogRows.add(new Row(y + 46, 16, tr("workbench.cancel"), null, "dialog:cancel", false, x, w));
            return;
        }
        String primary = confirmationKind == 0 ? "workbench.save_continue" : confirmationKind == 1 ? "publish" : "workbench.confirm";
        dialogRows.add(new Row(y, 16, tr(primary), null, "dialog:confirm", false, x, w));
        int offset = 20;
        if (confirmationKind == 0) {
            dialogRows.add(new Row(y + offset, 16, tr("workbench.discard_continue"), null, "dialog:discardContinue", false, x, w));
            offset += 20;
        }
        dialogRows.add(new Row(y + offset, 16, tr("workbench.cancel"), null, "dialog:cancel", false, x, w));
    }

    private int dialogHeight() {
        if (recoveryDialog) return 122;
        if (confirmationKind == 4) return 128;
        return confirmationKind == 0 ? 118 : 96;
    }

    private void positionRetireInput() {
        if (confirmationKind != 4 || pendingAction == null) return;
        if (retireInput == null) {
            retireInput = new Input(dialogX() + 10, dialogY() + 40, dialogWidth() - 20, tr("maintenance.retire_hint", retirementWord()));
            // Confirm one map id or the frozen batch size; each request still names its exact map id.
            // 单图输入地图 ID，批量输入冻结后的数量；每个服务端请求仍逐图确认精确 ID。
            retireInput.setMaxLength(256);
            retireInput.inputZone = "dialog";
            retireInput.formErrorRing = false;
            addDrawableChild(retireInput);
        }
        retireInput.setX(dialogX() + 10);
        retireInput.setY(dialogY() + 40 + (int) Math.floor(zoneOffsetY("dialog")));
        retireInput.visible = true;
    }

    /** The differently worded confirmation for a source that changed after capture: it names the file count. / 源世界在捕获后有改动时措辞不同、写明文件数的确认。 */
    private void confirmAcknowledgedRetirement() {
        NbtCompound info = MapEditClientState.maintenanceInfo();
        if (info == null || !info.contains("sourceConfirmation", NbtElement.STRING_TYPE) || MapEditClientState.maintenanceBusy()) return;
        retirementTargets = List.of(MapEditClientState.maintenanceMap());
        retirementAcknowledgement = info.getString("sourceConfirmation");
        confirm(tr(info.getString("sourceCheck").equals("changed") ? "maintenance.retire_changed_confirm" : "maintenance.retire_unverified_confirm",
                retirementTargets.getFirst().toString(), info.getInt("sourceFiles"), retirementAcknowledgement), () -> { }, 4);
    }

    private void confirmRetirement(List<Identifier> targets) {
        if (targets.isEmpty() || MapEditClientState.maintenanceBusy()) return;
        retirementTargets = List.copyOf(targets);
        retirementAcknowledgement = null;
        confirm(retirementTargets.size() == 1 ? tr("maintenance.retire_confirm", retirementWord())
                : tr("maintenance.retire_batch_confirm", retirementTargets.size(), retirementWord()), () -> { }, 4);
    }

    private String retirementWord() {
        if (retirementAcknowledgement != null) return retirementAcknowledgement;
        return retirementTargets.size() == 1 ? retirementTargets.getFirst().toString() : Integer.toString(retirementTargets.size());
    }

    private void renderDialog(DrawContext context, int mouseX, int mouseY) {
        double progress = dialogClosing ? 1 - dialogCloseMotion.get() : slateMotion.dialogOpen().get();
        // Slate's modal backdrop: alpha-160 black fading with the dialog itself. / Slate 模态遮罩随弹层同步淡变。
        double backdropAlpha = dialogClosing ? 1 - dialogCloseMotion.get() : slateMotion.backdrop().get();
        context.fill(0, 0, width, height, ((int) (0xA0 * Math.min(1, backdropAlpha)) << 24));
        pushZone(context, "dialog");
        double off = zoneOffsetY("dialog");
        int y = dialogY(), x = dialogX() - 6, w = dialogWidth() + 12;
        rounded(context, x, y - 6, w, dialogHeight() + 6, 3, MapEditSlateMotion.scaledAlpha(DIALOG_BG, Math.max(0.05, Math.min(1, progress))));
        hairline(context, x, y - 6, w, dialogHeight() + 6, 3);
        int lineY = y;
        for (var line : textRenderer.wrapLines(confirmation == null ? Text.empty() : confirmation, dialogWidth() - 12)) {
            if (lineY >= y + 40) break;
            drawStableText(context, line, dialogX() + 6, lineY, TEXT, false); lineY += LINE;
        }
        for (Row row : dialogRows) {
            boolean enabled = !row.action().equals("dialog:confirm") || confirmationKind != 4 || retireWordMatches();
            Row base = new Row(row.y(), row.h(), row.text(), null, enabled ? row.action() : "noop", row.selected(), row.x(), row.w());
            drawButton(context, base, base.y(), mouseX, mouseY - off, true, "dialog");
        }
        popZone(context);
    }

    private boolean retireWordMatches() {
        return retireInput != null && retireInput.getText().trim().equals(retirementWord());
    }

    // Dialog exit motion: Slate closes modals over 120 ms OUT_CUBIC. Confirmed actions fire at once —
    // network requests never wait for a fade — while the frozen dialog paints its way out with input
    // already blocked. / 弹层退场动效：Slate 模态关闭 120ms OUT_CUBIC。确认动作立即生效——网络请求
    // 绝不等待淡出——冻结的弹层在输入已封锁的状态下淡出。
    private final MapEditSlateMotion.Anim dialogCloseMotion = MapEditSlateMotion.Anim.of(0, 120);
    private boolean dialogClosing;

    private void startDialogClose() {
        if (pendingAction == null || dialogClosing) return;
        dialogClosing = true;
        dialogCloseMotion.set(1);
    }

    /** Drops a finished dialog exit; like the overlay exit it runs after the frame, never mid-render. /
     * 丢弃已完成的弹层退场；与覆盖层退场一样在帧后运行。 */
    private void finishDialogClose() {
        if (!dialogClosing || dialogCloseMotion.active()) return;
        dialogClosing = false;
        recoveryDialog = false;
        pendingAction = null;
        confirmation = null;
        dialogCloseMotion.snap(0);
        rebuildPreservingInputs();
    }

    private void cancelConfirmation() {
        recoveryDismissed |= recoveryDialog;
        if (pendingAction != null) {
            startDialogClose();
            return;
        }
        recoveryDialog = false;
        confirmation = null;
        rebuildPreservingInputs();
    }

    private void runConfirmed() {
        Runnable action = pendingAction;
        if (action != null) action.run();
        startDialogClose();
        if (client != null && client.currentScreen == this) rebuildPreservingInputs();
    }

    // ------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        x *= canvasZoom; y *= canvasZoom;
        MapEditDrawerLayout layout = geometry();
        if (pendingAction != null) {
            // Dialog rows live in absolute coordinates plus the same rising offset the dialog renders
            // with — the modal is clickable where it visibly is. A leaving dialog swallows input. /
            // 弹层行按绝对坐标加同一上浮偏移；退场中的弹层吞掉输入。
            if (dialogClosing) return true;
            double dialogDy = visualOffset("dialog")[1];
            if (retireInput != null && retireInput.mouseClicked(x, y, button)) { setFocused(retireInput); return true; }
            Row hit = hitRow(dialogRows, x, y - dialogDy, 0, 0, height);
            if (hit != null) dialogAction(hit.action());
            return true;
        }
        if (button == 0 && startScrollDrag(x, y)) return true;
        if (searchField != null && searchField.visible && searchField.mouseClicked(x, y, button)) {
            setFocused(searchField); return true;
        }
        Input previous = getFocused() instanceof Input input ? input : null;
        for (Control control : controls) {
            if (control.input().visible && control.input().mouseClicked(x, y, button)) {
                if (previous != null && previous != control.input()) flushForm();
                setFocused(control.input()); return true;
            }
        }
        if (previous != null) flushForm();
        setFocused(null);
        if (searchField != null) searchField.setFocused(false);
        // Every hit test uses the zone's current frame offset — the exact same values the renderer
        // draws with — so an animated layer is clickable where it visibly is, not where it will end. /
        // 所有命中检测使用区域当前帧偏移——与渲染完全同一份值——动画中的层在其可见位置可点。
        double toolbarDy = visualOffset("toolbar")[1];
        if (layout.toolbarHit(toolbarRowCount, x, y - toolbarDy)) {
            Row hit = hitRow(toolbarRows, x, y - toolbarDy, 0, 0, layout.toolbarBottom());
            if (hit != null) toolbarAction(hit.action());
            return true;
        }
        double overlayDy = visualOffset("overlay")[1];
        if (overlay != null) {
            // A leaving overlay keeps painting but swallows input without acting on it. /
            // 退场中的覆盖层继续绘制但吞掉输入。
            if (overlayClosing) return true;
            if (layout.overlayHit(toolbarRowCount, x, y - overlayDy)) {
                if (x >= layout.overlayRight() - 20 && y - overlayDy < layout.overlayTop(toolbarRowCount) + 18) closeOverlay();
                else {
                    Row hit = hitRow(allOverlayRows(), x, y - overlayDy, overlayScroll(), overlayContentTop(), overlayViewBottom());
                    if (hit != null) overlayAction(hit);
                }
            } else closeOverlay();
            return true;
        }
        double treeDy = visualOffset("tree")[1];
        if (treeVisible() && layout.treeHit(treeContentHeight + 28, x, y - treeDy)) {
            // The header switch button opens the map library; the rows below it select objects. / 头部切换按钮打开地图库。
            int[] sw = navSwitchRect();
            if (x >= sw[0] && x < sw[0] + sw[2] && y - treeDy >= sw[1] && y - treeDy < sw[1] + sw[3]) {
                toggleOverlay("library");
                return true;
            }
            Row hit = hitRow(treeRows, x, y - treeDy, treeScroll, treeTop(), treeBottom());
            if (hit != null) {
                if (hit.selected() && hit.action().startsWith("select:")) return true;
                panelAction(hit, x);
            }
            return true;
        }
        double panelDy = visualOffset("panel")[1];
        if (inspectorVisible() && layout.sheetTabHit(panelFullHeight(), x, y - panelDy)) {
            panelOpen = false;
            rebuildPreservingInputs();
            return true;
        }
        if (inspectorVisible() && layout.inspectorHit(panelFullHeight(), x, y - panelDy)) {
            Row hit = hitRow(rows, x, y - panelDy, scroll, panelTop(), panelBottom());
            if (hit != null) panelAction(hit, x);
            return true;
        }
        if (!chromeHitCanvas(x, y)) {
            // A tap outside every drawn rectangle first folds any open narrow layer and still picks in
            // the world on the same gesture — the layer never eats clicks beyond its own rectangle. /
            // 点击落在所有绘制矩形之外：先收起展开的窄窗层，同一手势仍在世界中取点——层绝不吞掉自身矩形之外的点击。
            if (layout.narrow() && (navOpen || panelOpen)) {
                navOpen = false;
                panelOpen = false;
                rebuildPreservingInputs();
            }
            pickWorld(x, y, button);
        }
        return true;
    }

    /** World picking in the blank scene: the point or field under the cursor becomes the selection;
     * empty clicks keep everything as it is. / 空白场景中的世界取点。 */
    private void pickWorld(double x, double y, int button) {
        if (button != 0) return;
        MapEditPickTarget picked = MapEditWorldRenderer.pointAt(x / canvasZoom, y / canvasZoom);
        if (picked instanceof MapEditPickTarget.RoomSpawn point) {
            selection = new Selection.SpawnSel(point.roomIndex(), point.spawnIndex());
            revealSelection = true;
            // World picking always locates the point inside the tree: its room opens for this
            // navigation even when the user folded it before. / 世界取点恒在树中定位该点：
            // 即使用户此前折叠过，所属房间也为这次导航展开。
            folds().expand(point.roomIndex());
            if (geometry().narrow()) panelOpen = true;
        } else if (picked != null) {
            selection = new Selection.FieldSel(picked);
            scroll = 0;
            if (geometry().narrow()) panelOpen = true;
        } else return;
        navOpen = false;
        remember();
        rebuildPreservingInputs();
    }

    /** The row under the pointer in content coordinates, clipped to the viewport it scrolls in. The
     * scroll fraction is part of the position, exactly as the renderer paints it. / 指针下的行；
     * 滚动小数是位置的一部分，与渲染绘制完全一致。 */
    private @Nullable Row hitRow(List<Row> source, double x, double y, double scrolled, int viewTop, int viewBottom) {
        for (Row row : source) {
            double ry = viewTop + row.y() - scrolled;
            if (ry + row.h() < viewTop || ry > viewBottom) continue;
            if (x >= row.x() && x < row.x() + row.w() && y >= ry && y < ry + row.h()) return row;
        }
        return null;
    }

    private void dialogAction(String action) {
        switch (action) {
            case "dialog:cancel" -> cancelConfirmation();
            case "dialog:restore" -> {
                MapEditClientState.sendWorkspaceAction(MapEditWorkspaceActionC2SPacket.RECOVER);
                cancelConfirmation();
            }
            case "dialog:deleteRecovery" -> {
                MapEditClientState.sendWorkspaceAction(MapEditWorkspaceActionC2SPacket.DELETE_RECOVERY);
                cancelConfirmation();
            }
            case "dialog:discardContinue" -> {
                MapEditClientState.discardLocalChanges();
                if (MapEditClientState.workspaceMine() > 0) MapEditClientState.requestDiscardMine();
                runConfirmed();
            }
            case "dialog:confirm" -> {
                if (confirmationKind == 4) {
                    if (!retireWordMatches()) return;
                    MapEditClientState.startRetirementBatch(retirementTargets, retirementAcknowledgement);
                    cancelConfirmation();
                    return;
                }
                if (confirmationKind != 2 && !flushForm()) {
                    cancelConfirmation();
                    return;
                }
                if (confirmationKind == 0) {
                    MapEditClientState.sendSave();
                    // The continuation (switching maps, leaving) runs when the workspace acknowledges the save.
                    // 续操作在工作区确认保存后执行。
                    Runnable continuation = pendingAction;
                    MapEditClientState.setSaveContinuation(continuation);
                    pendingAction = null;
                    confirmation = null;
                    rebuildPreservingInputs();
                    return;
                }
                runConfirmed();
            }
            default -> { }
        }
    }

    private void toolbarAction(String action) {
        switch (action) {
            case "close" -> close();
            case "hide" -> {
                // The menu's hide entry shares the F7 fold: one step back into the world, everything
                // restorable through the next F7. / 菜单的隐藏入口与 F7 收起一致：一步回到世界。
                close();
            }
            case "objects" -> {
                // The narrow objects entry: toggles the drawer, always closing the sheet first — the two
                // layers are mutually exclusive. / 窄窗对象入口：切换抽屉，并先关闭底片——两层互斥。
                flushForm();
                navOpen = !navOpen;
                if (navOpen) {
                    panelOpen = false;
                    // A freshly appearing layer replays its own short entrance. / 新出现的层重播其短入场。
                    slateMotion.entries().reset("tree");
                    slateMotion.entries().ensure("tree");
                }
                remember();
                rebuildPreservingInputs();
            }
            case "inspect" -> {
                // The narrow inspect entry: toggles the bottom sheet, always closing the drawer first. /
                // 窄窗检查入口：切换底片，并先关闭抽屉。
                flushForm();
                panelOpen = !panelOpen;
                if (panelOpen) {
                    navOpen = false;
                    slateMotion.entries().reset("panel");
                    slateMotion.entries().ensure("panel");
                }
                remember();
                rebuildPreservingInputs();
            }
            case "library" -> toggleOverlay("library");
            case "browser" -> {
                flushForm();
                selection = null;
                remember();
                rebuildPreservingInputs();
            }
            case "preview" -> {
                MapEditClientState.togglePreview();
                rebuildPreservingInputs();
            }
            case "statusPill" -> {
                // The clickable summary resolves to its subject: invalid input simply opens the
                // inspector where the full untruncated error line lives; a validation problem jumps
                // straight to the first offender. / 可点摘要直达其对象：非法输入展开检查器——
                // 完整未截断的错误行就在那里；校验问题直接跳到第一个问题对象。
                if (!problems.isEmpty()) jumpToProblem(problems.getFirst());
                else if (inputError != null || badLobby()) {
                    if (geometry().narrow()) {
                        panelOpen = true;
                        navOpen = false;
                        slateMotion.entries().reset("panel");
                        slateMotion.entries().ensure("panel");
                    }
                    rebuildPreservingInputs();
                }
            }
            case "publicLobby" -> {
                // The public lobby's ready area is edited only outside a map session: inside one, the
                // entry first runs the ordinary leave flow (with its unsaved-changes dialog), and the
                // lobby objects appear on their own once the session is gone. / 公共准备区只在无地图会话
                // 时编辑：会话内此入口先走常规返回大厅流程（含未保存处理），会话结束后大厅对象自然出现。
                if (MapEditClientState.hasSession()) {
                    if (MapEditClientState.closeRetryAllowed()) {
                        Runnable returnToLobbyTools = () -> {
                            lobbyAreaAfterClose = true;
                            MapEditClientState.sendClose();
                        };
                        if (unsaved()) confirm(tr("workbench.leave"), returnToLobbyTools, 0);
                        else returnToLobbyTools.run();
                    }
                } else {
                    flushForm();
                    selection = new Selection.FieldSel(MapEditPickTarget.lobbyReadyArea());
                    scroll = 0;
                    remember();
                    rebuildPreservingInputs();
                }
            }
            case "simulation" -> toggleSimulation();
            case "stats" -> toggleOverlay("stats");
            case "maintenance" -> toggleOverlay("maintenance");
            case "manage" -> toggleOverlay("manage");
            case "mapMenu" -> toggleOverlay("more");
            case "save" -> {
                if (flushForm()) {
                    MapEditClientState.sendSave();
                    rebuildPreservingInputs();
                }
            }
            case "publish" -> {
                if (!flushForm() || !problems.isEmpty()) return;
                confirm(tr("workbench.publish"), () -> {
                    MapEditClientState.sendSave();
                    // Publishing a stale draft is worse than publishing nothing: the publish goes out only after
                    // the save is acknowledged. / 发布旧草稿比不发布更糟：保存确认后才发出发布。
                    MapEditClientState.setSaveContinuation(MapEditClientState::sendPublish);
                }, 1);
            }
            case "lobby" -> {
                if (!MapEditClientState.closeRetryAllowed()) return;
                if (unsaved()) confirm(tr("workbench.leave"), () -> MapEditClientState.sendClose(), 0);
                else MapEditClientState.sendClose();
            }
            default -> { }
        }
    }

    private void toggleOverlay(String which) {
        flushForm();
        overlay = Objects.equals(overlay, which) ? null : which;
        if ("maintenance".equals(overlay)) MapEditClientState.requestMaintenanceCatalog();
        // A modal overlay takes over the window; the narrow layers fold behind it without losing state. /
        // 模态覆盖层接管窗口；窄窗浮层在其后收起而不丢状态。
        if (overlay != null) navOpen = false;
        if (overlay != null) {
            // Every overlay open replays its own short entrance; the menu uses the faster channel. /
            // 每次打开覆盖层重播其短入场；更多菜单用更快通道。
            slateMotion.entries().reset("overlay");
            slateMotion.entries().ensure("overlay");
            if ("more".equals(overlay)) {
                slateMotion.menuOpen().snap(0);
                slateMotion.menuOpen().set(1);
            }
        }
        setFocused(null);
        rebuildPreservingInputs();
    }

    // Overlay exit motion: Slate closes menus over 100 ms. The layer keeps painting while it leaves
    // and stops accepting input at once; the frame loop drops the overlay key when the channel
    // settles. / 覆盖层退场动效：Slate 菜单关闭 100ms。退出期间继续绘制但立即停止接受输入，
    // 通道归位后帧循环丢弃覆盖层键。
    private final MapEditSlateMotion.Anim overlayCloseMotion = MapEditSlateMotion.Anim.of(0, 100);
    private boolean overlayClosing;

    private void closeOverlay() {
        flushForm();
        if (overlay != null) {
            overlayClosing = true;
            overlayCloseMotion.set(1);
            return;
        }
        rebuildPreservingInputs();
    }

    /** Drops a finished exit; called once per frame so content never rebuilds mid-animation. /
     * 丢弃已完成的退场；每帧调用一次，内容绝不在动画中途重建。 */
    private void finishOverlayClose() {
        if (!overlayClosing || overlayCloseMotion.active()) return;
        overlayClosing = false;
        overlay = null;
        overlayCloseMotion.snap(0);
        rebuildPreservingInputs();
    }

    private void overlayAction(Row hit) {
        String action = hit.action();
        if (action.startsWith("voteToggle:")) {
            Identifier map = Identifier.of(action.substring("voteToggle:".length()));
            var entry = MapEditClientState.mapEntry(map);
            if (entry != null) MapEditClientState.sendVoteAvailability(map, entry.info().getBoolean("voteClosed"));
            rebuildPreservingInputs();
            return;
        }
        if (action.startsWith("libraryGroup:")) {
            int group = Integer.parseInt(action.substring("libraryGroup:".length()));
            GROUP_OPEN[group] = !GROUP_OPEN[group];
            rebuildPreservingInputs();
            return;
        }
        if (action.startsWith("library:")) {
            Identifier mapId = Identifier.of(action.substring("library:".length()));
            requestMap(mapId);
            return;
        }
        if (action.startsWith("maintenanceSelect:")) {
            MapEditClientState.toggleRetirementSelection(Identifier.of(action.substring("maintenanceSelect:".length())));
            rebuildPreservingInputs();
            return;
        }
        if (action.startsWith("maintenanceTarget:")) {
            MapEditClientState.selectMaintenanceTarget(Identifier.of(action.substring("maintenanceTarget:".length())));
            rebuildPreservingInputs();
            return;
        }
        if (action.startsWith("moreAction:")) {
            String target = action.substring("moreAction:".length());
            if (target.equals("stats") || target.equals("maintenance") || target.equals("manage") || target.equals("voting")) {
                overlay = target;
                if ("maintenance".equals(target)) MapEditClientState.requestMaintenanceCatalog();
                rebuildPreservingInputs();
            } else {
                overlay = null;
                toolbarAction(target);
            }
            return;
        }
        switch (action) {
            case "removeSelectedPoint" -> requestPointRemoval();
            case "statsTypes" -> {
                statsTypesOpen = !statsTypesOpen;
                rebuildPreservingInputs();
            }
            case "rescan" -> {
                if (!MapEditClientState.hasSession() || MapEditClientState.workspaceStatsLoading()) return;
                lastStatsRequest = System.nanoTime();
                MapEditClientState.sendWorkspaceAction(MapEditWorkspaceActionC2SPacket.STATS);
            }
            case "maintenanceScan" -> MapEditClientState.sendMaintenance(MapEditClientState.MAINTENANCE_SCAN, "");
            case "maintenanceInspect" -> MapEditClientState.sendMaintenance(MapEditClientState.MAINTENANCE_INSPECT_SOURCE, "");
            case "maintenanceSelectAll", "maintenanceClearSelection" -> {
                MapEditClientState.selectAllRetirementTargets(action.equals("maintenanceSelectAll"));
                rebuildPreservingInputs();
            }
            case "maintenanceRetire" -> {
                var selected = MapEditClientState.retirementSelection();
                confirmRetirement(selected.isEmpty() ? List.of(MapEditClientState.maintenanceMap()) : selected);
            }
            case "maintenanceRetireAcknowledged" -> confirmAcknowledgedRetirement();
            case "maintenanceRetry" -> confirmRetirement(MapEditClientState.retirementBatch().failedTargets().stream()
                    .filter(MapEditClientState::sourceSelectable).toList());
            case "maintenanceRefreshSources" -> { MapEditClientState.requestMaintenanceCatalog(); rebuildPreservingInputs(); }
            case "maintenanceCompleted" -> { maintenanceCompletedExpanded = !maintenanceCompletedExpanded; rebuildPreservingInputs(); }
            case "maintenanceLegacy" -> { maintenanceLegacyExpanded = !maintenanceLegacyExpanded; rebuildPreservingInputs(); }
            case "discardMine" -> confirm(tr("workbench.discard"), () -> {
                formEdited = false;
                inputError = null;
                if (MapEditClientState.workspaceMine() > 0) MapEditClientState.requestDiscardMine();
                else MapEditClientState.discardLocalChanges();
            }, 2);
            case "recoverRestore" -> {
                MapEditClientState.sendWorkspaceAction(MapEditWorkspaceActionC2SPacket.RECOVER);
                closeOverlay();
            }
            case "recoverDelete" -> confirm(tr("recovery.message"), () -> {
                MapEditClientState.sendWorkspaceAction(MapEditWorkspaceActionC2SPacket.DELETE_RECOVERY);
            }, 2);
            case "resetPublished" -> confirm(tr("reset.confirm"), () -> MapEditClientState.sendResetPublished(), 2);
            default -> { }
        }
    }

    private void requestPointRemoval() {
        if (!flushForm() || !(selection instanceof Selection.SpawnSel spawn) || MapEditClientState.working() == null) return;
        var room = MapEditConfig.room(MapEditClientState.working(), spawn.room());
        if (room == null || spawn.spawn() >= room.spawnPoints().size()) return;
        var expected = room.spawnPoints().get(spawn.spawn());
        var expectedMap = MapEditClientState.sessionMap();
        confirm(tr("workbench.remove_point_confirm", spawn.spawn() + 1), () -> {
            if (!Objects.equals(expectedMap, MapEditClientState.sessionMap()) || MapEditClientState.working() == null) return;
            var current = MapEditConfig.room(MapEditClientState.working(), spawn.room());
            if (current == null || spawn.spawn() >= current.spawnPoints().size() || !expected.equals(current.spawnPoints().get(spawn.spawn()))) {
                inputError = tr("workbench.point_changed").getString(); return;
            }
            var points = new ArrayList<>(current.spawnPoints()); points.remove(spawn.spawn());
            int max = current.maxPlayers() == current.spawnPoints().size() ? points.size() : current.maxPlayers();
            replaceRoom(spawn.room(), new MapEditConfig.Room(points, max, current.name()));
            formStash.remove(formIdentity()); formEdited = false; overlay = null;
            selection = new Selection.RoomSel(spawn.room()); remember();
        }, 2);
    }

    private void panelAction(Row hit, double x) {
        String action = hit.action();
        if (action.startsWith("voteToggle:")) { overlayAction(hit); return; }
        if (action.startsWith("problem:")) {
            // A problem row in the inspector jumps exactly like the capsule summary does. /
            // 检查器中的问题行与顶部摘要同一跳转行为。
            int index = Integer.parseInt(action.substring("problem:".length()));
            if (index >= 0 && index < problems.size()) jumpToProblem(problems.get(index));
            return;
        }
        if (action.startsWith("toggleRoom:")) {
            // Folding is pure presentation: no form commit, no network, no selection or scroll change. /
            // 折叠纯表现：不提交表单、不发网络、不动选中与滚动。
            folds().toggle(Integer.parseInt(action.substring("toggleRoom:".length())), relevantRoom());
            remember();
            rebuildPreservingInputs();
            return;
        }
        if (action.equals("mapLibrary") || action.equals("mapVersions") || action.equals("mapStats") || action.equals("mapFiles")) {
            toggleOverlay(switch (action) { case "mapLibrary" -> "library"; case "mapVersions" -> "manage"; case "mapStats" -> "stats"; default -> "maintenance"; });
            return;
        }
        // The inline teleport segment of a spawn row activates instead of the row body when the click lands on it.
        // 落点行的行内传送段在点击落在其上时代替行主体激活。
        if (hit.inline() != null && hit.action().startsWith("select:spawn:") && x >= hit.x() + hit.w() - 34) {
            if (canNavigate()) {
                String[] parts = action.split(":");
                MapEditClientState.sendNavigate(new MapEditPickTarget.RoomSpawn(
                        Integer.parseInt(parts[2]), Integer.parseInt(parts[3])));
            }
            return;
        }
        // Navigation never gates on the form: valid input auto-commits in the attempt, invalid input stays
        // visible with its error and simply never writes. / 导航不因表单受阻：有效输入在尝试中自动提交，
        // 无效输入带着错误留在原地，只是不落盘。
        if (action.startsWith("select:room:")) {
            flushForm();
            int index = Integer.parseInt(action.substring("select:room:".length()));
            selection = new Selection.RoomSel(index);
            // Selecting a room by name reveals its rows: the fold opens for this navigation without
            // erasing the user's other explicit fold marks. / 按名称选中房间即展开其行。
            folds().expand(index);
        } else if (action.startsWith("select:spawn:")) {
            flushForm();
            String[] parts = action.split(":");
            int roomIndex = Integer.parseInt(parts[2]), pointIndex = Integer.parseInt(parts[3]);
            boolean wasExpanded = selection instanceof Selection.SpawnSel selected && selected.room() == roomIndex && selected.spawn() == pointIndex;
            selection = wasExpanded ? new Selection.RoomSel(roomIndex) : new Selection.SpawnSel(roomIndex, pointIndex);
            revealSelection = !wasExpanded;
            folds().expand(roomIndex);
        } else if (action.equals("select:map")) {
            flushForm(); selection = null; scroll = 0;
        } else if (action.equals("select:readyArea")) {
            // Lobby configuration is only editable outside a map session: the tree never offers this
            // row during one, and the action refuses defensively even if a stale row survived a rebuild.
            // 大厅配置只在无地图会话时可编辑：会话内对象树绝不提供此行；即使陈旧的行躲过重建，
            // 动作也防御性拒绝。
            if (MapEditClientState.hasSession()) return;
            flushForm();
            selection = new Selection.FieldSel(MapEditPickTarget.lobbyReadyArea());
        } else if (action.equals("select:playArea")) {
            flushForm();
            selection = new Selection.FieldSel(MapEditPickTarget.playArea());
        } else if (action.equals("select:spawnPos")) {
            flushForm();
            selection = new Selection.FieldSel(MapEditPickTarget.spawnPos());
        } else if (action.equals("select:spectatorSpawnPos")) {
            flushForm();
            selection = new Selection.FieldSel(MapEditPickTarget.spectatorSpawnPos());
        } else {
            switch (action) {
                case "back" -> {
                    flushForm();
                    if (selection instanceof Selection.SpawnSel spawn) selection = new Selection.RoomSel(spawn.room());
                    else selection = null;
                }
                case "addRoom" -> {
                    flushForm();
                    if (MapEditClientState.working() == null) return;
                    var rooms = new ArrayList<>(MapEditConfig.rooms(MapEditClientState.working()));
                    rooms.add(new MapEditConfig.Room(List.of(), 1, null));
                    MapEditConfig.writeRooms(MapEditClientState.working(), rooms);
                    MapEditClientState.markDirty();
                    selection = new Selection.RoomSel(rooms.size() - 1);
                }
                case "teleport" -> {
                    if (target != null && canNavigate()) MapEditClientState.sendNavigate(target);
                    return;
                }
                case "captureHere" -> {
                    flushForm();
                    if (target == null || client == null) return;
                    if (!canPick(target.scope() == MapEditPickTarget.Scope.LOBBY)) return;
                    MapEditClientState.capturePoseNow(target, client);
                }
                case "pick" -> {
                    flushForm();
                    if (target == null || client == null) return;
                    if (!canPick(target.scope() == MapEditPickTarget.Scope.LOBBY)) return;
                    remember();
                    MapEditClientState.armPick(target);
                    MapEditClientState.setDrawerWanted(false);
                    client.setScreen(null);
                    return;
                }
                case "pointOptions" -> { toggleOverlay("point"); return; }
                case "removeSpawn" -> { requestPointRemoval(); return; }
                default -> {
                    if (action.startsWith("removeRoom:")) {
                        int index = Integer.parseInt(action.substring("removeRoom:".length()));
                        flushForm();
                        confirm(tr("workbench.remove_room"), () -> {
                            NbtCompound config = MapEditClientState.working();
                            if (config == null) return;
                            var rooms = new ArrayList<>(MapEditConfig.rooms(config));
                            if (index < 0 || index >= rooms.size()) return;
                            rooms.remove(index);
                            MapEditConfig.writeRooms(config, rooms);
                            MapEditClientState.markDirty();
                            // The fold memory shifts down with the rooms after the removed one, so a
                            // user's explicit fold never reopens the wrong room. / 折叠记忆随房间下移，
                            // 显式折叠绝不套到错误房间上。
                            folds().removeRoom(index);
                            selection = null;
                        }, 2);
                        return;
                    }
                    if (action.startsWith("addSpawnHere:")) {
                        int index = Integer.parseInt(action.substring("addSpawnHere:".length()));
                        flushForm();
                        if (client == null || !canPick(false)) return;
                        MapEditClientState.capturePoseNow(new MapEditPickTarget.RoomSpawn(index, MapEditPickTarget.RoomSpawn.ADD_SPAWN), client);
                    } else if (action.startsWith("addSpawnPick:")) {
                        int index = Integer.parseInt(action.substring("addSpawnPick:".length()));
                        flushForm();
                        if (client == null || !canPick(false)) return;
                        remember();
                        MapEditClientState.armPick(new MapEditPickTarget.RoomSpawn(index, MapEditPickTarget.RoomSpawn.ADD_SPAWN));
                        MapEditClientState.setDrawerWanted(false);
                        client.setScreen(null);
                        return;
                    }
                }
            }
        }
        remember();
        rebuildPreservingInputs();
    }

    private void jumpToProblem(MapEditValidation.Problem issue) {
        // Jumping to a problem opens the narrow sheet so the offending object is actually visible. /
        // 跳转问题时展开窄窗底片，让问题对象真实可见。
        panelOpen = true;
        navOpen = false;
        overlay = null;
        if (issue.roomIndex() >= 0) {
            selection = issue.spawnIndex() < 0 ? new Selection.RoomSel(issue.roomIndex())
                    : new Selection.SpawnSel(issue.roomIndex(), issue.spawnIndex());
            // The problem jump is a navigation: the owning room opens so the offending object is
            // actually visible in the tree. / 问题跳转是导航：所属房间展开让问题对象真实可见。
            folds().expand(issue.roomIndex());
        } else {
            selection = new Selection.FieldSel("spawnPos".equals(issue.field()) ? MapEditPickTarget.spawnPos()
                    : "spectatorSpawnPos".equals(issue.field()) ? MapEditPickTarget.spectatorSpawnPos() : MapEditPickTarget.playArea());
        }
        scroll = 0;
        remember();
        rebuildPreservingInputs();
    }

    private void toggleSimulation() {
        if (!flushForm()) return;
        boolean enable = !MapEditClientState.simulating();
        Runnable action = () -> {
            MapEditClientState.sendSimulation(enable);
            rebuildPreservingInputs();
        };
        if (enable) confirm(tr("drawer.simulation_confirm"), action, 2);
        else action.run();
    }

    private void requestMap(Identifier mapId) {
        if (mapId.equals(MapEditClientState.sessionMap())) {
            closeOverlay();
            return;
        }
        Runnable action = () -> {
            remember();
            inputError = null;
            overlay = null;
            MapEditClientState.sendOpen(mapId);
        };
        if (unsaved()) confirm(tr("workbench.switch_map"), action, 0);
        else {
            action.run();
            rebuildPreservingInputs();
        }
    }

    /** Queue one automatic scan per statistics-open session state; manual rescans share the cooldown. / 自动扫描节流。 */
    private void maybeScanStats() {
        if (!("stats".equals(overlay) || selection == null && overlay == null) || !MapEditClientState.hasSession() || MapEditClientState.workspaceStats() != null
                || MapEditClientState.workspaceStatsLoading() || MapEditClientState.workspaceStatsError() != null) return;
        long now = System.nanoTime();
        if (now - lastStatsRequest < 5_000_000_000L) return;
        lastStatsRequest = now;
        MapEditClientState.sendWorkspaceAction(MapEditWorkspaceActionC2SPacket.STATS);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        x *= canvasZoom; y *= canvasZoom;
        if (pendingAction != null) return true;
        // The wheel feeds the shared scroll entry with continuous targets; the channels ease the
        // positions over Slate's 180 ms. Hit zones again use the current frame offsets. /
        // 滚轮向共用入口写入连续目标；通道按 Slate 180ms 缓动位置。命中区同样使用当前帧偏移。
        double overlayDy = visualOffset("overlay")[1];
        if (overlay != null && !overlayClosing && geometry().overlayHit(toolbarRowCount, x, y - overlayDy)) {
            scrollTo("overlay", overlayScrollChannel.target() - vertical * 24, false);
            return true;
        }
        double treeDy = visualOffset("tree")[1];
        if (treeVisible() && geometry().treeHit(treeContentHeight + 28, x, y - treeDy)) {
            scrollTo("tree", treeScrollChannel.target() - vertical * 24, false);
            return true;
        }
        double panelDy = visualOffset("panel")[1];
        if (inspectorVisible() && geometry().inspectorHit(panelFullHeight(), x, y - panelDy)) {
            scrollTo("panel", panelScrollChannel.target() - vertical * 24, false);
            return true;
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (pendingAction != null) {
            // A leaving dialog is inert: keys never restart or re-fire it. / 退场中的弹层不再响应按键。
            if (dialogClosing) return true;
            if (key == GLFW.GLFW_KEY_ESCAPE) { cancelConfirmation(); return true; }
            if (retireInput != null && retireInput.isFocused()) { retireInput.keyPressed(key, scanCode, modifiers); return true; }
            return super.keyPressed(key, scanCode, modifiers);
        }
        // F7 folds the tools back into the world in one step: the editing session, inputs, scroll and
        // selection survive in the cached screen, and the next F7 restores everything through the
        // existing reopen path. / F7 一步把工具收进世界：会话、输入、滚动与选中存于缓存界面，
        // 下一次 F7 经既有重开路径完整恢复。
        if (MapEditClient.drawerKeyMatches(key, scanCode)) { close(); return true; }
        if (key == GLFW.GLFW_KEY_S && hasControlDown()) {
            if (flushForm()) { MapEditClientState.sendSave(); rebuildPreservingInputs(); }
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (getFocused() instanceof Input input) {
            input.setText(input.appliedValue);
            formEdited = controls.stream().anyMatch(control -> !control.input().getText().equals(control.input().appliedValue));
            inputError = null; setFocused(null); return true;
        }
        if (getFocused() instanceof TextFieldWidget) { setFocused(null); return true; }
            if (overlay != null) { closeOverlay(); return true; }
            if (geometry().narrow() && (navOpen || panelOpen)) {
                // Escape folds the open narrow layer before it folds the tools themselves. / Esc 先收起展开的窄窗层。
                navOpen = false;
                panelOpen = false;
                rebuildPreservingInputs();
                return true;
            }
            close(); return true;
        }
        if (searchField != null && searchField.isFocused()) { searchField.keyPressed(key, scanCode, modifiers); return true; }
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && getFocused() instanceof Input) {
            if (flushForm()) rebuildPreservingInputs(); return true;
        }
        if ((key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN) && getFocused() instanceof Input input
                && (numbers.contains(input) || input == capacity)) {
            try {
            java.math.BigDecimal step = input == capacity ? java.math.BigDecimal.ONE
                    : hasShiftDown() ? java.math.BigDecimal.TEN : hasAltDown() ? new java.math.BigDecimal("0.1") : java.math.BigDecimal.ONE;
            java.math.BigDecimal next = new java.math.BigDecimal(input.getText().trim()).add(key == GLFW.GLFW_KEY_UP ? step : step.negate());
            input.setText(next.stripTrailingZeros().toPlainString());
                if (flushForm()) rebuildPreservingInputs();
            } catch (NumberFormatException ignored) { inputError = tr("workbench.invalid_number").getString(); }
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (pendingAction != null && retireInput != null && retireInput.isFocused()) {
            return retireInput.charTyped(chr, modifiers);
        }
        if (searchField != null && searchField.isFocused() && searchField.charTyped(chr, modifiers)) return true;
        return super.charTyped(chr, modifiers);
    }

    @Override
    public void close() {
        if (pendingAction != null) {
            cancelConfirmation();
            return;
        }
        // Folding the tools is a single step back into the world: valid input auto-commits in the
        // attempt, invalid input stays unwritten and the tools fold away anyway — a mistyped number
        // must never hold the screen hostage. The cached screen keeps the session, the inputs, the
        // scroll positions and the selection, so the next F7 restores everything through the existing
        // reopen path. / 收起工具是一步回到世界：有效输入在尝试中自动提交；无效输入不落盘，工具照常收起——
        // 一个输错的数字绝不能挟持界面。缓存界面保留会话、输入、滚动与选中，下一次 F7 经既有重开路径全部恢复。
        flushForm();
        remember();
        MapEditClientState.setDrawerWanted(false);
        if (client != null) client.setScreen(null);
    }

    // ------------------------------------------------------------- server notifications

    public void onOpenFailed(@Nullable String error) {
        inputError = error;
        rebuildPreservingInputs();
    }

    public void onMapsUpdated() {
        if (pendingAction == null) rebuildPreservingInputs();
    }

    public void onMaintenanceUpdated() {
        if (pendingAction == null) rebuildPreservingInputs();
    }

    /** The server confirmed the reset: inputs describing the pre-reset world retire with it, stashes included. / 重置确认后表单与 stash 一起退场。 */
    public void onResetFinished() {
        formEdited = false;
        inputError = null;
        formStash.clear();
        if (pendingAction == null) rebuild();
    }

    public void onWorkspaceUpdated() {
        if (pendingAction == null && MapEditClientState.workspaceRecovery() && !recoveryDismissed
                && MapEditClientState.hasSession()) {
            openRecoveryDialog();
        }
        if (pendingAction == null) rebuildPreservingInputs();
    }

    /** Retain the lobby inspector only after its map-close acknowledgement. / 收到地图关闭确认后，按入口意图保留大厅检查器。 */
    static @Nullable MapEditScreen reopenLobbyAfterClose() {
        // Dimension transfer may already have replaced currentScreen before the close ACK arrives.
        // 切维度可能先于关闭确认替换currentScreen，因此从既有缓存读取入口意图。
        if (cached == null || !cached.lobbyAreaAfterClose || MapEditClientState.lobby() == null) return null;
        cached.onStateUpdated();
        return cached;
    }
    public void onStateUpdated() {
        if (!Objects.equals(boundMap, MapEditClientState.sessionMap())) {
            bindMap();
            if (lobbyAreaAfterClose && !MapEditClientState.hasSession() && MapEditClientState.lobby() != null) {
                // The close the public-lobby entry waited for actually finished: the lobby objects are
                // back in the tree, so the ready area selects itself instead of making the user hunt. /
                // 公共大厅入口等待的返回真正完成：大厅对象已回到对象树，自动选中准备区。
                lobbyAreaAfterClose = false;
                selection = new Selection.FieldSel(MapEditPickTarget.lobbyReadyArea());
                scroll = 0;
                remember();
            }
            rebuild();
        } else if (pendingAction == null) {
            rebuildPreservingInputs();
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private static String decimal(double value) {
        return Double.isFinite(value) ? java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString() : Double.toString(value);
    }


    /**
     * One validation problem in user language: the owning room by its real name (falling back to the
     * numbered "room N" only when unnamed), the spawn as its one-based ordinal, then the localized
     * problem itself — never internal zero-based indices with # sigils and never a raw translation key.
     * 用户语言描述一个校验问题：所属房间用真实名称（未命名才回退到编号的"房间 N"），落点用从 1 开始
     * 的序号，然后是本地化的问题本身——绝不暴露内部零基下标与 # 符号，也绝不裸露翻译键。
     */
    private String describeProblem(MapEditValidation.Problem problem) {
        String reason = tr("problem." + problem.key()).getString();
        if (problem.field() != null) return tr("problem.describe", tr("field." + problem.field()).getString(), reason).getString();
        String roomName = null;
        NbtCompound config = MapEditClientState.working();
        var room = config == null ? null : MapEditConfig.room(config, problem.roomIndex());
        if (room != null && room.name() != null && !room.name().isBlank()) roomName = room.name();
        if (roomName == null) roomName = tr("panel.object.room", problem.roomIndex() + 1).getString();
        String object = problem.spawnIndex() < 0 ? roomName
                : tr("problem.object_spawn", roomName, problem.spawnIndex() + 1).getString();
        return tr("problem.describe", object, reason).getString();
    }

    private void drawText(DrawContext context, Text text, int x, int y, int color, int maxWidth) {
        if (maxWidth <= 0) return;
        String s = text.getString();
        if (textRenderer.getWidth(s) > maxWidth) {
            s = textRenderer.trimToWidth(s, Math.max(0, maxWidth - textRenderer.getWidth("…"))) + "…";
        }
        drawStableText(context, s, x, y, color, false);
    }

        private void alignTextPixels(DrawContext context, int x, int y) {
            var matrix = context.getMatrices().peek().getPositionMatrix();
            double density = client.getWindow().getScaleFactor();
            double px = x * matrix.m00() + matrix.m30(), py = y * matrix.m11() + matrix.m31();
            context.getMatrices().translate((float) ((MapEditSlateMotion.snapPixel(px, density) - px) / matrix.m00()),
                    (float) ((MapEditSlateMotion.snapPixel(py, density) - py) / matrix.m11()), 0);
        }

        private int drawStableText(DrawContext context, String text, int x, int y, int color, boolean shadow) {
            if (!MapEditSlateMotion.textVisible(color)) return 0;
            context.getMatrices().push();
            try { alignTextPixels(context, x, y); return context.drawText(textRenderer, text, x, y, color, shadow); }
            finally { context.getMatrices().pop(); }
        }

        private int drawStableText(DrawContext context, net.minecraft.text.OrderedText text, int x, int y, int color, boolean shadow) {
            if (!MapEditSlateMotion.textVisible(color)) return 0;
            context.getMatrices().push();
            try { alignTextPixels(context, x, y); return context.drawText(textRenderer, text, x, y, color, shadow); }
            finally { context.getMatrices().pop(); }
        }

    // ------------------------------------------------------------- widgets

    /**
     * The vanilla text widget keeps its full editing behavior — focus, cursor, selection, precision,
     * Enter/Escape and arrow stepping are untouched. Its surface follows Slate's input spec: recessed
     * bg2 fill transitioning toward surface on hover and focus, a focus ring easing toward the brass
     * accent over 160 ms, an error ring while invalid input is pending. Both channels key on the form
     * identity so rebuilt instances continue mid-flight. The widget's integer position carries only the
     * integer part of the zone entrance and the scroll; the renderer adds the remaining fraction
     * through one matrix translation — the exact same remainder hit tests subtract — so the box, its
     * text and the rows around it move as one continuous position instead of stepping apart. /
     * 原生文本控件保持完整编辑行为——焦点、光标、选区、精度、回车/Esc 与步进原样不动。表面按 Slate
     * 输入规格：bg2 内凹底在 hover/focus 向 surface 过渡，焦点环 160ms 内渐变为黄铜 accent，待决非法
     * 输入显示错误环；两条通道按表单身份键控，重建的实例中途续走。控件的整数坐标只承载区域入场与
     * 滚动的整数部分；渲染器经一层矩阵平移补上剩余小数——命中检测减去的正是同一份余量——因此框、
     * 文字与周围的行作为一个连续位置移动，绝不各自踏步分离。
     */
    private final class Input extends TextFieldWidget {
        private String appliedValue = "";
        // The chrome zone this input animates with; panel inputs also share the scroll fraction. /
        // 输入所属动效区域；检查器输入还共享滚动小数。
        String inputZone = "panel";
        boolean formErrorRing = true;
        Input(int x, int y, int w, Text label) {
            this(x, y, w, 20, label);
        }

        Input(int x, int y, int w, int h, Text label) {
            super(MapEditScreen.this.textRenderer, x, y, w, h, label);
            setDrawsBackground(false); setEditableColor(TEXT); setUneditableColor(DIM);
        }

        /** The stable channel key of this field inside its own form. / 字段在所属表单内的稳定通道键。 */
        private String channelKey() {
            return "input|" + formIdentity() + "|" + getMessage().getString();
        }

        /** Share the full content offset, then snap the native raster to the same physical grid. / 共用完整内容偏移，并对齐相同物理像素网格。 */
        private double inputFraction() {
            double off = MapEditSlateMotion.contentOffset(zoneOffsetY(inputZone), "panel".equals(inputZone) ? scroll : 0);
            double y = getY() + off - Math.floor(off);
            return MapEditSlateMotion.snapPixel(y, client.getWindow().getScaleFactor() / canvasZoom) - getY();
        }

        @Override public int getInnerWidth() { return Math.max(0, getWidth() - 6); }

        @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
            // The acceptance window shifts by the same fraction the rendering adds, so the clickable
            // box is exactly the visible one. / 接受窗口按渲染加上的同一份小数平移，可点范围恰为可见范围。
            return super.mouseClicked(mouseX, mouseY - inputFraction(), button);
        }

        @Override public void onClick(double mouseX, double mouseY) {
            super.onClick(mouseX - 3, mouseY - (height - textRenderer.fontHeight) / 2.0);
        }

        @Override public void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
            double fraction = inputFraction();
            boolean hovered = mouseX >= getX() && mouseX < getX() + width && mouseY - fraction >= getY() && mouseY - fraction < getY() + height;
            String hoverKey = channelKey() + "|h";
            slateMotion.hovers().target(hoverKey, hovered);
            double hoverT = slateMotion.hovers().value(hoverKey);
            // The focus channel shares the hover machinery at its own Slate duration: retargeting
            // mid-flight continues from the current eased value. / 焦点通道共用 hover 机制但用 Slate 焦点时长。
            String focusKey = channelKey() + "|f";
            slateMotion.hovers().target(focusKey, isFocused(), 160);
            double focusT = slateMotion.hovers().value(focusKey);
            int fill = MapEditSlateMotion.mix(FIELD, SURFACE, Math.max(hoverT * 0.6, focusT));
            // One translation covers the fill, the ring and the text: the whole input rides the
            // remainder of its zone and scroll. / 一层平移覆盖填充、描边与文字：整个输入随区域与滚动余量移动。
            context.getMatrices().push();
            context.getMatrices().translate(0, (float) fraction, 0);
            rounded(context, getX(), getY(), width, height, 3, fill);
            if (formErrorRing && inputError != null) {
                // Invalid input carries the danger ring instead of the neutral or focus border. /
                // 非法输入显示危险环。
                MapEditSurface.stroke(context, getX(), getY(), width, height, 3, ERROR);
            } else if (focusT > 0.01) {
                MapEditSurface.stroke(context, getX(), getY(), width, height, 3,
                        MapEditSlateMotion.mix(EDGE, ACCENT, focusT));
            } else {
                MapEditSurface.stroke(context, getX(), getY(), width, height, 3, 0x80333333);
            }
            context.enableScissor(getX() + 2, getY() + 1 + (int) Math.round(fraction), getX() + width - 2, getY() + height - 1 + (int) Math.round(fraction));
            context.getMatrices().push();
            int offset = (height - textRenderer.fontHeight) / 2;
            context.getMatrices().translate(3, offset, 0);
            super.renderWidget(context, mouseX - 3, (int) Math.round(mouseY - offset - fraction), delta);
            context.getMatrices().pop(); context.disableScissor();
            context.getMatrices().pop();
        }
    }
}
