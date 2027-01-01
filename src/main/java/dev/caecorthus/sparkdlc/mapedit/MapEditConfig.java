package dev.caecorthus.sparkdlc.mapedit;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * Typed access to the map-edit configuration tree. The tree mirrors what a published Slime template carries and
 * what {@code SlimeMapEdits.draftConfig/writeConfig} exchange:
 * <ul>
 * <li>{@code MapVariables}: Wathe's world component, flat {@code <key><suffix>} doubles — of it the redesign keeps
 * the absolute {@code playArea}, {@code spawnPos} and {@code spectatorSpawnPos} only;</li>
 * <li>{@code MapConfiguration}: Wathe's datapack codec — of it the editor owns {@code rooms}, each room a compound
 * with {@code spawn_points} (a list of {@code x/y/z/yaw/pitch}), optional {@code max_players} and optional
 * {@code name}.</li>
 * </ul>
 * Everything else in the tree (scenery, fog, legacy keys, the retired per-map ready area and reset offsets) is
 * passed through untouched: a write copies the merged tree and changes only the keys these methods own.
 * 地图编辑配置树的类型化访问。这棵树镜像已发布 Slime 模板携带的内容，也是
 * {@code SlimeMapEdits.draftConfig/writeConfig} 交换的形式：
 * <ul>
 * <li>{@code MapVariables}：Wathe 的世界组件，扁平的 {@code <key><后缀>} double——重设计只保留绝对的
 * {@code playArea}、{@code spawnPos} 与 {@code spectatorSpawnPos}；</li>
 * <li>{@code MapConfiguration}：Wathe 数据包 codec——编辑器负责其中的 {@code rooms}，每个房间是一个带
 * {@code spawn_points}（{@code x/y/z/yaw/pitch} 列表）、可选 {@code max_players} 与可选 {@code name} 的 compound。</li>
 * </ul>
 * 树中其余内容（环境、雾、遗留键、已退役的每图准备区与重置偏移）原样传递：写入时复制合并后的树，只改这些方法负责的键。
 */
public final class MapEditConfig {
    public static final String KEY_MAP_VARIABLES = "MapVariables";
    public static final String KEY_MAP_CONFIGURATION = "MapConfiguration";
    public static final String KEY_ROOMS = "rooms";
    public static final String KEY_SPAWN_POINTS = "spawn_points";
    public static final String KEY_MAX_PLAYERS = "max_players";
    public static final String KEY_NAME = "name";

    private MapEditConfig() {
    }

    // ---------------------------------------------------------------------------------------------
    // Small typed views / 小型类型视图
    // ---------------------------------------------------------------------------------------------

    /** A position with orientation, the shape of {@code spawnPos}/{@code spectatorSpawnPos}. / 带朝向的位置，即 spawnPos 与 spectatorSpawnPos 的形态。 */
    public record OrientedPos(double x, double y, double z, float yaw, float pitch) {
        public Vec3d pos() {
            return new Vec3d(x, y, z);
        }
    }

    /** One room of the map: spawn points plus an optional capacity and name. / 地图的一个房间：落点列表加上可选容量与名字。 */
    public record Room(List<MapEditSpawnPoint> spawnPoints, int maxPlayers, @Nullable String name) {
        public Room {
            spawnPoints = List.copyOf(spawnPoints);
        }

        /** The display name, falling back to the numbered label Wathe itself uses. / 显示名，缺省时退回 Wathe 自己使用的编号标签。 */
        public String displayName(int index) {
            return name == null || name.isBlank() ? "Room " + (index + 1) : name;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // MapVariables / 地图变量
    // ---------------------------------------------------------------------------------------------

    public static @Nullable Box readBox(NbtCompound config, String key) {
        NbtCompound variables = variables(config);
        String[] suffixes = {"MinX", "MinY", "MinZ", "MaxX", "MaxY", "MaxZ"};
        double[] values = new double[6];
        for (int i = 0; i < suffixes.length; i++) {
            if (!variables.contains(key + suffixes[i], NbtElement.DOUBLE_TYPE)) {
                return null;
            }
            values[i] = variables.getDouble(key + suffixes[i]);
        }
        return new Box(values[0], values[1], values[2], values[3], values[4], values[5]);
    }

    public static void writeBox(NbtCompound config, String key, Box box) {
        NbtCompound variables = variables(config);
        variables.putDouble(key + "MinX", box.minX);
        variables.putDouble(key + "MinY", box.minY);
        variables.putDouble(key + "MinZ", box.minZ);
        variables.putDouble(key + "MaxX", box.maxX);
        variables.putDouble(key + "MaxY", box.maxY);
        variables.putDouble(key + "MaxZ", box.maxZ);
    }

    public static @Nullable OrientedPos readOrientedPos(NbtCompound config, String key) {
        NbtCompound variables = variables(config);
        if (!variables.contains(key + "X", NbtElement.DOUBLE_TYPE)) {
            return null;
        }
        return new OrientedPos(
                variables.getDouble(key + "X"),
                variables.getDouble(key + "Y"),
                variables.getDouble(key + "Z"),
                variables.getFloat(key + "Yaw"),
                variables.getFloat(key + "Pitch")
        );
    }

    public static void writeOrientedPos(NbtCompound config, String key, OrientedPos pos) {
        NbtCompound variables = variables(config);
        variables.putDouble(key + "X", pos.x());
        variables.putDouble(key + "Y", pos.y());
        variables.putDouble(key + "Z", pos.z());
        variables.putFloat(key + "Yaw", pos.yaw());
        variables.putFloat(key + "Pitch", pos.pitch());
    }

    public static @Nullable Box playArea(NbtCompound config) {
        return readBox(config, "playArea");
    }

    public static @Nullable OrientedPos spawnPos(NbtCompound config) {
        return readOrientedPos(config, "spawnPos");
    }

    public static @Nullable OrientedPos spectatorSpawnPos(NbtCompound config) {
        return readOrientedPos(config, "spectatorSpawnPos");
    }

    // ---------------------------------------------------------------------------------------------
    // Rooms (MapConfiguration) / 房间
    // ---------------------------------------------------------------------------------------------

    public static List<Room> rooms(NbtCompound config) {
        NbtCompound configuration = configuration(config);
        List<Room> rooms = new ArrayList<>();
        if (!configuration.contains(KEY_ROOMS, NbtElement.LIST_TYPE)) {
            return rooms;
        }
        NbtList list = configuration.getList(KEY_ROOMS, NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            rooms.add(readRoom(list.getCompound(i)));
        }
        return rooms;
    }

    public static @Nullable Room room(NbtCompound config, int index) {
        List<Room> rooms = rooms(config);
        return index >= 0 && index < rooms.size() ? rooms.get(index) : null;
    }

    /** Explicit user-confirmed repair; leaves existing capacities and unrelated room data intact. */
    public static int completeMissingRoomCapacities(NbtCompound config) {
        NbtList rooms = configuration(config).getList(KEY_ROOMS, NbtElement.COMPOUND_TYPE);
        int changed = 0;
        for (int i = 0; i < rooms.size(); i++) {
            NbtCompound room = rooms.getCompound(i);
            int spawns = room.getList(KEY_SPAWN_POINTS, NbtElement.COMPOUND_TYPE).size();
            if (room.getInt(KEY_MAX_PLAYERS) <= 0 && spawns > 0) {
                room.putInt(KEY_MAX_PLAYERS, spawns);
                changed++;
            }
        }
        return changed;
    }

    public static void writeRooms(NbtCompound config, List<Room> rooms) {
        NbtList list = new NbtList();
        for (Room room : rooms) {
            list.add(writeRoom(room));
        }
        configuration(config).put(KEY_ROOMS, list);
    }

    private static Room readRoom(NbtCompound tag) {
        List<MapEditSpawnPoint> points = new ArrayList<>();
        if (tag.contains(KEY_SPAWN_POINTS, NbtElement.LIST_TYPE)) {
            NbtList spawns = tag.getList(KEY_SPAWN_POINTS, NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < spawns.size(); i++) {
                NbtCompound point = spawns.getCompound(i);
                points.add(new MapEditSpawnPoint(
                        point.getDouble("x"), point.getDouble("y"), point.getDouble("z"),
                        point.getFloat("yaw"), point.getFloat("pitch")
                ));
            }
        }
        // Wathe's RoomConfig carries max_players as an Optional whose absence means "as many as there are spawn
        // points" (getMaxPlayers falls back to spawnPoints.size()); reading an absent key as zero would mark every
        // such room invalid in the editor although the runtime treats it as fully configured.
        // Wathe 的 RoomConfig 把 max_players 存成 Optional，缺省表示"与落点数相等"（getMaxPlayers 回退到
        // spawnPoints.size()）；把缺失的键读成 0 会让编辑器把每个这样的房间标为无效，而运行时视其为完整配置。
        int maxPlayers = tag.contains(KEY_MAX_PLAYERS, NbtElement.INT_TYPE)
                ? tag.getInt(KEY_MAX_PLAYERS) : points.size();
        String name = tag.contains(KEY_NAME, NbtElement.STRING_TYPE) ? tag.getString(KEY_NAME) : null;
        return new Room(points, maxPlayers, name);
    }

    private static NbtCompound writeRoom(Room room) {
        NbtCompound tag = new NbtCompound();
        NbtList spawns = new NbtList();
        for (MapEditSpawnPoint point : room.spawnPoints()) {
            NbtCompound entry = new NbtCompound();
            entry.putDouble("x", point.x());
            entry.putDouble("y", point.y());
            entry.putDouble("z", point.z());
            entry.putFloat("yaw", point.yaw());
            entry.putFloat("pitch", point.pitch());
            spawns.add(entry);
        }
        tag.put(KEY_SPAWN_POINTS, spawns);
        // The write is the exact inverse of the read above: an absent key reads as the spawn count, so a capacity
        // equal to the spawn count must go back absent — otherwise an untouched room gains a key on every
        // round-trip and the three-way merge would see phantom local edits everywhere.
        // 写入是上面读取的严格逆运算：缺失的键读出落点数，因此等于落点数的容量必须写回缺失——否则未动过的房间每次
        // 往返都会多出一个键，三路合并会把幻影般的本地修改看得到处都是。
        if (room.maxPlayers() != room.spawnPoints().size()) {
            tag.putInt(KEY_MAX_PLAYERS, room.maxPlayers());
        }
        if (room.name() != null && !room.name().isBlank()) {
            tag.putString(KEY_NAME, room.name());
        }
        return tag;
    }

    // ---------------------------------------------------------------------------------------------
    // Field-level three-way merge / 字段级三路合并
    // ---------------------------------------------------------------------------------------------

    /**
     * Every editable map key of the tree that merges as one field: the positions and areas of {@code MapVariables}.
     * The room list is merged separately, by identity ({@link #mergeRooms}).
     * 配置树中作为单个字段合并的可编辑键：{@code MapVariables} 的每个位置与区域。房间列表另行按身份合并
     * （{@link #mergeRooms}）。
     */
    public enum Field {
        PLAY_AREA("playArea"),
        SPAWN_POS("spawnPos"),
        SPECTATOR_SPAWN_POS("spectatorSpawnPos");

        private final String variablesKey;

        Field(String variablesKey) {
            this.variablesKey = variablesKey;
        }

        public String variablesKey() {
            return variablesKey;
        }
    }

    /**
     * Copies the keys the editor owns from {@code source} into {@code target}: the three {@code MapVariables}
     * fields and the whole {@code rooms} list. Retired per-map keys ({@code readyArea}, {@code playAreaOffset},
     * {@code resetTemplateArea}, {@code resetPasteOffset}) are stripped from {@code target} instead — the redesign
     * removes them, and a publish must not resurrect them.
     * 把编辑器负责的键从 {@code source} 复制进 {@code target}：{@code MapVariables} 的三个字段与整个 {@code rooms} 列表。
     * 已退役的每图键（{@code readyArea}、{@code playAreaOffset}、{@code resetTemplateArea}、{@code resetPasteOffset}）改为从
     * {@code target} 中剥除——重设计取消了它们，发布绝不能把它们复活。
     */
    public static void copyEditableFields(NbtCompound source, NbtCompound target) {
        for (Field field : Field.values()) {
            copyFlatKey(variables(source), variables(target), field.variablesKey(), "MinX", "MinY", "MinZ", "MaxX", "MaxY", "MaxZ",
                    "X", "Y", "Z", "Yaw", "Pitch");
        }
        stripRetiredKeys(variables(target));
        NbtCompound sourceConfiguration = configuration(source);
        if (sourceConfiguration.contains(KEY_ROOMS, NbtElement.LIST_TYPE)) {
            configuration(target).put(KEY_ROOMS, sourceConfiguration.getList(KEY_ROOMS, NbtElement.COMPOUND_TYPE).copy());
        } else {
            configuration(target).remove(KEY_ROOMS);
        }
    }

    /** The retired per-map keys of the redesign, removed from any tree the editor writes. / 重设计中已退役的每图键，编辑器写出的任何树都会移除它们。 */
    public static void stripRetiredKeys(NbtCompound variables) {
        for (String key : new String[]{"readyArea", "playAreaOffset", "resetTemplateArea", "resetPasteOffset"}) {
            for (String suffix : new String[]{"MinX", "MinY", "MinZ", "MaxX", "MaxY", "MaxZ", "X", "Y", "Z", "Yaw", "Pitch"}) {
                variables.remove(key + suffix);
            }
        }
    }

    private static void copyFlatKey(NbtCompound source, NbtCompound target, String key, String... suffixes) {
        for (String suffix : suffixes) {
            String flat = key + suffix;
            if (source.contains(flat)) {
                target.put(flat, source.get(flat).copy());
            } else {
                target.remove(flat);
            }
        }
    }

    /**
     * Merges the editor-owned fields of {@code theirs} (the server's newest draft) with the fields the local user
     * changed relative to {@code base}: a field the user touched keeps the user's value, a field they did not touch
     * follows the server. Rooms merge by identity, not by list index ({@link #mergeRooms}). Runs on both sides: the
     * server merges an apply into the shared draft, the client merges a state push into its working copy.
     * 把 {@code theirs}（服务端最新草稿）中编辑器负责的字段与本地用户相对 {@code base} 改过的字段合并：用户动过的字段保留用户的值，
     * 没动过的跟随服务端。房间按身份而非列表下标合并（{@link #mergeRooms}）。两端都运行：服务端把一次应用合并进共享草稿，
     * 客户端把一次状态推送合并进工作副本。
     */
    public static NbtCompound mergeFields(NbtCompound base, NbtCompound theirs, NbtCompound mine) {
        base = base.copy();
        mine = mine.copy();
        NbtCompound merged = theirs.copy();
        for (Field field : Field.values()) {
            if (!flatEquals(variables(base), variables(mine), field.variablesKey())) {
                copyFlatKey(variables(mine), variables(merged), field.variablesKey(),
                        "MinX", "MinY", "MinZ", "MaxX", "MaxY", "MaxZ", "X", "Y", "Z", "Yaw", "Pitch");
            }
        }
        writeRooms(merged, mergeRooms(rooms(base), rooms(theirs), rooms(mine)));
        MapStructures.mergeWeights(base, merged, mine);
        stripRetiredKeys(variables(merged));
        // Environment leaves merge one at a time over the same base/mine comparison; everything the
        // environment module does not own already rides along inside the server's copy. The merge returns
        // a detached copy, so the accumulated tree replaces the working one outright.
        // 环境叶子在同样的 base/mine 比较上逐字段合并；环境模块不负责的一切已经随服务端副本就位。合并返回
        // 分离副本，因此累积树整体替换工作树。
        merged = MapEditEnvironment.mergeFields(base, merged, mine);
        merged = MapTaskConfiguration.mergeFields(base, merged, mine);
        merged = MapPlayerSettings.mergeFields(base, merged, mine);
        merged = MapRules.mergeFields(base, merged, mine);
        return MapSelectionSettings.mergeFields(base, merged, mine);
    }

    /**
     * The client's merge of a state push while its own staged writes may still be on the way. {@code base} is the
     * last draft the server pushed, {@code sent} what the user's writes will make the draft hold
     * ({@link #accumulateSent}; null when nothing is on the way), {@code theirs} the pushed draft and {@code mine}
     * the working copy now. A field stays the user's when it differs from {@code base} (changed and not yet
     * confirmed) or from {@code sent} (changed again after the send); otherwise it follows the server. Without
     * {@code sent}, undoing a change before its echo arrives looked untouched ({@code mine == base}) and the echo
     * put the undone value back.
     * 客户端在自己的暂存写入可能仍在途时对状态推送的合并。{@code base} 是服务端上次推送的草稿，{@code sent} 是用户的写入将使
     * 草稿持有的内容（{@link #accumulateSent}；没有在途写入时为 null），{@code theirs} 是本次推送的草稿，{@code mine} 是当前
     * 工作副本。字段与 {@code base} 不同（已改、尚未确认）或与 {@code sent} 不同（发送后又改）时保留用户的值，否则跟随服务端。
     * 没有 {@code sent} 时，在回显到达前撤销一次修改看上去像没动过（{@code mine == base}），回显会把已撤销的值放回来。
     */
    public static NbtCompound mergeEcho(NbtCompound base, @Nullable NbtCompound sent, NbtCompound theirs, NbtCompound mine) {
        NbtCompound merged = mergeFields(base, theirs, mine);
        return sent == null ? merged : mergeFields(sent, merged, mine);
    }

    /**
     * What the user's writes will make the draft hold, after one more write of {@code mine} against {@code base}
     * goes out. The server applies only the fields a write changed relative to its base, so only those fields
     * replace what earlier writes sent; a write that carries a field unchanged (the undone value, sent again before
     * the first echo came back) leaves the earlier sent value standing, exactly as the server will.
     * 再发出一次以 {@code base} 为基础的 {@code mine} 写入之后，用户的写入将使草稿持有的内容。服务端只应用一次写入相对其基础
     * 改过的字段，因此只有这些字段替换更早写入所发送的内容；原样携带某字段的写入（已撤销的值，在首个回显返回前再次发送）
     * 让更早发送的值保持不变，与服务端的处理完全一致。
     */
    public static NbtCompound accumulateSent(@Nullable NbtCompound sent, NbtCompound base, NbtCompound mine) {
        return sent == null ? mine.copy() : mergeFields(base, sent, mine);
    }

    /**
     * What {@code sent} becomes once a state push was merged: a field the user has not touched since the send
     * ({@code sent == mineBefore}) follows the merge result, so it stops counting as a local change; a field they
     * did touch keeps the sent value until the next write replaces it.
     * 一次状态推送合并之后 {@code sent} 变成什么：用户发送后没动过的字段（{@code sent == mineBefore}）跟随合并结果，
     * 不再算作本地修改；动过的字段保留已发送的值，直到下一次写入替换它。
     */
    public static NbtCompound advanceSent(NbtCompound sent, NbtCompound mineBefore, NbtCompound merged) {
        return mergeFields(mineBefore, merged, sent);
    }

    // ---------------------------------------------------------------------------------------------
    // Room merge by identity / 按身份合并房间
    // ---------------------------------------------------------------------------------------------

    /**
     * Three-way merge of the room list. A room has no id — Wathe stores a plain list and the list index is the
     * room number — so identity is found by aligning each side with {@code base}: equal rooms first (longest common
     * subsequence), then, between those, rooms that are still recognisably the same (same name, a shared spawn
     * point, or the same spawn list), then one-for-one edits in place. From there: a room only one side changed
     * takes that side, a room one side deleted is gone unless the user changed it, a room both changed merges per
     * field ({@link #mergeRoom}), and rooms either side added are all kept (theirs first, then the user's; the same
     * new room on both sides, the echo of the user's own write, counts once). Deleting room 0 therefore no longer
     * shifts another editor's change of room 2 onto the wrong room, and two appended rooms both survive.
     * 房间列表的三路合并。房间没有 id——Wathe 存的是普通列表，列表下标就是房间号——因此身份靠把两边各自与 {@code base} 对齐来确定：
     * 先是相等的房间（最长公共子序列），其间是仍可认出为同一个的房间（同名、有共同落点或落点列表相同），最后是一对一的就地修改。
     * 在此之上：只有一边改过的房间取那一边；一边删除的房间消失，除非用户改过它；两边都改过的房间逐字段合并（{@link #mergeRoom}）；
     * 任何一边新增的房间全部保留（先对方、后用户；两边相同的新房间即用户自己写入的回显，只算一次）。于是删除 0 号房间不再把
     * 另一名编辑者对 2 号房间的修改错位，两个追加的房间也都保留。
     */
    public static List<Room> mergeRooms(List<Room> base, List<Room> theirs, List<Room> mine) {
        return mergeList(base, theirs, mine, MapEditConfig::sameRoom, MapEditConfig::mergeRoom);
    }

    /** Whether two unequal rooms are still the same room: its name, one of its spawn points or its whole spawn list survived. / 两个不相等的房间是否仍是同一个：名字、某个落点或整个落点列表保留了下来。 */
    private static boolean sameRoom(Room a, Room b) {
        if (a.name() != null && !a.name().isBlank() && a.name().equals(b.name())) {
            return true;
        }
        if (a.spawnPoints().equals(b.spawnPoints())) {
            return true;
        }
        for (MapEditSpawnPoint point : a.spawnPoints()) {
            if (b.spawnPoints().contains(point)) {
                return true;
            }
        }
        return false;
    }

    /**
     * A room both sides changed: the name and the capacity follow the user where the user changed them, the spawn
     * points merge as a list of their own (a point both moved keeps the user's). A capacity that tracks the spawn
     * count (Wathe's absent {@code max_players}) keeps tracking the merged count.
     * 两边都改过的房间：名字与容量在用户改过时跟随用户，落点作为自己的列表合并（两边都移动过的点保留用户的）。跟随落点数的容量
     * （Wathe 缺省的 {@code max_players}）继续跟随合并后的数量。
     */
    private static Room mergeRoom(Room base, Room theirs, Room mine) {
        String name = java.util.Objects.equals(mine.name(), base.name()) ? theirs.name() : mine.name();
        List<MapEditSpawnPoint> points = mergeList(base.spawnPoints(), theirs.spawnPoints(), mine.spawnPoints(),
                (a, b) -> false, (b, t, m) -> m);
        boolean baseTracks = base.maxPlayers() == base.spawnPoints().size();
        boolean mineTracks = mine.maxPlayers() == mine.spawnPoints().size();
        boolean mineChanged = baseTracks != mineTracks || !mineTracks && mine.maxPlayers() != base.maxPlayers();
        Room capacity = mineChanged ? mine : theirs;
        boolean tracks = capacity.maxPlayers() == capacity.spawnPoints().size();
        return new Room(points, tracks ? points.size() : capacity.maxPlayers(), name);
    }

    /** How one element both sides changed is settled. / 两边都改过的元素如何定夺。 */
    @FunctionalInterface
    private interface BothChanged<T> {
        T merge(T base, T theirs, T mine);
    }

    /**
     * The list merge behind {@link #mergeRooms}, also used for the spawn points of one room. Pure and
     * order-preserving; {@code mine} wins every conflict the per-element merge does not settle.
     * {@link #mergeRooms} 背后的列表合并，也用于单个房间的落点。纯函数、保持顺序；逐元素合并没有定夺的冲突一律 {@code mine} 胜。
     */
    private static <T> List<T> mergeList(List<T> base, List<T> theirs, List<T> mine,
                                         java.util.function.BiPredicate<T, T> same, BothChanged<T> both) {
        if (mine.equals(base)) {
            return new ArrayList<>(theirs);
        }
        if (theirs.equals(base) || theirs.equals(mine)) {
            return new ArrayList<>(mine);
        }
        int[] toTheirs = align(base, theirs, same);
        int[] toMine = align(base, mine, same);
        // An element both sides added is one element: the user's copy is dropped where theirs carries it too.
        // 两边都新增的元素是同一个元素：对方已带有时丢弃用户的那份。
        boolean[] duplicate = sharedAdditions(theirs, added(theirs.size(), toTheirs), mine, added(mine.size(), toMine));
        List<T> merged = new ArrayList<>();
        int theirNext = 0;
        int myNext = 0;
        for (int i = 0; i < base.size(); i++) {
            int theirIndex = toTheirs[i];
            int myIndex = toMine[i];
            if (theirIndex >= 0) {
                for (; theirNext < theirIndex; theirNext++) {
                    merged.add(theirs.get(theirNext));
                }
                theirNext = theirIndex + 1;
            }
            if (myIndex >= 0) {
                for (; myNext < myIndex; myNext++) {
                    if (!duplicate[myNext]) {
                        merged.add(mine.get(myNext));
                    }
                }
                myNext = myIndex + 1;
            }
            T baseElement = base.get(i);
            if (myIndex < 0) {
                continue; // the user deleted it / 用户删除了它
            }
            T myElement = mine.get(myIndex);
            boolean mineChanged = !myElement.equals(baseElement);
            if (theirIndex < 0) {
                if (mineChanged) {
                    merged.add(myElement); // deleted there, changed here: the user's change wins / 对方删除、这里修改：用户的修改胜
                }
                continue;
            }
            T theirElement = theirs.get(theirIndex);
            if (!mineChanged) {
                merged.add(theirElement);
            } else if (theirElement.equals(baseElement) || theirElement.equals(myElement)) {
                merged.add(myElement);
            } else {
                merged.add(both.merge(baseElement, theirElement, myElement));
            }
        }
        for (; theirNext < theirs.size(); theirNext++) {
            merged.add(theirs.get(theirNext));
        }
        for (; myNext < mine.size(); myNext++) {
            if (!duplicate[myNext]) {
                merged.add(mine.get(myNext));
            }
        }
        return merged;
    }

    /**
     * For every element of {@code base}, the index of the element of {@code other} it became, or -1 when it was
     * deleted. Order-preserving: equal elements anchor the alignment, and between two anchors elements pair up when
     * {@code same} recognises them, then one for one when the same number is left on both sides (edits in place).
     * 对 {@code base} 的每个元素给出它在 {@code other} 中变成的元素下标，被删除则为 -1。保持顺序：相等的元素作为对齐锚点，
     * 两个锚点之间先由 {@code same} 认出的元素配对，再在两边剩余数量相同时一对一配对（就地修改）。
     */
    private static <T> int[] align(List<T> base, List<T> other, java.util.function.BiPredicate<T, T> same) {
        int[] match = new int[base.size()];
        java.util.Arrays.fill(match, -1);
        int[][] length = commonLengths(base, other);
        int i = 0;
        int j = 0;
        int gapBase = 0;
        int gapOther = 0;
        while (i < base.size() && j < other.size()) {
            if (base.get(i).equals(other.get(j))) {
                pairGap(base, other, gapBase, i, gapOther, j, same, match);
                match[i] = j;
                i++;
                j++;
                gapBase = i;
                gapOther = j;
            } else if (length[i + 1][j] >= length[i][j + 1]) {
                i++;
            } else {
                j++;
            }
        }
        pairGap(base, other, gapBase, base.size(), gapOther, other.size(), same, match);
        return match;
    }

    /** Longest-common-subsequence lengths of the two tails, {@code [i][j]} for {@code base[i..]} and {@code other[j..]}. / 两个尾段的最长公共子序列长度。 */
    private static <T> int[][] commonLengths(List<T> base, List<T> other) {
        int[][] length = new int[base.size() + 1][other.size() + 1];
        for (int i = base.size() - 1; i >= 0; i--) {
            for (int j = other.size() - 1; j >= 0; j--) {
                length[i][j] = base.get(i).equals(other.get(j))
                        ? length[i + 1][j + 1] + 1 : Math.max(length[i + 1][j], length[i][j + 1]);
            }
        }
        return length;
    }

    /** Pairs the changed elements of one stretch between two anchors. / 为两个锚点之间的一段配对被修改的元素。 */
    private static <T> void pairGap(List<T> base, List<T> other, int baseFrom, int baseTo, int otherFrom, int otherTo,
                                    java.util.function.BiPredicate<T, T> same, int[] match) {
        int runBase = baseFrom;
        int runOther = otherFrom;
        int cursor = otherFrom;
        for (int i = baseFrom; i < baseTo; i++) {
            for (int j = cursor; j < otherTo; j++) {
                if (same.test(base.get(i), other.get(j))) {
                    pairInPlace(runBase, i, runOther, j, match);
                    match[i] = j;
                    cursor = j + 1;
                    runBase = i + 1;
                    runOther = j + 1;
                    break;
                }
            }
        }
        pairInPlace(runBase, baseTo, runOther, otherTo, match);
    }

    /** Elements nothing recognised: one for one when the counts agree, otherwise deletions and additions. / 无法认出的元素：数量一致时一对一，否则视为删除与新增。 */
    private static void pairInPlace(int baseFrom, int baseTo, int otherFrom, int otherTo, int[] match) {
        if (baseTo - baseFrom != otherTo - otherFrom) {
            return;
        }
        for (int k = 0; k < baseTo - baseFrom; k++) {
            match[baseFrom + k] = otherFrom + k;
        }
    }

    /** Which indices of a side are additions: not the image of any base element. / 一边的哪些下标是新增：不是任何 base 元素的对应。 */
    private static boolean[] added(int size, int[] match) {
        boolean[] added = new boolean[size];
        java.util.Arrays.fill(added, true);
        for (int index : match) {
            if (index >= 0) {
                added[index] = false;
            }
        }
        return added;
    }

    /** Marks the user's additions that theirs added as well, each of theirs answering for one of the user's. / 标出对方同样新增的用户新增项，对方的每一项只对应用户的一项。 */
    private static <T> boolean[] sharedAdditions(List<T> theirs, boolean[] theirAdded, List<T> mine, boolean[] myAdded) {
        boolean[] shared = new boolean[mine.size()];
        boolean[] used = new boolean[theirs.size()];
        for (int m = 0; m < mine.size(); m++) {
            if (!myAdded[m]) {
                continue;
            }
            for (int t = 0; t < theirs.size(); t++) {
                if (theirAdded[t] && !used[t] && theirs.get(t).equals(mine.get(m))) {
                    used[t] = true;
                    shared[m] = true;
                    break;
                }
            }
        }
        return shared;
    }

    private static boolean flatEquals(NbtCompound first, NbtCompound second, String key) {
        for (String suffix : new String[]{"MinX", "MinY", "MinZ", "MaxX", "MaxY", "MaxZ", "X", "Y", "Z", "Yaw", "Pitch"}) {
            String flat = key + suffix;
            NbtElement a = first.get(flat);
            NbtElement b = second.get(flat);
            if (!java.util.Objects.equals(a, b)) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------------------------------------
    // Tree access / 树访问
    // ---------------------------------------------------------------------------------------------

    /** The {@code MapVariables} subtree, created when absent. / {@code MapVariables} 子树，缺失时创建。 */
    public static NbtCompound variables(NbtCompound config) {
        return subtree(config, KEY_MAP_VARIABLES);
    }

    /** The {@code MapConfiguration} subtree, created when absent. / {@code MapConfiguration} 子树，缺失时创建。 */
    public static NbtCompound configuration(NbtCompound config) {
        return subtree(config, KEY_MAP_CONFIGURATION);
    }

    private static NbtCompound subtree(NbtCompound config, String key) {
        if (!config.contains(key, NbtElement.COMPOUND_TYPE)) {
            config.put(key, new NbtCompound());
        }
        return config.getCompound(key);
    }

    // ---------------------------------------------------------------------------------------------
    // Lobby (the shared overworld's MapVariables) / 大厅（共享主世界的 MapVariables）
    // ---------------------------------------------------------------------------------------------

    /** Writes the ready area into a flat {@code MapVariables} compound (the lobby component's own shape). / 把准备区写进扁平的 MapVariables compound（大厅组件自身的形态）。 */
    public static void writeLobbyReadyArea(NbtCompound variables, Box box) {
        variables.putDouble("readyAreaMinX", box.minX);
        variables.putDouble("readyAreaMinY", box.minY);
        variables.putDouble("readyAreaMinZ", box.minZ);
        variables.putDouble("readyAreaMaxX", box.maxX);
        variables.putDouble("readyAreaMaxY", box.maxY);
        variables.putDouble("readyAreaMaxZ", box.maxZ);
    }

    /** The lobby ready area out of a flat {@code MapVariables} compound. / 从扁平的 MapVariables compound 读出大厅准备区。 */
    public static @Nullable Box readLobbyReadyArea(NbtCompound variables) {
        String[] suffixes = {"MinX", "MinY", "MinZ", "MaxX", "MaxY", "MaxZ"};
        double[] values = new double[6];
        for (int i = 0; i < suffixes.length; i++) {
            if (!variables.contains("readyArea" + suffixes[i], NbtElement.DOUBLE_TYPE)) {
                return null;
            }
            values[i] = variables.getDouble("readyArea" + suffixes[i]);
        }
        return new Box(values[0], values[1], values[2], values[3], values[4], values[5]);
    }

    /** Writes the oriented lobby spawn into a flat {@code MapVariables} compound, Wathe's own key shape. / 把带朝向的大厅出生点写进扁平的 MapVariables compound，即 Wathe 自己的键形态。 */
    public static void writeLobbySpawnPos(NbtCompound variables, OrientedPos pos) {
        variables.putDouble("spawnPosX", pos.x());
        variables.putDouble("spawnPosY", pos.y());
        variables.putDouble("spawnPosZ", pos.z());
        variables.putFloat("spawnPosYaw", pos.yaw());
        variables.putFloat("spawnPosPitch", pos.pitch());
    }

    /**
     * The oriented lobby spawn out of a flat {@code MapVariables} compound: all five keys present and typed, or
     * null. A partially written group reads as absent here — the server treats the same partial group as an
     * invalid packet instead, because a corrupt input field is exactly what it looks like.
     * 从扁平的 MapVariables compound 读出带朝向的大厅出生点：五个键齐全且类型正确，否则为 null。残缺组在这里读作
     * 缺失——服务端则把同样的残缺组视为非法包，因为那正是输入框损坏的形态。
     */
    public static @Nullable OrientedPos readLobbySpawnPos(NbtCompound variables) {
        if (!variables.contains("spawnPosX", NbtElement.NUMBER_TYPE)
                || !variables.contains("spawnPosY", NbtElement.NUMBER_TYPE)
                || !variables.contains("spawnPosZ", NbtElement.NUMBER_TYPE)
                || !variables.contains("spawnPosYaw", NbtElement.NUMBER_TYPE)
                || !variables.contains("spawnPosPitch", NbtElement.NUMBER_TYPE)) {
            return null;
        }
        return new OrientedPos(
                variables.getDouble("spawnPosX"),
                variables.getDouble("spawnPosY"),
                variables.getDouble("spawnPosZ"),
                variables.getFloat("spawnPosYaw"),
                variables.getFloat("spawnPosPitch")
        );
    }

    /** Whether any spawn key is present in a flat tree — the completeness check the server's atom applies. / 扁平树中是否存在任一出生点键——服务端原子校验用的完整性判断。 */
    public static boolean hasAnyLobbySpawnKey(NbtCompound variables) {
        for (String key : variables.getKeys()) {
            if (key.startsWith("spawnPos")) return true;
        }
        return false;
    }

    /** A spawn oriented position from where a player stands. / 玩家站定取点：位置与脚下朝向。 */
    public static OrientedPos orientedFrom(Vec3d pos, float yaw, float pitch) {
        return new OrientedPos(pos.x, pos.y, pos.z, yaw, pitch);
    }

    /** A spawn point from where a player stands. / 玩家站定取点形成的房间落点。 */
    public static MapEditSpawnPoint spawnFrom(Vec3d pos, float yaw, float pitch) {
        return new MapEditSpawnPoint(pos.x, pos.y, pos.z, yaw, pitch);
    }

    /** The block corners of a box, for the selection visualization. / 盒子的方块角，供选区可视化使用。 */
    public static BlockPos floorMin(Box box) {
        return BlockPos.ofFloored(box.minX, box.minY, box.minZ);
    }
}
