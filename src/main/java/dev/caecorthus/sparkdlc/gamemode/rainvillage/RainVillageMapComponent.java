package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightMapComponent.SpawnPoint;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.Component;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * What an administrator set up for the Rain-Prayer Village mode on one map (CCA {@code sparkdlc:rain_village_map}; a
 * Wathe map is a dimension, so a world component is per map): how many Vengeful Souls a round here has
 * ({@code /sparkdlc rainVillage souls}), the places of each side ({@code /sparkdlc rainVillage spawnPoint}): where
 * the Operators begin, and the lair of the souls, and the places of the Operators' objectives
 * ({@code /sparkdlc rainVillage altar | relic}). Saved with the world, server only, never synced.
 * 管理员为某张地图设置的祈雨村模式数据（CCA {@code sparkdlc:rain_village_map}；Wathe 的一张地图就是一个维度，因此世界组件即按地图
 * 保存）：此地图一局有多少名怨魂（{@code /sparkdlc rainVillage souls}），每个阵营的位置
 * （{@code /sparkdlc rainVillage spawnPoint}）：干员的初始点与怨魂的巢穴，以及干员目标的位置
 * （{@code /sparkdlc rainVillage altar | relic}）。随存档保存，仅服务端，从不同步。
 */
public final class RainVillageMapComponent implements Component {
    public static final ComponentKey<RainVillageMapComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("rain_village_map"), RainVillageMapComponent.class);

    private static final String SOULS_KEY = "Souls";
    private static final String SPAWNS_KEY = "SpawnPoints";
    private static final String ALTAR_KEY = "Altar";
    private static final String RELICS_KEY = "Relics";

    private int souls = RainVillageRules.AUTO_SOULS;
    // Saved under the side's id; a side without a point may be absent. / 以阵营 id 为名存盘；没有出生点的阵营可以不存在。
    private final Map<RainVillageSide, List<SpawnPoint>> spawnPoints = new EnumMap<>(RainVillageSide.class);

    private @Nullable Vec3d altar;
    // Saved under the keepsake's id. / 以信物 id 为名存盘。
    private final Map<RainVillageRelic, Vec3d> relicPlaces = new EnumMap<>(RainVillageRelic.class);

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
     * The places of {@code side}, in the order they were added; empty when never set.
     * {@code side} 的位置，按添加顺序；从未设定时为空。
     */
    public List<SpawnPoint> spawnPoints(RainVillageSide side) {
        return Collections.unmodifiableList(spawnPoints.getOrDefault(side, List.of()));
    }

    /** Adds a point; returns its number from 1, 0 when the list is full. / 添加一个点；返回从 1 起的编号，列表已满时返回 0。 */
    public int addSpawnPoint(RainVillageSide side, SpawnPoint point) {
        List<SpawnPoint> points = spawnPoints.computeIfAbsent(side, key -> new ArrayList<>());
        if (points.size() >= RainVillageRules.MAX_SPAWN_POINTS) {
            return 0;
        }
        points.add(point);
        return points.size();
    }

    /** Removes point {@code number}; the ones after it move up. / 移除第 {@code number} 个点；其后的点依次前移。 */
    public boolean removeSpawnPoint(RainVillageSide side, int number) {
        if (number < 1 || number > spawnPoints(side).size()) {
            return false;
        }
        spawnPoints.get(side).remove(number - 1);
        return true;
    }

    public void clearSpawnPoints(RainVillageSide side) {
        spawnPoints.remove(side);
    }

    /** Where the keepsakes are offered; null when never set. / 供奉信物的地方；从未设定时为 null。 */
    public @Nullable Vec3d altar() {
        return altar;
    }

    /** Null takes the altar away. / 传入 null 即移除祭坛。 */
    public void setAltar(@Nullable Vec3d altar) {
        this.altar = altar;
    }

    /** Where {@code relic} is bound; null when never set. / {@code relic} 的所在地；从未设定时为 null。 */
    public @Nullable Vec3d relicPlace(RainVillageRelic relic) {
        return relicPlaces.get(relic);
    }

    /** Null takes the place away. / 传入 null 即移除该位置。 */
    public void setRelicPlace(RainVillageRelic relic, @Nullable Vec3d place) {
        if (place == null) {
            relicPlaces.remove(relic);
        } else {
            relicPlaces.put(relic, place);
        }
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        souls = Math.max(RainVillageRules.AUTO_SOULS, tag.getInt(SOULS_KEY));
        spawnPoints.clear();
        NbtCompound lists = tag.getCompound(SPAWNS_KEY);
        // Until 2026-12-15 a side had one list for each of the two worlds. An old map keeps the one that means the same
        // now: where the Operators began, and where the souls appeared in the hunt.
        // 2026-12-15 之前，每个阵营在两个世界中各有一份列表。旧地图保留如今含义相同的那一份：干员的开局位置，以及怨魂在猎杀中
        // 出现的位置。
        readSpawnPoints(lists, RainVillageSide.OPERATORS, "operators", "surface.operators", "underworld.operators");
        readSpawnPoints(lists, RainVillageSide.VENGEFUL_SOULS,
                "vengeful_souls", "underworld.vengeful_souls", "surface.vengeful_souls");
        altar = tag.contains(ALTAR_KEY) ? readPosition(tag.getCompound(ALTAR_KEY)) : null;
        relicPlaces.clear();
        NbtCompound relics = tag.getCompound(RELICS_KEY);
        for (RainVillageRelic relic : RainVillageRelic.values()) {
            if (relics.contains(relic.id())) {
                relicPlaces.put(relic, readPosition(relics.getCompound(relic.id())));
            }
        }
    }

    static Vec3d readPosition(NbtCompound tag) {
        return new Vec3d(tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z"));
    }

    static NbtCompound writePosition(Vec3d position) {
        NbtCompound tag = new NbtCompound();
        tag.putDouble("X", position.x);
        tag.putDouble("Y", position.y);
        tag.putDouble("Z", position.z);
        return tag;
    }

    /** The first of {@code names} that holds a point is the side's list. / {@code names} 中第一个含有出生点的即为该阵营的列表。 */
    private void readSpawnPoints(NbtCompound lists, RainVillageSide side, String... names) {
        for (String name : names) {
            List<SpawnPoint> points = SpawnPoint.readList(lists.getList(name, NbtElement.COMPOUND_TYPE),
                    RainVillageRules.MAX_SPAWN_POINTS);
            if (!points.isEmpty()) {
                spawnPoints.put(side, points);
                return;
            }
        }
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        // Written only once set, so a map that never used the mode saves nothing. / 仅在设定后写入，从未用过本模式的地图不写任何内容。
        if (souls != RainVillageRules.AUTO_SOULS) {
            tag.putInt(SOULS_KEY, souls);
        }
        NbtCompound lists = new NbtCompound();
        spawnPoints.forEach((side, points) -> {
            if (!points.isEmpty()) {
                lists.put(side.id(), SpawnPoint.writeList(points));
            }
        });
        if (!lists.isEmpty()) {
            tag.put(SPAWNS_KEY, lists);
        }
        if (altar != null) {
            tag.put(ALTAR_KEY, writePosition(altar));
        }
        if (!relicPlaces.isEmpty()) {
            NbtCompound relics = new NbtCompound();
            relicPlaces.forEach((relic, place) -> relics.put(relic.id(), writePosition(place)));
            tag.put(RELICS_KEY, relics);
        }
    }
}
