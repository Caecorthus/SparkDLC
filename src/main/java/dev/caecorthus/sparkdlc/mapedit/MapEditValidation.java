package dev.caecorthus.sparkdlc.mapedit;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.Box;
import org.jetbrains.annotations.Nullable;

/**
 * Validation of one map-edit configuration tree, shared by the editor screen (which shows every problem next to
 * its row) and the server (which refuses to publish while any problem stands). The rules are the redesign's:
 * <ul>
 * <li>the play area is mandatory and must have real volume on every axis — the round kills players below its floor
 * and sweeps spectators outside it, so a degenerate box is never deliberate;</li>
 * <li>every match spawn must be finite in coordinates and orientation and, when a play area exists, inside it —
 * workshop positions are translated into the arena before boarding. A NaN yaw or pitch
 * corrupts the rotation packet of the teleport;</li>
 * <li>a map with rooms validates every room: at least one spawn point, a positive capacity, every spawn point
 * finite and inside the play area or its source template, with a landing for every active variant;</li>
 * <li>a map without rooms needs an explicit spawn position — there is no room spawn to fall back to;</li>
 * <li>the spectator spawn is mandatory, since a round always produces spectators.</li>
 * </ul>
 * Positions exactly at the world origin count as unconfigured: the pre-populated zero default object
 * must not pass as configuration.
 * 对一份地图编辑配置树的校验，编辑界面（把每个问题显示在对应行旁）与服务端（存在任何问题时拒绝发布）共用。规则即重设计的约定：
 * <ul>
 * <li>游玩区必须有且在每条轴上有真实体积——对局会处死低于其底面的玩家、清扫其外的旁观者，退化盒绝不可能是刻意配置；</li>
 * <li>每个实际出生点的坐标与朝向必须有限，且在游玩区存在时位于其中。模板坐标在登车前平移到赛场。
 * NaN 朝向会破坏传送包的旋转数据；</li>
 * <li>有房间的地图逐间校验：容量为正，落点有限，在游玩区或对应模板内，每个可抽取的版本都要有落点；</li>
 * <li>没有房间的地图要求显式比赛出生点——没有房间落点可以回退；</li>
 * <li>旁观出生点必须配置，因为对局总会产生旁观者。</li>
 * </ul>
 * 恰好位于世界原点的位置视为未配置：预填的零值默认对象绝不能当作配置通过。
 */
public final class MapEditValidation {

    /** One problem, identified by a translation key suffix and the rows it belongs to. / 一个问题，以翻译键后缀和它所属的行标识。 */
    public record Problem(String key, @Nullable String field, int roomIndex, int spawnIndex) {
        public static Problem of(String key) {
            return new Problem(key, null, -1, -1);
        }

        public static Problem field(String key, String field) {
            return new Problem(key, field, -1, -1);
        }

        public static Problem room(String key, int roomIndex) {
            return new Problem(key, null, roomIndex, -1);
        }

        public static Problem spawn(String key, int roomIndex, int spawnIndex) {
            return new Problem(key, null, roomIndex, spawnIndex);
        }
    }

    private MapEditValidation() {
    }

    public static List<Problem> validate(NbtCompound config) {
        List<Problem> problems = new ArrayList<>();
        Box playArea = MapEditConfig.playArea(config);
        if (!hasVolume(playArea)) {
            problems.add(Problem.field("missing_play_area", "playArea"));
            playArea = null;
        }
        List<MapStructures.Slot> slots = MapStructures.slots(config);
        if (MapStructures.configured(config) && (playArea == null || !MapStructures.validLayout(slots, playArea))) {
            problems.add(Problem.of("invalid_structures"));
        }
        List<MapEditConfig.Room> rooms = MapEditConfig.rooms(config);
        if (rooms.isEmpty()) {
            MapEditConfig.OrientedPos spawn = MapEditConfig.spawnPos(config);
            if (!isConfigured(spawn)) {
                problems.add(Problem.field("missing_spawn", "spawnPos"));
            } else {
                checkPoint(problems, "spawnPos", -1, -1, spawn.x(), spawn.y(), spawn.z(),
                        spawn.yaw(), spawn.pitch(), playArea);
            }
        }
        MapEditConfig.OrientedPos spectator = MapEditConfig.spectatorSpawnPos(config);
        if (!isConfigured(spectator)) {
            problems.add(Problem.field("missing_spectator_spawn", "spectatorSpawnPos"));
        } else {
            checkPoint(problems, "spectatorSpawnPos", -1, -1, spectator.x(), spectator.y(), spectator.z(),
                    spectator.yaw(), spectator.pitch(), playArea);
        }
        for (int index = 0; index < rooms.size(); index++) {
            MapEditConfig.Room room = rooms.get(index);
            if (room.spawnPoints().isEmpty()) {
                problems.add(Problem.room("room_no_spawns", index));
            }
            if (room.maxPlayers() <= 0) {
                problems.add(Problem.room("room_no_capacity", index));
            }
            if (!slots.isEmpty() && !MapStructures.coversRoom(slots, room)) {
                problems.add(Problem.room("invalid_structures", index));
            }
            for (int spawnIndex = 0; spawnIndex < room.spawnPoints().size(); spawnIndex++) {
                MapEditSpawnPoint point = room.spawnPoints().get(spawnIndex);
                checkPoint(problems, null, index, spawnIndex, point.x(), point.y(), point.z(),
                        point.yaw(), point.pitch(), MapStructures.inWorkshop(slots, point) ? null : playArea);
            }
        }
        // Environment problems join the same list as field problems: the leaf path carries the row,
        // the rule carries the translation key, so the screen can point at the exact input.
        // 环境问题以字段问题身份并入同一列表：叶子路径携带所属行，规则携带翻译键，界面因此能指向确切输入。
        for (String environment : MapEditEnvironment.validate(config)) {
            problems.add(Problem.field("env_" + MapEditEnvironment.problemRule(environment),
                    MapEditEnvironment.problemField(environment)));
        }
        if (!MapTaskConfiguration.validate(config).isEmpty()) problems.add(Problem.of("invalid_tasks"));
        if (!MapPlayerSettings.validate(config).isEmpty()) problems.add(Problem.of("invalid_player_settings"));
        if (!MapRules.validate(config).isEmpty()) problems.add(Problem.of("invalid_rules"));
        return problems;
    }

    private static void checkPoint(List<Problem> problems, @Nullable String field, int roomIndex, int spawnIndex,
                                   double x, double y, double z, float yaw, float pitch, @Nullable Box playArea) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || !Float.isFinite(yaw) || !Float.isFinite(pitch)) {
            addPointProblem(problems, "non_finite", field, roomIndex, spawnIndex);
            return;
        }
        if (playArea != null && !playArea.contains(x, y, z)) {
            addPointProblem(problems, "outside_play_area", field, roomIndex, spawnIndex);
        }
    }

    private static void addPointProblem(List<Problem> problems, String key, @Nullable String field,
                                        int roomIndex, int spawnIndex) {
        if (field != null) {
            problems.add(Problem.field(key, field));
        } else {
            problems.add(Problem.spawn(key, roomIndex, spawnIndex));
        }
    }

    /** A box counts as configured when it has real volume on every axis. / 盒子在每条轴上有真实体积才算已配置。 */
    public static boolean hasVolume(@Nullable Box box) {
        return box != null
                && box.maxX - box.minX > 0.0 && box.maxY - box.minY > 0.0 && box.maxZ - box.minZ > 0.0
                && Double.isFinite(box.minX) && Double.isFinite(box.minY) && Double.isFinite(box.minZ)
                && Double.isFinite(box.maxX) && Double.isFinite(box.maxY) && Double.isFinite(box.maxZ);
    }

    /** The largest edge the public ready area may have: a sanity bound against corrupted packets, generous enough for any real lobby. / 公共准备区允许的最大边长：针对损坏数据包的合理性上限，对任何真实大厅都足够宽松。 */
    public static final double MAX_LOBBY_AREA_AXIS = 512.0;

    /**
     * The public ready area of the shared lobby: real volume, finite and bounded coordinates. Validated on the
     * server before the overworld component changes, and shown on the lobby row of the editor.
     * 共享大厅的公共准备区：真实体积、有限且有界的坐标。服务端在改动主世界组件前校验，并显示在编辑器的大厅行上。
     */
    public static boolean isValidLobbyReadyArea(@Nullable Box box) {
        return hasVolume(box)
                && box.maxX - box.minX <= MAX_LOBBY_AREA_AXIS
                && box.maxY - box.minY <= MAX_LOBBY_AREA_AXIS
                && box.maxZ - box.minZ <= MAX_LOBBY_AREA_AXIS
                && Math.abs(box.minX) <= 30_000_000.0 && Math.abs(box.maxX) <= 30_000_000.0
                && Math.abs(box.minZ) <= 30_000_000.0 && Math.abs(box.maxZ) <= 30_000_000.0
                && box.minY >= -2048.0 && box.maxY <= 4096.0;
    }

    /** A position counts as configured when it is finite and not the all-zero default object. / 位置坐标有限且不是全零默认对象才算已配置。 */
    public static boolean isConfigured(@Nullable MapEditConfig.OrientedPos pos) {
        return pos != null && Double.isFinite(pos.x()) && Double.isFinite(pos.y()) && Double.isFinite(pos.z())
                && (pos.x() != 0.0 || pos.y() != 0.0 || pos.z() != 0.0);
    }

    /** True while any problem stands; publishing requires this to be false. / 存在任何问题时为真；发布要求它为假。 */
    public static boolean hasProblems(NbtCompound config) {
        return !validate(config).isEmpty();
    }
}
