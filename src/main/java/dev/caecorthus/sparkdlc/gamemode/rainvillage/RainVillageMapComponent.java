package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import dev.caecorthus.sparkdlc.SparkDLC;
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
import java.util.Map;
import java.util.TreeMap;

/**
 * What an administrator set up for the Rain-Prayer Village mode on one map (CCA {@code sparkdlc:rain_village_map}; a
 * Wathe map is a dimension, so a world component is per map): how many Vengeful Souls a round here has
 * ({@code /sparkdlc rainVillage souls}), and where each side appears in each of the two worlds
 * ({@code /sparkdlc rainVillage spawnPoint}). Saved with the world, server only, never synced.
 * 管理员为某张地图设置的祈雨村模式数据（CCA {@code sparkdlc:rain_village_map}；Wathe 的一张地图就是一个维度，因此世界组件即按地图
 * 保存）：此地图一局有多少名怨魂（{@code /sparkdlc rainVillage souls}），以及每个阵营在两个世界中各自出现的位置
 * （{@code /sparkdlc rainVillage spawnPoint}）。随存档保存，仅服务端，从不同步。
 */
public final class RainVillageMapComponent implements Component {
    public static final ComponentKey<RainVillageMapComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("rain_village_map"), RainVillageMapComponent.class);

    private static final String SOULS_KEY = "Souls";
    private static final String SPAWNS_KEY = "SpawnPoints";

    private int souls = RainVillageRules.AUTO_SOULS;
    // By the list's saved name; a list without a point is absent. / 以列表的存盘名为键；没有出生点的列表不存在。
    private final Map<String, List<SpawnPoint>> spawnPoints = new TreeMap<>();

    public RainVillageMapComponent(World world) {
    }

    /**
     * The configured soul count of a round here; {@link RainVillageRules#AUTO_SOULS} when never set (the mode then
     * takes its default). The round bounds it by the players ({@link RainVillageRules#soulCount}).
     * 此地图设定的一局怨魂数；从未设定时为 {@link RainVillageRules#AUTO_SOULS}（此时由模式取默认值）。对局会按玩家数对它限幅
     * （{@link RainVillageRules#soulCount}）。
     */
    public int souls() {
        return souls;
    }

    public void setSouls(int souls) {
        this.souls = Math.max(RainVillageRules.AUTO_SOULS, souls);
    }

    /**
     * Where {@code side} appears in {@code phase}, in the order they were added; empty when never set.
     * {@code side} 在 {@code phase} 中出现的位置，按添加顺序；从未设定时为空。
     */
    public List<SpawnPoint> spawnPoints(RainVillagePhase phase, RainVillageSide side) {
        return Collections.unmodifiableList(spawnPoints.getOrDefault(listName(phase, side), List.of()));
    }

    /** Adds a point; returns its number from 1, 0 when the list is full. / 添加一个点；返回从 1 起的编号，列表已满时返回 0。 */
    public int addSpawnPoint(RainVillagePhase phase, RainVillageSide side, SpawnPoint point) {
        List<SpawnPoint> points = spawnPoints.computeIfAbsent(listName(phase, side), name -> new ArrayList<>());
        if (points.size() >= RainVillageRules.MAX_SPAWN_POINTS) {
            return 0;
        }
        points.add(point);
        return points.size();
    }

    /** Removes point {@code number}; the ones after it move up. / 移除第 {@code number} 个点；其后的点依次前移。 */
    public boolean removeSpawnPoint(RainVillagePhase phase, RainVillageSide side, int number) {
        if (number < 1 || number > spawnPoints(phase, side).size()) {
            return false;
        }
        spawnPoints.get(listName(phase, side)).remove(number - 1);
        return true;
    }

    public void clearSpawnPoints(RainVillagePhase phase, RainVillageSide side) {
        spawnPoints.remove(listName(phase, side));
    }

    private static String listName(RainVillagePhase phase, RainVillageSide side) {
        return phase.id() + "." + side.id();
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        souls = Math.max(RainVillageRules.AUTO_SOULS, tag.getInt(SOULS_KEY));
        spawnPoints.clear();
        NbtCompound lists = tag.getCompound(SPAWNS_KEY);
        for (String name : lists.getKeys()) {
            spawnPoints.put(name, SpawnPoint.readList(lists.getList(name, NbtElement.COMPOUND_TYPE),
                    RainVillageRules.MAX_SPAWN_POINTS));
        }
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        // Written only once set, so a map that never used the mode saves nothing. / 仅在设定后写入，从未用过本模式的地图不写任何内容。
        if (souls != RainVillageRules.AUTO_SOULS) {
            tag.putInt(SOULS_KEY, souls);
        }
        NbtCompound lists = new NbtCompound();
        spawnPoints.forEach((name, points) -> {
            if (!points.isEmpty()) {
                lists.put(name, SpawnPoint.writeList(points));
            }
        });
        if (!lists.isEmpty()) {
            tag.put(SPAWNS_KEY, lists);
        }
    }
}
