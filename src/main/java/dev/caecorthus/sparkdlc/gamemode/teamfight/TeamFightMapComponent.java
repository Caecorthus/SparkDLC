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
 * n's), the most teams a round here may have, an optional centre for the closing zone, and the team that attacks in
 * a demolition round here. Saved with the world, server only, never synced.
 * 管理员为某张地图设置的团队战数据（CCA {@code sparkdlc:team_fight_map}；Wathe 的一张地图就是一个维度，因此世界组件即按地图保存）：
 * 按添加顺序排列的团队出生点（第 n 个属于第 n 队）、此地图一局最多的队伍数、可选的缩圈圆心，以及此地图爆破对局中进攻的队伍。
 * 随存档保存，仅服务端，从不同步。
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
    private static final String ATTACKERS_KEY = "Attackers";

    /** One team's spawn point. / 一支队伍的出生点。 */
    public record SpawnPoint(double x, double y, double z, float yaw, float pitch) {
    }

    /** The centre of the closing zone. / 缩圈的圆心。 */
    public record ZoneCenter(double x, double z) {
    }

    private final List<SpawnPoint> spawnPoints = new ArrayList<>();
    private int teams;
    private @Nullable ZoneCenter zoneCenter;
    private int attackers;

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
     * The team that attacks in a demolition round here; 0 when never set (the mode then takes its default).
     * 此地图爆破对局中进攻的队伍；从未设定为 0（此时由模式取默认值）。
     */
    public int attackers() {
        return attackers;
    }

    public void setAttackers(int team) {
        attackers = Math.max(0, team);
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        spawnPoints.clear();
        NbtList list = tag.getList(SPAWNS_KEY, NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size() && spawnPoints.size() < MAX_SPAWN_POINTS; i++) {
            NbtCompound point = list.getCompound(i);
            spawnPoints.add(new SpawnPoint(point.getDouble("X"), point.getDouble("Y"), point.getDouble("Z"),
                    point.getFloat("Yaw"), point.getFloat("Pitch")));
        }
        teams = Math.max(0, tag.getInt(TEAMS_KEY));
        zoneCenter = tag.contains(ZONE_X_KEY, NbtElement.NUMBER_TYPE) && tag.contains(ZONE_Z_KEY, NbtElement.NUMBER_TYPE)
                ? new ZoneCenter(tag.getDouble(ZONE_X_KEY), tag.getDouble(ZONE_Z_KEY)) : null;
        attackers = Math.max(0, tag.getInt(ATTACKERS_KEY));
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        NbtList list = new NbtList();
        for (SpawnPoint spawn : spawnPoints) {
            NbtCompound point = new NbtCompound();
            point.putDouble("X", spawn.x());
            point.putDouble("Y", spawn.y());
            point.putDouble("Z", spawn.z());
            point.putFloat("Yaw", spawn.yaw());
            point.putFloat("Pitch", spawn.pitch());
            list.add(point);
        }
        tag.put(SPAWNS_KEY, list);
        tag.putInt(TEAMS_KEY, teams);
        if (zoneCenter != null) {
            tag.putDouble(ZONE_X_KEY, zoneCenter.x());
            tag.putDouble(ZONE_Z_KEY, zoneCenter.z());
        }
        // Written only once set, so a map that never used it saves as before. / 仅在设定后写入，从未用过它的地图存档与以往相同。
        if (attackers != 0) {
            tag.putInt(ATTACKERS_KEY, attackers);
        }
    }
}
