/*
 * Behavioral port of StarRailExpress's scene climate features — the desert hotel's thirst, sand
 * storm, hurricanes, coffins and cellar hatches, the sewers' pollution, poison zones, valves,
 * fog and dust cleaning, and the rain-village/airport swim ban and starfield — licensed GPL-3.0
 * by their authors; original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC as one per-world per-round instance, driven
 * by the wiring owner with exactly the markers of the imported scene schema.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import dev.doctor4t.wathe.cca.GameWorldComponent;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * Scene climate of one live round. Constructed per world per round by the wiring owner; every
 * feature reads only the markers it owns and never touches dimensions without matching markers
 * or settings keys, so the four source maps each light up their own share and every other world
 * stays untouched:
 * <p>
 * 单局场景气候。由接线方按世界按局构建；每个功能只读取自己负责的标记与设置键，没有对应标记或键的维度完全不受影响，
 * 四张来源地图各自点亮属于自己的部分：
 * <ul>
 * <li>沙漠旅馆：THIRST 口渴条（boss 条反馈）、补水（水泵水 +10/其他饮品 +4）、风沙氛围、飓风装置、棺材木乃伊、地窖舱门；</li>
 * <li>下水道：POLLUTION 污染条、毒区中毒、雾区致盲/迷失、水阀泄漏与三轮旋转修复、CLEAN_DUST 清灰、开局 area_map；</li>
 * <li>祈雨村/空港：canSwim=false 禁泳；空港 STATION_STARFIELD 星空氛围。</li>
 * </ul>
 * Scene gates are world-editing devices rather than climate, yet they share the same sabotage
 * source, so they live in {@link SceneDevices} here: they drop shut on blackout or independent
 * scene sabotage ({@link SceneSabotage#activate}) or plain redstone, like the original.
 * 场景门属于改动世界的设备而非气候，但它与阀门共享同一破坏来源，故一并归入本包的 SceneDevices：
 * 与原版一致，停电、独立场景破坏或普通红石都会使其落下。
 */
public final class SceneClimate {
    private static final Map<ServerWorld, SceneClimate> LIVE = new ConcurrentHashMap<>();
    // Physical blocks load independently of imported scene metadata and can outlive a round.
    // 实体方块的加载与导入场景元数据无关，且可以跨局保留。
    private static final Map<ServerWorld, SceneZones> PLACED_FOG = new IdentityHashMap<>();

    private final ServerWorld world;
    private final SceneMarkers markers;
    private final SceneBars bars;
    private final SceneItems items;
    private final SceneZones zones;
    private final SceneDevices devices;
    private final SceneCoffins coffins;
    private final SceneHurricanes hurricanes;
    private final SceneCleanup cleanup;
    private final SceneAmbience ambience;

    public SceneClimate(ServerWorld world, NbtCompound settings, Map<BlockPos, NbtCompound> markers) {
        this.world = world;
        this.markers = SceneMarkers.parse(markers);
        this.bars = new SceneBars(world, settings.getString("mapStatusBar"));
        this.zones = new SceneZones(world, this.markers.poisonZones, this.markers.fogZones);
        SceneZones placed = PLACED_FOG.get(world);
        if (placed != null) {
            zones.fog.addAll(placed.fog);
        }
        this.devices = new SceneDevices(world, this.markers.gates, this.markers.valves, this.markers.cellars);
        this.coffins = new SceneCoffins(world, this.markers.coffins);
        this.hurricanes = new SceneHurricanes(world, this.markers.hurricanes);
        this.cleanup = new SceneCleanup(world, this.markers.dust, settings);
        this.ambience = new SceneAmbience(world, settings);
        // The settings object holds no positions, so the fallback vanilla map centers on the
        // centroid of the scene markers themselves — every marker sits inside the play area.
        // 设置对象不含任何坐标，因此兜底原版地图以场景标记质心为中心——所有标记都在游戏区内。
        double cx = 0;
        double cz = 0;
        if (!markers.isEmpty()) {
            for (BlockPos pos : markers.keySet()) {
                cx += pos.getX() + 0.5;
                cz += pos.getZ() + 0.5;
            }
            cx /= markers.size();
            cz /= markers.size();
        }
        this.items = new SceneItems(world, settings, cx, cz);
        this.items.setDrinkAccounting(bars.isThirst());
        SceneClimate previous = LIVE.put(world, this);
        if (previous != null && previous != this) previous.close();
    }

    /**
     * Grants the thirst restoration of one drunk bottle of water — the wired-in hook for
     * {@code noellesroles:a_bottle_of_water}, and safe to call for any bottle of water.
     * No-op on maps without a thirst bar. / 结算一瓶水的口渴恢复——noellesroles:a_bottle_of_water
     * 的接线钩子，任何水瓶皆可调用。无口渴条的地图上为空操作。
     */
    public void drink(ServerPlayerEntity player) {
        bars.drinkWater(player);
    }

    /**
     * Grants the smaller restoration of a generic drink (+4 of the original). / 结算普通饮品的小额恢复（原版 +4）。
     */
    public void drinkOther(ServerPlayerEntity player) {
        bars.drinkOther(player);
    }

    /**
     * Static hook for the wiring owner: drinks one bottle of water on the instance of the
     * player's own world, when a live round runs there. / 接线方静态钩子：在玩家所在世界的存活实例上结算一瓶水。
     */
    public static void hydrate(ServerPlayerEntity player) {
        SceneClimate climate = LIVE.get(player.getServerWorld());
        if (climate != null) climate.drink(player);
    }

    public static void loadFog(ServerWorld world, BlockPos pos) {
        SceneZones placed = PLACED_FOG.computeIfAbsent(world, key -> new SceneZones(key, List.of(), List.of()));
        placed.fog.add(pos);
        SceneClimate climate = of(world);
        if (climate != null) {
            climate.zones.fog.add(pos);
        }
    }

    public static void unloadFog(ServerWorld world, BlockPos pos) {
        SceneZones placed = PLACED_FOG.get(world);
        if (placed == null || !placed.fog.remove(pos)) {
            return;
        }
        SceneClimate climate = of(world);
        if (climate != null && !climate.markers.fogZones.contains(pos)) {
            climate.zones.fog.remove(pos);
        }
    }

    public static void forgetFog(ServerWorld world) {
        PLACED_FOG.remove(world);
    }

    /** Linked maps tick the merged set instead, so adjacent blocks share a dwell timer.
     * 联接地图由场景统一处理合并后的雾区，相邻标记共用驻留计时。 */
    public static void tickPlacedFog(ServerWorld world, Predicate<ServerPlayerEntity> playing) {
        SceneZones zones = PLACED_FOG.get(world);
        if (zones == null) {
            return;
        }
        if (GameWorldComponent.KEY.get(world).getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            zones.close();
            if (zones.empty()) {
                forgetFog(world);
            }
        } else if (!zones.empty()) {
            zones.tick(world.getPlayers(playing));
        }
    }

    /** The live climate instance of a world, or null outside a running round. / 世界的存活气候实例；不在局中为 null。 */
    public static @Nullable SceneClimate of(ServerWorld world) {
        return LIVE.get(world);
    }

    /** Test introspection: the tracked status bar value of one player, -1 without a bar. / 测试内省：玩家状态条追踪值，无状态条为 -1。 */
    public int statusValue(ServerPlayerEntity player) {
        return bars.value(player);
    }

    /** Test hook: preloads the sky drain timer so one interval closes within a few ticks. / 测试钩子：预置露天消耗计时，使一次结算在数 tick 内发生。 */
    public void preloadSkyTimer(ServerPlayerEntity player, int ticks) {
        bars.preloadSkyTimer(player, ticks);
    }

    /** Per game tick, with only this world's playing, alive, non-spectator players. / 每游戏 tick；传入仅限本世界在局存活非旁观玩家。 */
    public void tick(java.util.List<ServerPlayerEntity> players) {
        if (!players.isEmpty()) {
            bars.tick(players);
            zones.tick(players);
            coffins.tick(players);
            hurricanes.tick(players);
            ambience.tick(players);
            items.tick(players, bars);
        }
        devices.tick(players);
    }

    /**
     * Main-hand right click on a marker position, called by the wiring owner only.
     * Returns true when the interaction is fully handled. / 主手右键标记位置，仅由接线方调用；完全处理返回 true。
     */
    public boolean use(ServerPlayerEntity player, BlockPos pos) {
        if (cleanup.use(player, pos)) return true;
        return devices.use(player, pos);
    }

    /** Round-end cleanup of device state, status bars and leftover mummies. */
    public void close() {
        LIVE.remove(world, this);
        ambience.close();
        devices.close();
        zones.close();
        coffins.close();
        hurricanes.close();
        items.close();
        bars.close();
    }
}
