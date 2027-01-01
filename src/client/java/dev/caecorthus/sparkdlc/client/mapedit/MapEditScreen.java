package dev.caecorthus.sparkdlc.client.mapedit;

import dev.caecorthus.sparkdlc.mapedit.MapEditConfig;
import dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig;
import dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment;
import dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField;
import dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration;
import dev.caecorthus.sparkdlc.mapedit.MapEditSpawnPoint;
import dev.caecorthus.sparkdlc.mapedit.MapEditValidation;
import dev.caecorthus.sparkdlc.mapedit.MapSelectionSettings;
import dev.caecorthus.sparkdlc.mapedit.MapRules;
import dev.caecorthus.sparkdlc.mapedit.MapStructures;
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
import net.minecraft.util.math.Vec3d;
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
    // Pure-presentation fold memory of the task inspector's four sections, shared across screens like
    // the statistics fold: sections start expanded, a fold never touches the form or the document. /
    // 任务检查器四节区的纯表现折叠记忆，与统计折叠一样跨界面共享：节区默认展开，折叠绝不触碰表单或文档。
    private static final java.util.Set<String> TASK_SECTIONS_CLOSED = new java.util.HashSet<>();
    // The task type whose reward editor is currently expanded inside the refresh-and-rewards section;
    // null or an unknown value collapses the editor without losing any stored configuration. /
    // 刷新与奖励节区内当前展开奖励编辑器的任务类型；null 或未知值收起编辑器而不丢任何已存配置。
    private static @Nullable String rewardEditorTask;

    /** What the inspector currently edits; null shows the browser of everything selectable. / 检查器当前编辑的对象。 */
    private sealed interface Selection {
        record RoomSel(int room) implements Selection { }
        record SpawnSel(int room, int spawn) implements Selection { }
        record FieldSel(MapEditPickTarget target) implements Selection { }
        record EnvironmentSel() implements Selection { }
        record ScenerySel(@Nullable String clipId) implements Selection { }
        record StructureSel(int slot, int variant) implements Selection { }
        record TasksSel() implements Selection { }
        /** The role/trait availability lists — per-map inside a session, shared global in the lobby scope. / 身份/词条可用性清单——会话内按图，大厅范围共享全局。 */
        record SelectionSel(boolean lobby) implements Selection { }
        /** The shared lobby's round rules. / 共享大厅的对局规则。 */
        record LobbyRulesSel() implements Selection { }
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
                       @Nullable MapEditIcons.Icon icon, @Nullable Text hint, @Nullable Boolean switchState) {
        Row(int y, int h, Text text, @Nullable Text inline, String action, boolean selected, int x, int w) {
            this(y, h, text, inline, action, selected, x, w, null, null, null);
        }

        Row withIcon(MapEditIcons.Icon icon, Text hint) {
            return new Row(y, h, text, inline, action, selected, x, w, icon, hint, switchState);
        }

        /** Marks the row as a binary switch: the state text right-aligns and a small pill follows it. /
         * 标记为二元开关行：状态文字右对齐并跟随一个小开关丸。 */
        Row asSwitch(boolean on) {
            return new Row(y, h, text, inline, action, selected, x, w, icon, hint, on);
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
    private boolean recoveryDismissed, autoOpened, legacySceneryOpen;
    private double scroll, libraryScroll, statsScroll, maintenanceScroll, importsScroll, manageScroll, moreScroll;
    private @Nullable String inputError;
    private final List<Caption> captions = new ArrayList<>();
    private final List<Section> panelSections = new ArrayList<>(), treeSections = new ArrayList<>();
    private final List<Caption> treeCaptions = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private final List<Control> controls = new ArrayList<>();
    private final List<Input> numbers = new ArrayList<>();
    private @Nullable Input roomName, capacity, sceneryName;
    private List<MapStructures.Slot> structureSlots = List.of();
    private @Nullable Input structureWeight;
    private final Map<String, Input> sceneryInputs = new HashMap<>();
    private final Map<MapEditEnvironment.NumberField, Input> environmentNumbers = new java.util.EnumMap<>(MapEditEnvironment.NumberField.class);
    private final Map<MapEditEnvironment.SoundField, Input> environmentSounds = new java.util.EnumMap<>(MapEditEnvironment.SoundField.class);
    private final Map<MapTaskConfiguration.NumberField, Input> taskNumbers = new java.util.EnumMap<>(MapTaskConfiguration.NumberField.class);
    /** The round-rule inputs of the page on screen (map properties or lobby rules). / 当前页的对局规则输入。 */
    private final Map<MapRules.Field, Input> ruleNumbers = new java.util.EnumMap<>(MapRules.Field.class);
    private final Map<String, Input> ruleTexts = new java.util.HashMap<>();
    private @Nullable Input botCountInput, effectFilter;
    private int botCount = 8;
    private String effectQuery = "";
    private record EffectFields(Identifier id, Input level, @Nullable Input seconds) { }
    private final List<EffectFields> effectFields = new ArrayList<>();
    private final Map<dev.caecorthus.sparkdlc.mapedit.MapPlayerSettings.Field, Input> playerNumbers =
            new java.util.EnumMap<>(dev.caecorthus.sparkdlc.mapedit.MapPlayerSettings.Field.class);
    // The player inputs the user actually typed into. A state push restores every input's text, so an untouched
    // field can differ from its new applied value; only typed fields may write. / 用户真正键入过的玩家输入。
    // 状态推送会恢复所有输入文本，未改动的字段可能与新的已应用值不同；只有键入过的字段可以写入。
    private final java.util.Set<dev.caecorthus.sparkdlc.mapedit.MapPlayerSettings.Field> playerTyped =
            java.util.EnumSet.noneOf(dev.caecorthus.sparkdlc.mapedit.MapPlayerSettings.Field.class);
    // Reward editor inputs keyed by their field name inside the currently expanded editor; they flush
    // through the same bounded discipline as the pacing numbers. / 奖励编辑器输入按字段名键控，与节奏
    // 数值走同一有界冲刷纪律。
    private final Map<String, Input> rewardInputs = new HashMap<>();
    private @Nullable MapEditPickTarget target;
    private int contentHeight;
    private @Nullable String lastPanelPage, lastSceneryStatus;
    private List<MapEditValidation.Problem> problems = List.of();
    // Toolbar: fixed rows in screen coordinates, recomputed every rebuild. / 工具条：屏幕坐标的固定行。
    private final List<Row> toolbarRows = new ArrayList<>();
    /** The toolbar's state pill, known by identity: its width differs per layout and equals other slots' widths. /
     * 工具条的状态药丸，按对象身份识别：其宽度随布局变化，且会与其他槽位等宽。 */
    private @Nullable Row statusPillRow;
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
        if (selection instanceof Selection.EnvironmentSel) return map + "|environment";
        if (selection instanceof Selection.TasksSel) return map + "|tasks";
        if (selection instanceof Selection.SelectionSel sel) return map + "|selection:" + sel.lobby();
        if (selection instanceof Selection.LobbyRulesSel) return map + "|lobbyRules";
        if (selection instanceof Selection.ScenerySel scenery) return map + "|scenery:" + scenery.clipId();
        if (selection instanceof Selection.StructureSel selected) {
            return map + "|structure:" + selected.slot() + ":" + selected.variant();
        }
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
    /** The inbox entry token whose conflict copy the kind-6 dialog is composing a new identity for. / 类型 6 弹层正为其撰写新身份的冲突收件箱条目令牌。 */
    private @Nullable String inboxConflictToken;
    private List<Identifier> retirementTargets = List.of();
    // Set while the dialog asks for the confirmation of a source that changed after its template was captured.
    // 弹层在为"模板捕获后有改动的源世界"索要确认语时非空。
    private @Nullable String retirementAcknowledgement;
    // The legacy directory the kind-5 dialog imports once the exact id is typed. / kind-5 弹层在输入精确 id 后导入的旧目录。
    private @Nullable Identifier importConfirmation;
    private boolean maintenanceCompletedExpanded, maintenanceLegacyExpanded = true;
    private boolean adaptationDetailsExpanded, importDetailsExpanded;
    // The library search box shares the input surface: it rides the overlay's fractional entrance like
    // every other field. / 图库搜索框共用输入表面：与其他输入框一样随覆盖层小数入场移动。
    private @Nullable Input searchField;
    private @Nullable Input selectionFilter;
    private String selectionQuery = "";
    private final java.util.Set<String> filteredFolds = new java.util.HashSet<>();
    // The repair target input scrolls with the maintenance overlay content: it is content, not chrome,
    // so both its integer position and its fractional remainder carry the overlay scroll. /
    // 修复目标输入随维护覆盖层内容滚动：它是内容而非边框，整数坐标与小数余量都带上覆盖层滚动。
    private @Nullable Input repairInput;
    private String repairTargetText = "minecraft:stone";
    private int repairInputY = -1;
    // Library rows in overlay content coordinates. / 图库行（覆盖层内容坐标）。
    private final List<Row> libraryRows = new ArrayList<>();
    private int libraryHeight;
    private final List<Row> overlayRows = new ArrayList<>();
    /** Overlay rows that are actions, drawn as buttons; list entries and menu items stay list rows. /
     * 作为操作的覆盖层行，按按钮绘制；列表条目与菜单项保持列表行样式。 */
    private final java.util.Set<Row> overlayButtons = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private final List<Caption> overlayCaptions = new ArrayList<>();
    // The imports overlay's fixed chrome: tabs and the detail's back entry live outside the scroll
    // content — painted and hit-tested against the overlay's own top edge, never scrolled away. /
    // 导入覆盖层的固定镶边：页签与详情返回项在滚动内容之外——按覆盖层自身顶边绘制与命中，绝不滚走。
    private final List<Row> overlayChromeRows = new ArrayList<>();
    // Card rectangles in content space, painted inside the scroll transform beneath the rows. /
    // 内容空间中的卡片矩形，在滚动变换内绘制于行之下。
    private final List<int[]> overlayCards = new ArrayList<>();
    private int overlayContentHeight;
    // Imports page state: which of the two tabs owns the page, and which map the detail view shows. /
    // 导入页状态：哪个页签持有页面，详情视图展示哪张图。
    private String importsView = "add";
    private @Nullable Identifier importsDetailMap;
    private int cardX = -1, cardW = -1, cardContentStart = -1;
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
    /** The Tasks page already asked for a fresh scan during this visit. / 本次停留在任务页期间已请求过一次重新扫描。 */
    private boolean tasksStaleScanAsked;

    public MapEditScreen() {
        super(tr("title"));
        cached = this;
        inputError = MapEditClientState.takeOpenError();
        bindMap();
    }

    public static MapEditScreen reopen() { return cached == null ? new MapEditScreen() : cached; }
    public static void clearView() { cached = null; VIEWS.clear(); ROOM_FOLDS.clear(); }

    static boolean prepareToolsOff() {
        return cached == null || cached.flushForm() && cached.formStash.isEmpty();
    }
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
        playerTyped.clear();
        if (bound) remember();
        boundMap = next;
        selectionQuery = "";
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
        // Reopening the screen is a new visit to whatever page it shows. / 重新打开界面即是对所显示页面的一次新访问。
        tasksStaleScanAsked = false;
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
        boolean repairFocused = repairInput != null && repairInput.isFocused();
        int repairCursor = repairInput == null ? 0 : repairInput.getCursor();
        if (repairInput != null) repairTargetText = repairInput.getText();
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
        for (var child : children()) if (child instanceof Input input && input != searchField && input != retireInput && input != repairInput) {
            String name = input.getMessage().getString();
            if (input != selectionFilter && input != effectFilter && restore.containsKey(name)) input.setText(restore.get(name));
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
        if (repairFocused && repairInput != null && repairInput.visible) {
            repairInput.setFocused(true);
            setFocused(repairInput);
            repairInput.setCursor(Math.min(repairCursor, repairInput.getText().length()), false);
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
            for (var child : children()) if (child instanceof Input input && child != retireInput && child != searchField && child != repairInput && child != selectionFilter && child != effectFilter) live.put(input.getMessage().getString(), input.getText());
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
        selectionFilter = null;
        overlayRows.clear();
        overlayButtons.clear();
        overlayCaptions.clear();
        overlayChromeRows.clear();
        overlayCards.clear();
        toolbarRows.clear();
        statusPillRow = null;
        treeRows.clear();
        expandedPointTop = expandedPointBottom = -1;
        dialogRows.clear();
        numbers.clear();
        environmentNumbers.clear(); environmentSounds.clear();
        taskNumbers.clear();
        playerNumbers.clear();
        ruleNumbers.clear(); ruleTexts.clear(); botCountInput = null;
        effectFields.clear(); effectFilter = null;
        rewardInputs.clear();
        sceneryInputs.clear(); sceneryName = null;
        structureWeight = null;
        libraryRows.clear();
        roomName = capacity = null;
        retireInput = null;
        repairInput = null;
        repairInputY = -1;
        target = null;
        if (pendingAction != null) {
            buildDialog();
            positionRetireInput();
            return;
        }
        NbtCompound config = MapEditClientState.working();
        problems = config == null ? List.of() : MapEditValidation.validate(config);
        structureSlots = config == null ? List.of() : MapStructures.slots(config);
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
            else if (field.target().scope() == MapEditPickTarget.Scope.LOBBY && MapEditClientState.lobby() == null) selection = null;
        } else if (selection instanceof Selection.StructureSel selected) {
            if (selected.slot() >= structureSlots.size()
                    || selected.variant() >= structureSlots.get(selected.slot()).variants().size()) {
                selection = null;
            }
        } else if (selection instanceof Selection.EnvironmentSel && config == null) selection = null;
        else if (selection instanceof Selection.TasksSel && config == null) selection = null;
        else if (selection instanceof Selection.SelectionSel sel) {
            // Same availability gate as the lobby field rows: the global lists exist only with a pushed
            // lobby outside a session, the per-map ones only with a working copy inside one. /
            // 与大厅字段行同一可用性闸门：全局清单只在无会话且已推送大厅时存在，按图清单只在会话工作副本内存在。
            if (sel.lobby() && (MapEditClientState.hasSession() || MapEditClientState.lobby() == null)) selection = null;
            else if (!sel.lobby() && config == null) selection = null;
        } else if (selection instanceof Selection.LobbyRulesSel
                && (MapEditClientState.hasSession() || MapEditClientState.lobby() == null)) selection = null;
        else if (selection instanceof Selection.ScenerySel scenery) {
            if (config == null) selection = null;
            else if (scenery.clipId() != null && sceneryClip(config, scenery.clipId()) == null)
                selection = new Selection.ScenerySel(null);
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

    /** True while the ready-area selection carries invalid geometry — the same fact the retired bottom pill carried. /
     * 准备区选中携带无效几何——原底部胶囊承载的同一事实。 */
    private boolean badLobby() {
        return selection instanceof Selection.FieldSel field
                && field.target().equals(MapEditPickTarget.lobbyReadyArea()) && MapEditClientState.lobby() != null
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
        if (MapEditClientState.resetPending() || MapEditClientState.workspaceResetting()) return MapEditClientState.resetStatusText();
        if (MapEditClientState.savePending() || MapEditClientState.workspaceSaving()) return tr("drawer.saving");
        if (MapEditClientState.discardPending()) return tr("drawer.discarding");
        if (MapEditClientState.closing()) return tr("drawer.returning");
        if (MapEditClientState.opening()) return tr("workbench.loading");
        if (MapEditClientState.publishing()) return tr("drawer.publishing");
        if (MapEditClientState.saveResultError() != null) return tr("drawer.save_unconfirmed");
        if (inputError != null || badLobby()) return tr("atrium.status.input_error");
        if (!problems.isEmpty()) return tr("workbench.problems", problems.size());
        boolean hasDraft = MapEditClientState.workspaceHasDraftChanges();
        if (unsaved() || MapEditClientState.workspaceUnsaved()) return tr("atrium.unsaved");
        if (hasDraft) return tr("atrium.unpublished");
        return tr("atrium.saved");
    }

    /** The severity colour of the state summary, mirroring exactly the branches of {@link #statusPillText}. / 状态摘要的严重级颜色。 */
    private int statusPillInk() {
        if (MapEditClientState.savePending() || MapEditClientState.workspaceSaving() || MapEditClientState.publishing()) return ACCENT;
        if (MapEditClientState.saveResultError() != null) return ERROR;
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
        boolean idle = MapEditClientState.canSave();
        String saveError = MapEditClientState.saveResultError();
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
            toolbarRows.add(statusPillRow = new Row(row1, 18, pillText, null, pillAction, false, 4, 52)
                    .withIcon(null, saveError != null ? Text.literal(saveError) : inputError != null ? Text.literal(inputError) : null));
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
            // One centered capsule: state pill, save and publish, then the frequent map tools as icon buttons
            // (maps, versions, point preview, environment, imports), then more, hide and leaving the tools.
            // Every slot keeps a fixed rectangle inside the fixed capsule, so nothing migrates when state text
            // changes; the menu keeps only the rarer entries. / 居中胶囊：状态药丸、保存与发布，随后是常用地图工具
            // 的图标按钮（地图、版本、点位预览、环境运行、导入），最后是更多、收起与关闭编辑工具。固定胶囊内固定
            // 槽位；菜单只保留较少用的入口。
            int top = layout.rowTop(toolbarRowCount, 0);
            int left = layout.capsuleLeft() + 4;
            boolean session = MapEditClientState.hasSession();
            toolbarRows.add(statusPillRow = new Row(top, 18, pillText, null, pillAction, false, left, 64)
                    .withIcon(null, saveError != null ? Text.literal(saveError) : inputError != null ? Text.literal(inputError) : null));
            toolbarRows.add(new Row(top, 18, tr("drawer.save"), null, idle ? "save" : "noop", false, left + 68, 58)
                    .withIcon(MapEditIcons.Icon.SAVE, tr("atrium.save_hint")));
            toolbarRows.add(new Row(top, 18, tr("workbench.publish_short"), null, publishReady ? "publish" : "noop", true, left + 130, 64)
                    .withIcon(MapEditIcons.Icon.PUBLISH, tr("workbench.publish_short")));
            toolbarRows.add(new Row(top, 18, Text.empty(), null, "library", "library".equals(overlay), left + 202, 24)
                    .withIcon(MapEditIcons.Icon.MAP, tr("drawer.maps")));
            toolbarRows.add(new Row(top, 18, Text.empty(), null, session ? "manage" : "noop", "manage".equals(overlay), left + 228, 24)
                    .withIcon(MapEditIcons.Icon.CLOCK, tr("workbench.versions")));
            toolbarRows.add(new Row(top, 18, Text.empty(), null, "preview", MapEditClientState.previewEnabled(), left + 254, 24)
                    .withIcon(MapEditIcons.Icon.EYE, tr("atrium.preview").copy().append(": ")
                            .append(tr(MapEditClientState.previewEnabled() ? "atrium.state.on" : "atrium.state.off"))));
            toolbarRows.add(new Row(top, 18, Text.empty(), null, session ? "simulation" : "noop", MapEditClientState.simulating(), left + 280, 24)
                    .withIcon(MapEditIcons.Icon.PLAY, tr("atrium.simulation").copy().append(": ")
                            .append(tr(MapEditClientState.simulating() ? "atrium.state.on" : "atrium.state.off"))
                            .append("\n").append(tr("atrium.simulation_explain"))));
            toolbarRows.add(new Row(top, 18, Text.empty(), null, MapEditClientState.mayMaintain() ? "imports" : "noop",
                    "imports".equals(overlay), left + 306, 24)
                    .withIcon(MapEditIcons.Icon.FOLDER, tr("workbench.map_imports")));
            toolbarRows.add(new Row(top, 18, Text.empty(), null, "mapMenu", "more".equals(overlay), left + 336, 24)
                    .withIcon(MapEditIcons.Icon.MORE, tr("atrium.more")));
            // Hide is one step back into the world; the tools stay open behind it. / 收起只是一步回到世界，工具仍在其后开着。
            toolbarRows.add(new Row(top, 18, Text.empty(), null, "hide", false, left + 362, 24)
                    .withIcon(MapEditIcons.Icon.EYE_OFF, tr("atrium.hide_hint", drawerKeyName())));
            toolbarRows.add(new Row(top, 18, Text.empty(), null, "toolsOff", false, left + 388, 24)
                    .withIcon(MapEditIcons.Icon.EXIT, tr("tools.off")));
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
        if (MapEditClientState.saveResultError() != null) y = panelCaptionBlock(y, MapEditClientState.saveResultError(), ERROR);
        if (selection instanceof Selection.SpawnSel selected && config != null) {
            var room = MapEditConfig.room(config, selected.room());
            if (room != null) y = buildSpawnInspector(selected.room(), selected.spawn(), room, y);
        } else if (selection instanceof Selection.RoomSel selected && config != null) {
            var room = MapEditConfig.room(config, selected.room());
            if (room != null) y = buildRoomInspector(selected.room(), room, y);
        } else if (selection instanceof Selection.ScenerySel scenery && config != null) {
            y = buildSceneryInspector(config, scenery.clipId(), y);
        } else if (selection instanceof Selection.StructureSel selected) {
            y = buildStructureInspector(selected, y);
        } else if (selection instanceof Selection.EnvironmentSel && config != null) {
            y = buildEnvironmentInspector(config, y);
        } else if (selection instanceof Selection.TasksSel && config != null) {
            y = buildTasksInspector(config, y);
        } else if (selection instanceof Selection.SelectionSel sel) {
            NbtCompound root = sel.lobby() ? MapEditClientState.lobby() : config;
            if (root != null) y = buildSelectionInspector(sel, root, y);
        } else if (selection instanceof Selection.LobbyRulesSel) {
            NbtCompound lobby = MapEditClientState.lobby();
            if (lobby != null) y = buildLobbyRules(lobby, y);
        } else if (selection instanceof Selection.FieldSel field) {
            target = field.target();
            y = target.areaPick() ? buildAreaInspector((MapEditPickTarget.Area) target, y)
                    : buildPoseInspector(target, y);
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

    /** The variant for sections whose title is the interactive fold header itself: the header row
     * carries the caption's role, so no duplicate static title is printed above it. / 标题由可交互
     * 折叠头自身承载的变体：头部行兼任标题职责，不再在其上方重复打印静态标题。 */
    private int sectionStartBare(int y) {
        return y + 6;
    }

    private int sectionEnd(int start, int contentBottom, int color) {
        int bottom = contentBottom + 6;
        panelSections.add(new Section(start, bottom - start, color));
        return bottom + 8;
    }

    /** Characters a wrapped line never starts with (closing punctuation). / 换行后的行首不允许出现的字符（收尾标点）。 */
    private static final String NO_LINE_START = "。，、；：！？）】」』〉》”’….,;:!?)]}%";

    /**
     * The longest prefix of {@code remaining} that fits {@code width}, broken the way text should break: never
     * before closing punctuation (the character or Latin word before it moves down with it), never after an
     * opening bracket, and between words for Latin text. A word too wide for a line of its own, and a break that
     * could only be fixed by emptying the line, keep the plain width break.
     * {@code remaining} 中能放进 {@code width} 的最长前缀，按应有的方式断行：收尾标点绝不落到行首（其前的字或拉丁词
     * 随之下移），开括号绝不留在行尾，拉丁文字在单词之间断开。单独一行也放不下的词、以及只有清空本行才能修正的断点，
     * 保持按宽度硬断。
     */
    private String fitLine(String remaining, int width) {
        String line = textRenderer.trimToWidth(remaining, width);
        if (line.isEmpty() || line.length() >= remaining.length()) return line;
        // Walk the break left until it is a legal one. Every pass moves it left by at least one char, so the loop
        // ends; reaching the line start, or stepping back over more than four characters for punctuation, gives up.
        // 向左移动断点直到合法；每轮至少左移一个字符，故必然结束；退到行首、或为标点后退超过四个字符则放弃。
        int cut = line.length(), steps = 0;
        while (cut > 0) {
            boolean closerNext = NO_LINE_START.indexOf(remaining.charAt(cut)) >= 0;
            boolean insideToken = tokenChar(remaining, cut);
            if (tokenChar(remaining, cut - 1) && (insideToken || closerNext)) {
                // Move the whole Latin word (numbers, paths and ids included) down, with the closing punctuation
                // right after it. / 整个拉丁词（含数字、路径与 id）连同紧随其后的收尾标点一起移到下一行。
                int start = cut - 1, end = cut;
                while (start > 0 && tokenChar(remaining, start - 1)) start--;
                while (end < remaining.length() && tokenChar(remaining, end)) end++;
                if (!insideToken) while (end < remaining.length() && NO_LINE_START.indexOf(remaining.charAt(end)) >= 0) end++;
                if (textRenderer.getWidth(remaining.substring(start, end)) > width) return remaining.substring(0, cut);
                cut = start;
            } else if (closerNext || NO_LINE_END.indexOf(remaining.charAt(cut - 1)) >= 0) {
                // By code point: a surrogate pair is never split. / 按码点后退：绝不拆开代理对。
                if (++steps > 4) return line;
                cut = remaining.offsetByCodePoints(cut, -1);
            } else {
                return remaining.substring(0, cut);
            }
        }
        return line;
    }

    /** Characters a line never ends with (opening brackets). / 行尾不允许出现的字符（开括号）。 */
    private static final String NO_LINE_END = "（【「『〈《“‘([{";

    private static boolean wordChar(char c) {
        return c < 0x2E80 && (Character.isLetterOrDigit(c) || "_-/.:%".indexOf(c) >= 0);
    }

    /** A char of a Latin word; the comma between two digits belongs to its number. / 拉丁词中的字符；两个数字之间的逗号属于该数字。 */
    private static boolean tokenChar(String text, int index) {
        char c = text.charAt(index);
        return wordChar(c) || c == ',' && index > 0 && index + 1 < text.length()
                && Character.isDigit(text.charAt(index - 1)) && Character.isDigit(text.charAt(index + 1));
    }

    /**
     * A role or trait colour lifted until it reads on the dark panel: deep reds and blues keep their hue but gain
     * lightness, while colours already bright enough pass unchanged.
     * 提亮身份/词条颜色直到能在深色面板上看清：深红、深蓝保持色相但提高亮度，本已足够亮的颜色原样保留。
     */
    static int readableOnPanel(int rgb) {
        int r = rgb >> 16 & 0xFF, g = rgb >> 8 & 0xFF, b = rgb & 0xFF;
        double luma = 0.2126 * r + 0.7152 * g + 0.0722 * b;
        if (luma >= 110) return rgb & 0xFFFFFF;
        double mix = Math.min(0.6, (110 - luma) / 160.0);
        r = (int) Math.round(r + (255 - r) * mix);
        g = (int) Math.round(g + (255 - g) * mix);
        b = (int) Math.round(b + (255 - b) * mix);
        return r << 16 | g << 8 | b;
    }

    /** A full multi-line caption inside the panel: complete text wrapped to the column width, never
     * trimmed into half a sentence. Returns the cursor below the block. / 检查器内的完整多行说明：
     * 按列宽换行展示完整文字，绝不裁成半句。返回块下游标。 */
    private int panelCaptionBlock(int y, String text, int color) {
        String remaining = text;
        while (!remaining.isEmpty()) {
            String line = fitLine(remaining, panelWidth());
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
        if (MapEditClientState.mayMaintain() && entry != null && entry.info().contains("voteClosed", NbtElement.BYTE_TYPE)) {
            boolean closed = entry.info().getBoolean("voteClosed");
            // Voting availability is a state of the map, not an action: it joins the same switch row
            // family as every other toggle, with the state reading right-aligned. / 投票可用性是地图的
            // 一种状态而非动作：与其余开关同属一类开关行，状态读数右对齐。
            rows.add(switchRow(y, tr("control.map_voting"), tr(closed ? "atrium.state.off" : "atrium.state.on"),
                    !closed, MapEditClientState.voteControlPending() ? "noop" : "voteToggle:" + entry.mapId()));
            y += ROW_H + 6;
        }
        rows.add(row(y, tr("workbench.versions"), null, "mapVersions", false));
        y = sectionEnd(start, y + ROW_H, MODULE_ROOM);

        y = buildPlayerSettings(config, y);
        y = buildMapRules(config, y);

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
                y = problemGuidance(y, problem, x, w);
            }
            if (problems.stream().anyMatch(problem -> problem.key().equals("room_no_capacity")
                    && MapEditConfig.room(config, problem.roomIndex()) != null
                    && !MapEditConfig.room(config, problem.roomIndex()).spawnPoints().isEmpty())) {
                rows.add(row(y, tr("repair.capacities"), null, "repairCapacities", false)); y += ROW_H;
            }
            rows.add(row(y, tr("repair.check"), null, "recheckConfiguration", false)); y += ROW_H;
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
        if (!MapEditClientState.mayMaintain()) {
            return sectionEnd(start, y, MODULE_ACTIONS);
        }
        rows.add(row(y, tr("workbench.map_files"), null, "mapFiles", false)); y += ROW_H + 4;
        // Missing-content repair is a property of this map: the entry expands the same maintenance
        // overlay with this session as its target, never a parallel layout. / 缺失内容修复属于本图属性：
        // 入口以本会话为目标展开同一维护覆盖层，绝不另造布局。
        rows.add(row(y, tr("repair.entry"), null, "mapRepair", false));
        return sectionEnd(start, y + ROW_H, MODULE_ACTIONS);
    }

    /** The map's player baseline: base movement speed and base maximum stamina, both multipliers of the
     * normal values (1.0 = unchanged). / 地图玩家基准：基础移速与基础体力上限，均为常规值的倍率（1.0 = 不变）。 */
    private int buildPlayerSettings(NbtCompound config, int y) {
        int start = y;
        y = sectionStart(y, tr("player.title"));
        int w = (panelWidth() - 4) / 2;
        var form = MapEditFormLayout.STANDARD;
        var fields = dev.caecorthus.sparkdlc.mapedit.MapPlayerSettings.Field.values();
        for (int i = 0; i < fields.length; i++) {
            var field = fields[i];
            int x = panelLeft() + i % 2 * (w + 4), group = i / 2;
            Text label = tr("player." + field.key);
            caption(form.rowTop(y, group), label, DIM, x, w);
            double raw = dev.caecorthus.sparkdlc.mapedit.MapPlayerSettings.raw(config, field);
            Input input = input(x, form.inputTop(y, group), w, Double.isNaN(raw) ? "" : decimal(raw), label);
            // Restoration after a rebuild sets the text before any input regains focus, so only real typing
            // (into the focused input) marks the field. / 重建后的恢复在任何输入重新获得焦点之前设置文本，因此
            // 只有真实键入（焦点输入）才标记字段。
            input.setChangedListener(ignored -> {
                formEdited = true;
                if (input.isFocused()) playerTyped.add(field);
            });
            playerNumbers.put(field, input);
        }
        y = form.rowsBottom(y, (fields.length + 1) / 2);
        y = panelCaptionBlock(y + 2, tr("player.hint").getString(), MUTED);
        return sectionEnd(start, y, MODULE_POSE);
    }

    // ------------------------------------------------------------- round rules (map properties and lobby rules)

    private static final int[] TIME_PRESETS = {MapRules.DAY, MapRules.SUNDOWN, MapRules.NIGHT};

    /** The map's round rules: time, flow, length, mode and random ticks, players and vote text, then role dividends.
     * 地图属性页上的本图对局规则：时间、流逝、时长、模式与随机刻，人数与投票展示文字，然后是阵营除数。 */
    private int buildMapRules(NbtCompound config, int y) {
        NbtCompound lobby = MapEditClientState.lobby();
        int start = y;
        y = sectionStart(y, tr("rules.round"));
        y = ruleOptionRows(config, lobby, false, y);
        y = ruleNumberRow(config, lobby, false, MapRules.Field.ROUND_MINUTES, y);
        y = ruleNumberRow(config, lobby, false, MapRules.Field.RANDOM_TICK_SPEED, y);
        y = panelCaptionBlock(y + 2, tr("rules.inherit_hint").getString(), MUTED);
        y = sectionEnd(start, y, MODULE_POSE);
        start = y;
        y = sectionStart(y, tr("rules.players_and_vote"));
        y = ruleNumberPair(config, lobby, false, MapRules.Field.MIN_PLAYERS, MapRules.Field.MAX_PLAYERS, y);
        y = ruleTextRow(config, MapRules.DISPLAY_NAME, MapEditClientState.sessionDisplayName(), y);
        y = ruleTextRow(config, MapRules.DESCRIPTION, "", y);
        y = panelCaptionBlock(y + 2, tr("rules.players_hint").getString(), MUTED);
        y = playerLimitsIgnoredCaption(lobby, y);
        y = sectionEnd(start, y, MODULE_POSE);
        start = y;
        y = sectionStart(y, tr("rules.dividends"));
        y = ruleNumberPair(config, lobby, false, MapRules.Field.KILLER_DIVIDEND, MapRules.Field.VIGILANTE_DIVIDEND, y);
        y = ruleNumberPair(config, lobby, false, MapRules.Field.NEUTRAL_DIVIDEND, MapRules.Field.THIRD_FACTION_DIVIDEND, y);
        y = ruleNumberRow(config, lobby, false, MapRules.Field.GHOST_DIVIDEND, y);
        y = panelCaptionBlock(y + 2, tr("rules.dividends_hint").getString(), MUTED);
        return sectionEnd(start, y, MODULE_POSE);
    }

    /** The shared lobby's round rules: defaults every map inherits, the automatic start, the vote and test bots. /
     * 共享大厅的对局规则：每张地图继承的默认值、自动开始、投票与测试假人。 */
    private int buildLobbyRules(NbtCompound lobby, int y) {
        if (choosingEffects) return buildEffectPicker(lobby, y);
        int start = y;
        y = sectionStart(y, tr("rules.round_defaults"));
        y = ruleOptionRows(lobby, null, true, y);
        y = ruleNumberPair(lobby, null, true, MapRules.Field.ROUND_MINUTES, MapRules.Field.MIN_PLAYERS, y);
        y = panelCaptionBlock(y + 2, tr("rules.lobby_hint").getString(), MUTED);
        y = playerLimitsIgnoredCaption(lobby, y);
        y = sectionEnd(start, y, MODULE_POSE);

        start = y;
        y = sectionStart(y, tr("rules.auto_start"));
        int waitingTicks = lobby.getInt(dev.caecorthus.sparkdlc.mapedit.MapEditService.LOBBY_AUTO_START_TICKS);
        boolean on = MapRules.get(lobby, MapRules.Field.AUTO_START).orElse(waitingTicks > 0 ? 1 : 0) == 1;
        rows.add(switchRow(y, tr("rules.auto_start_switch"), tr(on ? "atrium.state.on" : "atrium.state.off"), on, "rules:auto"));
        y += ROW_H + 4;
        y = ruleNumberPair(lobby, null, true, MapRules.Field.AUTO_START_SECONDS, MapRules.Field.AUTO_START_PLAYERS, y);
        y = panelCaptionBlock(y + 2, tr("rules.auto_start_hint").getString(), MUTED);
        y = sectionEnd(start, y, MODULE_POSE);

        start = y;
        y = sectionStart(y, tr("rules.vote"));
        y = ruleNumberPair(lobby, null, true, MapRules.Field.VOTE_SECONDS, MapRules.Field.VOTE_CANDIDATES, y);
        y = ruleNumberRow(lobby, null, true, MapRules.Field.VOTE_AVOID_RECENT, y);
        y = panelCaptionBlock(y + 2, tr("rules.vote_hint").getString(), MUTED);
        y = sectionEnd(start, y, MODULE_POSE);

        y = buildLobbyEffects(lobby, y);
        start = y;
        y = sectionStart(y, tr("rules.bots"));
        if (!lobby.getBoolean(dev.caecorthus.sparkdlc.mapedit.MapEditService.LOBBY_CARPET)) {
            y = panelCaptionBlock(y, tr("rules.bots_unavailable").getString(), MUTED);
            botCountInput = null;
            return sectionEnd(start, y + 2, MODULE_ACTIONS);
        }
        caption(y, tr("rules.bots_online", lobby.getInt(dev.caecorthus.sparkdlc.mapedit.MapEditService.LOBBY_BOTS)), MUTED, panelLeft(), panelWidth());
        y += LINE + 4;
        var form = MapEditFormLayout.STANDARD;
        Text label = tr("rules.bots_count");
        caption(form.rowTop(y, 0), label, DIM, panelLeft(), panelWidth());
        botCountInput = input(panelLeft(), form.inputTop(y, 0), panelWidth(), Integer.toString(botCount), label);
        y = form.rowsBottom(y, 1) + 2;
        int half = (panelWidth() - 4) / 2;
        rows.add(new Row(y, ROW_H, tr("rules.bots_spawn"), null, "rules:bots:spawn", false, panelLeft(), half));
        rows.add(new Row(y, ROW_H, tr("rules.bots_clear"), null, "rules:bots:clear", false, panelLeft() + half + 4, panelWidth() - half - 4));
        y += ROW_H + 4;
        y = panelCaptionBlock(y, tr("rules.bots_hint").getString(), MUTED);
        return sectionEnd(start, y, MODULE_ACTIONS);
    }

    private static final int EFFECT_PAGE_SIZE = 7;
    private boolean choosingEffects;
    private int effectPage, effectPages = 1;
    private double effectReturnScroll;

    private int buildEffectPicker(NbtCompound lobby, int y) {
        int start = y;
        var registry = net.minecraft.registry.Registries.STATUS_EFFECT;
        var selected = new java.util.HashSet<Identifier>();
        for (var effect : MapRules.lobbyEffects(lobby)) selected.add(effect.id());
        y = sectionStart(y, tr("rules.effects"));
        rows.add(row(y, tr("rules.effect_done", selected.size()), null, "rules:effect:picker", false));
        y += ROW_H + 4;
        int width = panelWidth() - (effectQuery.isEmpty() ? 0 : 24);
        effectFilter = input(panelLeft(), y, width, effectQuery, tr("rules.effect_search"), 256);
        effectFilter.setPlaceholder(tr("rules.effect_search").copy().styled(style -> style.withColor(MUTED)));
        effectFilter.formErrorRing = false;
        effectFilter.setChangedListener(value -> {
            if (effectQuery.equals(value)) return;
            effectQuery = value;
            effectPage = 0;
            scroll = 0;
            rebuildPreservingInputs();
        });
        if (!effectQuery.isEmpty()) rows.add(new Row(y, 20, Text.empty(), null, "rules:effect:clear", false,
                panelRight() - 20, 20).withIcon(MapEditIcons.Icon.CLOSE, tr("selection.clear")));
        y += 24;
        String query = effectQuery.strip().toLowerCase(Locale.ROOT);
        var matches = registry.getIds().stream().filter(id -> id.toString().contains(query)
                || registry.get(id).getName().getString().toLowerCase(Locale.ROOT).contains(query))
                .sorted(java.util.Comparator.comparing((Identifier id) -> !id.getNamespace().equals("minecraft"))
                        .thenComparing(Identifier::toString)).toList();
        effectPages = Math.max(1, (matches.size() + EFFECT_PAGE_SIZE - 1) / EFFECT_PAGE_SIZE);
        effectPage = Math.min(effectPage, effectPages - 1);
        if (effectPages > 1) {
            int button = (panelWidth() - 56) / 2;
            rows.add(new Row(y, ROW_H, tr("task_points.previous"), null, "rules:effect:prev", false, panelLeft(), button));
            String index = (effectPage + 1) + " / " + effectPages;
            caption(y + 6, Text.literal(index), MUTED, panelLeft() + (panelWidth() - textRenderer.getWidth(index)) / 2, 56);
            rows.add(new Row(y, ROW_H, tr("task_points.next"), null, "rules:effect:next", false, panelRight() - button, button));
            y += ROW_H + 4;
        }
        int first = effectPage * EFFECT_PAGE_SIZE;
        for (var id : matches.subList(first, Math.min(first + EFFECT_PAGE_SIZE, matches.size()))) {
            var type = registry.get(id);
            Text state = type.isInstant() ? tr("rules.effect_once") : Text.empty();
            rows.add(new Row(y, SELECTION_ROW_H, type.getName(), state, "rules:effect:toggle:" + id,
                    false, panelLeft(), panelWidth()).asSwitch(selected.contains(id)));
            y += SELECTION_ROW_H + 4;
        }
        if (matches.isEmpty()) y = panelCaptionBlock(y, tr("rules.effect_none").getString(), MUTED);
        return sectionEnd(start, y, MODULE_POSE);
    }

    private int buildLobbyEffects(NbtCompound lobby, int y) {
        int start = y;
        y = sectionStart(y, tr("rules.effects"));
        y = panelCaptionBlock(y, tr("rules.effects_hint").getString(), MUTED) + 4;
        var registry = net.minecraft.registry.Registries.STATUS_EFFECT;
        var form = MapEditFormLayout.STANDARD;
        int left = panelLeft(), width = (panelWidth() - 4) / 2;
        var effects = MapRules.lobbyEffects(lobby);
        rows.add(row(y, tr("rules.effect_choose", effects.size()), null, "rules:effect:picker", false));
        y += ROW_H + 4;
        for (var effect : effects) {
            Identifier id = effect.id();
            var type = registry.get(id);
            Text name = type == null ? Text.literal(id.toString()) : type.getName();
            caption(y + 4, name, TEXT, left, panelWidth() - 24);
            rows.add(new Row(y, 18, Text.empty(), null, "rules:effect:remove:" + id, false, panelRight() - 18, 18)
                    .withIcon(MapEditIcons.Icon.CLOSE, tr("rules.effect_remove", name)));
            y += 20;
            Text level = tr("rules.effect_level"), seconds = tr("rules.effect_seconds");
            caption(form.rowTop(y, 0), level, DIM, left, width);
            caption(form.rowTop(y, 0), seconds, DIM, left + width + 4, width);
            Input amount = input(left, form.inputTop(y, 0), width, Integer.toString(effect.level()),
                    Text.literal(id + " " + level.getString()), 3);
            Input duration = null;
            if (type != null && type.isInstant()) {
                caption(form.inputTop(y, 0) + 5, tr("rules.effect_once"), MUTED, left + width + 4, width);
            } else {
                duration = input(left + width + 4, form.inputTop(y, 0), width,
                        effect.seconds() == -1 ? "" : Integer.toString(effect.seconds()), Text.literal(id + " " + seconds.getString()), 7);
                duration.setPlaceholder(tr("rules.effect_infinite").copy().styled(style -> style.withColor(MUTED)));
            }
            effectFields.add(new EffectFields(id, amount, duration));
            y = form.rowsBottom(y, 1) + 4;
        }
        return sectionEnd(start, y, MODULE_POSE);
    }

    /**
     * While Wathe is set to ignore map player limits (its default), the fewest / most players above change nothing:
     * one line says so. / Wathe 设为忽略地图人数限制（其默认值）时，上面的最少 / 最多人数不起任何作用：用一行说明。
     */
    private int playerLimitsIgnoredCaption(@Nullable NbtCompound lobby, int y) {
        if (lobby == null || !lobby.getBoolean(dev.caecorthus.sparkdlc.mapedit.MapEditService.LOBBY_IGNORES_PLAYER_LIMITS)) return y;
        return panelCaptionBlock(y, tr("rules.player_limits_ignored").getString(), MUTED);
    }

    /** Shared round options, plus the custom time input. / 两级共用的对局选项及自定义时刻输入。 */
    private int ruleOptionRows(NbtCompound root, @Nullable NbtCompound lobby, boolean lobbyLevel, int y) {
        var time = MapRules.get(root, MapRules.Field.TIME_OF_DAY);
        Text timeState = time.isEmpty()
                ? (lobbyLevel ? tr("rules.time.map") : tr("rules.inherit", timeName(MapRules.timeOfDay(null, lobby)).getString()))
                : timeName(time.getAsInt());
        rows.add(switchRow(y, tr("rules.time"), timeState, null, "rules:time"));
        y += ROW_H;
        boolean custom = time.isPresent() && time.getAsInt() != MapRules.MAP_TIME
                && java.util.Arrays.stream(TIME_PRESETS).noneMatch(value -> value == time.getAsInt());
        if (custom) {
            y = ruleNumberRow(root, lobby, lobbyLevel, MapRules.Field.TIME_OF_DAY, y + 2);
        } else {
            ruleNumbers.remove(MapRules.Field.TIME_OF_DAY);
        }
        var flow = MapRules.get(root, MapRules.Field.TIME_FLOW);
        Text flowState = flow.isEmpty()
                ? (lobbyLevel ? tr("rules.flow.0") : tr("rules.inherit", tr("rules.flow." + MapRules.timeFlow(null, lobby)).getString()))
                : tr("rules.flow." + flow.getAsInt());
        rows.add(switchRow(y, tr("rules.flow"), flowState, null, "rules:flow"));
        y += ROW_H;
        String mode = MapRules.gameMode(root);
        Text modeState = mode == null
                ? (lobbyLevel ? tr("rules.mode.default") : tr("rules.inherit", modeName(MapRules.gameMode(null, lobby)).getString()))
                : modeName(mode);
        rows.add(switchRow(y, tr("rules.mode"), modeState, null, "rules:mode"));
        y += ROW_H;
        boolean disabled = MapRules.fallDamageDisabled(root, lobby);
        if (lobbyLevel) {
            rows.add(switchRow(y, tr("rules.disable_fall_damage"), tr(disabled ? "atrium.state.on" : "atrium.state.off"),
                    disabled, "rules:fall"));
        } else {
            Text state = tr(disabled ? "rules.fall_damage.disabled" : "rules.fall_damage.allowed");
            if (MapRules.get(root, MapRules.Field.DISABLE_FALL_DAMAGE).isEmpty()) state = tr("rules.inherit", state.getString());
            rows.add(switchRow(y, tr("rules.fall_damage"), state, null, "rules:fall"));
        }
        return y + ROW_H + 4;
    }

    private Text timeName(int value) {
        if (value == MapRules.MAP_TIME) return tr("rules.time.map");
        if (value == MapRules.DAY) return tr("rules.time.day");
        if (value == MapRules.SUNDOWN) return tr("rules.time.sundown");
        if (value == MapRules.NIGHT) return tr("rules.time.night");
        return tr("rules.time.custom", value);
    }

    private Text modeName(String id) {
        if (id.isEmpty()) return tr("rules.mode.lobby");
        Identifier parsed = Identifier.tryParse(id);
        if (parsed == null) return Text.literal(id);
        return Text.translatableWithFallback("gamemode." + parsed.getNamespace() + "." + parsed.getPath(), parsed.getPath());
    }

    /** The placeholder an empty rule input shows: the value it inherits. / 空规则输入的占位提示：继承到的值。 */
    private String rulePlaceholder(NbtCompound root, @Nullable NbtCompound lobby, boolean lobbyLevel, MapRules.Field field) {
        return switch (field) {
            case RANDOM_TICK_SPEED -> tr("rules.flow.0").getString();
            case ROUND_MINUTES -> {
                int minutes = lobbyLevel ? 0 : MapRules.roundMinutes(null, lobby);
                yield minutes > 0 ? tr("rules.inherit", minutes).getString() : tr("rules.minutes.mode").getString();
            }
            case MIN_PLAYERS -> lobbyLevel ? Integer.toString(MapRules.DEFAULT_MIN_PLAYERS)
                    : tr("rules.inherit_from", MapRules.minPlayers(root, lobby),
                    tr("rules.source." + MapRules.minSource(root).name().toLowerCase(Locale.ROOT)).getString()).getString();
            case MAX_PLAYERS -> {
                var source = MapRules.maxSource(root);
                yield source == MapRules.BoundSource.SERVER ? tr("rules.source.server").getString()
                        : tr("rules.inherit_from", MapRules.maxPlayers(root, 0),
                        tr("rules.source." + source.name().toLowerCase(Locale.ROOT)).getString()).getString();
            }
            case AUTO_START_SECONDS -> {
                int ticks = root.getInt(dev.caecorthus.sparkdlc.mapedit.MapEditService.LOBBY_AUTO_START_TICKS);
                yield Integer.toString(ticks > 0 ? ticks / 20 : 30);
            }
            case AUTO_START_PLAYERS -> Integer.toString(root.getInt(dev.caecorthus.sparkdlc.mapedit.MapEditService.LOBBY_MODE_PLAYERS));
            case VOTE_SECONDS -> Integer.toString(MapRules.DEFAULT_VOTE_SECONDS);
            case VOTE_CANDIDATES -> tr("rules.vote_candidates.all").getString();
            case VOTE_AVOID_RECENT -> "0";
            case KILLER_DIVIDEND, VIGILANTE_DIVIDEND, NEUTRAL_DIVIDEND, THIRD_FACTION_DIVIDEND, GHOST_DIVIDEND ->
                    lobby == null ? "" : tr("rules.inherit", lobby.getCompound(
                            dev.caecorthus.sparkdlc.mapedit.MapEditService.LOBBY_DIVIDENDS).getInt(field.key)).getString();
            default -> "";
        };
    }

    private Input ruleInput(NbtCompound root, @Nullable NbtCompound lobby, boolean lobbyLevel, MapRules.Field field, int x, int y, int w) {
        var value = MapRules.get(root, field);
        Text label = tr("rules.field." + field.key);
        Input input = input(x, y, w, value.isPresent() ? Integer.toString(value.getAsInt()) : "", label);
        input.setPlaceholder(Text.literal(rulePlaceholder(root, lobby, lobbyLevel, field)).styled(style -> style.withColor(DIM)));
        ruleNumbers.put(field, input);
        return input;
    }

    private int ruleNumberRow(NbtCompound root, @Nullable NbtCompound lobby, boolean lobbyLevel, MapRules.Field field, int y) {
        var form = MapEditFormLayout.STANDARD;
        caption(form.rowTop(y, 0), tr("rules.field." + field.key), DIM, panelLeft(), panelWidth());
        ruleInput(root, lobby, lobbyLevel, field, panelLeft(), form.inputTop(y, 0), panelWidth());
        return form.rowsBottom(y, 1);
    }

    private int ruleNumberPair(NbtCompound root, @Nullable NbtCompound lobby, boolean lobbyLevel, MapRules.Field left, MapRules.Field right, int y) {
        var form = MapEditFormLayout.STANDARD;
        int w = (panelWidth() - 4) / 2;
        caption(form.rowTop(y, 0), tr("rules.field." + left.key), DIM, panelLeft(), w);
        caption(form.rowTop(y, 0), tr("rules.field." + right.key), DIM, panelLeft() + w + 4, w);
        ruleInput(root, lobby, lobbyLevel, left, panelLeft(), form.inputTop(y, 0), w);
        ruleInput(root, lobby, lobbyLevel, right, panelLeft() + w + 4, form.inputTop(y, 0), w);
        return form.rowsBottom(y, 1);
    }

    private int ruleTextRow(NbtCompound root, String key, String placeholder, int y) {
        var form = MapEditFormLayout.STANDARD;
        Text label = tr("rules.field." + key);
        caption(form.rowTop(y, 0), label, DIM, panelLeft(), panelWidth());
        String value = MapRules.text(root, key);
        Input input = input(panelLeft(), form.inputTop(y, 0), panelWidth(), value == null ? "" : value, label,
                key.equals(MapRules.DISPLAY_NAME) ? MapRules.MAX_NAME : MapRules.MAX_DESCRIPTION);
        if (!placeholder.isEmpty()) input.setPlaceholder(Text.literal(placeholder).styled(style -> style.withColor(DIM)));
        ruleTexts.put(key, input);
        return form.rowsBottom(y, 1);
    }

    /**
     * Writes the rule inputs into {@code root} with the parse, range-check, validate, then mutate discipline of the other
     * pages: an empty input inherits again. / 以其他页同样的纪律把规则输入写入 {@code root}：解析、域检查、验证、再修改；
     * 空输入恢复继承。
     */
    private boolean flushRules(NbtCompound root, boolean lobbyLevel) {
        if (ruleNumbers.isEmpty() && ruleTexts.isEmpty() && botCountInput == null) return true;
        NbtCompound candidate = root.copy();
        for (var entry : ruleNumbers.entrySet()) {
            MapRules.Field field = entry.getKey();
            String text = entry.getValue().getText().trim();
            if (text.isEmpty()) {
                MapRules.set(candidate, field, null);
                continue;
            }
            int value;
            try {
                value = Integer.parseInt(text);
            } catch (NumberFormatException invalid) {
                value = Integer.MIN_VALUE;
            }
            if (!field.accepts(value)) {
                inputError = tr("rules.invalid", tr("rules.field." + field.key).getString(), field.min, field.max).getString();
                return false;
            }
            MapRules.set(candidate, field, value);
        }
        for (var entry : ruleTexts.entrySet()) {
            // strip, not trim: a name of full-width spaces only is blank as well, and inherits. / 用 strip 而非 trim：
            // 只有全角空格的名称同样是空白，按继承处理。
            String text = entry.getValue().getText().strip();
            try {
                MapRules.setText(candidate, entry.getKey(), text.isEmpty() ? null : text);
            } catch (IllegalArgumentException invalid) {
                inputError = tr("problem.describe", tr("rules.field." + entry.getKey()).getString(),
                        tr("problem.invalid_rules").getString()).getString();
                return false;
            }
        }
        if (botCountInput != null) {
            try {
                botCount = Math.max(1, Math.min(dev.caecorthus.sparkdlc.round.mapreset.LobbyBots.MAX_BOTS,
                        Integer.parseInt(botCountInput.getText().trim())));
            } catch (NumberFormatException invalid) {
                inputError = tr("rules.invalid", tr("rules.bots_count").getString(), 1,
                        dev.caecorthus.sparkdlc.round.mapreset.LobbyBots.MAX_BOTS).getString();
                return false;
            }
        }
        if (lobbyLevel && !effectFields.isEmpty()) {
            var effects = new ArrayList<MapRules.LobbyEffect>();
            for (var fields : effectFields) {
                try {
                    int level = Integer.parseInt(fields.level().getText().strip());
                    String time = fields.seconds() == null ? "" : fields.seconds().getText().strip();
                    effects.add(new MapRules.LobbyEffect(fields.id(), level, time.isEmpty() ? -1 : Integer.parseInt(time)));
                } catch (IllegalArgumentException invalid) {
                    inputError = tr("rules.effect_invalid", fields.id().toString()).getString();
                    return false;
                }
            }
            MapRules.setLobbyEffects(candidate, effects);
        }
        if (!MapRules.validate(candidate).isEmpty()) {
            inputError = tr("rules.invalid_order").getString();
            return false;
        }
        if (!candidate.equals(root)) {
            root.put(MapEditConfig.KEY_MAP_CONFIGURATION, MapEditConfig.configuration(candidate).copy());
            if (lobbyLevel) MapEditClientState.markLobbyDirty();
            else MapEditClientState.markDirty();
        }
        return true;
    }

    /** The cycle rows, the auto-start switch and the bot buttons. / 循环行、自动开始开关与假人按钮。 */
    private void rulesAction(String action) {
        boolean lobbyLevel = selection instanceof Selection.LobbyRulesSel;
        NbtCompound root = lobbyLevel ? MapEditClientState.lobby() : MapEditClientState.working();
        if (root == null || !flushForm()) return;
        switch (action) {
            case "time" -> {
                var current = MapRules.get(root, MapRules.Field.TIME_OF_DAY);
                java.util.List<Integer> order = new java.util.ArrayList<>();
                order.add(null);
                if (!lobbyLevel) order.add(MapRules.MAP_TIME);
                for (int preset : TIME_PRESETS) order.add(preset);
                order.add(1000);
                Integer value = current.isPresent() ? current.getAsInt() : null;
                int index = order.indexOf(value);
                if (index < 0) index = order.size() - 1;
                MapRules.set(root, MapRules.Field.TIME_OF_DAY, order.get((index + 1) % order.size()));
            }
            case "flow" -> {
                var current = MapRules.get(root, MapRules.Field.TIME_FLOW);
                int next = current.isEmpty() ? (lobbyLevel ? MapRules.FLOW_FROZEN : MapRules.FLOW_MAP) : current.getAsInt() + 1;
                MapRules.set(root, MapRules.Field.TIME_FLOW, next > MapRules.FLOW_CYCLE ? null : next);
            }
            case "mode" -> {
                java.util.List<String> order = new java.util.ArrayList<>();
                order.add(null);
                if (!lobbyLevel) order.add("");
                dev.doctor4t.wathe.api.WatheGameModes.GAME_MODES.keySet().stream().map(Identifier::toString).sorted().forEach(order::add);
                int index = order.indexOf(MapRules.gameMode(root));
                MapRules.setGameMode(root, order.get((index + 1) % order.size()));
            }
            case "fall" -> {
                var current = MapRules.get(root, MapRules.Field.DISABLE_FALL_DAMAGE);
                if (!lobbyLevel && current.orElse(-1) == 0) MapRules.set(root, MapRules.Field.DISABLE_FALL_DAMAGE, null);
                else MapRules.set(root, MapRules.Field.DISABLE_FALL_DAMAGE, current.orElse(0) == 1 ? 0 : 1);
            }
            case "auto" -> {
                int waitingTicks = root.getInt(dev.caecorthus.sparkdlc.mapedit.MapEditService.LOBBY_AUTO_START_TICKS);
                boolean on = MapRules.get(root, MapRules.Field.AUTO_START).orElse(waitingTicks > 0 ? 1 : 0) == 1;
                MapRules.set(root, MapRules.Field.AUTO_START, on ? 0 : 1);
            }
            case "effect:picker" -> {
                if (!lobbyLevel) return;
                if (!choosingEffects) effectReturnScroll = scroll;
                choosingEffects = !choosingEffects;
                effectPage = 0;
                effectQuery = "";
                scroll = choosingEffects ? 0 : effectReturnScroll;
                rebuildPreservingInputs();
                return;
            }
            case "effect:prev", "effect:next" -> {
                effectPage = Math.floorMod(effectPage + (action.endsWith("next") ? 1 : -1), effectPages);
                scroll = 0;
                rebuildPreservingInputs();
                return;
            }
            case "effect:clear" -> { if (effectFilter != null) effectFilter.setText(""); return; }
            case String key when lobbyLevel && (key.startsWith("effect:toggle:") || key.startsWith("effect:remove:")) -> {
                var effects = new ArrayList<>(MapRules.lobbyEffects(root));
                var id = Identifier.of(key.split(":", 3)[2]);
                if (!effects.removeIf(item -> item.id().equals(id))) {
                    if (!key.startsWith("effect:toggle:") || effects.size() >= MapRules.MAX_LOBBY_EFFECTS) {
                        return;
                    }
                    effects.add(new MapRules.LobbyEffect(id, 1, -1));
                }
                MapRules.setLobbyEffects(root, effects);
            }
            case "bots:spawn" -> { MapEditClientState.sendBotAction("spawn", botCount); return; }
            case "bots:clear" -> { MapEditClientState.sendBotAction("clear", 0); return; }
            default -> { return; }
        }
        if (lobbyLevel) MapEditClientState.markLobbyDirty();
        else MapEditClientState.markDirty();
        formEdited = false;
        formStash.remove(formIdentity());
        rebuildPreservingInputs();
    }

    /** Flushes the two player multipliers with the same parse, range-check, validate, then mutate discipline
     * as the task numbers. / 与任务数值同法冲刷两个玩家倍率：解析、域检查、验证，然后才修改。 */
    private boolean flushPlayerSettings(NbtCompound config) {
        NbtCompound candidate = config.copy();
        for (var entry : playerNumbers.entrySet()) {
            Input input = entry.getValue();
            var field = entry.getKey();
            boolean typed = playerTyped.contains(field) && !Objects.equals(input.getText(), input.appliedValue);
            // A stored value that fails validation is shown as written and must be replaced before the page
            // can flush: retyping a value that looks the same still repairs it. / 未通过校验的存储值按原样展示，
            // 页面冲刷前必须替换：重新键入看似相同的值同样会修复它。
            if (!typed && !dev.caecorthus.sparkdlc.mapedit.MapPlayerSettings.invalid(config, field)) continue;
            String label = tr("player." + field.key).getString();
            double value;
            try {
                value = Double.parseDouble(input.getText().trim());
            } catch (NumberFormatException invalid) {
                value = Double.NaN;
            }
            if (!Double.isFinite(value) || value < field.min || value > field.max) {
                inputError = tr("player.invalid", label, decimal(field.min), decimal(field.max)).getString();
                return false;
            }
            dev.caecorthus.sparkdlc.mapedit.MapPlayerSettings.set(candidate, field, value);
        }
        if (!dev.caecorthus.sparkdlc.mapedit.MapPlayerSettings.validate(candidate).isEmpty()) {
            inputError = tr("problem.describe", tr("player.title").getString(),
                    tr("problem.invalid_player_settings").getString()).getString();
            return false;
        }
        playerTyped.clear();
        if (!candidate.equals(config)) {
            config.put(MapEditConfig.KEY_MAP_CONFIGURATION, MapEditConfig.configuration(candidate).copy());
            MapEditClientState.markDirty();
        }
        return true;
    }

    private int buildBrowser(@Nullable NbtCompound config, int y) {
        // Rows sit 2 px inside the section cards on both sides, so the content line (icons, captions, the header)
        // and the right edge (counts, the switch) keep the same 14 px from the island's edges. / 行在节区卡片内
        // 左右各留 2px，使内容线（图标、分组标题、头部）与右缘（数量、切换按钮）距浮岛边缘同为 14px。
        int left = geometry().treeLeft() + 6, w = geometry().treeWidth() - 12;
        int start = y;
        treeCaptions.add(new Caption(y + 6, tr("atrium.section.map"), TEXT, left + SELECT_BAR_W + SELECT_BAR_GAP, w - 8));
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
            if (!structureSlots.isEmpty()) {
                treeRows.add(new Row(y, ROW_H, tr("structures.title"), null, "select:structures",
                        selection instanceof Selection.StructureSel, left, w)
                        .withIcon(MapEditIcons.Icon.CUBE, tr("structures.title")));
                y += ROW_H;
            }
            treeRows.add(new Row(y, ROW_H, tr("scenery.title"), null, "select:scenery",
                    selection instanceof Selection.ScenerySel current && current.clipId() == null, left, w).withIcon(MapEditIcons.Icon.LOOP, tr("scenery.title")));
            y += ROW_H;
            treeRows.add(new Row(y, ROW_H, tr("environment.title"), null, "select:environment",
                    selection instanceof Selection.EnvironmentSel, left, w).withIcon(MapEditIcons.Icon.WEATHER, tr("environment.title")));
            y += ROW_H;
            // The tasks and interactions object joins the same map group: its switches and numbers are
            // per-map configuration exactly like the weather beside it. / 任务与互动对象加入同一地图组：
            // 其开关与数值与身旁的天气一样是按图配置。
            treeRows.add(new Row(y, ROW_H, tr("tasks.title"), null, "select:tasks",
                    selection instanceof Selection.TasksSel, left, w).withIcon(MapEditIcons.Icon.TASKS, tr("tasks.title")));
            y += ROW_H;
            // The availability lists are per-map overrides in this scope: inheritance follows the shared
            // lobby defaults edited outside the session. / 此范围内可用性清单是按图覆盖：继承跟随会话外编辑的共享大厅默认值。
            treeRows.add(new Row(y, ROW_H, tr("selection.title"), null, "select:selection",
                    selection instanceof Selection.SelectionSel sel && !sel.lobby(), left, w).withIcon(MapEditIcons.Icon.ROLES, tr("selection.title")));
            y += ROW_H;
        }
        treeSections.add(new Section(start, y + 6 - start, MODULE_ACTIONS));
        y += 14;
        // The public lobby is its own group — and it only exists outside a map editing session. A live
        // session tree never shows or edits lobby configuration: the reach-over was what made the public
        // ready area look like part of the current map. During a session the more menu carries the entry,
        // which leaves the session first. / 公共大厅是独立分组——且只在无地图编辑会话时存在。活跃会话的
        // 对象树绝不显示或编辑大厅配置：正是这种越界让公共准备区看似当前地图的一部分。会话内大厅入口
        // 在更多菜单中，先离开会话再管理。
        boolean lobbyScope = !MapEditClientState.hasSession() && MapEditClientState.mayMaintain();
        if (lobbyScope) {
            start = y;
            treeCaptions.add(new Caption(y + 6, tr("atrium.section.lobby"), TEXT, left + SELECT_BAR_W + SELECT_BAR_GAP, w - 8));
            y += 18;
            treeRows.add(new Row(y, ROW_H, tr("field.readyArea"), null, "select:readyArea",
                    selection instanceof Selection.FieldSel f && f.target().equals(MapEditPickTarget.lobbyReadyArea()), left, w)
                    .withIcon(MapEditIcons.Icon.AREA, tr("field.readyArea")));
            y += ROW_H;
            // The oriented public spawn is the lobby's own second object: independent of every map's
            // fallback spawnPos — those stay where they are, roomless-map configuration as before. /
            // 带朝向的公共出生点是大厅自己的第二个对象：独立于每张图的备用 spawnPos——后者保持原位，
            // 依旧是无房间地图的配置。
            treeRows.add(new Row(y, ROW_H, tr("field.lobbySpawnPos"), null, "select:lobbySpawnPos",
                    selection instanceof Selection.FieldSel f && f.target().equals(MapEditPickTarget.lobbySpawnPos()), left, w)
                    .withIcon(MapEditIcons.Icon.PIN, tr("field.lobbySpawnPos")));
            y += ROW_H;
            // The shared defaults the per-map lists inherit: a binary on/off for every role and trait,
            // applying to every match started from the lobby. / 按图清单继承的共享默认值：每个身份与词条
            // 一个二元开关，适用于大厅发起的每场比赛。
            treeRows.add(new Row(y, ROW_H, tr("rules.lobby_title"), null, "select:lobbyRules",
                    selection instanceof Selection.LobbyRulesSel, left, w).withIcon(MapEditIcons.Icon.CLOCK, tr("rules.lobby_title")));
            y += ROW_H;
            treeRows.add(new Row(y, ROW_H, tr("selection.title_lobby"), null, "select:lobbySelection",
                    selection instanceof Selection.SelectionSel sel && sel.lobby(), left, w).withIcon(MapEditIcons.Icon.ROLES, tr("selection.title_lobby")));
            y += ROW_H;
            treeSections.add(new Section(start, y + 6 - start, MODULE_ACTIONS));
            y += 14;
        }
        if (config == null) return y;

        start = y;
        treeCaptions.add(new Caption(y + 6, tr("atrium.section.rooms"), TEXT, left + SELECT_BAR_W + SELECT_BAR_GAP, w - 8));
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
                            selection instanceof Selection.SpawnSel s && s.room() == i && s.spawn() == j, left + 30, w - 30)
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
        y = sectionStart(y, tr("room_door.title"));
        caption(y, tr("room_door.key", room.displayName(roomIndex)), TEXT, x, w);
        y += LINE;
        y = panelCaptionBlock(y, tr("room_door.name_help").getString(), MUTED) + 4;
        boolean doorEditable = canPick(false) && MapEditClientState.canSave() && !MapEditClientState.simulating()
                && net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.canSend(
                        dev.caecorthus.sparkdlc.mapedit.net.MapEditRoomDoorC2SPacket.ID);
        int half = (w - 4) / 2;
        rows.add(new Row(y, ROW_H, tr("room_door.bind"), null, doorEditable ? "bindRoomDoor:" + roomIndex : "noop", false, x, half));
        rows.add(new Row(y, ROW_H, tr("room_door.unbind"), null, doorEditable ? "unbindRoomDoor:" + roomIndex : "noop", false,
                x + half + 4, w - half - 4));
        y = sectionEnd(start, y + ROW_H, MODULE_ACTIONS);
        start = y;
        y = sectionStart(y, tr("atrium.section.points"));
        caption(y, tr("workbench.points", room.spawnPoints().size()), TEXT, x, w);
        y += LINE + 6;
        if (room.spawnPoints().isEmpty()) { caption(y, tr("panel.room.empty"), MUTED, x, w); y += LINE + 4; }
        y = buildPoseSnapControls(y, false);
        y += 4;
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
        y = buildPoseSnapControls(y, true);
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

    private int buildPoseInspector(MapEditPickTarget poseTarget, int y) {
        int start = y;
        y = sectionStart(y, tr("atrium.section.pose"));
        y = buildNumericRows(poseTarget, y, false);
        y = buildPoseSnapControls(y, true);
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

    /** Capture preferences are local; changing them leaves the current point untouched. */
    private int buildPoseSnapControls(int y, boolean hasPose) {
        boolean position = MapEditClientState.snapPosition(), direction = MapEditClientState.snapDirection();
        rows.add(switchRow(y, tr("panel.snap_position"), tr(position ? "atrium.state.on" : "atrium.state.off"), position, "snapPosition")
                .withIcon(null, tr("panel.snap_position_hint")));
        y += ROW_H;
        rows.add(switchRow(y, tr("panel.snap_direction"), tr(direction ? "atrium.state.on" : "atrium.state.off"), direction, "snapDirection")
                .withIcon(null, tr("panel.snap_direction_hint")));
        y += ROW_H;
        if (hasPose) {
            rows.add(row(y + 4, tr("panel.snap_existing"), null, (position || direction) && !MapEditClientState.busy() ? "snapExisting" : "noop", false));
            y += ROW_H + 4;
        }
        return y;
    }

    private int buildStructureInspector(Selection.StructureSel selected, int y) {
        MapStructures.Slot slot = structureSlots.get(selected.slot());
        MapStructures.Variant variant = slot.variants().get(selected.variant());
        int start = y;
        y = structurePicker(y, "slot", selected.slot(), structureSlots.size(), slot.name());
        y = panelCaptionBlock(y, tr("structures.target", slot.target().toShortString()).getString(), MUTED);
        y = panelCaptionBlock(y, tr("structures.size", slot.size().getX(), slot.size().getY(), slot.size().getZ()).getString(), MUTED);
        y = sectionEnd(start, y, MODULE_POSE);

        start = y;
        y = structurePicker(y, "variant", selected.variant(), slot.variants().size(), variant.name());
        y = panelCaptionBlock(y, tr("structures.source", variant.source().toShortString()).getString(), MUTED);
        Text weight = tr("structures.weight");
        int fieldWidth = 48;
        caption(y + 6, weight, TEXT, panelLeft(), panelWidth() - fieldWidth - 4);
        structureWeight = input(panelRight() - fieldWidth, y, fieldWidth, Integer.toString(variant.weight()), weight);
        y = panelCaptionBlock(y + ROW_H + 4, tr("structures.odds").getString(), MUTED);
        int half = (panelWidth() - 4) / 2;
        rows.add(new Row(y, ROW_H, tr("structures.visit"), null, canNavigate() ? "structure:visit" : "noop",
                false, panelLeft(), half));
        rows.add(new Row(y, ROW_H, tr("structures.return"), null, canNavigate() ? "structure:return" : "noop",
                false, panelRight() - half, half));
        y = panelCaptionBlock(y + ROW_H + 4, tr("structures.edit").getString(), MUTED);
        y = sectionEnd(start, y, MODULE_ROOM);

        start = y;
        y = sectionStart(y, tr("structures.preview"));
        y = panelCaptionBlock(y, tr("structures.warning").getString(), WARN);
        boolean ready = canPreviewStructures();
        rows.add(new Row(y, ROW_H, tr("structures.roll"), null, ready ? "structure:roll" : "noop",
                false, panelLeft(), half));
        rows.add(new Row(y, ROW_H, tr("structures.reset"), null, ready ? "structure:reset" : "noop",
                false, panelRight() - half, half));
        y += ROW_H;
        if (!ready) {
            y = panelCaptionBlock(y + 4, Text.translatable("commands.sparkdlc.mapedit.structures_busy").getString(), MUTED);
        }
        return sectionEnd(start, y, MODULE_ACTIONS);
    }

    private int structurePicker(int y, String key, int index, int count, String name) {
        y = sectionStartBare(y);
        caption(y + 6, tr("structures." + key, index + 1, count), TEXT, panelLeft(), panelWidth() - 48);
        rows.add(new Row(y, ROW_H, Text.literal("<"), null, count > 1 ? "structure:" + key + "Prev" : "noop",
                false, panelRight() - 44, 20));
        rows.add(new Row(y, ROW_H, Text.literal(">"), null, count > 1 ? "structure:" + key + "Next" : "noop",
                false, panelRight() - 20, 20));
        return panelCaptionBlock(y + ROW_H + 3, name, ACCENT);
    }

    private boolean flushStructureWeight(NbtCompound config, Selection.StructureSel selected) {
        if (structureWeight == null || structureWeight.getText().equals(structureWeight.appliedValue)) {
            return true;
        }
        int weight = Integer.parseInt(structureWeight.getText().trim());
        if (!MapStructures.setWeight(config, selected.slot(), selected.variant(), weight)) {
            inputError = tr("structures.invalid_weight").getString();
            return false;
        }
        MapEditClientState.markDirty();
        return true;
    }

    private boolean canPreviewStructures() {
        return canNavigate() && MapEditClientState.canSave() && !MapEditClientState.simulating()
                && !MapEditClientState.simulationPending() && MapEditClientState.editors().size() <= 1;
    }

    private void structureAction(String action) {
        if (!(selection instanceof Selection.StructureSel selected) || !flushForm()) {
            rebuildPreservingInputs();
            return;
        }
        int step = action.endsWith("Prev") ? -1 : 1;
        switch (action) {
            case "slotPrev", "slotNext" -> selection = new Selection.StructureSel(
                    Math.floorMod(selected.slot() + step, structureSlots.size()), 0);
            case "variantPrev", "variantNext" -> selection = new Selection.StructureSel(selected.slot(),
                    Math.floorMod(selected.variant() + step, structureSlots.get(selected.slot()).variants().size()));
            case "visit" -> MapEditClientState.sendStructureNavigate(selected.slot(), selected.variant());
            case "return" -> MapEditClientState.sendStructureNavigate(selected.slot(), -1);
            case "roll", "reset" -> {
                int request = action.equals("roll") ? MapEditWorkspaceActionC2SPacket.ROLL_STRUCTURES
                        : MapEditWorkspaceActionC2SPacket.RESET_STRUCTURES;
                confirm(tr("structures.confirm", tr("structures." + action)), () -> previewStructures(request), 2);
                return;
            }
        }
        remember();
        rebuildPreservingInputs();
    }

    private void previewStructures(int request) {
        if (!canPreviewStructures()) {
            return;
        }
        // A newly typed weight may still be waiting for the next staged write. Never draw from an older pool.
        // 刚输入的签数可能还没暂存到服务端，不能按旧签数抽取。
        if (MapEditClientState.dirty()) {
            MapEditClientState.sendSave();
            MapEditClientState.setSaveContinuation(() -> MapEditClientState.sendWorkspaceAction(request));
        } else {
            MapEditClientState.sendWorkspaceAction(request);
        }
    }

    private static @Nullable MapSceneryConfig.Clip sceneryClip(NbtCompound config, @Nullable String id) {
        if (id == null) return null;
        return MapSceneryConfig.read(config).clips().stream().filter(clip -> clip.id().equals(id)).findFirst().orElse(null);
    }

    private int buildSceneryInspector(NbtCompound config, @Nullable String clipId, int y) {
        var scene = MapSceneryConfig.read(config);
        var clip = sceneryClip(config, clipId);
        int start = y;
        y = sectionStart(y, tr(clip == null ? "scenery.playback_mode" : "scenery.source_settings"));
        if (clip != null) {
            target = new MapEditPickTarget.ScenerySource(clip.id());
            caption(y, tr("scenery.name"), DIM, panelLeft(), panelWidth());
            sceneryName = input(panelLeft(), MapEditFormLayout.STANDARD.inputTop(y, 0), panelWidth(), clip.name(), tr("scenery.name"));
            sceneryName.setMaxLength(64);
            y = MapEditFormLayout.STANDARD.rowsBottom(y, 1);
            if (clip.source() == null) y = panelCaptionBlock(y, tr("scenery.source_missing").getString(), WARN);
            else {
                Box b = clip.source();
                y = sceneryNumericRows(y, new String[]{"min_x", "min_y", "min_z", "max_x", "max_y", "max_z"},
                        new double[]{b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ});
            }
            y = sectionEnd(start, y, MODULE_POSE);
            start = y; y = sectionStart(y, tr("scenery.source_actions"));
            rows.add(row(y, tr("scenery.pick_source"), null, "scenery:pick", false)); y += ROW_H + 4;
            rows.add(row(y, tr("scenery.visit_source"), null, clip.source() == null ? "noop" : "scenery:visit", false)); y += ROW_H + 4;
            rows.add(row(y, tr("scenery.return_observer"), null, MapSceneryClient.inspection() ? "scenery:return" : "noop", false)); y += ROW_H + 4;
            rows.add(row(y, tr("scenery.move_up"), null, "scenery:up", false)); y += ROW_H + 4;
            rows.add(row(y, tr("scenery.move_down"), null, "scenery:down", false)); y += ROW_H + 4;
            rows.add(row(y, tr("scenery.remove"), null, "scenery:remove", false)); y += ROW_H + 4;
            rows.add(row(y, tr("scenery.back"), null, "scenery:overview", false));
            return sectionEnd(start, y + ROW_H, MODULE_ACTIONS);
        }
        target = new MapEditPickTarget.SceneryCenter();
        rows.add(switchRow(y, tr("scenery.custom_loop"), tr(scene.enabled() ? "atrium.state.on" : "atrium.state.off"), scene.enabled(), "scenery:enabled"));
        // The explanation is a reading of the switch above it: a real gap separates the two, and the
        // same gap is what the audit asserts for every hint of this family. / 说明是对上方开关的解读：
        // 两者之间保持真实留白，审计对本族提示断言的正是这段留白。
        y = panelCaptionBlock(y + ROW_H + 4, tr("scenery.explain").getString(), MUTED);
        y = sectionEnd(start, y, MODULE_ACTIONS);
        start = y; y = sectionStart(y, tr("scenery.center"));
        var center = scene.center();
        y = sceneryNumericRows(y, new String[]{"center_x", "center_y", "center_z", "yaw"},
                center == null ? null : new double[]{center.x(), center.y(), center.z(), center.yaw()});
        y = buildPoseSnapControls(y, center != null);
        rows.add(row(y, tr("scenery.adopt_center"), null, "scenery:adopt", false)); y += ROW_H + 4;
        rows.add(row(y, tr("scenery.pick_center"), null, "scenery:pick", false)); y += ROW_H + 4;
        rows.add(row(y, tr("scenery.visit_center"), null, center == null ? "noop" : "scenery:center", false));
        y = sectionEnd(start, y + ROW_H, MODULE_POSE);
        start = y; y = sectionStart(y, tr("scenery.playback_settings"));
        y = sceneryNumericRows(y, new String[]{"speed", "offset", "gap"}, new double[]{scene.speed(), scene.offset(), scene.gap()});
        rows.add(switchRow(y, tr("scenery.direction"), tr(scene.reverse() ? "scenery.reverse" : "scenery.forward"), null, "scenery:reverse")); y += ROW_H;
        caption(y, tr("scenery.period", decimal(scene.period())), MUTED, panelLeft(), panelWidth()); y += LINE + 4;
        rows.add(switchRow(y, tr("environment.preview"), tr(MapEnvironmentClient.previewEnabled() && scene.enabled() ? "atrium.state.on" : "atrium.state.off"),
                MapEnvironmentClient.previewEnabled() && scene.enabled(), scene.enabled() ? "scenery:preview" : "noop")); y += ROW_H;
        rows.add(switchRow(y, tr("environment.playback"), tr(MapEnvironmentClient.previewPlaying() ? "atrium.state.on" : "atrium.state.off"), MapEnvironmentClient.previewPlaying(), "scenery:playing")); y += ROW_H;
        // The playback controls end the switch group: the real action buttons below keep their capsule
        // treatment and start with a visible gap instead of touching the last switch. / 播放控制结束
        // 开关组：下方真正的动作按钮保留胶囊处理，并以可见间距起始而非贴着最后一个开关。
        rows.add(row(y + 4, tr("scenery.restart"), null, "scenery:restart", false)); y += ROW_H + 4;
        rows.add(row(y, tr("scenery.refresh"), null, "scenery:refresh", false)); y += ROW_H;
        rows.add(row(y, tr("scenery.return_observer"), null, MapSceneryClient.inspection() ? "scenery:return" : "noop", false)); y += ROW_H;
        y = panelCaptionBlock(y, MapSceneryClient.status(), MUTED);
        y = sectionEnd(start, y, MODULE_ACTIONS);
        start = y; y = sectionStart(y, tr("scenery.clips", scene.clips().size()));
        for (var item : scene.clips()) {
            Text label = Text.literal(item.name()).append(" · ").append(tr(item.source() == null ? "scenery.unselected" : "scenery.selected"));
            rows.add(row(y, label, null, "scenery:clip:" + item.id(), false)); y += ROW_H;
        }
        rows.add(row(y, tr("scenery.add"), null, scene.clips().size() < 16 ? "scenery:add" : "noop", false));
        return sectionEnd(start, y + ROW_H, MODULE_ROOM);
    }

    private int sceneryNumericRows(int y, String[] fields, double @Nullable [] values) {
        int cell = (panelWidth() - 4) / 2;
        var form = MapEditFormLayout.STANDARD;
        for (int i = 0; i < fields.length; i++) {
            String key = fields[i];
            Text label = tr("scenery." + key);
            int x = panelLeft() + i % 2 * (cell + 4), row = i / 2;
            caption(form.rowTop(y, row), label, DIM, x, cell);
            sceneryInputs.put(key, input(x, form.inputTop(y, row), cell, values == null ? "" : decimal(values[i]), label));
        }
        return form.rowsBottom(y, (fields.length + 1) / 2);
    }

    private boolean sceneryInputChanged(String... keys) {
        for (String key : keys) {
            Input input = sceneryInputs.get(key);
            if (input != null && !Objects.equals(input.getText(), input.appliedValue)) return true;
        }
        return false;
    }

    private double sceneryInput(String key) {
        Input input = sceneryInputs.get(key);
        double value = Double.parseDouble(input.getText().trim());
        if (!Double.isFinite(value)) throw new NumberFormatException();
        return value;
    }

    private Text sceneryFieldName(@Nullable String field) {
        if (field != null) {
            if (field.contains(".clips")) return tr("scenery.source_settings");
            if (field.contains(".center")) return tr("scenery.center");
            for (String key : new String[]{"speed", "offset", "gap"}) if (field.endsWith("." + key)) return tr("scenery." + key);
        }
        return tr("scenery.title");
    }

    private String sceneryProblem(String problem) {
        return tr("problem.describe", sceneryFieldName(MapSceneryConfig.problemField(problem)).getString(),
                tr("problem.env_" + MapSceneryConfig.problemRule(problem)).getString()).getString();
    }

    private boolean flushScenery(NbtCompound config, @Nullable String clipId) {
        NbtCompound candidate = config.copy();
        try {
            for (var field : MapSceneryConfig.NumberField.values()) {
                String key = field.name().toLowerCase(Locale.ROOT);
                if (sceneryInputChanged(key)) MapSceneryConfig.setNumber(candidate, field, sceneryInput(key));
            }
            if (sceneryInputChanged("center_x", "center_y", "center_z", "yaw"))
                MapSceneryConfig.setCenter(candidate, new MapEditConfig.OrientedPos(sceneryInput("center_x"),
                        sceneryInput("center_y"), sceneryInput("center_z"), (float) sceneryInput("yaw"), 0));
            var clip = sceneryClip(candidate, clipId);
            if (clip != null) {
                Box source = clip.source();
                if (sceneryInputChanged("min_x", "min_y", "min_z", "max_x", "max_y", "max_z")) {
                    double minX = sceneryInput("min_x"), minY = sceneryInput("min_y"), minZ = sceneryInput("min_z");
                    double maxX = sceneryInput("max_x"), maxY = sceneryInput("max_y"), maxZ = sceneryInput("max_z");
                    if (minX >= maxX || minY >= maxY || minZ >= maxZ) throw new NumberFormatException();
                    source = new Box(minX, minY, minZ, maxX, maxY, maxZ);
                }
                String name = sceneryName == null ? clip.name() : sceneryName.getText().trim();
                if (name.isEmpty()) name = clip.name();
                MapSceneryConfig.updateClip(candidate, new MapSceneryConfig.Clip(clip.id(), name, source));
            }
            var errors = MapSceneryConfig.validate(candidate);
            if (!errors.isEmpty()) {
                inputError = sceneryProblem(errors.getFirst());
                return false;
            }
            if (!candidate.equals(config)) {
                config.put(MapEditConfig.KEY_MAP_CONFIGURATION, MapEditConfig.configuration(candidate).copy());
                MapEditClientState.markDirty();
            }
            return true;
        } catch (IllegalArgumentException error) {
            inputError = tr("scenery.invalid", error.getMessage() == null ? tr("workbench.invalid_number").getString() : error.getMessage()).getString();
            return false;
        }
    }

    private void sceneryNavigate(int action, @Nullable String clipId) {
        if (!flushForm() || MapEditClientState.busy()) return;
        Runnable navigate = () -> MapEditClientState.sendSceneryNavigate(action, clipId == null ? "" : clipId);
        if (MapEditClientState.dirty() || MapEditClientState.savePending()) {
            if (!MapEditClientState.savePending()) MapEditClientState.sendSave();
            MapEditClientState.setSaveContinuation(navigate);
        } else navigate.run();
    }

    private void sceneryAction(String action) {
        NbtCompound config = MapEditClientState.working();
        if (config == null || !(selection instanceof Selection.ScenerySel selected) || !flushForm()) return;
        var scene = MapSceneryConfig.read(config);
        var clip = sceneryClip(config, selected.clipId());
        if (action.startsWith("clip:")) {
            selection = new Selection.ScenerySel(action.substring(5)); scroll = 0;
        } else switch (action) {
            case "overview" -> { selection = new Selection.ScenerySel(null); scroll = 0; }
            case "add" -> { selection = new Selection.ScenerySel(MapSceneryConfig.addClip(config, tr("scenery.default_name", scene.clips().size() + 1).getString())); MapEditClientState.markDirty(); scroll = 0; }
            case "enabled" -> {
                NbtCompound candidate = config.copy(); MapSceneryConfig.setEnabled(candidate, !scene.enabled());
                var errors = MapSceneryConfig.validate(candidate);
                if (!errors.isEmpty()) { inputError = tr("scenery.setup_first").getString(); rebuildPreservingInputs(); return; }
                MapSceneryConfig.setEnabled(config, !scene.enabled()); MapEditClientState.markDirty();
            }
            case "reverse" -> { MapSceneryConfig.setReverse(config, !scene.reverse()); MapEditClientState.markDirty(); }
            case "adopt" -> { if (client != null) MapEditClientState.capturePoseNow(new MapEditPickTarget.SceneryCenter(), client); }
            case "visit" -> { sceneryNavigate(0, selected.clipId()); return; }
            case "center" -> { sceneryNavigate(1, ""); return; }
            case "return" -> { sceneryNavigate(2, ""); return; }
            case "pick" -> {
                if (client == null || !canPick(false)) return;
                remember(); MapEditClientState.armPick(clip == null ? new MapEditPickTarget.SceneryCenter() : new MapEditPickTarget.ScenerySource(clip.id()));
                MapEditClientState.setDrawerWanted(false); client.setScreen(null); return;
            }
            case "up", "down" -> { if (clip != null) { MapSceneryConfig.moveClip(config, clip.id(), action.equals("up") ? -1 : 1); MapEditClientState.markDirty(); } }
            case "remove" -> {
                if (clip == null) return;
                confirm(tr("scenery.remove_confirm", clip.name()), () -> {
                    MapSceneryConfig.removeClip(config, clip.id()); MapEditClientState.markDirty();
                    selection = new Selection.ScenerySel(null); formEdited = false; formStash.remove(formIdentity());
                    rebuildPreservingInputs();
                }, 2); return;
            }
            case "preview" -> { MapEnvironmentClient.setPreview(!MapEnvironmentClient.previewEnabled()); if (MapEnvironmentClient.previewEnabled()) MapSceneryClient.refresh(); }
            case "playing" -> MapEnvironmentClient.setPreviewPlaying(!MapEnvironmentClient.previewPlaying());
            case "restart" -> MapSceneryClient.resetPlayback();
            case "refresh" -> MapSceneryClient.refresh();
            default -> { return; }
        }
        if (MapSceneryConfig.validate(config).isEmpty()) inputError = null;
        remember(); rebuildPreservingInputs();
    }

    private int buildEnvironmentInspector(NbtCompound config, int y) {
        int start = y;
        y = sectionStart(y, tr("environment.preview"));
        rows.add(switchRow(y, tr("environment.preview"), tr(MapEnvironmentClient.previewEnabled() ? "atrium.state.on" : "atrium.state.off"), MapEnvironmentClient.previewEnabled(), "env:preview"));
        y += ROW_H;
        rows.add(switchRow(y, tr("environment.playback"), tr(MapEnvironmentClient.previewPlaying() ? "atrium.state.on" : "atrium.state.off"),
                MapEnvironmentClient.previewPlaying(), MapEnvironmentClient.previewEnabled() ? "env:playback" : "noop"));
        y += ROW_H;
        rows.add(switchRow(y, tr("environment.speed"), Text.literal(decimal(MapEnvironmentClient.previewSpeed()) + "×"), null, "env:speed"));
        y += ROW_H;
        y = sectionEnd(start, panelCaptionBlock(y + 4, tr("environment.preview_hint").getString(), MUTED), MODULE_ACTIONS);
        start = y;
        y = sectionStart(y, tr("environment.section.weather"));
        rows.add(switchRow(y, tr("environment.motion"), tr("environment.motion." + MapEditEnvironment.motion(config).name().toLowerCase(Locale.ROOT)), null, "env:motion"));
        y += ROW_H;
        rows.add(switchRow(y, tr("environment.snow"), tr("environment.snow." + MapEditEnvironment.snow(config).name().toLowerCase(Locale.ROOT)), null, "env:snow"));
        y = environmentNumericRows(config, y + ROW_H + 4, NumberField.WIND_X, NumberField.WIND_Y, NumberField.WIND_Z, NumberField.SNOW_DENSITY);
        y = sectionEnd(start, y, MODULE_POSE);
        rows.add(row(y, tr("scenery.legacy"), null, "env:legacy", legacySceneryOpen));
        y += ROW_H + 8;
        if (legacySceneryOpen) {
            start = y;
            y = sectionStart(y, tr("environment.section.scenery"));
            y = environmentNumericRows(config, y, NumberField.SCENERY_HEIGHT, NumberField.SCENERY_MIN_X, NumberField.SCENERY_MAX_X, NumberField.SCENERY_MIN_Z, NumberField.SCENERY_MAX_Z);
            y = sectionEnd(start, y, MODULE_POSE);
        }
        start = y;
        y = sectionStart(y, tr("environment.section.visibility"));
        y = environmentNumericRows(config, y, NumberField.VISIBILITY_DAY, NumberField.VISIBILITY_NIGHT, NumberField.VISIBILITY_SUNDOWN);
        y = sectionEnd(start, y, MODULE_POSE);
        start = y;
        y = sectionStart(y, tr("environment.section.fog"));
        y = environmentNumericRows(config, y, NumberField.FOG_START);
        y = environmentNumericRows(config, y, NumberField.FOG_END_MOVING, NumberField.FOG_END_STATIONARY);
        y = environmentNumericRows(config, y, NumberField.FOG_NIGHT_COLOR);
        y = panelCaptionBlock(y + 4, tr("environment.fog_hint").getString(), MUTED);
        rows.add(switchRow(y, tr("environment.camera_shake"), tr(MapEditEnvironment.getFlag(config, MapEditEnvironment.FlagField.CAMERA_SHAKE) ? "atrium.state.on" : "atrium.state.off"),
                MapEditEnvironment.getFlag(config, MapEditEnvironment.FlagField.CAMERA_SHAKE), "env:shake"));
        y = sectionEnd(start, y + ROW_H, MODULE_POSE);
        start = y;
        y = sectionStart(y, tr("environment.section.ambience"));
        for (var field : MapEditEnvironment.SoundField.values()) {
            Text label = tr("environment." + field.name().toLowerCase(Locale.ROOT));
            caption(y, label, DIM, panelLeft(), panelWidth());
            Input sound = input(panelLeft(), MapEditFormLayout.STANDARD.inputTop(y, 0), panelWidth(), MapEditEnvironment.getSound(config, field), label);
            sound.setMaxLength(256);
            environmentSounds.put(field, sound);
            y = MapEditFormLayout.STANDARD.rowsBottom(y, 1);
        }
        rows.add(switchRow(y, tr("environment.ambience_require_moving"), tr(MapEditEnvironment.getFlag(config, MapEditEnvironment.FlagField.AMBIENCE_REQUIRE_MOVING) ? "atrium.state.on" : "atrium.state.off"),
                MapEditEnvironment.getFlag(config, MapEditEnvironment.FlagField.AMBIENCE_REQUIRE_MOVING), "env:audioMoving"));
        y = panelCaptionBlock(y + ROW_H + 4, tr("environment.sound_hint").getString(), MUTED);
        y = sectionEnd(start, y, MODULE_ROOM);
        // The reset is a real action, not a state reading: it keeps the capsule button treatment and
        // starts a real gap below the section surface. / 重置是真正的动作而非状态读数：保留胶囊按钮
        // 处理，并与节区表面隔开真实间距。
        rows.add(row(y + 4, tr("environment.reset"), null, "env:reset", false));
        return y + ROW_H + 4;
    }

    /**
     * One row of a switch group: the bare label left-aligns at the content inset, the state value
     * right-aligns inside the same row, and binary states additionally paint the small switch pill.
     * These rows deliberately stay flat — a switch is a reading of state, not an action button, so it
     * never takes the centered capsule treatment that real actions keep. / 开关组的一行：裸标签在内容
     * 缩进处左对齐，状态值在同一行内右对齐，二元状态另绘小开关丸。这类行刻意保持扁平——开关是状态的
     * 读数而非动作按钮，绝不采用真正动作保留的居中胶囊处理。
     */
    private Row switchRow(int y, Text label, Text state, @Nullable Boolean binary, String action) {
        return new Row(y, ROW_H, label, state, action, false, panelLeft(), panelWidth(), null, null, binary);
    }

    /** A collapsible section header row inside the tasks inspector: fold chevron, title and an
     * optional right-aligned inline summary such as the enabled count. / 任务检查器内的可折叠节头行：
     * 折叠箭头、标题与可选的右对齐内联摘要（如已选数量）。 */
    private Row taskSectionRow(int y, Text title, @Nullable Text inline, String key) {
        return new Row(y, ROW_H, title, inline, "taskSection:" + key, false, panelLeft(), panelWidth());
    }

    private java.util.Set<String> currentFolds() {
        return selection instanceof Selection.SelectionSel && !selectionQuery.isBlank() ? filteredFolds : TASK_SECTIONS_CLOSED;
    }

    private boolean taskSectionOpen(String key) {
        return !currentFolds().contains(key);
    }

    private Text environmentFieldName(@Nullable String path) {
        for (var field : NumberField.values())
            if (field.path().equals(path)) return tr("environment." + field.name().toLowerCase(Locale.ROOT));
        for (var field : MapEditEnvironment.FlagField.values())
            if (field.path().equals(path)) return tr("environment." + field.name().toLowerCase(Locale.ROOT));
        for (var field : MapEditEnvironment.SoundField.values())
            if (field.path().equals(path)) return tr("environment." + field.name().toLowerCase(Locale.ROOT));
        if (path != null && path.endsWith(".motion")) return tr("environment.motion");
        if (path != null && path.endsWith(".snow")) return tr("environment.snow");
        return path == null ? tr("environment.title") : tr("environment.title").copy().append(" · " + path);
    }

    private int environmentNumericRows(NbtCompound config, int y, NumberField... fields) {
        int w = fields.length == 1 ? panelWidth() : (panelWidth() - 4) / 2;
        var form = MapEditFormLayout.STANDARD;
        for (int i = 0; i < fields.length; i++) {
            NumberField field = fields[i];
            int x = panelLeft() + i % 2 * (w + 4), group = i / 2;
            Text label = tr("environment." + field.name().toLowerCase(Locale.ROOT));
            caption(form.rowTop(y, group), label, DIM, x, w);
            environmentNumbers.put(field, input(x, form.inputTop(y, group), w, decimal(MapEditEnvironment.getNumber(config, field)), label));
        }
        return form.rowsBottom(y, (fields.length + 1) / 2);
    }

    private boolean flushEnvironment(NbtCompound config) {
        NbtCompound candidate = config.copy();
        String label = tr("environment.title").getString();
        try {
            for (var entry : environmentNumbers.entrySet()) {
                Input input = entry.getValue();
                if (Objects.equals(input.getText(), input.appliedValue)) continue;
                label = input.getMessage().getString();
                MapEditEnvironment.setNumber(candidate, entry.getKey(), Double.parseDouble(input.getText().trim()));
            }
            for (var entry : environmentSounds.entrySet()) {
                Input input = entry.getValue();
                if (Objects.equals(input.getText(), input.appliedValue)) continue;
                label = input.getMessage().getString();
                MapEditEnvironment.setSound(candidate, entry.getKey(), input.getText().trim());
            }
            var errors = MapEditEnvironment.validate(candidate);
            if (!errors.isEmpty()) {
                String error = errors.getFirst();
                inputError = tr("problem.describe", environmentFieldName(MapEditEnvironment.problemField(error)).getString(),
                        tr("problem.env_" + MapEditEnvironment.problemRule(error)).getString()).getString();
                return false;
            }
            if (!candidate.equals(config)) {
                config.put(MapEditConfig.KEY_MAP_CONFIGURATION, MapEditConfig.configuration(candidate).copy());
                MapEditClientState.markDirty();
            }
            return true;
        } catch (IllegalArgumentException invalid) {
            inputError = tr("environment.invalid", label + ": " + invalid.getMessage()).getString();
            return false;
        }
    }

    private void environmentAction(String action) {
        if (action.equals("legacy")) {
            if (!flushForm()) return;
            legacySceneryOpen = !legacySceneryOpen;
        } else if (action.equals("preview")) {
            if (!flushForm()) return;
            MapEnvironmentClient.setPreview(!MapEnvironmentClient.previewEnabled());
        } else if (action.equals("playback")) {
            MapEnvironmentClient.setPreviewPlaying(!MapEnvironmentClient.previewPlaying());
        } else if (action.equals("speed")) {
            double speed = MapEnvironmentClient.previewSpeed();
            MapEnvironmentClient.setPreviewSpeed(speed < 0.5 ? 0.5 : speed < 1 ? 1 : speed < 2 ? 2 : speed < 4 ? 4 : 0.25);
        } else {
            NbtCompound config = MapEditClientState.working();
            if (config == null) return;
            if (action.equals("reset")) {
                confirm(tr("environment.reset_confirm"), () -> {
                    MapEditEnvironment.reset(config);
                    MapEditClientState.markDirty();
                    formEdited = false; formStash.remove(formIdentity()); inputError = null;
                    rebuildPreservingInputs();
                }, 1);
                return;
            }
            if (!flushForm()) return;
            switch (action) {
                case "motion" -> MapEditEnvironment.setMotion(config, MapEditEnvironment.Motion.values()[(MapEditEnvironment.motion(config).ordinal() + 1) % MapEditEnvironment.Motion.values().length]);
                case "snow" -> MapEditEnvironment.setSnow(config, MapEditEnvironment.Snow.values()[(MapEditEnvironment.snow(config).ordinal() + 1) % MapEditEnvironment.Snow.values().length]);
                case "shake" -> MapEditEnvironment.setFlag(config, MapEditEnvironment.FlagField.CAMERA_SHAKE, !MapEditEnvironment.getFlag(config, MapEditEnvironment.FlagField.CAMERA_SHAKE));
                case "audioMoving" -> MapEditEnvironment.setFlag(config, MapEditEnvironment.FlagField.AMBIENCE_REQUIRE_MOVING, !MapEditEnvironment.getFlag(config, MapEditEnvironment.FlagField.AMBIENCE_REQUIRE_MOVING));
                default -> { return; }
            }
            MapEditClientState.markDirty();
        }
        rebuildPreservingInputs();
    }

    // ------------------------------------------------------------- tasks and interactions

    /**
     * The tasks-and-interactions inspector rides the same flush discipline as the environment: switches
     * write through the configuration's setters, the three bounded numbers validate before the document
     * mutates, and every write ends in the shared dirty echo. / 任务与互动检查器沿用环境的冲刷纪律：
     * 开关经配置 setter 写入，三个有界数值先验证再动文档，每次写入汇入共享脏回显。
     */
    private int buildTasksInspector(NbtCompound config, int y) {
        // Four collapsible sections carry the whole page: base tasks, scene tasks, minigames and the
        // refresh-and-rewards block. A folded section keeps only its header row — fold state is pure
        // presentation, so it survives rebuilds without ever touching the document. / 四个可折叠节区
        // 承载整页：基础任务、场景任务、小游戏与刷新奖励块。折叠节区只保留头部行——折叠状态纯表现，
        // 跨重建存活且绝不触碰文档。
        int start = y;
        y = sectionStartBare(y);
        rows.add(taskSectionRow(y, tr("tasks.section.native"), null, "native"));
        y += ROW_H;
        if (taskSectionOpen("native")) {
            for (var type : MapTaskConfiguration.TaskType.values()) {
                if (!type.nativeTask()) continue;
                boolean enabled = MapTaskConfiguration.taskEnabled(config, type);
                rows.add(switchRow(y, tr("tasks." + type.key), tr(enabled ? "atrium.state.on" : "atrium.state.off"), enabled, "task:" + type.key));
                y += ROW_H;
            }
            y = panelCaptionBlock(y + 4, tr("tasks.native_hint").getString(), MUTED);
        }
        y = sectionEnd(start, y, MODULE_ACTIONS);

        start = y;
        y = sectionStartBare(y);
        rows.add(taskSectionRow(y, tr("tasks.section.scene"), null, "scene"));
        y += ROW_H;
        // Only the tasks this map can run: a scene task appears once the map has its point block (or it is already
        // on), a minigame once a quest point runs it. The rest stays one line away, behind the task point tool.
        // 只列出本图能运行的任务：场景任务在地图有其点位方块（或已开启）时出现，小游戏在有任务点运行它时出现；其余在任务点
        // 工具放置点位后出现。
        // The scan itself is requested by maybeScanStats at render time, never from this builder: the request
        // rebuilds the screen synchronously. / 扫描由渲染期的 maybeScanStats 请求，绝不在此构建器内发起：请求会同步重建界面。
        NbtCompound pointStats = MapEditClientState.workspaceStats();
        java.util.Set<String> presentBlocks = null, presentGames = null;
        if (pointStats != null) {
            presentBlocks = new java.util.HashSet<>();
            var counts = pointStats.getList("counts", net.minecraft.nbt.NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < counts.size(); i++) presentBlocks.add(counts.getCompound(i).getString("id"));
            if (pointStats.contains("minigames", net.minecraft.nbt.NbtElement.LIST_TYPE)) {
                presentGames = new java.util.HashSet<>();
                var games = pointStats.getList("minigames", net.minecraft.nbt.NbtElement.STRING_TYPE);
                for (int i = 0; i < games.size(); i++) presentGames.add(games.getString(i));
            }
        }
        if (taskSectionOpen("scene")) {
            int hidden = 0;
            for (var feature : MapTaskConfiguration.Feature.SCENE) {
                boolean enabled = MapTaskConfiguration.enabled(config, feature);
                if (presentBlocks != null && !enabled && !presentBlocks.contains(feature.pointBlock)) { hidden++; continue; }
                rows.add(switchRow(y, tr("tasks." + feature.key), tr(enabled ? "atrium.state.on" : "atrium.state.off"), enabled, "task:" + feature.key));
                y += ROW_H;
                y = panelCaptionBlock(y + 4, tr("tasks." + feature.key + "_hint").getString(), MUTED) + 2;
            }
            // A failed scan leaves every task listed, without a count that will never arrive. / 扫描失败时列出全部任务，不再显示等不到结果的“统计中”。
            if (presentBlocks == null && MapEditClientState.workspaceStatsError() == null)
                y = panelCaptionBlock(y + 4, tr("tasks.points_pending").getString(), MUTED);
            else if (hidden > 0) y = panelCaptionBlock(y + 4, tr("tasks.scene_hidden", hidden).getString(), MUTED);
        }
        y = sectionEnd(start, y, MODULE_ACTIONS);

        // The scene mechanics the converted map brought along (a thirst or pollution bar, dust cleaning); maps without
        // them show no such section. / 转换地图自带的场景机制（口渴或污染条、清灰）；没有的地图不显示该节区。
        String statusBar = MapTaskConfiguration.statusBarKind(config);
        boolean dust = MapTaskConfiguration.cleanDustAvailable(config);
        if (!statusBar.isEmpty() || dust) {
            start = y;
            y = sectionStartBare(y);
            rows.add(taskSectionRow(y, tr("tasks.section.scene_mechanics"), null, "scene_mechanics"));
            y += ROW_H;
            if (taskSectionOpen("scene_mechanics")) {
                if (!statusBar.isEmpty()) {
                    String key = "tasks.scene_status_bar." + statusBar.toLowerCase(java.util.Locale.ROOT);
                    boolean enabled = MapTaskConfiguration.statusBarEnabled(config);
                    rows.add(switchRow(y, tr(key), tr(enabled ? "atrium.state.on" : "atrium.state.off"), enabled, "task:scene_status_bar"));
                    y += ROW_H;
                    y = panelCaptionBlock(y + 4, tr(key + "_hint").getString(), MUTED) + 2;
                }
                if (dust) {
                    boolean enabled = MapTaskConfiguration.cleanDustEnabled(config);
                    rows.add(switchRow(y, tr("tasks.scene_clean_dust"), tr(enabled ? "atrium.state.on" : "atrium.state.off"), enabled, "task:scene_clean_dust"));
                    y += ROW_H;
                    y = panelCaptionBlock(y + 4, tr("tasks.scene_clean_dust_hint").getString(), MUTED) + 2;
                }
            }
            y = sectionEnd(start, y, MODULE_ACTIONS);
        }

        start = y;
        y = sectionStartBare(y);
        // The header is the expandable multi-select summary: it always reports how many of the game
        // kinds stay chosen, even while the section is folded. / 头部即可展开多选列表的摘要：即使节区
        // 折叠也始终报告游戏种类中的已选数量。
        List<String> shownGames = new ArrayList<>();
        for (String game : MapTaskConfiguration.MINIGAMES) if (presentGames == null || presentGames.contains(game)) shownGames.add(game);
        int chosen = 0;
        for (String game : shownGames) if (MapTaskConfiguration.minigameEnabled(config, game)) chosen++;
        rows.add(taskSectionRow(y, tr("tasks.section.minigames"),
                Text.literal(chosen + "/" + shownGames.size()), "minigames"));
        y += ROW_H;
        if (taskSectionOpen("minigames")) {
            boolean gamesEnabled = MapTaskConfiguration.enabled(config, MapTaskConfiguration.Feature.MINIGAMES);
            rows.add(switchRow(y, tr("tasks.minigames"), tr(gamesEnabled ? "atrium.state.on" : "atrium.state.off"), gamesEnabled, "task:minigames"));
            y += ROW_H;
            if (!gamesEnabled)
                // The switched-off master states its exact meaning: dispatch pauses while every
                // per-game choice below stays exactly where the user left it. / 关闭的总开关说明其
                // 确切含义：派发暂停，下方逐游戏选择原样保留在用户离开处。
                y = panelCaptionBlock(y + 4, tr("tasks.minigames_off_pause").getString(), WARN);
            for (String game : shownGames) {
                boolean enabled = MapTaskConfiguration.minigameEnabled(config, game);
                rows.add(switchRow(y, tr("tasks.game_" + game), tr(enabled ? "atrium.state.on" : "atrium.state.off"), enabled,
                        gamesEnabled ? "task:game_" + game : "noop"));
                y += ROW_H;
            }
            int hiddenGames = MapTaskConfiguration.MINIGAMES.size() - shownGames.size();
            if (hiddenGames > 0) y = panelCaptionBlock(y + 4, tr("tasks.minigames_hidden", hiddenGames).getString(), MUTED);
            y = panelCaptionBlock(y + 4, tr("tasks.minigames_hint").getString(), MUTED);
        }
        y = sectionEnd(start, y, MODULE_POSE);

        start = y;
        y = sectionStartBare(y);
        rows.add(taskSectionRow(y, tr("tasks.section.pacing"), null, "pacing"));
        y += ROW_H;
        if (taskSectionOpen("pacing")) {
            int w = (panelWidth() - 4) / 2;
            var form = MapEditFormLayout.STANDARD;
            var fields = MapTaskConfiguration.NumberField.values();
            for (int i = 0; i < fields.length; i++) {
                MapTaskConfiguration.NumberField field = fields[i];
                int x = panelLeft() + i % 2 * (w + 4), group = i / 2;
                Text label = tr("tasks." + field.key);
                caption(form.rowTop(y, group), label, DIM, x, w);
                taskNumbers.put(field, input(x, form.inputTop(y, group), w,
                        Integer.toString(MapTaskConfiguration.number(config, field)), label));
            }
            y = form.rowsBottom(y, (fields.length + 1) / 2);
            // The reward list follows the pacing numbers with the same honesty the rest of the page
            // keeps: these are the map's base rewards, and role or trait bonuses apply on top — the
            // note says so in full instead of letting the numbers masquerade as the complete payout. /
            // 奖励列表以与本页其余部分一致的诚实跟随节奏数值：这些是地图基础奖励，职业与词条奖励在
            // 其上另计——说明完整写明，绝不让数值冒充完整收益。
            y = panelCaptionBlock(y + 2, tr("tasks.reward_note").getString(), MUTED);
            for (var type : MapTaskConfiguration.TaskType.values()) {
                var reward = MapTaskConfiguration.reward(config, type);
                boolean custom = reward.mode() == MapTaskConfiguration.RewardMode.CUSTOM;
                // Minigame pickers reuse the same translated names the multi-select rows carry. /
                // 小游戏选择行复用多选列表同款译名。
                Text taskName = tr(type.minigame() ? "tasks.game_" + type.key : "tasks." + type.key);
                rows.add(new Row(y, ROW_H, taskName, tr(custom ? "tasks.reward_custom" : "tasks.reward_inherit"),
                        "taskReward:" + type.key, rewardEditorTask != null && rewardEditorTask.equals(type.key), panelLeft(), panelWidth()));
                y += ROW_H;
                if (rewardEditorTask != null && rewardEditorTask.equals(type.key)) {
                    // The reward editor unfolds directly below the task it belongs to: the mode rides
                    // its own switch row, and custom numbers stay hidden until the mode asks for them. /
                    // 奖励编辑器在所属任务正下方展开：模式独占开关行，自定义数值在模式要求前保持隐藏。
                    rows.add(switchRow(y, tr("tasks.reward_mode"), tr(custom ? "tasks.reward_custom" : "tasks.reward_inherit"), custom, "task:rewardMode"));
                    y += ROW_H;
                    if (!custom) {
                        y = panelCaptionBlock(y + 4, tr("tasks.reward_inherited_detail",
                                reward.coins(), reward.tokens(), reward.sanityPercent()).getString(), MUTED);
                    } else {
                        String[][] rewardFields = {
                                {"coins", Integer.toString(reward.coins())},
                                {"tokens", Integer.toString(reward.tokens())},
                                {"sanity", Integer.toString(reward.sanityPercent())}};
                        for (int i = 0; i < rewardFields.length; i++) {
                            int x = panelLeft() + i % 2 * (w + 4), group = i / 2;
                            Text label = tr("tasks.reward_" + rewardFields[i][0]);
                            caption(form.rowTop(y, group), label, DIM, x, w);
                            rewardInputs.put(rewardFields[i][0], input(x, form.inputTop(y, group), w, rewardFields[i][1], label));
                        }
                        y = form.rowsBottom(y, (rewardFields.length + 1) / 2);
                    }
                }
            }
        }
        y = sectionEnd(start, y, MODULE_POSE);
        // Task points management is a real action with its own screen; the reset is another. Both keep
        // the capsule button treatment and start a real gap below the section surface. / 任务点管理是
        // 拥有独立界面的真实动作，重置亦然。两者保留胶囊按钮处理，并与节区表面隔开真实间距。
        rows.add(row(y + 4, tr("tasks.points"), null, "task:points", false)); y += ROW_H + 4;
        rows.add(row(y, tr("tasks.reset"), null, "task:reset", false));
        return y + ROW_H;
    }

    /** Flushes the bounded task numbers exactly like the environment flush: parse, range-check per
     * field, validate the candidate tree, and only then mutate the working document. The expanded reward
     * editor's numbers ride the same discipline — an out-of-range value neither applies nor gets lost. /
     * 与冲刷环境同法冲刷有界任务数值：解析、按字段域检查、验证候选树，然后才修改工作文档。展开的奖励
     * 编辑器数值走同一纪律——越界值既不生效也不丢失。 */
    private boolean flushTasks(NbtCompound config) {
        NbtCompound candidate = config.copy();
        String label = tr("tasks.title").getString();
        try {
            for (var entry : taskNumbers.entrySet()) {
                Input input = entry.getValue();
                if (Objects.equals(input.getText(), input.appliedValue)) continue;
                var field = entry.getKey();
                label = tr("tasks." + field.key).getString();
                String text = input.getText().trim();
                int value;
                try {
                    value = Integer.parseInt(text);
                } catch (NumberFormatException invalid) {
                    inputError = tr("tasks.invalid", label, field.min, field.max).getString();
                    return false;
                }
                if (value < field.min || value > field.max) {
                    inputError = tr("tasks.invalid", label, field.min, field.max).getString();
                    return false;
                }
                MapTaskConfiguration.setNumber(candidate, field, value);
            }
            // The reward editor's numbers only apply while the document already runs custom mode for
            // this task: typed values of an inherited editor never mutate the stored custom seed. /
            // 奖励编辑器数值只在文档已处该任务自定义模式时生效：继承编辑器中键入的值绝不修改已存的
            // 自定义种子。
            MapTaskConfiguration.TaskType editorType = null;
            if (rewardEditorTask != null)
                for (var type : MapTaskConfiguration.TaskType.values())
                    if (type.key.equals(rewardEditorTask)) editorType = type;
            if (editorType != null && !rewardInputs.isEmpty()) {
                int coins = -1, tokens = -1, sanity = -1;
                boolean changed = false;
                for (var entry : rewardInputs.entrySet()) {
                    Input input = entry.getValue();
                    if (Objects.equals(input.getText(), input.appliedValue)) continue;
                    changed = true;
                }
                if (changed) {
                    for (var entry : rewardInputs.entrySet()) {
                        Input input = entry.getValue();
                        String text = input.getText().trim();
                        int max = switch (entry.getKey()) {
                            case "coins" -> MapTaskConfiguration.MAX_COINS;
                            case "tokens" -> MapTaskConfiguration.MAX_TOKENS;
                            default -> MapTaskConfiguration.MAX_SANITY_PERCENT;
                        };
                        label = input.getMessage().getString();
                        int value;
                        try {
                            value = text.isEmpty() ? 0 : Integer.parseInt(text);
                        } catch (NumberFormatException invalid) {
                            inputError = tr("tasks.invalid", label, 0, max).getString();
                            return false;
                        }
                        if (value < 0 || value > max) {
                            inputError = tr("tasks.invalid", label, 0, max).getString();
                            return false;
                        }
                        switch (entry.getKey()) {
                            case "coins" -> coins = value;
                            case "tokens" -> tokens = value;
                            default -> sanity = value;
                        }
                    }
                    var stored = MapTaskConfiguration.reward(candidate, editorType);
                    MapTaskConfiguration.setReward(candidate, editorType, new MapTaskConfiguration.Reward(
                            stored.mode(),
                            coins >= 0 ? coins : stored.coins(),
                            tokens >= 0 ? tokens : stored.tokens(),
                            sanity >= 0 ? sanity : stored.sanityPercent()));
                }
            }
            var errors = MapTaskConfiguration.validate(candidate);
            if (!errors.isEmpty()) {
                inputError = tr("tasks.invalid", label,
                        MapTaskConfiguration.NumberField.REFRESH_SECONDS.min, MapTaskConfiguration.NumberField.REFRESH_SECONDS.max).getString();
                return false;
            }
            if (!candidate.equals(config)) {
                config.put(MapEditConfig.KEY_MAP_CONFIGURATION, MapEditConfig.configuration(candidate).copy());
                MapEditClientState.markDirty();
            }
            return true;
        } catch (IllegalArgumentException invalid) {
            inputError = label + ": " + invalid.getMessage();
            return false;
        }
    }

    private void tasksAction(String action) {
        if (action.startsWith("section:")) {
            // Section folding is pure presentation exactly like the room folds: no form commit, no
            // document write, just the fold memory flipping. / 节区折叠与房间折叠同为纯表现：
            // 不提交表单、不写文档，只翻转折叠记忆。
            String key = action.substring("section:".length());
            var folds = currentFolds();
            if (!folds.remove(key)) folds.add(key);
            rebuildPreservingInputs();
            return;
        }
        NbtCompound config = MapEditClientState.working();
        if (config == null) return;
        if (action.startsWith("rewardPick:")) {
            // Opening a reward editor applies pending input of the form it leaves behind; typing in an
            // invalid state simply keeps the editor closed. / 打开奖励编辑器会先应用其身后表单的待
            // 应用输入；处于非法状态的输入只会让编辑器保持关闭。
            if (!flushForm()) return;
            String key = action.substring("rewardPick:".length());
            rewardEditorTask = key.equals(rewardEditorTask) ? null : key;
            rebuildPreservingInputs();
            return;
        }
        if (action.equals("points")) {
            // The points manager is a full screen of its own; navigation there flushes this form first,
            // exactly like every other navigation in the workbench. / 任务点管理是独立完整界面；
            // 前往时先冲刷本表单，与工作台其余导航一致。
            if (!flushForm()) return;
            dev.caecorthus.sparkdlc.client.mapedit.MapTaskPointClient.open(this);
            return;
        }
        if (action.equals("reset")) {
            // The reset restores the shipped defaults through the same setters: base tasks back on (the
            // opt-in StarRailExpress ones back off), features off, games on, rewards inherited and the pacing numbers back at their defaults —
            // explicit keys, never a compound wipe. / 恢复默认经同一组 setter 落笔：基础任务恢复开（需开启的残月任务恢复关）、
            // 任务全关、小游戏全开、奖励回到继承、节奏数值回到默认——显式键写入，绝不整组抹除。
            confirm(tr("tasks.reset_confirm"), () -> {
                for (var type : MapTaskConfiguration.TaskType.values()) {
                    if (type.nativeTask()) MapTaskConfiguration.setTaskEnabled(config, type, !type.optIn());
                    else if (!type.minigame()) MapTaskConfiguration.setTaskEnabled(config, type, false);
                }
                MapTaskConfiguration.setEnabled(config, MapTaskConfiguration.Feature.MINIGAMES, false);
                for (String game : MapTaskConfiguration.MINIGAMES)
                    MapTaskConfiguration.setMinigameEnabled(config, game, true);
                for (var type : MapTaskConfiguration.TaskType.values()) {
                    var reward = MapTaskConfiguration.reward(config, type);
                    MapTaskConfiguration.setReward(config, type, new MapTaskConfiguration.Reward(
                            MapTaskConfiguration.RewardMode.INHERIT, reward.coins(), reward.tokens(), reward.sanityPercent()));
                }
                for (var field : MapTaskConfiguration.NumberField.values())
                    MapTaskConfiguration.setNumber(config, field, field.defaultValue);
                MapTaskConfiguration.setStatusBarEnabled(config, !MapTaskConfiguration.statusBarKind(config).isEmpty());
                MapTaskConfiguration.setCleanDustEnabled(config, MapTaskConfiguration.cleanDustAvailable(config));
                MapEditClientState.markDirty();
                formEdited = false; formStash.remove(formIdentity()); inputError = null;
                rebuildPreservingInputs();
            }, 1);
            return;
        }
        if (action.equals("rewardMode")) {
            if (!flushForm()) return;
            MapTaskConfiguration.TaskType type = null;
            if (rewardEditorTask != null)
                for (var candidate : MapTaskConfiguration.TaskType.values())
                    if (candidate.key.equals(rewardEditorTask)) type = candidate;
            if (type == null) return;
            var stored = MapTaskConfiguration.reward(config, type);
            // Switching to custom seeds the explicit numbers from the values the map currently inherits,
            // so the first custom edit is a continuation of the visible defaults, never a silent reset
            // to zero. / 切到自定义时以地图当前继承的数值为显式种子，使首次自定义编辑延续可见默认，
            // 绝不静默归零。
            MapTaskConfiguration.setReward(config, type, new MapTaskConfiguration.Reward(
                    stored.mode() == MapTaskConfiguration.RewardMode.CUSTOM
                            ? MapTaskConfiguration.RewardMode.INHERIT : MapTaskConfiguration.RewardMode.CUSTOM,
                    stored.coins(), stored.tokens(), stored.sanityPercent()));
            MapEditClientState.markDirty();
            rebuildPreservingInputs();
            return;
        }
        if (!flushForm()) return;
        if (action.equals("scene_status_bar") || action.equals("scene_clean_dust")) {
            if (action.equals("scene_status_bar")) MapTaskConfiguration.setStatusBarEnabled(config, !MapTaskConfiguration.statusBarEnabled(config));
            else MapTaskConfiguration.setCleanDustEnabled(config, !MapTaskConfiguration.cleanDustEnabled(config));
            MapEditClientState.markDirty();
            rebuildPreservingInputs();
            return;
        }
        for (var feature : MapTaskConfiguration.Feature.values()) {
            if (action.equals(feature.key)) {
                MapTaskConfiguration.setEnabled(config, feature, !MapTaskConfiguration.enabled(config, feature));
                MapEditClientState.markDirty();
                rebuildPreservingInputs();
                return;
            }
        }
        for (String game : MapTaskConfiguration.MINIGAMES) {
            if (action.equals("game_" + game)) {
                MapTaskConfiguration.setMinigameEnabled(config, game, !MapTaskConfiguration.minigameEnabled(config, game));
                MapEditClientState.markDirty();
                rebuildPreservingInputs();
                return;
            }
        }
        for (var type : MapTaskConfiguration.TaskType.values()) {
            if (type.nativeTask() && action.equals(type.key)) {
                MapTaskConfiguration.setTaskEnabled(config, type, !MapTaskConfiguration.taskEnabled(config, type));
                MapEditClientState.markDirty();
                rebuildPreservingInputs();
                return;
            }
        }
    }

    // ------------------------------------------------------------- role and trait availability / 身份与词条可用性

    /** The height of one availability entry: the state row plus the dim registry-id line beneath it. / 一个可用性条目的行高：状态行加下方暗色注册 id 行。 */
    private static final int SELECTION_ROW_H = ROW_H + 10;

    /** One availability row: the registry id, its localized display name and the role or trait's own color. / 一条可用性行：注册 id、本地化显示名与身份/词条自身的颜色。 */
    private record SelectionEntry(Identifier id, Text name, boolean editable) {
        boolean matches(String query) {
            return query.isEmpty() || id.toString().contains(query) || name.getString().toLowerCase(Locale.ROOT).contains(query);
        }
    }

    /**
     * Include every registered identity, marking mode-owned entries as read-only.
     */
    private static List<SelectionEntry> selectionEntries(MapSelectionSettings.Kind kind) {
        List<SelectionEntry> entries = new ArrayList<>();
        if (kind == MapSelectionSettings.Kind.ROLE) {
            for (dev.doctor4t.wathe.api.Role role : dev.doctor4t.wathe.api.WatheRoles.ROLES) {
                String path = role.identifier().getPath();
                String key = switch (role.identifier().toString()) {
                    case "wathe:no_role", "wathe:discovery_civilian" -> KEY + "selection." + path;
                    default -> "announcement.role." + path.replace("/", ".").toLowerCase(Locale.ROOT);
                };
                Text name = Text.translatableWithFallback(key, path)
                        .styled(style -> style.withColor(readableOnPanel(role.color())));
                entries.add(new SelectionEntry(role.identifier(), name, MapSelectionSettings.configurable(role)));
            }
        } else {
            for (var trait : MapSelectionSettings.traits()) {
                Text name = Text.translatableWithFallback(trait.nameTranslationKey(), trait.id().getPath())
                        .styled(style -> style.withColor(readableOnPanel(trait.color())));
                entries.add(new SelectionEntry(trait.id(), name, true));
            }
        }
        return entries;
    }

    /**
     * The availability an untracked id falls back to. A match copies the lobby's live components and the
     * per-map overrides ride on top, so anything nothing ever mentioned stays available: enabled is the
     * neutral base state of both lists, and the first touch of any row writes an explicit entry. /
     * 未追踪 id 回退到的可用性。比赛复制大厅的实时组件、按图覆盖叠加其上，因此任何未被提及的条目保持可用：
     * 启用是两张列表的中性基态，任何行的首次触碰都会写入显式条目。
     */
    private static boolean selectionBaseEnabled() {
        return true;
    }

    /** The state a per-map inherit actually resolves to: the lobby's explicit choice when one exists, the base state otherwise. / 按图继承实际解析到的状态：大厅有显式选择时用其值，否则用基态。 */
    private static boolean selectionInheritedEnabled(@Nullable NbtCompound lobby, MapSelectionSettings.Kind kind, Identifier id) {
        if (lobby != null) {
            var lobbyChoice = MapSelectionSettings.choice(lobby, kind, id);
            if (lobbyChoice != MapSelectionSettings.Choice.INHERIT) return lobbyChoice == MapSelectionSettings.Choice.ENABLED;
        }
        return selectionBaseEnabled();
    }

    /**
     * The availability inspector reuses the task page's collapsible-section discipline: roles and traits
     * each fold away behind their own header, entries are flat state rows whose label carries the role or
     * trait color and whose dim second line is the complete registry id. In a session each row is a switch at
     * the effective state: a click flips it, a state equal to the lobby default is stored as inheritance, and
     * the state word says whether the value is the map's own (enabled / disabled) or inherited; in the lobby
     * scope the same rows are plain binary switches, the global defaults every map inherits. / 可用性检查器
     * 复用任务页的可折叠节区纪律：身份与词条各自随头部折叠，条目是扁平状态行——标签携带身份/词条颜色，下方暗色
     * 第二行是完整注册 id。会话内每行是显示有效状态的开关：点击翻转，与大厅默认相同的状态存为继承，状态文字
     * 说明该值是本图自己的（启用/禁用）还是继承的；大厅范围内同样的行是纯二元开关，即每张图继承的全局默认值。
     */
    private int buildSelectionInspector(Selection.SelectionSel sel, NbtCompound root, int y) {
        String query = selectionQuery.strip().toLowerCase(Locale.ROOT);
        int width = panelWidth() - (selectionQuery.isEmpty() ? 0 : 24);
        selectionFilter = input(panelLeft(), y, width, selectionQuery, tr("selection.search"));
        selectionFilter.formErrorRing = false;
        selectionFilter.setPlaceholder(Text.translatable(KEY + "selection.search").styled(style -> style.withColor(DIM)));
        selectionFilter.setChangedListener(value -> {
            if (selectionQuery.equals(value)) return;
            selectionQuery = value;
            filteredFolds.clear();
            scroll = 0;
            rebuildPreservingInputs();
        });
        if (!selectionQuery.isEmpty()) {
            rows.add(new Row(y, 20, Text.empty(), null, "clearSelectionSearch", false, panelRight() - 20, 20)
                    .withIcon(MapEditIcons.Icon.CLOSE, tr("selection.clear")));
        }
        y += 26;
        int matches = 0;
        int start = y;
        y = sectionStartBare(y);
        for (MapSelectionSettings.Kind kind : MapSelectionSettings.Kind.values()) {
            String kindKey = kind.name().toLowerCase(Locale.ROOT);
            List<SelectionEntry> entries = selectionEntries(kind);
            int total = entries.size();
            if (!query.isEmpty()) {
                entries.removeIf(entry -> !entry.matches(query));
                if (entries.isEmpty()) continue;
            }
            matches += entries.size();
            String section = (sel.lobby() ? "lobby_" : "map_") + kindKey + "s";
            int overrides = 0;
            for (SelectionEntry entry : entries)
                if (MapSelectionSettings.choice(root, kind, entry.id()) != MapSelectionSettings.Choice.INHERIT) overrides++;
            rows.add(taskSectionRow(y, tr(kind == MapSelectionSettings.Kind.ROLE ? "selection.section.roles" : "selection.section.traits"),
                    Text.literal((query.isEmpty() ? overrides : entries.size()) + "/" + total), section));
            y += ROW_H;
            if (taskSectionOpen(section)) {
                if (entries.isEmpty()) {
                    y = panelCaptionBlock(y + 4, tr("selection.empty").getString(), MUTED);
                } else {
                    y = buildSelectionRows(sel, root, kind, kindKey, entries, y);
                }
            }
            y = sectionEnd(start, y, MODULE_ACTIONS);
            start = y;
            y = sectionStartBare(y);
        }
        if (matches == 0 && !query.isEmpty()) return panelCaptionBlock(y, tr("selection.no_results").getString(), MUTED);
        y = panelCaptionBlock(y, tr(sel.lobby() ? "selection.lobby_hint" : "selection.inherit_hint").getString(), MUTED);
        // The caption sits outside both section surfaces: it explains the page, not one list. /
        // 说明文字位于两个节区表面之外：它解释整页而非单个清单。
        return y + 2;
    }

    private int buildSelectionRows(Selection.SelectionSel sel, NbtCompound root, MapSelectionSettings.Kind kind,
                                   String kindKey, List<SelectionEntry> entries, int y) {
        for (SelectionEntry entry : entries) {
            var choice = MapSelectionSettings.choice(root, kind, entry.id());
            boolean explicitOn = choice == MapSelectionSettings.Choice.ENABLED;
            boolean explicitOff = choice == MapSelectionSettings.Choice.DISABLED;
            boolean effective = explicitOn || !explicitOff && selectionInheritedEnabled(MapEditClientState.lobby(), kind, entry.id());
            Text state;
            Boolean pill;
            if (!entry.editable()) {
                state = tr("selection.system");
                pill = null;
            } else if (sel.lobby()) {
                // The shared global list is binary exactly as the lobby's own components are: the first
                // touch of an untracked row writes the explicit opposite of the base state. /
                // 共享全局清单与大厅自身组件同为二元：未追踪行的首次触碰写入基态的显式反面。
                boolean on = !explicitOff;
                state = tr(on ? "atrium.state.on" : "atrium.state.off");
                pill = on;
            } else {
                // Every editable row shows its switch at the effective state; the label says whether that state
                // is the map's own or inherited from the shared lobby defaults. / 每个可编辑行都显示有效状态的开关；
                // 标签说明该状态是本图自己的设置还是继承自大厅共享默认值。
                state = explicitOn ? tr("selection.state.enabled")
                        : explicitOff ? tr("selection.state.disabled")
                        : tr("selection.state.inherit");
                pill = effective;
            }
            rows.add(new Row(y, SELECTION_ROW_H, entry.name(), state,
                    "selection:" + kindKey + ":" + (sel.lobby() ? "lobby" : "map") + ":" + entry.id(),
                    false, panelLeft(), panelWidth(), null, null, pill));
            y += SELECTION_ROW_H + 1;
        }
        return y + 3;
    }

    /**
     * One click on an availability row. The write goes straight through {@link MapSelectionSettings#set} into
     * the owning tree — the session working copy or the shared lobby draft — and flags exactly that half
     * dirty; the staged-save machinery and the lobby patch decide what reaches the wire, never this handler.
     * 可用性行的一次点击。写入经 {@link MapSelectionSettings#set} 直接进入所属树——会话工作副本或共享大厅草稿——
     * 并只把对应一半标脏；暂存保存机制与大厅补丁决定什么上线，此处理器绝不参与。
     */
    private void selectionAction(String rest) {
        String[] parts = rest.split(":", 4);
        if (parts.length != 4) return;
        MapSelectionSettings.Kind kind = switch (parts[0]) {
            case "role" -> MapSelectionSettings.Kind.ROLE;
            case "trait" -> MapSelectionSettings.Kind.TRAIT;
            default -> null;
        };
        boolean lobby = parts[1].equals("lobby");
        Identifier id = Identifier.tryParse(parts[2] + ":" + parts[3]);
        if (kind == null || id == null) return;
        if (kind == MapSelectionSettings.Kind.ROLE) {
            var role = dev.doctor4t.wathe.api.WatheRoles.getRole(id);
            if (role == null || !MapSelectionSettings.configurable(role)) return;
        }
        if (lobby && MapEditClientState.hasSession()) return;
        // Availability writes ride the same flush discipline as the task switches: pending input of the
        // form applies first, invalid input simply keeps the click inert. / 可用性写入沿用任务开关的冲刷
        // 纪律：表单待应用输入先提交，非法输入只会让这次点击无效。
        if (!flushForm()) return;
        NbtCompound root = lobby ? MapEditClientState.lobby() : MapEditClientState.working();
        if (root == null) return;
        var choice = MapSelectionSettings.choice(root, kind, id);
        MapSelectionSettings.Choice next;
        if (lobby) {
            next = choice == MapSelectionSettings.Choice.DISABLED ? MapSelectionSettings.Choice.ENABLED : MapSelectionSettings.Choice.DISABLED;
        } else {
            // A click flips the switch. A state equal to the shared default is stored as inheritance, so the
            // map keeps only its real overrides and follows later lobby changes everywhere else. / 点击翻转开关。
            // 与共享默认值相同的状态存为继承，本图只保留真正的覆盖，其余处继续跟随大厅之后的修改。
            boolean inherited = selectionInheritedEnabled(MapEditClientState.lobby(), kind, id);
            boolean effective = choice == MapSelectionSettings.Choice.ENABLED
                    || choice != MapSelectionSettings.Choice.DISABLED && inherited;
            boolean flipped = !effective;
            next = flipped == inherited ? MapSelectionSettings.Choice.INHERIT
                    : flipped ? MapSelectionSettings.Choice.ENABLED : MapSelectionSettings.Choice.DISABLED;
        }
        if (next == choice) return;
        MapSelectionSettings.set(root, kind, id, next);
        if (lobby) MapEditClientState.markLobbyDirty();
        else MapEditClientState.markDirty();
        rebuildPreservingInputs();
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
        return input(x, y, w, value, label, 96);
    }

    /**
     * {@code maxLength} is in force before the text goes in: the widget cuts a longer value at once.
     * {@code maxLength} 先于文字生效：控件会立刻截断更长的值。
     */
    private Input input(int x, int y, int w, String value, Text label, int maxLength) {
        Input input = new Input(x, y, w, label);
        input.setMaxLength(maxLength);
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
        if (selected instanceof MapEditPickTarget.Pos pos) {
            var p = pos.scope() == MapEditPickTarget.Scope.LOBBY
                    ? MapEditClientState.lobby() == null ? null : MapEditConfig.readLobbySpawnPos(MapEditClientState.lobby())
                    : config == null ? null : MapEditConfig.readOrientedPos(config, pos.variablesKey());
            return p == null ? null : new double[]{p.x(), p.y(), p.z(), p.yaw(), p.pitch()};
        }
        if (selected instanceof MapEditPickTarget.SceneryCenter && config != null) {
            var center = MapSceneryConfig.read(config).center();
            return center == null ? null : new double[]{center.x(), center.y(), center.z(), center.yaw(), 0};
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
            if (selection instanceof Selection.StructureSel selected && config != null && !flushStructureWeight(config, selected)) {
                return false;
            }
            if (selection instanceof Selection.EnvironmentSel && config != null && !flushEnvironment(config)) return false;
            if (selection instanceof Selection.TasksSel && config != null && !flushTasks(config)) return false;
            if (selection == null && config != null && !flushPlayerSettings(config)) return false;
            if (selection == null && config != null && !flushRules(config, false)) return false;
            if (selection instanceof Selection.LobbyRulesSel && MapEditClientState.lobby() != null
                    && !flushRules(MapEditClientState.lobby(), true)) return false;
            if (selection instanceof Selection.ScenerySel scenery && config != null && !flushScenery(config, scenery.clipId())) return false;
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
                } else if (target instanceof MapEditPickTarget.Pos pos && pos.scope() == MapEditPickTarget.Scope.LOBBY) {
                    // The lobby pose edits its own flat tree: finite coordinates inside the same
                    // bounds the server re-checks, angles limited the way every pose input is. /
                    // 大厅姿态编辑自己的扁平树：坐标有限且落在服务端复核的同一界限内，角度按所有
                    // 姿态输入的方式限制。
                    if (Math.abs(value[4]) > 90) throw new NumberFormatException();
                    if (Math.abs(value[0]) > 29_999_984 || Math.abs(value[2]) > 29_999_984) throw new NumberFormatException();
                    if (MapEditClientState.lobby() != null) {
                        MapEditConfig.writeLobbySpawnPos(MapEditClientState.lobby(),
                                new MapEditConfig.OrientedPos(value[0], value[1], value[2], (float) value[3], (float) value[4]));
                        MapEditClientState.markLobbyDirty();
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
            case "imports" -> buildImportsOverlay();
            case "manage" -> buildManageOverlay();
            case "more" -> buildMoreOverlay();
            case "voting" -> buildVotingOverlay();
            case "point" -> { overlayRow(0, tr("panel.remove_spawn"), "removeSelectedPoint"); overlayContentHeight = ROW_H + 4; }
            default -> { }
        }
    }

    private int overlayX() { return overlayPanelLeft() + 8; }
    private int overlayW() { return overlayPanelRight() - overlayPanelLeft() - 16; }

    /**
     * The overlay panel's rectangle. The capsule's more menu is a compact popover right under its button, as tall
     * as its few entries; every other overlay keeps the centered full-height panel. / 覆盖层面板矩形。胶囊的更多菜单
     * 是紧贴其按钮下方的小弹出层，高度只够容下几项；其余覆盖层保持居中的全高面板。
     */
    private boolean compactOverlay() { return "more".equals(overlay) && !geometry().narrow(); }
    private int overlayPanelLeft() {
        if (!compactOverlay()) return geometry().overlayLeft();
        var layout = geometry();
        return Math.max(MapEditDrawerLayout.MARGIN, Math.min(layout.capsuleLeft() + 4 + 360 - 200, width - 206));
    }
    private int overlayPanelRight() { return compactOverlay() ? overlayPanelLeft() + 200 : geometry().overlayRight(); }
    private int overlayPanelBottom() {
        int full = geometry().overlayBottom(toolbarRowCount);
        // Every overlay but the library is as tall as its content, so a short panel no longer trails a dark
        // empty column. / 除地图库外，覆盖层高度随内容，短面板不再拖着一截空白深色区域。
        if ("library".equals(overlay)) return full;
        return Math.min(full, Math.max(overlayContentTop() + 40, overlayContentTop() + overlayContentHeight + 10));
    }
    private boolean overlayPanelHit(double x, double y) {
        return x >= overlayPanelLeft() && x < overlayPanelRight()
                && y >= geometry().overlayTop(toolbarRowCount) && y < overlayPanelBottom();
    }
    /** Content top below the overlay header (the title row and, for the library, the search box). / 覆盖层内容顶边。 */
    private int overlayContentTop() { return geometry().overlayTop(toolbarRowCount) + 20 + ("library".equals(overlay) ? 20 : 0)
            + ("imports".equals(overlay) ? 24 : 0); }
    private int overlayViewBottom() { return overlayPanelBottom() - 6; }

    /** Rows and captions follow the card's inscribed edges while a card is open. / 行与说明在卡片敞开期间跟随卡片内缘。 */
    private int contentX() { return cardX >= 0 ? cardX : overlayX(); }
    private int contentW() { return cardW >= 0 ? cardW : overlayW(); }

    private void overlayRow(int y, Text text, String action) {
        // Content overlays mix actions with readings, so their actions wear a button surface, edged on the
        // same text line as the captions around them; the more menu is a plain menu. / 内容覆盖层中操作与
        // 读数混排，操作带按钮底色，左右边缘落在周围说明的文字线上；更多菜单是普通菜单。
        boolean button = !"more".equals(overlay) && !"point".equals(overlay);
        int inset = button ? overlayTextInset() : 0;
        Row row = new Row(y, ROW_H, text, null, action, false, contentX() + inset, contentW() - inset * 2);
        overlayRows.add(row);
        if (button) overlayButtons.add(row);
    }

    private void overlayRowW(int y, Text text, String action, int x, int w) {
        overlayRows.add(new Row(y, ROW_H, text, null, action, false, x, w));
    }

    /** Overlay titles, captions and paragraphs start where the action rows' labels do, past the selection gutter. /
     * 覆盖层标题、说明与段落与操作行标签同起点，越过选中标记栏。 */
    private int overlayTextInset() { return cardX >= 0 ? 0 : SELECT_BAR_W + SELECT_BAR_GAP; }

    private void overlayCaption(int y, Text text, int color) {
        // Import captions share the action rows' text baseline, including their selection gutter.
        int inset = overlayTextInset();
        overlayCaptions.add(new Caption(y, text, color, contentX() + inset, contentW() - inset));
    }

    /**
     * Opens a card: rows and captions added before {@link #cardEnd} sit inside its 10-pixel padding,
     * modules keep 15 pixels of air between them. / 打开一张卡片：{@link #cardEnd} 之前加入的行与说明
     * 落在其 10 像素内边距内，模块间留白 15 像素。
     */
    private int cardBegin(int y) {
        // Card content starts on the overlay's text line (title and loose captions), 10 px inside the card on
        // both sides. / 卡片内容起于覆盖层文字线（标题与卡外说明），左右均距卡片边 10px。
        cardX = overlayX() + SELECT_BAR_W + SELECT_BAR_GAP;
        cardW = overlayW() - (SELECT_BAR_W + SELECT_BAR_GAP) * 2;
        cardContentStart = y + 10;
        return cardContentStart;
    }

    private int cardEnd(int y) {
        int contentBottom = y + 2;
        overlayCards.add(new int[]{cardContentStart - 10, contentBottom + 8});
        cardX = cardW = cardContentStart = -1;
        return contentBottom + 8 + 15;
    }

    private void buildLibraryOverlay() {
        MapEditDrawerLayout layout = geometry();
        int x = overlayX();
        // The search box spans exactly the entries below it, starting on the title's text line. /
        // 搜索框与下方条目等宽，起于标题文字线。
        searchField = new Input(x + 8, layout.overlayTop(toolbarRowCount) + 22, overlayW() - 16, 16, tr("library.search"));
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
            String importState = entry.info().getString("importState");
            if ("INCOMPATIBLE".equals(importState)) marks.append('[').append(tr("import.mark.incompatible").getString()).append(']');
            else if ("CHECKING".equals(importState)) marks.append('[').append(tr("import.mark.checking").getString()).append(']');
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
                overlayCaption(y, tr("stats.total", String.format(Locale.ROOT, "%,d", stats.getLong("total"))), TEXT);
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
                                null, name.copy().append(Text.literal("\n" + id)), null);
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

    /**
     * One full paragraph inside an overlay, wrapped to the column width. Explicit newlines in the text are
     * honoured as real line breaks before the width wrap runs — scan failures carry theirs from the server,
     * and dropping them would merge two reports into one unreadable sentence.
     * 覆盖层内的完整段落，按列宽换行。文本中的显式换行先在宽度换行之前作为真实换行保留——扫描失败行从服务端
     * 携带换行，丢弃它们会把两份报告揉进一句无法阅读的话里。
     */
    private int overlayParagraph(int y, Text text, int color) {
        for (String segment : text.getString().split("\n", -1)) {
            String remaining = segment;
            while (!remaining.isEmpty()) {
                String line = fitLine(remaining, contentW() - overlayTextInset());
                if (line.isEmpty()) break;
                overlayCaption(y, Text.literal(line), color);
                remaining = remaining.substring(line.length()).stripLeading();
                y += LINE;
            }
        }
        return y;
    }

    private int buildAdaptationReport(int y, NbtCompound report) {
        NbtList changes = report.getList("changes", NbtElement.COMPOUND_TYPE);
        y = overlayParagraph(y, tr("import.adaptation_summary", changes.size()), ACCENT) + 3;
        overlayRow(y, tr(adaptationDetailsExpanded ? "import.adaptation_collapse" : "import.adaptation_expand"),
                "importAdaptationDetails"); y += ROW_H;
        if (!adaptationDetailsExpanded) return y + 5;
        for (int i = 0; i < changes.size(); i++) {
            NbtCompound change = changes.getCompound(i);
            String rule = switch (change.getString("kind")) {
                case "canonicalize_block", "canonicalize_item", "canonicalize_entity", "canonicalize_block_entity" -> "rename";
                case "drop_redundant_property" -> "property";
            case "drop_behavioral_property" -> "behavior";
                default -> "retained";
            };
            y = overlayParagraph(y, tr("import.adaptation." + rule, change.getLong("count")),
                    rule.equals("retained") ? WARN : TEXT);
            String description = change.getString("from");
            if (!change.getString("to").isBlank()) description += " → " + change.getString("to");
            if (!change.getString("property").isBlank()) description += " · " + change.getString("property") + "=" + change.getString("value");
            y = overlayParagraph(y, Text.literal(description), MUTED);
            if (!change.getString("detail").isBlank()) y = overlayParagraph(y, Text.literal(change.getString("detail")), DIM);
            y += 4;
        }
        if (report.getLong("omitted") > 0) y = overlayParagraph(y, tr("import.adaptation_omitted", report.getLong("omitted")), WARN);
        return y + 5;
    }

    private int buildImportDiagnostics(int y) {
        var entry = MapEditClientState.mapEntry(MapEditClientState.maintenanceMap());
        if (entry == null || !entry.info().contains("importDiagnostics", NbtElement.COMPOUND_TYPE)) return y;
        NbtCompound info = entry.info();
        NbtCompound report = info.getCompound("importDiagnostics");
        overlayRow(y, tr("import.copy_report"), "importCopyReport"); y += ROW_H + 4;
        if (!MapEditClientState.maintenanceBusy()) {
            overlayRow(y, tr("import.recheck"), "maintenanceScan"); y += ROW_H + 4;
            y = overlayParagraph(y, tr("import.automatic"), MUTED) + 3;
            if (report.getBoolean("checked") && !report.getBoolean("blocking")
                    && "ACTIVE".equals(info.getString("importState"))) {
                overlayRow(y, tr("import.open_editor"), "importOpenEditor"); y += ROW_H + 4;
            }
            // The placeholder-copy entry is justified by the blocking issues themselves: an
            // incompatible original carries no repair ledger yet — that is exactly what the copy is
            // for — so the offer keys on missing/invalid content findings instead. A real repair copy
            // (the ledger compound's own flag, never a filename guess) never parents another one. /
            // 占位副本入口由阻塞问题本身支撑：不兼容的原图尚没有修复账本——副本正是为此而建——因此入口
            // 看缺失/无效内容发现而非账本。真正的修复副本（账本自身的标记，绝不靠文件名猜测）绝不繁衍副本。
            boolean realRepairCopy = report.contains("repair", NbtElement.COMPOUND_TYPE)
                    && report.getCompound("repair").getBoolean("repair");
            boolean missingContent = report.getBoolean("blocking");
            if (missingContent) {
                boolean found = false;
                NbtList issues = report.getList("issues", NbtElement.COMPOUND_TYPE);
                for (int i = 0; i < issues.size(); i++) {
                    String kind = issues.getCompound(i).getString("kind");
                    if (kind.equals("missing_block") || kind.equals("invalid_block_property")
                            || kind.equals("missing_block_entity") || kind.equals("invalid_block_entity")) { found = true; break; }
                }
                missingContent = found;
            }
            if (!realRepairCopy && missingContent) {
                overlayRow(y, tr("repair.create_copy"), "repairCreateCopy"); y += ROW_H + 4;
            }
        }
        // The way into a finished copy activates only once the copy is really registered with its
        // repair summary scanned in — opening it while the creation future returned but the scan has
        // not landed yet would just fail. / 进入已完成副本的路径只在副本真实登记且修复摘要扫描入库后激活：
        // 创建 future 已返回而扫描尚未登记时直接开图只会失败。
        Identifier repairCopyId = Identifier.of(entry.mapId().getNamespace(), entry.mapId().getPath() + "_repair");
        NbtCompound maintenanceReply = MapEditClientState.maintenanceInfo();
        boolean copyDone = maintenanceReply != null && "repairCopy".equals(maintenanceReply.getString("operation"))
                && "done".equals(maintenanceReply.getString("state")) && maintenanceReply.contains("repairMap", NbtElement.STRING_TYPE);
        if (copyDone) repairCopyId = Identifier.of(maintenanceReply.getString("repairMap"));
        var copyEntry = MapEditClientState.mapEntry(repairCopyId);
        boolean copyRegistered = copyEntry != null && !copyEntry.mapId().equals(entry.mapId())
                && copyEntry.info().contains("importDiagnostics", NbtElement.COMPOUND_TYPE)
                && copyEntry.info().getCompound("importDiagnostics").contains("repair", NbtElement.COMPOUND_TYPE)
                && copyEntry.info().getCompound("importDiagnostics").getCompound("repair").getBoolean("repair");
        if (copyRegistered) {
            overlayRow(y, tr("repair.enter_copy", repairCopyId.toString()), "repairEnterCopy:" + repairCopyId); y += ROW_H + 4;
        }
        NbtCompound operation = MapEditClientState.maintenanceInfo();
        if (operation != null && operation.contains("adaptedMap", NbtElement.STRING_TYPE)) {
            String adaptedMap = operation.getString("adaptedMap");
            y = overlayParagraph(y, tr("import.adapted_copy", adaptedMap), GREEN) + 3;
            overlayRow(y, tr("import.view_adapted"), MapEditClientState.mapEntry(Identifier.of(adaptedMap)) == null
                    ? "noop" : "importViewAdapted:" + adaptedMap); y += ROW_H;
            y = buildAdaptationReport(y, operation.getCompound("adaptation"));
        } else if (report.contains("adaptation", NbtElement.COMPOUND_TYPE)) {
            y = buildAdaptationReport(y, report.getCompound("adaptation"));
        }
        y += 5;
        if ("CHECKING".equals(info.getString("importState"))) {
            y = overlayParagraph(y, tr("import.checking"), ACCENT) + 5;
        } else if (report.getBoolean("blocking")) {
            y = overlayParagraph(y, tr("import.blocked"), ERROR) + 5;
            NbtList issues = report.getList("issues", NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < issues.size(); i++) {
                NbtCompound issue = issues.getCompound(i);
                String kind = issue.getString("kind");
                String known = switch (kind) {
                    case "missing_block", "invalid_block_property", "missing_block_entity", "invalid_block_entity",
                            "missing_entity", "missing_biome", "invalid_block_data" -> kind;
                    default -> "default";
                };
                y = overlayParagraph(y, tr("import.issue." + known, issue.getLong("count")), ERROR);
                y = overlayParagraph(y, Text.literal(issue.getString("id")), TEXT);
                if (!issue.getString("detail").isBlank()) y = overlayParagraph(y, Text.literal(issue.getString("detail")), MUTED);
                NbtList samples = issue.getList("samples", NbtElement.STRING_TYPE);
                if (!samples.isEmpty()) {
                    List<String> locations = new ArrayList<>();
                    for (NbtElement sample : samples) locations.add(sample.asString());
                    y = overlayParagraph(y, tr("import.locations", String.join(" / ", locations)), DIM);
                }
                y = overlayParagraph(y, tr("import.fix." + known), MUTED) + 8;
            }
            if (report.getInt("omitted") > 0) y = overlayParagraph(y, tr("import.omitted", report.getInt("omitted")), ERROR) + 3;
        } else if ("DRAFT".equals(info.getString("importState"))) {
            y = overlayParagraph(y, tr("import.unresolved"), ERROR) + 4;
        } else if (report.getBoolean("checked")) {
            y = overlayParagraph(y, tr("import.compatible"), GREEN) + 4;
        }
        if ("BROKEN".equals(info.getString("importState")) && !info.getString("importFailure").isBlank())
            y = overlayParagraph(y, Text.literal(info.getString("importFailure")), ERROR) + 4;
        return y + 8;
    }

    /**
     * The interactive repair section of the maintenance overlay: the live query report drives the
     * group rows; before the first query the import pre-scan summary explains why the panel exists.
     * Everything here addresses the server's ledger coordinates only — the panel never asks for or
     * sends a world position. / 维护覆盖层的交互修复区：实时查询报告驱动分组行；首次查询前由导入
     * 预检摘要说明面板存在的原因。这里只用服务端台账坐标寻址——面板从不索取或发送世界坐标。
     */
    private int buildRepairPanel(int y, NbtCompound importReport) {
        NbtCompound live = MapEditRepairClient.report();
        boolean liveHere = live != null && Objects.equals(MapEditRepairClient.map(), MapEditClientState.maintenanceMap());
        boolean prescanned = importReport.contains("repair", NbtElement.COMPOUND_TYPE);
        // Repair copies always offer the panel: the ledger lives in them even before the first query.
        // The ledger compound's own flag decides — never a filename guess. / 修复副本始终提供面板：
        // 账本在首次查询之前就在；用账本自身的标记判断，绝不靠文件名猜测。
        boolean repairCopyTarget = prescanned && importReport.getCompound("repair").getBoolean("repair");
        if (!liveHere && !prescanned && !repairCopyTarget) return y;
        y += 4;
        y = overlayParagraph(y, tr("repair.panel_title"), TEXT) + 2;
        if (!liveHere && prescanned) {
            NbtCompound summary = importReport.getCompound("repair");
            y = overlayParagraph(y, tr("repair.missing_summary", summary.getLong("remaining"), summary.getLong("total")), WARN) + 2;
        }
        // Progress and outcomes read as honest text lines: a working mutation reports the server's own
        // changed/skipped/total tally, a timeout keeps the last report instead of pretending freshness. /
        // 进度与结果如实成文：进行中的修改显示服务端自己的 changed/skipped/total；超时保留最近报告而不伪装新鲜。
        NbtCompound reply = MapEditRepairClient.lastReply();
        if (MapEditRepairClient.busy()) {
            y = overlayParagraph(y, tr(reply != null && reply.contains("total") ? "repair.working_progress" : "repair.working",
                    reply == null ? 0L : reply.getLong("changed"), reply == null ? 0L : reply.getLong("skipped"),
                    reply == null ? 0L : reply.getLong("total")), ACCENT) + 2;
        } else if (MapEditRepairClient.timedOut()) {
            y = overlayParagraph(y, tr("repair.timeout"), ERROR) + 2;
        } else if (reply != null && "failed".equals(reply.getString("state"))) {
            String code = MapEditRepairClient.error();
            Text failure = code.isEmpty() ? Text.literal(reply.getString("message")) : tr("repair.error." + code);
            if (failure.getString().equals("repair.error." + code)) failure = Text.literal(reply.getString("message"));
            y = overlayParagraph(y, tr("repair.failed", failure.getString()), ERROR) + 2;
        } else if (reply != null && "done".equals(reply.getString("state")) && reply.contains("total")
                && reply.getLong("total") > 0) {
            y = overlayParagraph(y, tr("repair.done_progress", reply.getLong("changed"), reply.getLong("skipped"), reply.getLong("total")), GREEN) + 2;
        }
        if (MapEditRepairClient.saveRequired())
            y = overlayParagraph(y, tr("repair.save_recheck_hint"), WARN) + 2;
        if (!MapEditRepairClient.busy())
            y = overlayParagraph(y, tr("repair.live_hint"), MUTED) + 3;

        // The target input is overlay content: it scrolls with the rows and is visible only fully
        // inside the viewport, exactly like the inspector's inputs. It stays put while a mutation
        // runs — hiding it mid-operation would quietly discard whatever the user was typing. /
        // 目标输入是覆盖层内容：随行滚动，与检查器输入一样只有完全在视口内才可见。修改进行中保持原位——
        // 中途隐藏会悄悄丢弃用户正在输入的内容。
        overlayCaption(y, tr("repair.target_input"), MUTED);
        y += LINE + 2;
        repairInputY = y;
        repairInput = new Input(overlayX(), overlayContentTop() + y, overlayW(), 20, tr("repair.target_input"));
        repairInput.inputZone = "overlay";
        repairInput.formErrorRing = false;
        repairInput.setMaxLength(256);
        repairInput.setText(repairTargetText);
        repairInput.setChangedListener(value -> repairTargetText = value);
        addDrawableChild(repairInput);
        y += 24;
        if (!MapEditRepairClient.validTargetId(repairTargetText)) {
            y = overlayParagraph(y, tr("repair.invalid_target"), ERROR) + 2;
        }

        if (!MapEditRepairClient.busy()) {
            overlayRow(y, tr(liveHere ? "repair.recheck" : "repair.query"), "repairQuery"); y += ROW_H + 2;
        }
        if (!liveHere) return y + 4;

        y = overlayParagraph(y, tr("repair.groups_summary", live.getLong("remaining"), live.getLong("total")), TEXT) + 3;
        var groups = MapEditRepairClient.groups();
        for (var group : groups) {
            boolean open = MapEditRepairClient.selectedGroup() == group.index();
            // Group headers fold exactly like the library groups: the chevron lives in the row's own
            // left strip, the row is never a selection. / 分组头与图库一致折叠：箭头在行自身左条内。
            overlayRows.add(new Row(y, ROW_H, Text.literal(group.id()), Text.literal(group.remaining() + "/" + group.total()),
                    "repairGroup:" + group.index(), false, overlayX(), overlayW())
                    .withIcon(null, tr(open ? "atrium.room_collapse" : "atrium.room_expand")));
            y += ROW_H;
            if (!open) continue;
            overlayCaption(y, tr(group.kind().equals("block_entity") ? "repair.kind_block_entity" : "repair.kind_block"), DIM);
            y += LINE + 2;
            java.util.List<Integer> sampleIndexes = MapEditRepairClient.sampleIndexes(group.index());
            for (int i = 0; i < group.samples().size(); i++) {
                String sample = group.samples().get(i);
                int ledgerIndex = group.sampleIndex(sampleIndexes, i);
                // Samples without explicit ledger indexes are display-only proof; with them the row
                // locates that exact position. Neither path ever sends a coordinate upstream. /
                // 无显式下标的样例仅作展示证据；有下标时该行定位该精确位置。两条路都不会上行坐标。
                if (ledgerIndex >= 0) {
                    overlayRow(y, tr("repair.sample_at", sample), "repairSample:" + group.index() + ":" + ledgerIndex);
                    y += ROW_H;
                } else {
                    overlayCaption(y, Text.literal(sample), DIM);
                    y += LINE;
                }
            }
            y += 2;
            boolean idle = !MapEditRepairClient.busy();
            overlayRow(y, tr("repair.locate_next"), idle ? "repairLocate:" + group.index() : "noop"); y += ROW_H + 4;
            boolean validTarget = MapEditRepairClient.validTargetId(repairTargetText);
            overlayRow(y, tr("repair.replace_all", group.remaining()), idle && validTarget ? "repairReplaceAll:" + group.index() : "noop"); y += ROW_H + 4;
            overlayRow(y, tr("repair.ignore_all", group.remaining()), idle ? "repairIgnoreAll:" + group.index() : "noop"); y += ROW_H + 4;
            y += 3;
        }
        if (groups.isEmpty()) y = overlayParagraph(y, tr("repair.nothing_pending"), GREEN) + 3;

        // The sticky single-position operations act on the last LOCATE answer; they outlive the
        // thirty-second highlight because forgetting the target would force a pointless re-locate. /
        // 持久的单位置操作作用于最近一次 LOCATE 答复；高亮三十秒消退后它们仍在——遗忘目标只会逼用户无谓地重新定位。
        if (MapEditRepairClient.focusedPos() != null) {
            y += 3;
            var pos = MapEditRepairClient.focusedPos();
            y = overlayParagraph(y, tr("repair.focused_at", pos.getX() + "," + pos.getY() + "," + pos.getZ(),
                    MapEditRepairClient.focus() != null ? tr("repair.focus_highlight_on").getString() : tr("repair.focus_highlight_off").getString()), TEXT) + 2;
            // The sticky target predates a finished mutation: say so plainly instead of presenting it
            // as fresh — re-locating after the save/recheck is the honest continuation. It stays
            // clickable because re-operating on an already-resolved position is a harmless server-side
            // no-op. / 持久目标早于一次已完成的修改：如实说明而不是冒充新鲜——保存复检后重新定位才是
            // 诚实后续。它保持可点，因为对已解决的位置重复操作只是无害的服务端空转。
            if (MapEditRepairClient.mutationSinceFocus())
                y = overlayParagraph(y, tr("repair.focus_stale"), WARN) + 2;
            boolean idle = !MapEditRepairClient.busy();
            boolean validTarget = MapEditRepairClient.validTargetId(repairTargetText);
            overlayRow(y, tr("repair.locate_again"), idle ? "repairLocateFocused" : "noop"); y += ROW_H + 4;
            overlayRow(y, tr("repair.replace_one"), idle && validTarget ? "repairReplaceOne" : "noop"); y += ROW_H + 4;
            overlayRow(y, tr("repair.ignore_one"), idle ? "repairIgnoreOne" : "noop"); y += ROW_H + 4;
        } else {
            y = overlayParagraph(y, tr("repair.no_focus"), DIM) + 2;
        }
        return y + 4;
    }

    /**
     * The storage half of the file management split: directory usage, the cleanup candidates, the
     * completed records and the unmapped legacy directories. Import diagnostics, repairs and the
     * scan/convert pipeline live in the imports overlay — this page never retells them.
     * 文件管理拆分的存储半边：目录占用、待清理项、已清理记录与未归属旧目录。导入诊断、修复与扫描/转换
     * 流程在导入覆盖层——本页绝不复述它们。
     */
    private void buildMaintenanceOverlay() {
        int y = 4;
        boolean busy = MapEditClientState.maintenanceBusy();
        if (!busy) {
            overlayRow(y, tr("maintenance.refresh_sources"), "maintenanceRefreshSources"); y += ROW_H + 3;
        } else { overlayCaption(y, tr("maintenance.queued_hint"), ACCENT); y += LINE + 3; }
        var sources = MapEditClientState.maintenanceSources().stream()
                .filter(entry -> !MapEditClientState.sourceInternal(entry.mapId())).toList();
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
            overlayRow(y, tr("maintenance.select_all"), "maintenanceSelectAll"); y += ROW_H + 4;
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
                for (var entry : legacy) {
                    y = maintenanceSourceRow(y, entry, false);
                    // Legacy directories with real terrain offer their import entry right where they are
                    // listed: the jump aims the imports overlay at exactly this directory. Directories
                    // without importable content say so in one short line instead of a dead button. /
                    // 有真实地形的旧目录在列出处直接提供导入入口：跳转后导入覆盖层正对该目录；
                    // 无可导入内容的目录用一行短说明代替死按钮。
                    if (MapEditClientState.sourceImportable(entry.mapId())) {
                        overlayRow(y, tr("imports.import_this", entry.displayName()),
                                MapEditClientState.maintenanceBusy() ? "noop" : "maintenanceImportLegacy:" + entry.mapId());
                        y += ROW_H + 2;
                    } else {
                        y = overlayParagraph(y, tr("imports.not_importable"), DIM) + 2;
                    }
                }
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
            // Import traffic belongs to the imports page: the storage page points there instead of
            // retelling the pipeline. The wording follows the import's own state machine — while the
            // request is in flight the page is where progress lives, afterwards it is where the
            // finished verdict lives; claiming an in-flight import after it finished would lie. /
            // 导入流量属于导入页：存储页指路而非复述流水线。措辞跟随导入自身状态机——请求在途时该页
            // 承载进度，结束后承载终局裁决；已完成后仍声称正在导入即不实陈述。
            if ("importSource".equals(info.getString("operation"))) {
                overlayRow(y, tr(MapEditClientState.importSourceInFlight() ? "imports.view_imports" : "imports.view_result"),
                        "maintenanceGotoImports");
                y += ROW_H;
            }
            if (info.getBoolean("alreadyCleaned")) y = overlayParagraph(y, tr("maintenance.already_done"), ACCENT);
            else if ("retire".equals(info.getString("operation")) && "done".equals(state)) {
                overlayCaption(y, tr("maintenance.reclaimed", info.getInt("files"), info.getLong("bytes")), TEXT); y += LINE;
            } else if (info.contains("bytes", NbtElement.LONG_TYPE)) {
                overlayCaption(y, tr("maintenance.bytes", info.getLong("bytes")), TEXT); y += LINE;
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
                overlayRow(y, tr("maintenance.inspect"), "maintenanceInspect"); y += ROW_H + 4;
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

    /**
     * The imports half of the file management split: adding sources, the scan/copy/convert progress and
     * the compatibility diagnostics with their repairs. Technical details — exact paths, naming rules and
     * migration records — start folded; the page itself stays short. Legacy source directories list here
     * with their confirmed import action, so an unmapped world never needs a manual rename or marker.
     * 文件管理拆分的导入半边：添加来源、扫描/复制/转换进度与兼容诊断及修复。技术细节——精确路径、命名规则
     * 与迁移记录——默认折叠，页面本身保持简短。旧源目录在此列出并附确认式导入动作，未归属世界无需手工
     * 改名或创建标记。
     */
    private void buildImportsOverlay() {
        buildImportsChrome();
        int y = switch (importsView) {
            case "records" -> buildImportsRecordsPage();
            case "detail" -> buildImportDetailPage();
            default -> buildImportsAddPage();
        };
        overlayContentHeight = y + 4;
    }

    /**
     * The fixed chrome strip: back entry for the detail, then the two tabs. Positions are relative to
     * the overlay's own top edge and never join the scroll content. / 固定镶边条：详情返回项在前，然后
     * 两个页签。位置相对覆盖层自身顶边，绝不进入滚动内容。
     */
    private void buildImportsChrome() {
        // The strip sits below the title row: the title ink ends near +16 and the close control at +18,
        // so the chrome rows open at +22 and the content top leaves them six pixels of air. /
        // 镶边条位于标题行之下：标题墨色约 +16 结束、关闭控件 +18，页签行从 +22 开始，
        // 内容顶边为其留出六像素空隙。
        int x = overlayX();
        if ("detail".equals(importsView)) {
            overlayChromeRows.add(new Row(22, 16, tr("imports.back"), null, "importDetailBack", false, x, 56));
            x += 60;
        }
        // The two tabs fill the track edge to edge, so the segmented control is exactly as wide as the cards. /
        // 两个页签铺满底槽，分段控件与卡片等宽。
        int tabW = Math.max(72, (overlayW() - (x - overlayX()) - 2) / 2);
        overlayChromeRows.add(new Row(22, 16, tr("imports.tab_add"), null, "importTabAdd", "add".equals(importsView), x, tabW));
        overlayChromeRows.add(new Row(22, 16, tr("imports.tab_records"), null, "importTabRecords", !"add".equals(importsView), x + tabW + 2, tabW));
    }

    private void switchImportsView(String view, @Nullable Identifier detail) {
        importsView = view;
        importsDetailMap = detail;
        overlayScroll(0);
        rebuildPreservingInputs();
    }

    // ------------------------------------------------------------- add page

    /** The add-map page: two independent cards, drop-in file import first, legacy directories second. / 添加地图页：两张独立卡片，文件导入在前，旧目录在后。 */
    private int buildImportsAddPage() {
        int y = 4;
        boolean busy = MapEditClientState.maintenanceBusy();

        y = cardBegin(y);
        overlayCaption(y, tr("imports.card_file"), TEXT); y += LINE + 5;
        // One sentence is the whole instruction: the .sparkmap or the bundle .zip drops into the import
        // directory as-is, the scan finds it, and its entries are what the user then picks. The namespace
        // directories are the scanner's own bookkeeping, not something the user arranges by hand. /
        // 一句话即完整指引：把 .sparkmap 或地图合集 .zip 放进导入目录，扫描后选择。命名空间目录是
        // 扫描器自己的整理，不需要用户手工安排。
        y = overlayParagraph(y, tr("import.drop"), MUTED) + 5;
        if (!busy) {
            overlayRow(y, tr("imports.scan"), "maintenanceScan"); y += ROW_H + 2;
            overlayRow(y, tr("imports.refresh"), "maintenanceRefreshSources"); y += ROW_H + 2;
        } else { overlayCaption(y, tr("maintenance.queued_hint"), ACCENT); y += LINE + 2; }
        // A scanning or queued state reads as progress right where it was started; the completed tallies
        // live on the records page. / scanning/queued 在发起处读作进度；完成的计数住在记录页。
        var scanResult = MapEditClientState.latestScanResult();
        if (scanResult != null && scanResult.info().contains("scan", NbtElement.COMPOUND_TYPE)) {
            NbtCompound scan = scanResult.info().getCompound("scan");
            String scanState = scanResult.info().getString("state");
            if ("scanning".equals(scanState) || "queued".equals(scanState)) {
                y = overlayParagraph(y, tr("imports.scan_running", scan.getInt("scanned"), scan.getInt("imported"),
                        scan.getInt("failed"), scan.getInt("queued")), ACCENT) + 2;
            }
        }
        y += 4;
        // The technical reference folds behind one row: path layout, naming rules and the setup order
        // are reference material, not the front page. / 技术参考折叠在一行之后：路径布局、命名规则与
        // 配置顺序是参考材料，不是首页。
        overlayRow(y, tr(importDetailsExpanded ? "imports.details_collapse" : "imports.details_expand"), "importsDetails");
        y += ROW_H + 2;
        if (importDetailsExpanded) {
            for (String key : new String[]{"import.path", "import.folder", "import.ready", "import.setup", "import.anvil"})
                y = overlayParagraph(y, tr(key), MUTED) + 2;
        }
        y = cardEnd(y);

        y = buildInboxCard(y);

        y = cardBegin(y);
        var sources = MapEditClientState.maintenanceSources().stream()
                .filter(entry -> !MapEditClientState.sourceInternal(entry.mapId())).toList();
        var legacy = sources.stream().filter(entry -> MapEditClientState.sourceUnmapped(entry.mapId())).toList();
        overlayCaption(y, tr("imports.card_legacy"), TEXT); y += LINE + 5;
        if (MapEditClientState.maintenanceCatalogError() != null)
            y = overlayParagraph(y, Text.literal(MapEditClientState.maintenanceCatalogError()), ERROR) + 3;
        if (!legacy.isEmpty()) {
            y = overlayParagraph(y, tr("imports.legacy_hint"), MUTED) + 4;
            for (var entry : legacy) {
                overlayRows.add(new Row(y, ROW_H, Text.literal(entry.displayName()), null, "maintenanceTarget:" + entry.mapId(),
                        entry.mapId().equals(MapEditClientState.maintenanceMap()), contentX(), contentW()));
                y += ROW_H + 1;
                // The directory's id rides exactly once, in secondary ink, with its size on the same line —
                // never repeated across the title, the caption and the button. / 目录 ID 以次级墨色恰好
                // 出现一次，与占用同行——绝不在标题、说明与按钮间重复。
                String sizeText = entry.info().contains("sourceBytes", NbtElement.LONG_TYPE)
                        ? maintenanceBytes(entry.info().getLong("sourceBytes")) : "";
                y = overlayParagraph(y, tr("imports.legacy_id_size", entry.mapId().toString(), sizeText), DIM) + 2;
                if (MapEditClientState.sourceImportable(entry.mapId())) {
                    boolean active = MapEditClientState.importSourceInFlight()
                            && entry.mapId().equals(MapEditClientState.importSourceMap());
                    overlayRow(y, tr("imports.import_this", entry.displayName()),
                            !busy && !active ? "importImportLegacy:" + entry.mapId() : "noop");
                    y += ROW_H + 4;
                } else {
                    y = overlayParagraph(y, tr("imports.not_importable"), DIM) + 4;
                }
            }
        } else {
            y = overlayParagraph(y, tr(MapEditClientState.maintenanceCatalogKnown() ? "imports.no_legacy" : "maintenance.catalog_waiting"), MUTED) + 2;
        }
        y = cardEnd(y);
        return y;
    }

    // ------------------------------------------------------------- records page

    /**
     * The import inbox card: one row per server-issued file entry, exactly as the scanner reported it.
     * Every row names itself once — its display title in primary ink, the file name and its state in
     * secondary ink — and then carries exactly the one action its state allows: a ready entry imports,
     * a failed one retries, a conflicting one never overwrites and instead asks for a typed new identity.
     * Queued and waiting rows are progress, not buttons: the server pipeline is already moving them.
     * 导入收件箱卡：每个服务端签发的文件条目一行，与扫描器报告完全一致。每行自报一次——主墨色显示
     * 标题，次墨色是文件名与状态——然后恰好携带其状态允许的一个动作：就绪条目导入，失败条目重试，
     * 冲突条目绝不覆盖、要求输入新身份。queued 与 waiting 行是进度而非按钮：服务端流水线已在推进。
     */
    private int buildInboxCard(int y) {
        y = cardBegin(y);
        overlayCaption(y, tr("imports.card_inbox"), TEXT); y += LINE + 5;
        var entries = MapEditClientState.inboxEntries();
        if (entries.isEmpty()) {
            y = overlayParagraph(y, tr("imports.inbox_empty"), MUTED) + 2;
            y = cardEnd(y);
            return y;
        }
        boolean busy = MapEditClientState.inboxBusy() || MapEditClientState.maintenanceBusy();
        String pending = MapEditClientState.inboxPendingToken();
        for (NbtCompound entry : entries) {
            String token = entry.getString("token");
            String state = entry.getString("state");
            String fileName = entry.getString("fileName");
            String name = entry.getString("name");
            boolean isPending = pending != null && pending.equals(token);
            String title = name.isEmpty() || name.equals(fileName) ? fileName : name;
            overlayCaption(y, Text.literal(title), TEXT);
            y += LINE + 1;
            // The file name and the honest server state share one secondary line; a bundle entry adds
            // its embedded map id, because several rows can come from one zip. / 文件名与如实的
            // 服务端状态共用一条次级行；合集条目附上其内嵌地图 ID，因为一个 zip 会产生多行。
            String key = switch (state) {
                case "ready" -> "imports.inbox_state_ready";
                case "waiting" -> "imports.inbox_state_waiting";
                case "queued" -> "imports.inbox_state_queued";
                case "imported" -> "imports.inbox_state_imported";
                case "conflict" -> "imports.inbox_state_conflict";
                case "duplicate" -> "imports.inbox_state_duplicate";
                // Installed data without a definition: a verdict, never progress. / 已装数据但缺定义：是裁决而非进度。
                case "blocked" -> "imports.inbox_state_blocked";
                case "failed" -> "imports.inbox_state_failed";
                default -> "imports.inbox_state_waiting";
            };
            String mapId = entry.getString("map");
            int stateColor = switch (state) {
                case "ready" -> ACCENT;
                case "conflict", "blocked" -> WARN;
                case "failed" -> ERROR;
                default -> MUTED;
            };
            y = overlayParagraph(y, tr(key, fileName), isPending ? ACCENT : stateColor) + 1;
            if (!mapId.isEmpty() && !"archive".equals(entry.getString("kind")))
                y = overlayParagraph(y, Text.literal(mapId), DIM) + 1;
            // The server's own message is the whole reason — never a client guess. It wraps fully. /
            // 服务端自己的消息就是完整原因——绝不用客户端猜测，完整换行呈现。
            String message = entry.getString("message");
            if (!message.isEmpty()) y = overlayParagraph(y, Text.literal(message), "failed".equals(state) ? ERROR : DIM) + 1;
            if (!busy && !isPending) {
                switch (state) {
                    case "ready" -> {
                        boolean reimport = entry.getBoolean("reimport");
                        if (reimport) y = overlayParagraph(y, tr("imports.reimport_hint"), MUTED) + 2;
                        Text action = reimport ? tr("imports.reimport", mapId)
                                : tr("imports.inbox_import", name.isEmpty() ? fileName : name);
                        overlayRow(y, action, "inboxImport:" + token);
                        y += ROW_H + 2;
                    }
                    case "failed" -> {
                        overlayRow(y, tr("imports.inbox_retry"), "inboxRetry:" + token);
                        y += ROW_H + 2;
                    }
                    case "conflict" -> {
                        overlayRow(y, tr("imports.inbox_copy_new_id"), "inboxCopyNewId:" + token);
                        y += ROW_H + 2;
                    }
                    default -> { }
                }
            }
            y += 4;
        }
        // The newest terminal verdict sits below the list: the operator reads what the last click did
        // without leaving the page. / 最新终局裁决列在列表下方：操作者不离开页面就能读到上次点击的结果。
        if (MapEditClientState.inboxNotice() != null) {
            y = overlayParagraph(y, Text.literal(MapEditClientState.inboxNotice()),
                    "done".equals(MapEditClientState.inboxNoticeState()) ? ACCENT : ERROR) + 2;
        }
        y = cardEnd(y);
        return y;
    }

    // ------------------------------------------------------------- records page

    /**
     * The import records page: the directory scan tallies as one labelled block, then one compact record
     * per map with its real state. Empty zero statistics fold away entirely. / 导入记录页：目录扫描计数
     * 作为单独成块并如实标注，随后每图一条紧凑记录带真实状态。空零统计整体收起。
     */
    private int buildImportsRecordsPage() {
        int y = 4;
        var scanResult = MapEditClientState.latestScanResult();
        if (scanResult != null && scanResult.info().contains("scan", NbtElement.COMPOUND_TYPE)) {
            NbtCompound scan = scanResult.info().getCompound("scan");
            String scanState = scanResult.info().getString("state");
            boolean active = "scanning".equals(scanState) || "queued".equals(scanState);
            boolean emptyTally = scan.getInt("scanned") == 0 && scan.getInt("imported") == 0 && scan.getInt("failed") == 0;
            if (active || !emptyTally) {
                y = cardBegin(y);
                overlayCaption(y, tr("imports.scan_tally"), TEXT); y += LINE + 5;
                if (active) {
                    y = overlayParagraph(y, tr("imports.scan_running", scan.getInt("scanned"), scan.getInt("imported"),
                            scan.getInt("failed"), scan.getInt("queued")), ACCENT) + 2;
                } else {
                    y = overlayParagraph(y, tr("maintenance.scan_counts", scan.getInt("scanned"), scan.getInt("imported"),
                            scan.getInt("failed"), scan.getInt("queued")), MUTED) + 2;
                }
                if (scan.getInt("waiting") > 0) {
                    y = overlayParagraph(y, tr("import.waiting", scan.getInt("waiting")), ACCENT);
                    for (NbtElement input : scan.getList("waitingInputs", NbtElement.STRING_TYPE))
                        y = overlayParagraph(y, Text.literal(input.asString()), DIM);
                }
                // The per-file failure list behind the count: each rejected input names itself, then its
                // real reason in full — newlines the server carried stay line breaks, and nothing is
                // trimmed into half a sentence. The count alone never says which file failed or why.
                // 计数背后的逐文件失败列表：每个被拒绝的输入先自报文件名，再完整给出真实原因——服务端
                // 携带的换行保留为换行，任何内容都不会裁成半句。仅有计数永远说不清哪个文件失败、为何失败。
                var failures = scan.getList("failures", NbtElement.STRING_TYPE);
                if (!failures.isEmpty()) {
                    y = overlayParagraph(y, tr("imports.scan_failures"), TEXT) + 2;
                    for (NbtElement line : failures) {
                        String full = line.asString();
                        String[] parts = full.split(": ", 2);
                        if (parts.length == 2 && !parts[0].isEmpty()) {
                            overlayCaption(y, Text.literal(parts[0]), ERROR);
                            y += LINE;
                            y = overlayParagraph(y, Text.literal(parts[1]), WARN) + 1;
                        } else {
                            y = overlayParagraph(y, Text.literal(full), WARN) + 1;
                        }
                    }
                }
                y = cardEnd(y);
            }
        }

        List<MapEditMapListS2CPacket.Entry> records = new ArrayList<>();
        for (var entry : MapEditClientState.maps()) {
            String importState = entry.info().getString("importState");
            if (entry.info().contains("importDiagnostics", NbtElement.COMPOUND_TYPE)
                    || !importState.isEmpty() && !"ACTIVE".equals(importState)
                    || entry.info().contains("importMissing", NbtElement.LIST_TYPE)
                            && !entry.info().getList("importMissing", NbtElement.STRING_TYPE).isEmpty()) {
                records.add(entry);
            }
        }
        // An import still copying has no registration yet: its record exists before the map does. /
        // 仍在复制的导入尚无登记：其记录先于地图存在。
        Identifier flying = MapEditClientState.importSourceMap();
        boolean flyingListed = flying != null && records.stream().anyMatch(entry -> entry.mapId().equals(flying));
        if ((MapEditClientState.importSourceInFlight() || MapEditClientState.importSourceState() != null)
                && flying != null && !flyingListed) {
            y = importRecordBlock(y, null, flying);
        }
        if (records.isEmpty() && flying == null) {
            y = cardBegin(y);
            y = overlayParagraph(y, tr("imports.records_empty"), MUTED) + 2;
            y = cardEnd(y);
            return y;
        }
        for (var entry : records) y = importRecordBlock(y, entry, entry.mapId());
        return y;
    }

    /** One compact record: the map's name row into its detail, the true state underneath. / 一条紧凑记录：名称行进入详情，真实状态在下。 */
    private int importRecordBlock(int y, @Nullable MapEditMapListS2CPacket.Entry entry, Identifier map) {
        y = cardBegin(y);
        String name = entry != null ? entry.displayName() : map.toString();
        String state = recordStateText(entry, map);
        overlayRows.add(new Row(y, ROW_H, Text.literal(name), Text.literal(state), "importRecord:" + map, false, contentX(), contentW()));
        y += ROW_H + 2;
        // The in-flight or just-finished pipeline states narrate inside the map's own record: progress
        // while copying, the verdict afterwards. / 在途或刚结束的流水线状态在地图自己的记录里叙述：
        // 复制时是进度，之后是裁决。
        if (map.equals(MapEditClientState.importSourceMap())) {
            if (MapEditClientState.importSourceInFlight()) {
                y = overlayParagraph(y, tr("imports.running", map.toString()), ACCENT) + 2;
                var importPacket = MapEditClientState.importSourceResult(map);
                if (importPacket != null && importPacket.info().contains("scan", NbtElement.COMPOUND_TYPE)) {
                    NbtCompound importScan = importPacket.info().getCompound("scan");
                    y = overlayParagraph(y, tr("imports.pipeline_counts", importScan.getInt("scanned"), importScan.getInt("imported"),
                            importScan.getInt("failed")), DIM) + 2;
                }
            } else if (MapEditClientState.importSourceState() != null) {
                String importState = MapEditClientState.importSourceState();
                if (MapEditClientState.importSourceRegistered() && map.equals(MapEditClientState.importedMap())) {
                    y = overlayParagraph(y, tr("imports.registered", map.toString()), GREEN) + 2;
                } else if ("done".equals(importState)) {
                    y = overlayParagraph(y, tr("imports.waiting_registration"), ACCENT) + 2;
                } else if ("failed".equals(importState) || "blocked".equals(importState)) {
                    String failure = MapEditClientState.importSourceFailure();
                    y = overlayParagraph(y, tr("imports.failed", failure == null ? importState : failure), ERROR) + 2;
                    if (importState.equals("blocked")) y = overlayParagraph(y, tr("imports.blocked_hint"), MUTED) + 2;
                }
            }
        }
        return cardEnd(y);
    }

    /** The one-line state beside a record's name: honest about checking, blocking, gaps and health. / 记录名旁的一行状态：如实反映检查中、阻塞、缺项与健康。 */
    private String recordStateText(@Nullable MapEditMapListS2CPacket.Entry entry, Identifier map) {
        if (entry == null) return tr("imports.state_incoming").getString();
        if (map.equals(MapEditClientState.importSourceMap()) && MapEditClientState.importSourceInFlight())
            return tr("imports.state_importing").getString();
        String importState = entry.info().getString("importState");
        if ("CHECKING".equals(importState)) return tr("imports.state_checking").getString();
        if ("BROKEN".equals(importState)) return tr("imports.state_broken").getString();
        if ("DRAFT".equals(importState)) return tr("imports.state_draft").getString();
        if (entry.info().contains("importDiagnostics", NbtElement.COMPOUND_TYPE)
                && entry.info().getCompound("importDiagnostics").getBoolean("blocking"))
            return tr("imports.state_blocked").getString();
        if (entry.info().contains("importMissing", NbtElement.LIST_TYPE)
                && !entry.info().getList("importMissing", NbtElement.STRING_TYPE).isEmpty())
            return tr("imports.state_config_gaps").getString();
        return tr("imports.state_ready").getString();
    }

    // ------------------------------------------------------------- detail page

    /**
     * One map's detail: name and id in a single header, then content compatibility, configuration and
     * repair in their own cards. Diagnostics ride the server's entry facts exactly as before. /
     * 单图详情：名称与 ID 只出现在一处页头，随后内容兼容、配置与修复各自成卡。诊断完全沿用服务端条目事实。
     */
    private int buildImportDetailPage() {
        int y = 4;
        Identifier map = importsDetailMap == null ? MapEditClientState.maintenanceMap() : importsDetailMap;
        var entry = MapEditClientState.mapEntry(map);
        if (entry == null) {
            y = cardBegin(y);
            y = overlayParagraph(y, tr("imports.detail_missing", map.toString()), MUTED) + 2;
            return cardEnd(y);
        }
        // The one-time header: name first, the exact id in secondary ink — nowhere else on the page. /
        // 一次性页头：名称在前，精确 ID 以次级墨色在后——页面他处不再重复。
        overlayCaption(y, Text.literal(entry.displayName()), TEXT); y += LINE + 2;
        y = overlayParagraph(y, Text.literal(map.toString()), DIM) + 6;

        // The pipeline strip of the detail's own map: progress in flight, the verdict afterwards.
        // 本图流水线条带：在途为进度，结束为裁决。
        if (map.equals(MapEditClientState.importSourceMap())) {
            if (MapEditClientState.importSourceInFlight()) {
                y = overlayParagraph(y, tr("imports.state_importing"), ACCENT) + 3;
            } else if (MapEditClientState.importSourceState() != null) {
                String importState = MapEditClientState.importSourceState();
                if (MapEditClientState.importSourceRegistered() && map.equals(MapEditClientState.importedMap())) {
                    y = overlayParagraph(y, tr("imports.detail_registered"), GREEN) + 2;
                    overlayRow(y, tr("imports.open_imported"), "importOpenImported"); y += ROW_H + 3;
                } else if ("done".equals(importState)) {
                    y = overlayParagraph(y, tr("imports.waiting_registration"), ACCENT) + 3;
                } else if ("failed".equals(importState) || "blocked".equals(importState)) {
                    String failure = MapEditClientState.importSourceFailure();
                    y = overlayParagraph(y, tr("imports.failed", failure == null ? importState : failure), ERROR) + 2;
                    if (importState.equals("blocked")) y = overlayParagraph(y, tr("imports.blocked_hint"), MUTED) + 2;
                }
            }
        }

        y = cardBegin(y);
        overlayCaption(y, tr("imports.detail_content"), TEXT); y += LINE + 5;
        y = buildImportDiagnostics(y);
        y = cardEnd(y);

        y = cardBegin(y);
        overlayCaption(y, tr("imports.detail_config"), TEXT); y += LINE + 5;
        if ("CHECKING".equals(entry.info().getString("importState"))) {
            y = overlayParagraph(y, tr("import.checking"), ACCENT) + 2;
        } else if (entry.info().contains("importMissing", NbtElement.LIST_TYPE)
                && !entry.info().getList("importMissing", NbtElement.STRING_TYPE).isEmpty()) {
            for (NbtElement key : entry.info().getList("importMissing", NbtElement.STRING_TYPE)) {
                String problem = key.asString();
                Text line = Text.translatable("screen.sparkdlc.mapedit.problem." + problem);
                y = overlayParagraph(y, line.getString().equals("screen.sparkdlc.mapedit.problem." + problem)
                        ? Text.literal(problem) : line, WARN) + 1;
            }
            y = overlayParagraph(y, tr("imports.detail_config_hint"), MUTED) + 2;
        } else {
            y = overlayParagraph(y, tr("imports.detail_config_complete"), GREEN) + 2;
        }
        y = cardEnd(y);

        NbtCompound repairDiagnostics = entry.info().contains("importDiagnostics", NbtElement.COMPOUND_TYPE)
                ? entry.info().getCompound("importDiagnostics") : new NbtCompound();
        // Match the panel's own data gate before allocating a card, so empty repair sections take no space.
        boolean hasRepair = repairDiagnostics.contains("repair", NbtElement.COMPOUND_TYPE)
                || MapEditRepairClient.report() != null && Objects.equals(MapEditRepairClient.map(), MapEditClientState.maintenanceMap());
        if (hasRepair) {
            y = cardBegin(y);
            overlayCaption(y, tr("imports.detail_repair"), TEXT); y += LINE + 5;
            y = buildRepairPanel(y, repairDiagnostics) + 2;
            y = cardEnd(y);
        }

        // Gameplay support is its own card: functional facts never blend into the content-compat verdict
        // — an integrated green there would lie about partial bridges, and an unsupported red there would
        // lie about the content. Unknown feature ids print verbatim rather than vanish. / 玩法支持独立成卡：
        // 功能事实绝不混入内容兼容裁决——那里的绿色会为半成品桥接说谎，红色会为内容说谎。未知特性 ID
        // 原文呈现而非消失。
        NbtList support = repairDiagnostics.contains("gameplaySupport", NbtElement.LIST_TYPE)
                ? repairDiagnostics.getList("gameplaySupport", NbtElement.COMPOUND_TYPE) : new NbtList();
        if (!support.isEmpty()) {
            y = cardBegin(y);
            overlayCaption(y, tr("imports.detail_gameplay"), TEXT); y += LINE + 5;
            for (NbtElement element : support) {
                NbtCompound fact = (NbtCompound) element;
                String feature = fact.getString("feature");
                String state = fact.getString("state");
                int ink = "integrated".equals(state) ? GREEN : "partial".equals(state) ? WARN : ERROR;
                Text label = gameplayFeatureName(feature);
                overlayRows.add(new Row(y, ROW_H, label, Text.literal(tr("imports.gameplay_state." + state,
                        feature).getString()), "noop", false, contentX(), contentW()));
                y += ROW_H + 1;
                Text hint = gameplayFeatureHint(feature, state);
                if (hint != null) y = overlayParagraph(y, hint, MUTED) + 2;
            }
            y = cardEnd(y);
        }
        return y;
    }

    /** The display name of a gameplay feature: the minigame family reuses the per-game task names,
     * unknown ids print verbatim. / 玩法特性的显示名：小游戏家族复用逐游戏任务名，未知 ID 原文呈现。 */
    private static Text gameplayFeatureName(String feature) {
        if (feature.startsWith("minigame:")) {
            String game = feature.substring("minigame:".length());
            Text named = tr("tasks.game_" + game);
            return named.getString().equals("screen.sparkdlc.mapedit.tasks.game_" + game)
                    ? Text.literal(feature) : named;
        }
        Text named = tr("imports.gameplay." + feature);
        return named.getString().equals("screen.sparkdlc.mapedit.imports.gameplay." + feature)
                ? Text.literal(feature) : named;
    }

    /** The honest one-line difference of a partial or unsupported feature, null where nothing needs
     * saying. / 部分接入或未接入特性的如实一行差异；无需说明时为 null。 */
    private static @Nullable Text gameplayFeatureHint(String feature, String state) {
        if ("integrated".equals(state)) {
            if ("scene_tasks".equals(feature) || "water_progress".equals(feature))
                return tr("imports.gameplay_hint.switch_gated");
            return null;
        }
        if (feature.startsWith("minigame:")) return tr("imports.gameplay_hint.minigame_missing");
        Text hint = tr("imports.gameplay_hint." + feature);
        return hint.getString().equals("screen.sparkdlc.mapedit.imports.gameplay_hint." + feature) ? null : hint;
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
            // A switch row, not an action button: the button painter draws no switch. / 开关行而非操作按钮：按钮绘制不画开关。
            overlayRowW(y, tr(closed ? "control.enable_map" : "control.disable_map", entry.displayName()),
                    known && !MapEditClientState.voteControlPending() ? "voteToggle:" + entry.mapId() : "noop",
                    contentX(), contentW());
            y += ROW_H + 2;
            overlayCaption(y, tr(closed ? "control.closed" : "control.open"), closed ? DIM : GREEN);
            y += LINE + 8;
        }
        overlayContentHeight = y;
    }

    private void buildMoreOverlay() {
        // The capsule's menu. On a wide window the capsule already carries maps, versions, preview, the
        // environment, imports, hide and leaving the tools, so the menu keeps only the rarer entries; the narrow
        // band has no room for them and the menu lists everything. / 胶囊的菜单。宽窗胶囊已带地图、版本、预览、
        // 环境运行、导入、收起与关闭编辑工具，菜单只保留较少用的入口；窄窗工具带放不下，菜单列出全部。
        boolean wide = !geometry().narrow();
        int y = 0;
        if (!wide) {
            overlayRow(y, tr("drawer.maps"), "moreAction:library");
            y += ROW_H + 6;
            overlayRow(y, tr("workbench.versions"), "moreAction:manage");
            y += ROW_H + 6;
        }
        if (MapEditClientState.mayMaintain()) {
            overlayRow(y, tr("control.title"), "moreAction:voting");
            y += ROW_H + 6;
            if (!wide) {
                overlayRow(y, tr("workbench.map_imports"), "moreAction:imports");
                y += ROW_H + 6;
            }
            overlayRow(y, tr("workbench.map_files"), "moreAction:maintenance");
            y += ROW_H + 6;
            // The public ready area belongs to the shared lobby, never to the map being edited — so its
            // management entry lives here, and inside a session it leaves the session first. /
            // 公共准备区属于共享大厅而非正在编辑的地图——其管理入口在这里，会话内先离开会话。
            overlayRow(y, tr("field.readyArea"), "moreAction:publicLobby");
            y += ROW_H + 6;
        }
        if (!wide) {
            y += 4;
            overlayCaption(y, tr("atrium.section.view"), DIM);
            y += LINE + 3;
            Text previewState = tr(MapEditClientState.previewEnabled() ? "atrium.state.on" : "atrium.state.off");
            overlayRow(y, tr("atrium.preview").copy().append(": ").append(previewState), "moreAction:preview");
            y += ROW_H + 8;
            // The environment simulation is an advanced, low-frequency tool: it keeps its own group with a
            // one-line explanation of exactly what it unfreezes, and enabling it still asks for confirmation.
            // 环境运行是高级低频工具：独占一组并附一行说明——精确写出它恢复的内容；开启仍需确认。
            overlayCaption(y, tr("atrium.section.advanced"), DIM);
            y += LINE + 3;
            Text simState = tr(MapEditClientState.simulating() ? "atrium.state.on" : "atrium.state.off");
            overlayRow(y, tr("atrium.simulation").copy().append(": ").append(simState),
                    MapEditClientState.hasSession() ? "moreAction:simulation" : "noop");
            y += ROW_H + 3;
            y = overlayParagraph(y, tr("atrium.simulation_explain"), DIM) + 8;
            overlayRow(y, tr("atrium.hide").copy().append(" (").append(drawerKeyName()).append(")"), "moreAction:hide");
            y += ROW_H + 6;
        }
        overlayRow(y, tr("footer.lobby"), "moreAction:lobby");
        y += ROW_H + 6;
        if (!wide) {
            overlayRow(y, tr("tools.off"), "moreAction:toolsOff");
            y += ROW_H + 6;
        }
        overlayContentHeight = y - 2;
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
                overlayCaption(y, MapEditClientState.resetStatusText(), ACCENT);
                y += LINE;
                if (MapEditClientState.resetStalled()) {
                    // The stall is a marker on top of the pending state, never a failure: the hint says the
                    // wait continues and the refresh re-asks the server instead of retrying the reset. /
                    // 停滞是待确认状态之上的标记，绝非失败：提示说明等待仍在继续，刷新是重新询问服务端而非重试重置。
                    y = overlayParagraph(y + 1, tr("reset.stalled_hint"), DIM) + 2;
                    overlayRow(y, tr("reset.refresh"), "resetRefresh");
                    y += ROW_H;
                }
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
            case "imports" -> importsScroll;
            case "more" -> moreScroll;
            default -> manageScroll;
        };
    }

    private void overlayScroll(double value) {
        switch (overlay == null ? "" : overlay) {
            case "library" -> libraryScroll = value;
            case "stats" -> statsScroll = value;
            case "maintenance" -> maintenanceScroll = value;
            case "imports" -> importsScroll = value;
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
        if (repairInput != null) {
            // Content scrolling applies to both the integer position and the renderer's remainder:
            // the box stays exactly under its caption and never separates from it mid-travel. /
            // 内容滚动同时落在整数坐标与渲染余量上：输入框始终贴在说明文字下方，行进中绝不分离。
            double overlayOff = zoneOffsetY("overlay");
            double contentOff = MapEditSlateMotion.contentOffset(overlayOff, "imports".equals(overlay) ? importsScroll : 0);
            int repairViewTop = overlayContentTop();
            repairInput.setX(overlayX());
            repairInput.setY(repairViewTop + repairInputY + (int) Math.floor(contentOff));
            double visualY = repairViewTop + repairInputY + contentOff;
            repairInput.visible = "imports".equals(overlay) && !overlayClosing
                    && visualY >= repairViewTop && visualY + repairInput.getHeight() <= overlayViewBottom();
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
                right = overlayPanelRight(); top = overlayContentTop(); bottom = overlayViewBottom();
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
            // Two hairline dividers group the capsule: publishing, map tools, leaving. / 两条细分隔线为胶囊分组：发布、地图工具、离开。
            for (int divider : new int[]{198, 332}) {
                int x = layout.capsuleLeft() + 4 + divider;
                context.fill(x, layout.capsuleTop() + 7, x + 1, layout.capsuleBottom() - 7, EDGE);
            }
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
        boolean stateRow = rows.contains(row) && row.inline() != null;
        boolean moduleAction = rows.contains(row) && row.inline() == null;
        // The state pill: the one text-only slot of the capsule, in idle or clickable form. Its ink is
        // the severity of the state it summarizes, computed by the toolbar builder — never reparsed
        // from the rendered text. / 状态药丸：胶囊唯一的纯文字槽位，分静态与可点两种。墨色是所摘要状态
        // 的严重级，由工具条构建器算出——绝不从渲染文本反推。
        boolean pill = row == statusPillRow;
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
            int base = enabled ? buttonSurface(row) : MODULE_ACTIONS;
            int hoverFill = base == SURFACE ? SURFACE_HOVER : MapEditSlateMotion.mix(base, 0xFFFFFFFF, 0.05);
            fill = MapEditSlateMotion.mix(base, hoverFill, hoverT);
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
        // State rows and collapsible section headers are not centered capsule buttons: their label
        // starts at the content-left inset and the state value right-aligns in the same row rectangle,
        // exactly like the object tree's rows. Binary switches add the small pill after the state text;
        // section headers rotate their fold chevron in the left strip. / 状态行与可折叠节头并非居中胶囊
        // 按钮：标签从内容左缩进开始，状态值在同一行矩形内右对齐，与对象树的行一致。二元开关在状态文字
        // 后追加小开关丸；节头在左条内旋转折叠箭头。
        boolean sectionHeader = row.action().startsWith("taskSection:");
        // Availability entries are the two-line variant of a state row: the colored localized name on the
        // row line, the complete registry id dimmed beneath it. / 可用性条目是状态行的两行变体：行内是带
        // 颜色的本地化名称，下方是暗色完整注册 id。
        boolean selectionEntry = (row.action().startsWith("selection:") || row.action().startsWith("rules:effect:toggle:")) && row.inline() != null;
        String text = row.text().getString();
        int iconSize = row.icon() != null ? 9 : 0;
        int iconGap = iconSize > 0 && !text.isEmpty() ? 4 : 0;
        int padding = 6;
        int textY = selectionEntry ? y + 3 : MapEditDrawerLayout.buttonTextY(y, row.h(), textRenderer.fontHeight) + 1;
        int ink;
        if (pill) {
            // The state pill paints no background of its own; its colour carries the state severity. / 状态药丸不画底，颜色承载状态严重级。
            ink = statusPillInk();
        } else if (primary) ink = enabled ? ACCENT_INK : DIM;
        else if (danger) ink = MapEditSlateMotion.mix(ERROR, ACCENT_INK, hoverT);
        else if (soft) ink = enabled ? ACCENT : DIM;
        else ink = !enabled ? DIM : moduleAction || stateRow || row.selected() ? TEXT : MapEditSlateMotion.mix(MUTED, TEXT, hoverT);
        if (selectionEntry && enabled && row.text().getStyle().getColor() != null) {
            // The row label's authored color is the role or trait's own — preserve it verbatim instead of
            // the neutral state-row ink; dimmed rows already fall back through the disabled ink above. /
            // 行标签自带的作者是颜色身份/词条色——原样保留而非状态行的中性墨色；禁用行已在上方的禁用墨色回退。
            ink = 0xFF000000 | (row.text().getStyle().getColor().getRgb() & 0xFFFFFF);
        }
        if (stateRow || sectionHeader) {
            int inlineWidth = row.inline() == null ? 0 : textRenderer.getWidth(row.inline().getString());
            int pillWidth = row.switchState() != null ? 28 : 0;
            // The label's left edge is the content edge itself: captions, input boxes and switch labels
            // of every inspector share exactly one vertical line. Only the fold chevron keeps its own
            // indented strip, mirroring the object tree's exception. / 标签左缘即内容缘本身：每个检查器
            // 的说明、输入框与开关标签共享同一条竖线。仅折叠箭头保留自己的缩进条，与对象树的例外一致。
            int labelX = row.x() + (sectionHeader ? 13 : 0);
            // Plain rows end exactly on the content's right edge, where input boxes and buttons end too; only a
            // section header keeps an inner padding inside its own fill. / 普通行恰好止于内容右缘（输入框与按钮
            // 也止于此）；仅节标题在自身底色内保留内边距。
            int stateRight = row.x() + row.w() - (sectionHeader ? 6 : 0) - pillWidth;
            int textSpace = Math.max(0, stateRight - inlineWidth - (row.inline() == null ? 0 : 6) - labelX);
            boolean ellipsized = false;
            if (!text.isEmpty() && textRenderer.getWidth(text) > textSpace) {
                int ellipsisWidth = textRenderer.getWidth("…");
                text = textSpace > ellipsisWidth ? textRenderer.trimToWidth(text, textSpace - ellipsisWidth) + "…" : "";
                ellipsized = true;
            }
            enableZoneScissor(context, zone, row.x(), y, row.x() + row.w(), y + row.h());
            context.getMatrices().push();
            context.getMatrices().translate(0, pressDy, 0);
            if (sectionHeader) {
                boolean open = taskSectionOpen(row.action().substring("taskSection:".length()));
                double rotation = slateMotion.chevrons().value(row.action(), open);
                MapEditIcons.drawChevron(context, row.x() - 1, y + (row.h() - 10) / 2f, 10, rotation,
                        MapEditSlateMotion.mix(DIM, TEXT, hoverT));
            }
            if (!text.isEmpty()) drawStableText(context, text, labelX, textY, ink, false);
            if (row.inline() != null) {
                String state = row.inline().getString();
                int stateX = stateRight - textRenderer.getWidth(state);
                // On a two-line entry the state word centres on the whole row, level with its switch. /
                // 两行条目的状态文字按整行垂直居中，与开关齐平。
                int stateY = selectionEntry ? MapEditDrawerLayout.buttonTextY(y, row.h(), textRenderer.fontHeight) + 1 : textY;
                drawStableText(context, state, stateX, stateY, enabled ? DIM : MapEditSlateMotion.mix(DIM, 0xFF000000, 0.25), false);
            }
            if (selectionEntry) {
                // The complete registry id on its own line, visually trimmed to the row with the full
                // text as the tooltip whenever the trim actually drops characters. / 完整注册 id 独占一行，
                // 按行宽视觉裁剪，裁剪真实丢弃字符时完整文本作为 tooltip 提供。
                String fullId = row.action().split(":", 4)[3];
                String idText = fullId;
                int idSpace = Math.max(0, stateRight - inlineWidth - (row.inline() == null ? 0 : 6) - labelX);
                boolean idEllipsized = false;
                if (textRenderer.getWidth(idText) > idSpace) {
                    int ellipsisWidth = textRenderer.getWidth("…");
                    idText = idSpace > ellipsisWidth ? textRenderer.trimToWidth(idText, idSpace - ellipsisWidth) + "…" : "";
                    idEllipsized = true;
                }
                if (!idText.isEmpty()) drawStableText(context, idText, labelX, y + 16, DIM, false);
                if (interactive && hover && idEllipsized) offerTooltip(row, Text.literal(fullId));
            }
            if (row.switchState() != null) {
                boolean on = row.switchState();
                int sx = row.x() + row.w() - 22;
                int sy = (int) (y + (row.h() - 12) / 2f);
                // The off track is a visible grey: the field colour equals the card surface and left only the
                // knob showing, which read as a stray square. / 关闭状态的轨道用可见的灰色：输入框色与卡片表面相同，
                // 只剩滑块可见，看起来像一个孤立的小方块。
                rounded(context, sx, sy, 22, 12, 3, enabled ? on ? ACCENT : EDGE_STRONG : MapEditSlateMotion.mix(EDGE, 0xFF000000, 0.3));
                rounded(context, sx + (on ? 12 : 2), sy + 2, 8, 8, 2, enabled ? on ? ACCENT_INK : MUTED : DIM);
            }
            context.getMatrices().pop();
            context.disableScissor();
            if (interactive && hover) {
                if (row.hint() != null) offerTooltip(row, row.hint());
                else if (ellipsized && !row.text().getString().isEmpty()) offerTooltip(row, row.text());
            }
            return;
        }
        // The glyph+text group centers as a unit; long labels ellipsize inside whatever space remains
        // after the icon, never before measuring it. / 图标+文字组整体居中；长标签在图标之后剩余空间内省略。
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
        return new int[]{layout.treeRight() - 38, layout.treeTop() + 4, 30, 14};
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
        drawText(context, toolbarTitle(MapEditClientState.hasSession()), left + 6 + SELECT_BAR_W + SELECT_BAR_GAP, top + 8,
                MapEditSlateMotion.scaledAlpha(TEXT, fade), right - left - 60);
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
        List<double[]> chevrons = new ArrayList<>();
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
            if (chevron) {
                // Chevrons paint after every row, so a selected room's fill can reach under its own fold glyph. /
                // 折叠箭头在所有行之后绘制，选中房间的底色才能延伸到其折叠箭头下方。
                chevrons.add(new double[]{treeRows.indexOf(row), iy, hoverT, alpha, hover ? 1 : 0});
                continue;
            }
            // A room row's selection spans the fold strip on its left, so the room reads as one selected line. /
            // 房间行的选中区域覆盖其左侧折叠条，整行读作一条选中行。
            int fillX = row.action().startsWith("select:room:") ? row.x() - 16 : row.x();
            if (row.selected() || hoverT > 0.01) {
                int fillColor = row.selected() ? ROW_SELECTED
                        : MapEditSlateMotion.mix(0x002A2A2A, ROW_HOVER, hoverT);
                rounded(context, fillX, iy, row.x() + row.w() - fillX, row.h(), 3, MapEditSlateMotion.scaledAlpha(fillColor, alpha));
            }
            // Slate's selection mark: a 2 px accent bar on the selected row's left edge. /
            // Slate 选中标记：行左缘 2px accent 竖条。
            if (row.selected()) context.fill(fillX, iy + 4, fillX + 2, iy + row.h() - 4,
                    MapEditSlateMotion.scaledAlpha(ACCENT, alpha));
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
            int countX = row.x() + row.w() - countWidth - 8;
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
            }
            if (hover) {
                if (row.hint() != null) offerTooltip(row, row.hint());
                else if (ellipsized) offerTooltip(row, row.text());
            }
        }
        for (double[] entry : chevrons) {
            Row row = treeRows.get((int) entry[0]);
            int roomIndex = Integer.parseInt(row.action().substring("toggleRoom:".length()));
            double rotation = slateMotion.chevrons().value(row.action(), roomExpanded(roomIndex));
            MapEditIcons.drawChevron(context, row.x() + SELECT_BAR_W + SELECT_BAR_GAP - 1, (int) entry[1] + (row.h() - 10) / 2f, 10, rotation,
                    MapEditSlateMotion.scaledAlpha(MapEditSlateMotion.mix(DIM, TEXT, entry[2]), entry[3]));
            if (entry[4] > 0 && row.hint() != null) offerTooltip(row, row.hint());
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
        drawText(context, panelTitle(), panelLeft(), top + 7, MapEditSlateMotion.scaledAlpha(TEXT, fade), right - panelLeft() - 7);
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

    /**
     * An inspector button's surface, lifted off the card it sits on: the standard surface shares the pose card's
     * colour exactly, which left those buttons as bare text.
     * 检查器按钮的底色，比其所在卡片略亮：标准底色与位姿卡片同色，曾令这些按钮只剩文字。
     */
    private int buttonSurface(Row row) {
        if (!rows.contains(row)) return SURFACE;
        for (Section section : panelSections) {
            if (row.y() < section.y() || row.y() >= section.y() + section.h()) continue;
            return section.color() == MODULE_ACTIONS ? SURFACE : MapEditSlateMotion.mix(section.color(), 0xFFFFFFFF, 0.06);
        }
        return SURFACE;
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
        if (selection instanceof Selection.StructureSel) {
            return tr("structures.title");
        }
        if (selection instanceof Selection.EnvironmentSel) return tr("environment.title");
        if (selection instanceof Selection.TasksSel) return tr("tasks.title");
        if (selection instanceof Selection.SelectionSel sel) return tr(sel.lobby() ? "selection.title_lobby" : "selection.title");
        if (selection instanceof Selection.LobbyRulesSel) return tr("rules.lobby_title");
        if (selection instanceof Selection.ScenerySel scenery) {
            var config = MapEditClientState.working();
            var clip = config == null ? null : sceneryClip(config, scenery.clipId());
            return clip == null ? tr("scenery.title") : tr("scenery.title").copy().append(" / " + clip.name());
        }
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
        int left = overlayPanelLeft(), right = overlayPanelRight();
        int top = layout.overlayTop(toolbarRowCount), bottom = overlayPanelBottom();
        rounded(context, left, top, right - left, bottom - top, 3, MapEditSlateMotion.scaledAlpha(DIALOG_BG, Math.max(0.35, fade)));
        hairline(context, left, top, right - left, bottom - top, 3);
        // The title names the open panel; the trailing ellipsis belongs to the entry that opened it. /
        // 标题命名已打开的面板；末尾省略号属于打开它的入口。
        String title = overlayTitle().getString().replaceFirst("(…|\\.\\.\\.)$", "");
        drawText(context, Text.literal(title), left + 8 + SELECT_BAR_W + SELECT_BAR_GAP, top + 7, TEXT, right - left - 40);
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
        // The fixed chrome strip rides the overlay's own top edge, outside the scroll transform.
        // 固定镶边条钉在覆盖层自身顶边，在滚动变换之外。
        // The import tabs are one segmented control: a shared track, the chosen segment raised, labels centred.
        // The back control of the detail view keeps the same segment look. / 导入标签页是一组分段控件：
        // 共用底槽、选中段凸起、标签居中；详情视图的返回控件沿用同样的分段外观。
        if (!overlayChromeRows.isEmpty()) {
            int trackLeft = overlayChromeRows.getFirst().x(), trackRight = overlayChromeRows.getLast().x() + overlayChromeRows.getLast().w();
            int trackTop = top + overlayChromeRows.getFirst().y();
            rounded(context, trackLeft - 2, trackTop - 2, trackRight - trackLeft + 4, overlayChromeRows.getFirst().h() + 4, 3,
                    MapEditSlateMotion.scaledAlpha(STRIP, fade));
        }
        for (Row row : overlayChromeRows) {
            int iy = top + row.y();
            boolean hover = mouseX >= row.x() && mouseX < row.x() + row.w() && mouseY - off >= iy && mouseY - off < iy + row.h();
            boolean disabled = row.action().equals("noop");
            String key = "overlay|" + row.action();
            if (!disabled) slateMotion.hovers().target(key, hover);
            double hoverT = slateMotion.hovers().value(key);
            if (row.selected() || hoverT > 0.01) {
                int fillColor = row.selected() ? SURFACE_ACTIVE : MapEditSlateMotion.mix(0x002A2A2A, ROW_HOVER, hoverT);
                rounded(context, row.x(), iy, row.w(), row.h(), 3, MapEditSlateMotion.scaledAlpha(fillColor, fade));
            }
            int ink = MapEditSlateMotion.scaledAlpha(disabled ? DIM : row.selected() ? TEXT : MapEditSlateMotion.mix(MUTED, TEXT, hoverT), fade);
            String label = row.text().getString();
            drawStableText(context, label, MapEditDrawerLayout.buttonTextX(row.x(), row.w(), textRenderer.getWidth(label)),
                    MapEditDrawerLayout.buttonTextY(iy, row.h(), textRenderer.fontHeight) + 1, ink, false);
        }
        enableZoneScissor(context, "overlay", left + 2, viewTop, right - 2, viewBottom);
        context.getMatrices().push();
        context.getMatrices().translate(0, (float) -scrolled, 0);
        // Cards paint beneath their rows, inside the same scroll transform, clipped like the content.
        // 卡片绘制在行之下、同一滚动变换内，与内容同受剪裁。
        for (int[] card : overlayCards) {
            double cardTop = viewTop + card[0] - scrolled;
            double cardBottom = viewTop + card[1] - scrolled;
            if (cardBottom < viewTop || cardTop > viewBottom) continue;
            rounded(context, overlayX() - 2, viewTop + card[0], overlayW() + 4, card[1] - card[0], 3,
                    MapEditSlateMotion.scaledAlpha(SURFACE, Math.min(fade, 0.92)));
            hairline(context, overlayX() - 2, viewTop + card[0], overlayW() + 4, card[1] - card[0], 3);
        }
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
            if (overlayButtons.contains(row)) {
                drawOverlayButton(context, row, iy, hover, disabled, hoverT, alpha);
                continue;
            }
            if (row.selected() || hoverT > 0.01) {
                int fillColor = row.selected() ? ROW_SELECTED : MapEditSlateMotion.mix(0x002A2A2A, ROW_HOVER, hoverT);
                rounded(context, row.x(), iy, row.w(), row.h(), 3, MapEditSlateMotion.scaledAlpha(fillColor, alpha));
            }
            if (row.selected()) context.fill(row.x(), iy + 4, row.x() + SELECT_BAR_W, iy + row.h() - 4,
                    MapEditSlateMotion.scaledAlpha(ACCENT, alpha));
            int ink = MapEditSlateMotion.scaledAlpha(disabled ? DIM : row.selected() ? TEXT : MapEditSlateMotion.mix(MUTED, TEXT, hoverT), alpha);
            // The fold chevron of a group header rotates inside the row's own left strip, exactly like
            // the room headers of the object tree. / 分组头的折叠箭头在行自身左条内旋转，与对象树一致。
            boolean chevronRow = row.action().startsWith("libraryGroup:") || row.action().startsWith("repairGroup:") || row.action().equals("statsTypes");
            int contentX = row.x() + SELECT_BAR_W + SELECT_BAR_GAP;
            int textX = contentX;
            if (chevronRow) {
                boolean open = row.action().equals("statsTypes") ? statsTypesOpen
                        : row.action().startsWith("repairGroup:")
                        ? MapEditRepairClient.selectedGroup() == Integer.parseInt(row.action().substring("repairGroup:".length()))
                        : GROUP_OPEN[Integer.parseInt(row.action().substring("libraryGroup:".length()))];
                double rotation = slateMotion.chevrons().value(row.action(), open);
                // The chevron's ink starts on the overlay's text line (title, captions); the label follows at
                // the indent library entries use. / 箭头墨迹起于覆盖层文字线（标题、说明），标签位于地图条目的缩进处。
                MapEditIcons.drawChevron(context, row.x() + 6, iy + (row.h() - 10) / 2f, 10, rotation, ink);
                textX = row.x() + 20;
            } else if (row.icon() != null) {
                MapEditIcons.draw(context, row.icon(), contentX, iy + (row.h() - 9) / 2f, 9, ink);
                textX = contentX + 14;
            } else if (row.action().startsWith("library:")) {
                textX = row.x() + 12;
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
            // A library entry shows its id beneath the name only when the two differ; an unnamed map would
            // otherwise print its id twice. / 地图库条目仅在名称与 id 不同时于下方显示 id，未命名地图否则会重复显示两遍。
            String libraryId = row.action().startsWith("library:") ? row.action().substring("library:".length()) : null;
            String bareName = row.text().getString().replaceFirst("^● ", "");
            boolean libraryEntry = libraryId != null && !bareName.equals(libraryId) && !bareName.startsWith(libraryId + " ");
            int textY = libraryEntry ? MapEditDrawerLayout.twoLineTextY(iy, row.h(), textRenderer.fontHeight)
                    : MapEditDrawerLayout.buttonTextY(iy, row.h(), textRenderer.fontHeight) + 1;
            if (!text.isEmpty()) drawStableText(context, text, textX, textY, ink, false);
            if (libraryEntry) drawText(context, Text.literal(libraryId), textX,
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
                rounded(context, sx, iy + 4, 22, 12, 3, enabled ? ACCENT : EDGE_STRONG);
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

    /**
     * An overlay action drawn as a button: a raised surface with the label centred, red for actions that throw
     * work away. Rows stacked without a gap still read apart through the 1 px inset.
     * 按按钮绘制的覆盖层操作：凸起底色、标签居中，丢弃工作的操作为红色。无间隔堆叠的行靠 1px 内缩仍可区分。
     */
    private void drawOverlayButton(DrawContext context, Row row, int iy, boolean hover, boolean disabled, double hoverT, double alpha) {
        String action = row.action();
        boolean danger = action.startsWith("maintenanceRetire") || action.equals("recoverDelete")
                || action.equals("resetPublished") || action.equals("discardMine");
        int fill = disabled ? 0xFF1F1F1F
                : danger ? MapEditSlateMotion.mix(DANGER_BG, 0xFFE5484D, hoverT * 0.55)
                : MapEditSlateMotion.mix(0xFF2C2C2C, 0xFF363636, hoverT);
        rounded(context, row.x(), iy + 1, row.w(), row.h() - 2, 3, MapEditSlateMotion.scaledAlpha(fill, alpha));
        String label = row.text().getString();
        int space = row.w() - 12;
        boolean cut = textRenderer.getWidth(label) > space;
        if (cut) label = textRenderer.trimToWidth(label, Math.max(0, space - textRenderer.getWidth("…"))) + "…";
        int ink = disabled ? DIM : danger ? MapEditSlateMotion.mix(ERROR, ACCENT_INK, hoverT) : TEXT;
        drawStableText(context, label, MapEditDrawerLayout.buttonTextX(row.x(), row.w(), textRenderer.getWidth(label)),
                MapEditDrawerLayout.buttonTextY(iy, row.h(), textRenderer.fontHeight) + 1, MapEditSlateMotion.scaledAlpha(ink, alpha), false);
        if (hover && row.hint() != null) offerTooltip(row, row.hint());
        else if (hover && cut) offerTooltip(row, row.text());
    }

    private Text overlayTitle() {
        return switch (overlay == null ? "" : overlay) {
            case "library" -> tr("workbench.library");
            case "stats" -> tr("workbench.map_statistics");
            case "maintenance" -> tr("workbench.map_files");
            case "imports" -> tr("workbench.map_imports");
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
        if (confirmationKind == 4 || confirmationKind == 5 || confirmationKind == 6) {
            // The typed confirmations (retirement, legacy import, inbox copy identity): the input sits
            // between the message and the rows; the confirm row activates only when the typed word
            // matches. / 输入确认弹层（清理、旧目录导入、收件箱副本身份）：输入框位于消息与按钮行之间；
            // 确认行仅在输入的词匹配时激活。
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
        if (confirmationKind == 4 || confirmationKind == 5 || confirmationKind == 6) return 128;
        return confirmationKind == 0 ? 118 : 96;
    }

    private void positionRetireInput() {
        if ((confirmationKind != 4 && confirmationKind != 5 && confirmationKind != 6) || pendingAction == null) return;
        if (retireInput == null) {
            retireInput = new Input(dialogX() + 10, dialogY() + 40, dialogWidth() - 20,
                    confirmationKind == 6 ? tr("imports.inbox_new_id_hint") : tr("maintenance.retire_hint", retirementWord()));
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

    /**
     * The legacy import asks for the exact directory id: importing parses real terrain into a template,
     * so the intent is typed, exactly like the destructive retirement. / 旧目录导入索要精确目录 id：
     * 导入会把真实地形解析为模板，因此意图按与破坏性清理相同的方式输入确认。
     */
    private void confirmImportSource(Identifier map) {
        if (MapEditClientState.maintenanceBusy() || !MapEditClientState.sourceImportable(map)) return;
        importConfirmation = map;
        confirm(tr("imports.confirm", map.toString(), map.toString()), () -> { }, 5);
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
        importConfirmation = null;
        confirm(retirementTargets.size() == 1 ? tr("maintenance.retire_confirm", retirementWord())
                : tr("maintenance.retire_batch_confirm", retirementTargets.size(), retirementWord()), () -> { }, 4);
    }

    /** The word the typed confirmation requires: the import directory id for kind 5, the retirement id or batch size otherwise. / 输入确认要求的词。 */
    private String retirementWord() {
        if (importConfirmation != null) return importConfirmation.toString();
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
            boolean enabled;
            if (!row.action().equals("dialog:confirm")) enabled = true;
            else if (confirmationKind == 6) enabled = inboxNewIdValid();
            else enabled = confirmationKind != 4 && confirmationKind != 5 || retireWordMatches();
            Row base = new Row(row.y(), row.h(), row.text(), null, enabled ? row.action() : "noop", row.selected(), row.x(), row.w());
            drawButton(context, base, base.y(), mouseX, mouseY - off, true, "dialog");
        }
        popZone(context);
    }

    private boolean retireWordMatches() {
        return retireInput != null && retireInput.getText().trim().equals(retirementWord());
    }

    /** The typed inbox copy identity: any parseable identifier qualifies; the server re-validates the rest. / 输入的收件箱副本身份：任何可解析的标识符即合格；其余由服务端重新校验。 */
    private boolean inboxNewIdValid() {
        return retireInput != null && Identifier.tryParse(retireInput.getText().trim()) != null;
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
        inboxConflictToken = null;
        dialogCloseMotion.snap(0);
        rebuildPreservingInputs();
    }

    private void cancelConfirmation() {
        recoveryDismissed |= recoveryDialog;
        importConfirmation = null;
        if (pendingAction != null) {
            startDialogClose();
            return;
        }
        recoveryDialog = false;
        confirmation = null;
        inboxConflictToken = null;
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
        if (repairInput != null && repairInput.visible && repairInput.mouseClicked(x, y, button)) {
            setFocused(repairInput); return true;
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
        if (repairInput != null) repairInput.setFocused(false);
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
            if (overlayPanelHit(x, y - overlayDy)) {
                if (x >= overlayPanelRight() - 20 && y - overlayDy < layout.overlayTop(toolbarRowCount) + 18) closeOverlay();
                else {
                    // The fixed chrome strip answers before the scrolling content: its rows anchor to the
                    // overlay's own top edge and never move with the scroll. / 固定镶边条先于滚动内容应答：
                    // 其行锚定覆盖层自身顶边，绝不随滚动移动。
                    Row chrome = hitRow(overlayChromeRows, x, y - overlayDy, 0,
                            layout.overlayTop(toolbarRowCount), layout.overlayTop(toolbarRowCount) + 44);
                    if (chrome != null) {
                        overlayAction(chrome);
                    } else {
                        Row hit = hitRow(allOverlayRows(), x, y - overlayDy, overlayScroll(), overlayContentTop(), overlayViewBottom());
                        if (hit != null) overlayAction(hit);
                    }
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
            selection = picked instanceof MapEditPickTarget.SceneryCenter ? new Selection.ScenerySel(null)
                    : picked instanceof MapEditPickTarget.ScenerySource source ? new Selection.ScenerySel(source.clipId())
                    : new Selection.FieldSel(picked);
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
                if (confirmationKind == 5) {
                    if (!retireWordMatches() || importConfirmation == null) return;
                    MapEditClientState.sendImportSource(importConfirmation);
                    cancelConfirmation();
                    return;
                }
                if (confirmationKind == 6) {
                    // The typed text IS the new identity — a valid identifier the user composed,
                    // never a copy of an existing one. The server re-validates everything: conflicts,
                    // tokens, the pipeline. / 输入的文本本身就是新身份——用户组合出的合法标识符，
                    // 绝非现存者的复制品。服务端重新校验一切：冲突、令牌、流水线。
                    if (retireInput == null || inboxConflictToken == null) return;
                    Identifier newId = Identifier.tryParse(retireInput.getText().trim());
                    if (newId == null) return;
                    NbtCompound entry = null;
                    for (NbtCompound candidate : MapEditClientState.inboxEntries()) {
                        if (candidate.getString("token").equals(inboxConflictToken)) { entry = candidate; break; }
                    }
                    if (entry == null) { cancelConfirmation(); return; }
                    MapEditClientState.sendInboxImport(entry, false, newId);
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
            case "imports" -> toggleOverlay("imports");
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
            case "toolsOff" -> MapEditClientState.requestTools(false);
            case "simulation" -> toggleSimulation();
            case "stats" -> toggleOverlay("stats");
            case "maintenance" -> toggleOverlay("maintenance");
            case "manage" -> toggleOverlay("manage");
            case "mapMenu" -> toggleOverlay("more");
            case "save" -> {
                if (MapEditClientState.canSave() && flushForm()) {
                    MapEditClientState.sendSave();
                    rebuildPreservingInputs();
                }
            }
            case "publish" -> {
                if (!MapEditClientState.canSave() || !flushForm() || !problems.isEmpty()) return;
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
        if ("maintenance".equals(overlay) || "imports".equals(overlay)) MapEditClientState.refreshMaintenanceCatalogOnOpen();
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
        if (action.equals("importTabAdd")) {
            switchImportsView("add", null);
            return;
        }
        if (action.equals("importTabRecords")) {
            switchImportsView("records", null);
            return;
        }
        if (action.equals("importDetailBack")) {
            // Back always returns to the records the detail was opened from. / 返回恒回到详情来源的记录页。
            switchImportsView("records", null);
            return;
        }
        if (action.startsWith("importRecord:")) {
            Identifier map = Identifier.of(action.substring("importRecord:".length()));
            // Opening a detail also aims the shared maintenance target at it: diagnostics, the repair
            // panel and the confirmation channels all key on that target. / 打开详情同时把共享维护目标
            // 对准它：诊断、修复面板与确认通道都以该目标为键。
            MapEditClientState.selectMaintenanceTarget(map);
            switchImportsView("detail", map);
            return;
        }
        if (action.startsWith("importViewAdapted:")) {
            MapEditClientState.selectMaintenanceTarget(Identifier.of(action.substring("importViewAdapted:".length())));
            overlayScroll(0);
            rebuildPreservingInputs();
            return;
        }
        if (action.equals("importAdaptLegacy")) {
            Identifier sourceMap = MapEditClientState.maintenanceMap();
            confirm(tr("import.adapt_confirm", sourceMap.toString()), () -> {
                MapEditClientState.selectMaintenanceTarget(sourceMap);
                MapEditClientState.sendMaintenance(dev.caecorthus.sparkdlc.mapedit.net.MapEditMaintenanceC2SPacket.ADAPT_LEGACY_TMM,
                        sourceMap.toString());
            }, 2);
            return;
        }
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
        // Inbox rows act on server-issued tokens only; the client never names a filesystem path. Import
        // and retry fire immediately — both are additive pipeline operations — while the conflict copy
        // pauses for the typed new identity: the user has to say out loud which map id the copy will
        // occupy, because overwriting the existing one is never on the table. / 收件箱行只作用于服务端
        // 签发的令牌；客户端绝不点名文件系统路径。导入与重试立即发出——两者都是追加式流水线操作——
        // 冲突副本则停下索要输入的新身份：用户必须明确说出副本占用哪个地图 ID，覆盖现存者永远不在选项内。
        if (action.startsWith("inboxImport:") || action.startsWith("inboxRetry:") || action.startsWith("inboxCopyNewId:")) {
            String token = action.substring(action.indexOf(':') + 1);
            NbtCompound entry = null;
            for (NbtCompound candidate : MapEditClientState.inboxEntries()) {
                if (candidate.getString("token").equals(token)) { entry = candidate; break; }
            }
            if (entry == null || MapEditClientState.inboxBusy()) return;
            if (action.startsWith("inboxCopyNewId:")) {
                inboxConflictToken = token;
                confirm(tr("imports.inbox_new_id_confirm", entry.getString("map"), entry.getString("fileName")), () -> { }, 6);
            } else {
                boolean retry = action.startsWith("inboxRetry:");
                MapEditClientState.sendInboxImport(entry, retry, null);
            }
            rebuildPreservingInputs();
            return;
        }
        if (action.startsWith("maintenanceImportLegacy:") || action.startsWith("importImportLegacy:")) {
            // The legacy import entry aims the target first, then either jumps into the imports
            // overlay (from the storage page) or asks for the typed confirmation right here. /
            // 旧目录导入入口先锁定目标，随后要么跳入导入覆盖层（来自存储页），要么就地索要输入确认。
            boolean jump = action.startsWith("maintenanceImportLegacy:");
            Identifier legacy = Identifier.of(action.substring(action.indexOf(':') + 1));
            MapEditClientState.selectMaintenanceTarget(legacy);
            if (jump) {
                overlay = "imports";
                switchImportsView("add", null);
            } else {
                confirmImportSource(legacy);
            }
            return;
        }
        if (action.equals("importOpenImported")) {
            // The produced map opens through the ordinary flow — the registration check already
            // passed, so this is a plain open, never a shortcut around the pipeline. /
            // 产出地图走常规打开流程——登记核对已通过，这就是普通打开，绝非绕过流水线的捷径。
            Identifier produced = MapEditClientState.importedMap();
            if (produced != null && MapEditClientState.importSourceRegistered()) requestMap(produced);
            return;
        }
        // ------------------------------------------------------------ repair actions
        if (action.startsWith("repairGroup:")) {
            int group = Integer.parseInt(action.substring("repairGroup:".length()));
            // One accordion fold: reopening the open group collapses it, anything else opens alone. /
            // 单开手风琴：重击已开组即收起，其余情况独占展开。
            MapEditRepairClient.selectGroup(MapEditRepairClient.selectedGroup() == group ? -1 : group);
            rebuildPreservingInputs();
            return;
        }
        if (action.startsWith("repairSample:")) {
            String[] parts = action.split(":");
            MapEditRepairClient.sendLocate(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
            rebuildPreservingInputs();
            return;
        }
        if (action.startsWith("repairLocate:")) {
            int group = Integer.parseInt(action.substring("repairLocate:".length()));
            var entry = MapEditRepairClient.group(group);
            if (entry == null || entry.firstIndex() < 0) return;
            // LOCATE names exactly the original positions[index] the request carries — the protocol
            // has no scan-forward semantics, so the only honest "next" is the summary's own firstIndex
            // of the newest report. Anything beyond that is coordinated protocol work, not a client
            // guess. / LOCATE 精确定位请求携带的原 positions[index]——协议没有向后扫描语义，唯一诚实的
            // “下一处”就是最新报告摘要自己的 firstIndex；更多行为属于需协调的协议工作，不由客户端猜测。
            MapEditRepairClient.sendLocate(group, entry.firstIndex());
            rebuildPreservingInputs();
            return;
        }
        if (action.startsWith("repairReplaceAll:")) {
            int group = Integer.parseInt(action.substring("repairReplaceAll:".length()));
            confirmRepairBatch(group, false);
            return;
        }
        if (action.startsWith("repairIgnoreAll:")) {
            int group = Integer.parseInt(action.substring("repairIgnoreAll:".length()));
            confirmRepairBatch(group, true);
            return;
        }
        if (action.startsWith("repairEnterCopy:")) {
            // Entering the copy is the ordinary editor open flow with its session switch, never a
            // shortcut around the ledger. / 进入副本走常规打开编辑流程，绝非绕过台账的捷径。
            requestMap(Identifier.of(action.substring("repairEnterCopy:".length())));
            return;
        }
        switch (action) {
            case "repairCreateCopy" -> {
                Identifier sourceMap = MapEditClientState.maintenanceMap();
                confirm(tr("repair.create_confirm", sourceMap.toString()), () -> {
                    // CREATE_REPAIR rides the maintenance channel with the exact source id as its
                    // confirmation. / CREATE_REPAIR 经维护通道发出，确认语为精确源ID。
                    MapEditClientState.selectMaintenanceTarget(sourceMap);
                    MapEditClientState.sendMaintenance(dev.caecorthus.sparkdlc.mapedit.net.MapEditMaintenanceC2SPacket.CREATE_REPAIR,
                            sourceMap.toString());
                }, 2);
            }
            case "repairQuery" -> { MapEditRepairClient.sendQuery(); rebuildPreservingInputs(); }
            case "repairLocateFocused" -> {
                if (MapEditRepairClient.focusedIndex() >= 0) {
                    MapEditRepairClient.sendLocate(MapEditRepairClient.focusedGroup(), MapEditRepairClient.focusedIndex());
                    rebuildPreservingInputs();
                }
            }
            case "repairReplaceOne" -> {
                if (repairInput != null) repairTargetText = repairInput.getText();
                String target = MapEditRepairClient.targetId(repairTargetText);
                var pos = MapEditRepairClient.focusedPos();
                if (target == null || pos == null || MapEditRepairClient.focusedIndex() < 0) return;
                int group = MapEditRepairClient.focusedGroup(), index = MapEditRepairClient.focusedIndex();
                confirm(tr("repair.replace_one_confirm", target, pos.getX() + "," + pos.getY() + "," + pos.getZ()),
                        () -> MapEditRepairClient.sendReplaceOne(group, index, target), 2);
            }
            case "repairIgnoreOne" -> {
                var pos = MapEditRepairClient.focusedPos();
                if (pos == null || MapEditRepairClient.focusedIndex() < 0) return;
                int group = MapEditRepairClient.focusedGroup(), index = MapEditRepairClient.focusedIndex();
                confirm(tr("repair.ignore_one_confirm", pos.getX() + "," + pos.getY() + "," + pos.getZ()),
                        () -> MapEditRepairClient.sendIgnoreOne(group, index), 2);
            }
            default -> { }
        }
        if (action.startsWith("repair")) return;
        if (action.startsWith("moreAction:")) {
            String target = action.substring("moreAction:".length());
            if (target.equals("stats") || target.equals("maintenance") || target.equals("imports") || target.equals("manage") || target.equals("voting")) {
                overlay = target;
                if ("maintenance".equals(target) || "imports".equals(target)) MapEditClientState.refreshMaintenanceCatalogOnOpen();
                rebuildPreservingInputs();
            } else {
                overlay = null;
                toolbarAction(target);
            }
            return;
        }
        switch (action) {
            case "importCopyReport" -> {
                var entry = MapEditClientState.mapEntry(MapEditClientState.maintenanceMap());
                if (client != null && entry != null) client.keyboard.setClipboard(entry.info().toString());
            }
            case "importOpenEditor" -> requestMap(MapEditClientState.maintenanceMap());
            case "importAdaptationDetails" -> { adaptationDetailsExpanded = !adaptationDetailsExpanded; rebuildPreservingInputs(); }
            case "importsDetails" -> { importDetailsExpanded = !importDetailsExpanded; rebuildPreservingInputs(); }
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
            case "maintenanceGotoImports" -> {
                overlay = "imports";
                // Import traffic lives in the records: progress in flight, verdicts afterwards. /
                // 导入流量住在记录页：在途为进度，结束后为裁决。
                switchImportsView("records", null);
            }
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
            // A refresh is the polite poke of a possibly silent server: it re-reads the facts without ever
            // retrying the operation itself. / 刷新是对可能静默的服务端的礼貌催问：重读事实而绝不重试操作本身。
            case "resetRefresh" -> MapEditClientState.sendRefresh();
            default -> { }
        }
    }

    /**
     * The batch confirmation states the server's own summary — the expected count and the target id —
     * and the skip guarantee in plain words: positions a collaborator changed by hand are never
     * overwritten. / 批量确认写明服务端摘要中的预计数量与目标ID，并明说协作者手工改过的位置会被跳过。
     */
    private void confirmRepairBatch(int group, boolean ignore) {
        if (repairInput != null) repairTargetText = repairInput.getText();
        var entry = MapEditRepairClient.group(group);
        if (entry == null) return;
        if (!ignore) {
            String target = MapEditRepairClient.targetId(repairTargetText);
            if (target == null) return;
            confirm(tr("repair.replace_all_confirm", entry.remaining(), target),
                    () -> MapEditRepairClient.sendReplaceAll(group, target), 2);
        } else {
            confirm(tr("repair.ignore_all_confirm", entry.remaining()),
                    () -> MapEditRepairClient.sendIgnoreAll(group), 2);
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
        switch (action) {
            case "snapPosition", "snapDirection" -> {
                if (action.equals("snapPosition")) MapEditClientState.toggleSnapPosition();
                else MapEditClientState.toggleSnapDirection();
                rebuildPreservingInputs();
                return;
            }
            case "snapExisting" -> {
                if (target == null || MapEditClientState.busy() || !MapEditClientState.hasPoseSnapping() || !flushForm()) {
                    rebuildPreservingInputs();
                    return;
                }
                double[] pose = values(target);
                if (pose != null) MapEditClientState.writeStandCapture(target, new Vec3d(pose[0], pose[1], pose[2]),
                        (float) pose[3], (float) pose[4]);
                rebuildPreservingInputs();
                return;
            }
        }
        if (action.startsWith("env:")) { environmentAction(action.substring(4)); return; }
        if (action.startsWith("rules:")) { rulesAction(action.substring("rules:".length())); return; }
        if (action.equals("clearSelectionSearch") && selectionFilter != null) { selectionFilter.setText(""); return; }
        if (action.startsWith("selection:")) { selectionAction(action.substring("selection:".length())); return; }
        if (action.startsWith("taskSection:")) { tasksAction("section:" + action.substring("taskSection:".length())); return; }
        if (action.startsWith("taskReward:")) { tasksAction("rewardPick:" + action.substring("taskReward:".length())); return; }
        if (action.startsWith("task:")) { tasksAction(action.substring(5)); return; }
        if (action.startsWith("structure:")) {
            structureAction(action.substring("structure:".length()));
            return;
        }
        if (action.startsWith("scenery:")) { sceneryAction(action.substring(8)); return; }
        if (action.startsWith("voteToggle:")) { overlayAction(hit); return; }
        if (action.equals("repairCapacities")) {
            if (!flushForm() || MapEditClientState.busy()) return;
            confirm(tr("repair.capacities_confirm"), () -> {
                NbtCompound config = MapEditClientState.working();
                if (config == null) return;
                if (MapEditConfig.completeMissingRoomCapacities(config) > 0) MapEditClientState.markDirty();
                formEdited = false;
                problems = MapEditValidation.validate(config);
                rebuildPreservingInputs();
            }, 2);
            return;
        }
        if (action.equals("recheckConfiguration")) {
            if (flushForm() && MapEditClientState.working() != null) {
                problems = MapEditValidation.validate(MapEditClientState.working());
                rebuildPreservingInputs();
            }
            return;
        }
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
        if (action.equals("mapRepair")) {
            // The repair entry fixes the maintenance target on the session map before expanding the
            // imports overlay, so the diagnostics and the repair panel describe the map being edited. An
            // already-open imports overlay stays open — toggling it shut would punish the exact
            // user already looking at it. / 修复入口先把维护目标锁定在会话地图再展开导入覆盖层；已展开的
            // 导入覆盖层保持展开，切换关闭只会惩罚正在看着它的用户。
            if (MapEditClientState.sessionMap() != null) {
                MapEditClientState.selectMaintenanceTarget(MapEditClientState.sessionMap());
                if (!"imports".equals(overlay)) toggleOverlay("imports");
                else rebuildPreservingInputs();
            }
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
        } else if (action.equals("select:structures")) {
            flushForm();
            selection = new Selection.StructureSel(0, 0);
            panelOpen = true;
            navOpen = false;
            scroll = 0;
        } else if (action.equals("select:scenery")) {
            flushForm(); selection = new Selection.ScenerySel(null); scroll = 0;
            MapEditClientState.setVisualizing(true);
        } else if (action.equals("select:environment")) {
            flushForm(); selection = new Selection.EnvironmentSel(); scroll = 0;
        } else if (action.equals("select:tasks")) {
            flushForm(); selection = new Selection.TasksSel(); scroll = 0;
        } else if (action.equals("select:selection")) {
            flushForm(); selection = new Selection.SelectionSel(false); scroll = 0;
        } else if (action.equals("select:lobbyRules")) {
            if (MapEditClientState.hasSession()) return;
            flushForm(); choosingEffects = false; selection = new Selection.LobbyRulesSel(); scroll = 0;
        } else if (action.equals("select:lobbySelection")) {
            // Same session gate as the ready area rows beside it. / 与身旁准备区行相同的会话闸门。
            if (MapEditClientState.hasSession()) return;
            flushForm(); selection = new Selection.SelectionSel(true); scroll = 0;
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
        } else if (action.equals("select:lobbySpawnPos")) {
            // Same session gate as the ready area row beside it. / 与身旁准备区行相同的会话闸门。
            if (MapEditClientState.hasSession()) return;
            flushForm();
            selection = new Selection.FieldSel(MapEditPickTarget.lobbySpawnPos());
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
                    if (action.startsWith("bindRoomDoor:") || action.startsWith("unbindRoomDoor:")) {
                        if (!flushForm() || client == null || !canPick(false) || !MapEditClientState.canSave()
                                || MapEditClientState.simulating()) return;
                        if (MapEditClientState.dirty()) {
                            client.player.sendMessage(tr("room_door.save_first"), false);
                            return;
                        }
                        int index = Integer.parseInt(action.substring(action.indexOf(':') + 1));
                        remember();
                        MapEditClientState.armPick(new MapEditPickTarget.RoomDoor(index, MapEditClientState.revision(), action.startsWith("bind")));
                        MapEditClientState.setDrawerWanted(false);
                        client.setScreen(null);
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
        } else if (issue.field() != null && issue.field().contains("scenery_loop")) {
            selection = new Selection.ScenerySel(null);
        } else if (issue.key().startsWith("env_")) {
            selection = new Selection.EnvironmentSel();
        } else if (issue.key().equals("invalid_structures")) {
            selection = structureSlots.isEmpty() ? null : new Selection.StructureSel(0, 0);
        } else if (issue.key().equals("invalid_tasks")) {
            selection = new Selection.TasksSel();
        } else if (issue.key().equals("invalid_player_settings") || issue.key().equals("invalid_rules")) {
            selection = null;
        } else {
            selection = new Selection.FieldSel("spawnPos".equals(issue.field()) ? MapEditPickTarget.spawnPos()
                    : "spectatorSpawnPos".equals(issue.field()) ? MapEditPickTarget.spectatorSpawnPos() : MapEditPickTarget.playArea());
        }
        scroll = 0;
        remember();
        rebuildPreservingInputs();
        if (issue.key().equals("room_no_capacity") && capacity != null) setFocused(capacity);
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
        var entry = MapEditClientState.mapEntry(mapId);
        if (MapEditClientState.mayMaintain() && entry != null && ("INCOMPATIBLE".equals(entry.info().getString("importState"))
                || "CHECKING".equals(entry.info().getString("importState"))
            || "DRAFT".equals(entry.info().getString("importState"))
            || "BROKEN".equals(entry.info().getString("importState")))) {
            // A map the import pipeline still owns opens its diagnostics page, never the editor. /
            // 导入流水线仍持有的地图打开其诊断页，绝不进编辑器。
            MapEditClientState.selectMaintenanceTarget(mapId);
            overlay = "imports";
            overlayScroll(0);
            rebuildPreservingInputs();
            return;
        }
        if (mapId.equals(MapEditClientState.sessionMap())) { closeOverlay(); return; }
        Runnable action = () -> {
            remember(); inputError = null; overlay = null;
            MapEditClientState.sendOpen(mapId);
        };
        if (unsaved()) confirm(tr("workbench.switch_map"), action, 0);
        else { action.run(); rebuildPreservingInputs(); }
    }

    /**
     * Queue one automatic scan per statistics-open session state; manual rescans share the cooldown. The Tasks page
     * filters its rows by the scanned points, so it asks again when it is opened on a stale snapshot: once per visit
     * to the page (a point placed with the tool shows up on coming back), never again while the page stays open,
     * because a scan reads the whole map and every edit of any editor makes the snapshot stale again; at most one
     * request per cooldown (5 s), none after an error.
     * 自动扫描节流。任务页按扫描到的点位筛选行，所以在快照已过期时打开它会重新请求：每次进入该页一次（用工具放下的点位回来就能
     * 看到），停留期间不再重复，因为一次扫描要读整张地图，而任何编辑者的每次编辑都会让快照再次过期；每个冷却期（5 秒）至多一次，
     * 出错后不再自动请求。
     */
    private void maybeScanStats() {
        boolean tasksPage = selection instanceof Selection.TasksSel;
        if (!tasksPage) tasksStaleScanAsked = false;
        boolean refreshStale = tasksPage && !tasksStaleScanAsked && MapEditClientState.workspaceStatsStale();
        if (!("stats".equals(overlay) || selection == null && overlay == null || tasksPage) || !MapEditClientState.hasSession()
                || MapEditClientState.workspaceStats() != null && !refreshStale
                || MapEditClientState.workspaceStatsLoading() || MapEditClientState.workspaceStatsError() != null) return;
        long now = System.nanoTime();
        if (now - lastStatsRequest < 5_000_000_000L) return;
        lastStatsRequest = now;
        if (tasksPage) tasksStaleScanAsked = true;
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
        if (overlay != null && !overlayClosing && overlayPanelHit(x, y - overlayDy)) {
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
        if (overlay == null && selectionFilter != null && hasControlDown() && key == GLFW.GLFW_KEY_F) {
            scroll = 0;
            syncScrollChannels();
            positionInputs();
            setFocused(selectionFilter);
            selectionFilter.setFocused(true);
            selectionFilter.setCursorToEnd(false);
            selectionFilter.setSelectionEnd(0);
            return true;
        }
        if (selectionFilter != null && selectionFilter.isFocused() && overlay == null) {
            if (key == GLFW.GLFW_KEY_ESCAPE && !selectionQuery.isEmpty()) selectionFilter.setText("");
            else if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) setFocused(null);
            else selectionFilter.keyPressed(key, scanCode, modifiers);
            return true;
        }
        if (key == GLFW.GLFW_KEY_S && hasControlDown()) {
            if (MapEditClientState.canSave() && flushForm()) { MapEditClientState.sendSave(); rebuildPreservingInputs(); }
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (getFocused() instanceof Input input) {
            // The repair target commits nowhere: Escape simply leaves the field instead of resetting
            // it to a value it never applied. / 修复目标没有提交语义：Esc 只离开输入框，不复位文本。
            if (input == repairInput) { setFocused(null); return true; }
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
        if (repairInput != null && repairInput.isFocused()) { repairInput.keyPressed(key, scanCode, modifiers); return true; }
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
        if (repairInput != null && repairInput.isFocused() && repairInput.charTyped(chr, modifiers)) return true;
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
    @Override public void tick() {
        if (selection instanceof Selection.ScenerySel && pendingAction == null) {
            String status = MapSceneryClient.status();
            if (!Objects.equals(status, lastSceneryStatus)) {
                lastSceneryStatus = status;
                rebuildPreservingInputs();
            }
        }
        // The reset stall marker is time-driven, so no packet announces its onset: one cheap probe per
        // tick flips the pill and the manage overlay exactly when the wait crosses the threshold, and
        // flips them back when progress resumes. / 重置停滞标记由时间驱动，没有数据包宣告它的出现：
        // 每 tick 一次廉价探测，在等待越过阈值时翻正药丸与管理覆盖层，进展恢复时翻回。
        boolean stalled = MapEditClientState.resetStalled();
        if (stalled != resetStallShown && pendingAction == null) {
            resetStallShown = stalled;
            rebuildPreservingInputs();
        }
        // The highlight-expiry caption must not linger past the thirty seconds it describes: one cheap
        // probe per tick flips the panel line exactly when the frame in the world goes out. /
        // 高亮消退标注不得越过它所描述的三十秒：每 tick 一次廉价探测，在世界框线消失时同步翻正该行。
        boolean focusLit = MapEditRepairClient.focus() != null;
        if (focusLit != repairFocusLit && "imports".equals(overlay) && pendingAction == null) {
            repairFocusLit = focusLit;
            rebuildPreservingInputs();
        }
    }

    private boolean repairFocusLit;
    private boolean resetStallShown;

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


    private static String problemKey(MapEditValidation.Problem problem) {
        return problem.key().equals("invalid_structures") && problem.roomIndex() >= 0
                ? "structure_room" : problem.key();
    }

    private int problemGuidance(int y, MapEditValidation.Problem problem, int x, int width) {
        List<Text> text = new ArrayList<>();
        if (problem.key().equals("room_no_capacity")) {
            var room = MapEditClientState.working() == null ? null
                    : MapEditConfig.room(MapEditClientState.working(), problem.roomIndex());
            if (room != null) text.add(tr("repair.capacity_value", room.maxPlayers(), room.spawnPoints().size()));
        }
        text.add(tr("repair." + (problem.key().startsWith("env_") ? "environment" : problemKey(problem))));
        for (Text paragraph : text) {
            String remaining = paragraph.getString();
            while (!remaining.isEmpty()) {
                String line = textRenderer.trimToWidth(remaining, width);
                if (line.isEmpty()) break;
                caption(y, Text.literal(line), MUTED, x, width);
                remaining = remaining.substring(line.length()).stripLeading();
                y += LINE;
            }
        }
        return y + 5;
    }

    /**
     * One validation problem in user language: the owning room by its real name (falling back to the
     * numbered "room N" only when unnamed), the spawn as its one-based ordinal, then the localized
     * problem itself — never internal zero-based indices with # sigils and never a raw translation key.
     * 用户语言描述一个校验问题：所属房间用真实名称（未命名才回退到编号的"房间 N"），落点用从 1 开始
     * 的序号，然后是本地化的问题本身——绝不暴露内部零基下标与 # 符号，也绝不裸露翻译键。
     */
    private String describeProblem(MapEditValidation.Problem problem) {
        String reason = tr("problem." + problemKey(problem)).getString();
        if (problem.key().equals("invalid_structures") && problem.roomIndex() < 0) {
            return tr("problem.describe", tr("structures.title"), reason).getString();
        }
        if (problem.key().equals("invalid_tasks")) return tr("problem.describe", tr("tasks.title").getString(), reason).getString();
        if (problem.key().equals("invalid_player_settings")) return tr("problem.describe", tr("player.title").getString(), reason).getString();
        if (problem.key().equals("invalid_rules")) return tr("problem.describe", tr("rules.round").getString(), reason).getString();
        if (problem.key().startsWith("env_") && problem.field() != null && problem.field().contains("scenery_loop"))
            return tr("problem.describe", sceneryFieldName(problem.field()).getString(), reason).getString();
        if (problem.key().startsWith("env_"))
            return tr("problem.describe", environmentFieldName(problem.field()).getString(), reason).getString();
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
        private static final int TEXT_INSET = 6;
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
            // Overlay inputs are scrolling content too: without the overlay scroll here the box and
            // its glyphs would drift apart the moment the repair list moves. / 覆盖层输入同样是滚动内容。
            double zoneScroll = "panel".equals(inputZone) ? scroll : "overlay".equals(inputZone) ? overlayScroll() : 0;
            double off = MapEditSlateMotion.contentOffset(zoneOffsetY(inputZone), zoneScroll);
            double y = getY() + off - Math.floor(off);
            return MapEditSlateMotion.snapPixel(y, client.getWindow().getScaleFactor() / canvasZoom) - getY();
        }

        @Override public int getInnerWidth() { return Math.max(0, getWidth() - TEXT_INSET * 2); }

        @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
            // The acceptance window shifts by the same fraction the rendering adds, so the clickable
            // box is exactly the visible one. / 接受窗口按渲染加上的同一份小数平移，可点范围恰为可见范围。
            return super.mouseClicked(mouseX, mouseY - inputFraction(), button);
        }

        /**
         * The vertical shift of the text raster inside the box, shared by rendering and click mapping.
         * The font's ink occupies the top seven rows of its nine-row em, so centering the em would push
         * the digits visibly high; centering the ink instead means the shift is half the difference
         * between the box height and the ink height. / 文字光栅在框内的垂直位移，渲染与点击映射共用。
         * 字体油墨占据九行 em 的顶部七行，居中 em 会把数字明显推上；改为居中油墨，位移为框高与油墨高
         * 之差的一半。
         */
        private double textShift() {
            return (height - 7) / 2.0;
        }

        @Override public void onClick(double mouseX, double mouseY) {
            super.onClick(mouseX - TEXT_INSET, mouseY - textShift());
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
            context.enableScissor(getX() + TEXT_INSET, getY() + 1 + (int) Math.round(fraction), getX() + width - TEXT_INSET, getY() + height - 1 + (int) Math.round(fraction));
            context.getMatrices().push();
            // Rendering, the click map and the scissor all read the same ink-centered shift, so the
            // digits the user sees are exactly where the mouse believes they are. / 渲染、点击映射与
            // 裁剪读取同一个油墨居中位移，用户看到的数字恰在鼠标认定的位置。
            double shift = textShift();
            context.getMatrices().translate(TEXT_INSET, (float) shift, 0);
            super.renderWidget(context, mouseX - TEXT_INSET, (int) Math.round(mouseY - shift - fraction), delta);
            context.getMatrices().pop(); context.disableScissor();
            context.getMatrices().pop();
        }
    }
}
