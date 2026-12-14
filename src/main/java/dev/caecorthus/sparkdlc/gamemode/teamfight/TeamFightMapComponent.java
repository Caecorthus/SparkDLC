package dev.caecorthus.sparkdlc.gamemode.teamfight;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.Component;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * What an administrator set up for team fight on one map (CCA {@code sparkdlc:team_fight_map}; a Wathe map is a
 * dimension, so a world component is per map): the team spawn points in the order they were added (the n-th is team
 * n's), the most teams a round here may have, and an optional centre for the closing zone. Saved with the world,
 * server only, never synced.
 * <p>
 * Until 2026-12-13 the demolition mode kept its set-up here as well: it played on the spawn points of teams 1 and 2
 * and its attacking team was this component's {@code Attackers}. Since the owner had the two modes' commands split
 * it has a component of its own ({@code gamemode.demolition.DemolitionMapComponent}). A map saved before the split
 * still owes that component what the mode had here: it is read once ({@link DemolitionLegacy}), kept across saves
 * until the demolition side takes it ({@link #takeDemolitionLegacy}), and never written in the old place again.
 * The carry-over is one way: a build from before the split that loads and saves such a world drops the mode's own
 * component and the marks written here, so going back means restoring the world as it was before the update.
 * <p>
 * 管理员为某张地图设置的团队战数据（CCA {@code sparkdlc:team_fight_map}；Wathe 的一张地图就是一个维度，因此世界组件即按地图保存）：
 * 按添加顺序排列的团队出生点（第 n 个属于第 n 队）、此地图一局最多的队伍数，以及可选的缩圈圆心。随存档保存，仅服务端，从不同步。
 * <p>
 * 2026-12-13 之前，爆破模式的设置也放在这里：它使用第 1、2 队的出生点，进攻队伍即本组件的 {@code Attackers}。所有者要求把两种模式的
 * 指令拆开之后，爆破模式有了自己的组件（{@code gamemode.demolition.DemolitionMapComponent}）。拆分之前保存的地图仍欠该组件一份
 * 爆破模式原本放在这里的设置：它只被读取一次（{@link DemolitionLegacy}），在爆破一侧取走之前跨存档保留
 * （{@link #takeDemolitionLegacy}），此后不再写回旧位置。这次接续是单向的：拆分之前的构建加载并保存这样的世界时，会丢掉爆破模式
 * 自己的组件和这里写下的标记，因此回退版本意味着把世界恢复到更新之前的样子。
 */
public final class TeamFightMapComponent implements Component {
    public static final ComponentKey<TeamFightMapComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("team_fight_map"), TeamFightMapComponent.class);

    /** The most team spawn points a map keeps. / 一张地图最多保留的团队出生点数。 */
    public static final int MAX_SPAWN_POINTS = 16;

    private static final String SPAWNS_KEY = "SpawnPoints";
    private static final String TEAMS_KEY = "Teams";
    private static final String ZONE_X_KEY = "ZoneCenterX";
    private static final String ZONE_Z_KEY = "ZoneCenterZ";
    // Written since the modes were split (2026-12-13) by a map that has the two points the demolition mode played on
    // before: two points without it are from before the split. A map with fewer points that never named an attacking
    // team saves exactly as it always did (its saved data, and the content digest a source map is compared by, do not
    // change by being loaded); one that did name a team is changed once, by the carry-over itself.
    // 自两种模式拆分（2026-12-13）起，由拥有两个出生点（拆分前爆破模式使用的那两个）的地图写入：有两个出生点却没有它的数据来自
    // 拆分之前。出生点更少、且从未指定过进攻队伍的地图存档与以往完全相同（它的存档数据以及用于比对源地图的内容摘要，不会因为
    // 被加载而改变）；指定过进攻队伍的地图只因这次接续本身改变一次。
    private static final String SPLIT_KEY = "ModesSplit";
    // The demolition set-up of a map saved before the split, while nobody has taken it yet.
    // 拆分之前保存的地图上的爆破设置，尚未被取走时保存在这里。
    private static final String DEMOLITION_LEGACY_KEY = "DemolitionLegacy";
    // Where the demolition mode's attacking team was saved before the split; read only. / 拆分之前爆破模式进攻队伍的保存位置；只读不写。
    private static final String LEGACY_ATTACKERS_KEY = "Attackers";
    // The demolition mode played on the points of teams 1 and 2. / 爆破模式使用的是第 1、2 队的出生点。
    private static final int LEGACY_DEMOLITION_POINTS = 2;

    /** One team's spawn point. / 一支队伍的出生点。 */
    public record SpawnPoint(double x, double y, double z, float yaw, float pitch) {
        /** At most {@code max} points of a saved list, in order. / 已保存列表中的至多 {@code max} 个点，保持顺序。 */
        public static List<SpawnPoint> readList(NbtList list, int max) {
            List<SpawnPoint> points = new ArrayList<>();
            for (int i = 0; i < list.size() && points.size() < max; i++) {
                NbtCompound point = list.getCompound(i);
                points.add(new SpawnPoint(point.getDouble("X"), point.getDouble("Y"), point.getDouble("Z"),
                        point.getFloat("Yaw"), point.getFloat("Pitch")));
            }
            return points;
        }

        public static NbtList writeList(List<SpawnPoint> points) {
            NbtList list = new NbtList();
            for (SpawnPoint spawn : points) {
                NbtCompound point = new NbtCompound();
                point.putDouble("X", spawn.x());
                point.putDouble("Y", spawn.y());
                point.putDouble("Z", spawn.z());
                point.putFloat("Yaw", spawn.yaw());
                point.putFloat("Pitch", spawn.pitch());
                list.add(point);
            }
            return list;
        }
    }

    /** The centre of the closing zone. / 缩圈的圆心。 */
    public record ZoneCenter(double x, double z) {
    }

    /**
     * What the demolition mode had on a map saved before the split: the spawn points of teams 1 and 2 as they were
     * then (none when the map had fewer than two, which the mode did not use), and the attacking team (0: never
     * set).
     * 拆分之前保存的地图上爆破模式的设置：当时第 1、2 队的出生点（地图不足两个出生点时为空，那时爆破模式并不使用它们），以及进攻队伍
     * （0 表示从未设定）。
     */
    public record DemolitionLegacy(List<SpawnPoint> spawnPoints, int attackers) {
        public DemolitionLegacy {
            spawnPoints = List.copyOf(spawnPoints);
        }

        private boolean isEmpty() {
            return spawnPoints.isEmpty() && attackers == 0;
        }
    }

    private final List<SpawnPoint> spawnPoints = new ArrayList<>();
    private int teams;
    private @Nullable ZoneCenter zoneCenter;
    private @Nullable DemolitionLegacy demolitionLegacy;

    public TeamFightMapComponent(World world) {
    }

    public List<SpawnPoint> spawnPoints() {
        return Collections.unmodifiableList(spawnPoints);
    }

    /** Adds a spawn point; returns its team number, or 0 when the map is full. / 添加出生点；返回其队伍编号，已满则返回 0。 */
    public int addSpawnPoint(SpawnPoint point) {
        if (spawnPoints.size() >= MAX_SPAWN_POINTS) {
            return 0;
        }
        spawnPoints.add(point);
        return spawnPoints.size();
    }

    /**
     * Removes team {@code team}'s spawn point; the later ones move up. The configured team count shrinks with the
     * list. / 移除第 {@code team} 队的出生点；其后的出生点依次前移。设定的队伍数随列表一同缩小。
     */
    public boolean removeSpawnPoint(int team) {
        if (team < 1 || team > spawnPoints.size()) {
            return false;
        }
        spawnPoints.remove(team - 1);
        teams = Math.min(teams, spawnPoints.size());
        return true;
    }

    public void clearSpawnPoints() {
        spawnPoints.clear();
        teams = 0;
    }

    /** The configured most teams of a round here; 0 when never set. / 此地图设定的一局最多队伍数；从未设定为 0。 */
    public int teams() {
        return teams;
    }

    public void setTeams(int teams) {
        this.teams = Math.max(0, teams);
    }

    public @Nullable ZoneCenter zoneCenter() {
        return zoneCenter;
    }

    public void setZoneCenter(@Nullable ZoneCenter center) {
        zoneCenter = center;
    }

    /**
     * Hands over, once, what a map saved before the split owes the demolition mode; null when there is nothing (a
     * map saved since, a new map, or already taken). Only {@code DemolitionMapComponent.of} calls this.
     * 交出（仅一次）拆分之前保存的地图欠爆破模式的设置；没有时为 null（拆分之后保存的地图、新地图，或已被取走）。只有
     * {@code DemolitionMapComponent.of} 调用它。
     */
    public @Nullable DemolitionLegacy takeDemolitionLegacy() {
        DemolitionLegacy legacy = demolitionLegacy;
        demolitionLegacy = null;
        return legacy;
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        spawnPoints.clear();
        spawnPoints.addAll(SpawnPoint.readList(tag.getList(SPAWNS_KEY, NbtElement.COMPOUND_TYPE), MAX_SPAWN_POINTS));
        teams = Math.max(0, tag.getInt(TEAMS_KEY));
        zoneCenter = tag.contains(ZONE_X_KEY, NbtElement.NUMBER_TYPE) && tag.contains(ZONE_Z_KEY, NbtElement.NUMBER_TYPE)
                ? new ZoneCenter(tag.getDouble(ZONE_X_KEY), tag.getDouble(ZONE_Z_KEY)) : null;

        DemolitionLegacy legacy = null;
        if (tag.contains(DEMOLITION_LEGACY_KEY, NbtElement.COMPOUND_TYPE)) {
            // Read before the split by an earlier start of this build and not taken yet. / 本构建此前某次启动时已从拆分前的数据中读出、尚未被取走。
            NbtCompound saved = tag.getCompound(DEMOLITION_LEGACY_KEY);
            legacy = new DemolitionLegacy(
                    SpawnPoint.readList(saved.getList(SPAWNS_KEY, NbtElement.COMPOUND_TYPE), LEGACY_DEMOLITION_POINTS),
                    Math.max(0, saved.getInt(LEGACY_ATTACKERS_KEY)));
        } else if (!tag.getBoolean(SPLIT_KEY)) {
            // Saved before the split: the demolition mode played on the points of teams 1 and 2 when the map had
            // both, and its attacking team was saved here.
            // 拆分之前保存：地图同时有第 1、2 队的出生点时爆破模式就用它们，进攻队伍也保存在这里。
            legacy = new DemolitionLegacy(spawnPoints.size() >= LEGACY_DEMOLITION_POINTS
                    ? spawnPoints.subList(0, LEGACY_DEMOLITION_POINTS) : List.of(),
                    Math.max(0, tag.getInt(LEGACY_ATTACKERS_KEY)));
        }
        demolitionLegacy = legacy == null || legacy.isEmpty() ? null : legacy;
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        tag.put(SPAWNS_KEY, SpawnPoint.writeList(spawnPoints));
        tag.putInt(TEAMS_KEY, teams);
        if (zoneCenter != null) {
            tag.putDouble(ZONE_X_KEY, zoneCenter.x());
            tag.putDouble(ZONE_Z_KEY, zoneCenter.z());
        }
        if (spawnPoints.size() >= LEGACY_DEMOLITION_POINTS) {
            tag.putBoolean(SPLIT_KEY, true);
        }
        // Not taken yet (no demolition round or command touched this map since it was loaded): kept as it was read,
        // so that later changes to the team fight's own points do not reach it.
        // 尚未被取走（地图加载后还没有爆破对局或指令碰过它）：按读出时的样子保留，此后对团队战自身出生点的修改不会影响它。
        if (demolitionLegacy != null) {
            NbtCompound saved = new NbtCompound();
            saved.put(SPAWNS_KEY, SpawnPoint.writeList(demolitionLegacy.spawnPoints()));
            saved.putInt(LEGACY_ATTACKERS_KEY, demolitionLegacy.attackers());
            tag.put(DEMOLITION_LEGACY_KEY, saved);
        }
    }
}
