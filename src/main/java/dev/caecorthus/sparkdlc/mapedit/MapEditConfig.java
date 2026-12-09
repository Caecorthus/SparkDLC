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
     * Every editable map key of the tree, as a leaf NBT path: the room list counts as one field per room (indexed)
     * so two editors adding different rooms never erase each other, while edits to one room merge against other
     * rooms by index. Positions and areas of {@code MapVariables} are one field each.
     * 配置树的全部可编辑键，以叶子 NBT 路径表示：房间列表按房间逐字段（按下标），使两名编辑者各自添加不同房间时互不抹除，
     * 而同一房间的修改按下标与其他房间合并。{@code MapVariables} 的每个位置与区域各占一个字段。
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
     * follows the server. Rooms merge per index over the union of room indices.
     * 把 {@code theirs}（服务端最新草稿）中编辑器负责的字段与本地用户相对 {@code base} 改过的字段合并：用户动过的字段保留用户的值，
     * 没动过的跟随服务端。房间按下标在两边下标的并集上合并。
     */
    public static NbtCompound mergeFields(NbtCompound base, NbtCompound theirs, NbtCompound mine) {
        NbtCompound merged = theirs.copy();
        for (Field field : Field.values()) {
            if (!flatEquals(variables(base), variables(mine), field.variablesKey())) {
                copyFlatKey(variables(mine), variables(merged), field.variablesKey(),
                        "MinX", "MinY", "MinZ", "MaxX", "MaxY", "MaxZ", "X", "Y", "Z", "Yaw", "Pitch");
            }
        }
        List<Room> baseRooms = rooms(base);
        List<Room> theirRooms = rooms(theirs);
        List<Room> myRooms = rooms(mine);
        int count = Math.max(Math.max(baseRooms.size(), theirRooms.size()), myRooms.size());
        List<Room> mergedRooms = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Room baseRoom = i < baseRooms.size() ? baseRooms.get(i) : null;
            Room theirRoom = i < theirRooms.size() ? theirRooms.get(i) : null;
            Room myRoom = i < myRooms.size() ? myRooms.get(i) : null;
            boolean mineChanged = !java.util.Objects.equals(myRoom, baseRoom);
            Room chosen = mineChanged ? myRoom : theirRoom;
            if (chosen != null) {
                mergedRooms.add(chosen);
            }
        }
        writeRooms(merged, mergedRooms);
        stripRetiredKeys(variables(merged));
        return merged;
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
