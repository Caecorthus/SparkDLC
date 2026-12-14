package dev.caecorthus.sparkdlc.gamemode.demolition;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightMapComponent;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightMapComponent.SpawnPoint;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.world.World;
import org.ladysnake.cca.api.v3.component.Component;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * What an administrator set up for the demolition mode on one map (CCA {@code sparkdlc:demolition_map}; a Wathe map
 * is a dimension, so a world component is per map; owner 2026-12-13: the mode's set-up is its own, apart from the
 * team fight's): the spawn points of its two teams in the order they were added (the n-th is team n's in the first
 * half; after the side switch each side keeps the place it started from, see
 * {@code DemolitionService.startNextRound}), and the team that attacks first. Saved with the world, server only,
 * never synced.
 * <p>
 * Read it through {@link #of}: before the split the mode played on the team fight's spawn points of teams 1 and 2
 * and kept its attacking team in the team fight's component, and {@code of} is where a map saved then gets that
 * set-up as its own, once ({@link TeamFightMapComponent#takeDemolitionLegacy}). From then on the two modes share
 * nothing on the map.
 * <p>
 * 管理员为某张地图设置的爆破模式数据（CCA {@code sparkdlc:demolition_map}；Wathe 的一张地图就是一个维度，因此世界组件即按地图保存；
 * 所有者 2026-12-13：本模式的设置归它自己，与团队战分开）：按添加顺序排列的两支队伍的出生点（上半场第 n 个属于第 n 队；换边之后
 * 攻守双方各自沿用开局时的位置，见 {@code DemolitionService.startNextRound}），以及先进攻的队伍。随存档保存，仅服务端，从不同步。
 * <p>
 * 请通过 {@link #of} 读取：拆分之前本模式使用团队战第 1、2 队的出生点，进攻队伍也存在团队战的组件里；当时保存的地图就是在
 * {@code of} 中把那份设置一次性变成自己的（{@link TeamFightMapComponent#takeDemolitionLegacy}）。此后两种模式在地图上不再共用任何东西。
 */
public final class DemolitionMapComponent implements Component {
    public static final ComponentKey<DemolitionMapComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("demolition_map"), DemolitionMapComponent.class);

    private static final String SPAWNS_KEY = "SpawnPoints";
    private static final String ATTACKERS_KEY = "Attackers";

    private final List<SpawnPoint> spawnPoints = new ArrayList<>();
    private int attackers;

    public DemolitionMapComponent(World world) {
    }

    /**
     * The demolition set-up of {@code world}. A map saved before the modes were split first takes over what the
     * mode had in the team fight's component, unless it has something of its own already.
     * {@code world} 的爆破模式设置。两种模式拆分之前保存的地图会先接过本模式原本放在团队战组件里的内容，除非它已经有了自己的设置。
     */
    public static DemolitionMapComponent of(World world) {
        DemolitionMapComponent map = KEY.get(world);
        TeamFightMapComponent.DemolitionLegacy legacy = TeamFightMapComponent.KEY.get(world).takeDemolitionLegacy();
        if (legacy != null && map.spawnPoints.isEmpty() && map.attackers == 0) {
            map.spawnPoints.addAll(legacy.spawnPoints().subList(0,
                    Math.min(DemolitionRules.TEAMS, legacy.spawnPoints().size())));
            map.attackers = legacy.attackers();
        }
        return map;
    }

    public List<SpawnPoint> spawnPoints() {
        return Collections.unmodifiableList(spawnPoints);
    }

    /** Adds a spawn point; returns its team number, or 0 when both teams have one. / 添加出生点；返回其队伍编号，两队都已有出生点则返回 0。 */
    public int addSpawnPoint(SpawnPoint point) {
        if (spawnPoints.size() >= DemolitionRules.TEAMS) {
            return 0;
        }
        spawnPoints.add(point);
        return spawnPoints.size();
    }

    /** Removes team {@code team}'s spawn point; the other one moves up. / 移除第 {@code team} 队的出生点；另一个出生点前移。 */
    public boolean removeSpawnPoint(int team) {
        if (team < 1 || team > spawnPoints.size()) {
            return false;
        }
        spawnPoints.remove(team - 1);
        return true;
    }

    public void clearSpawnPoints() {
        spawnPoints.clear();
    }

    /**
     * The team that attacks first in a match here; 0 when never set (the mode then takes its default).
     * 此地图一场比赛中先进攻的队伍；从未设定为 0（此时由模式取默认值）。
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
        spawnPoints.addAll(SpawnPoint.readList(tag.getList(SPAWNS_KEY, NbtElement.COMPOUND_TYPE),
                DemolitionRules.TEAMS));
        attackers = Math.max(0, tag.getInt(ATTACKERS_KEY));
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        // A map the mode was never set up on writes nothing. / 从未为本模式设置过的地图什么也不写。
        if (!spawnPoints.isEmpty()) {
            tag.put(SPAWNS_KEY, SpawnPoint.writeList(spawnPoints));
        }
        if (attackers != 0) {
            tag.putInt(ATTACKERS_KEY, attackers);
        }
    }
}
