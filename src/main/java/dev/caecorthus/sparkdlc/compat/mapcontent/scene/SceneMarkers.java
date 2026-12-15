/*
 * Behavioral port of StarRailExpress's org.agmas.noellesroles scene features,
 * licensed GPL-3.0 by their authors; original: https://github.com/catmoon-train/StarRailExpress
 */

package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

/**
 * Typed index over the imported scene markers. The marker map keys are absolute reset-area
 * positions; each value carries {@code state:{Name,Properties}} with the ORIGINAL block id
 * (the placeholders that actually stand in the world — brown carpet or structure void — are
 * never named here) and {@code originalEntity} with the historical block entity payload.
 * <p>
 * 导入场景标记的类型化索引。键是重置区绝对坐标；每个值携带 state:{Name,Properties}（原始方块 ID，
 * 世界里实际占位的棕地毯/结构空位不会出现在这里）和 originalEntity（历史方块实体载荷）。
 */
final class SceneMarkers {
    static final String SCENE_DUST = "noellesroles:scene_dust";
    static final String POISON_ZONE = "noellesroles:poison_zone";
    static final String FOG_ZONE = "noellesroles:fog_zone";
    static final String SCENE_GATE = "noellesroles:scene_gate";
    static final String WATER_VALVE = "noellesroles:water_valve";
    static final String WATER_PUMP = "noellesroles:water_pump";
    static final String COFFIN = "noellesroles:coffin";
    static final String CELLAR = "noellesroles:cellar";
    static final String HURRICANE_DEVICE = "noellesroles:hurricane_device";

    final List<BlockPos> dust = new ArrayList<>();
    final List<BlockPos> poisonZones = new ArrayList<>();
    final List<BlockPos> fogZones = new ArrayList<>();
    final List<BlockPos> gates = new ArrayList<>();
    final List<BlockPos> valves = new ArrayList<>();
    final List<BlockPos> pumps = new ArrayList<>();
    final List<BlockPos> coffins = new ArrayList<>();
    final List<BlockPos> cellars = new ArrayList<>();
    final List<HurricaneConfig> hurricanes = new ArrayList<>();

    /** Hurricane device configuration, from the historical entity payload with the original defaults. / 飓风装置配置，取自历史实体载荷，缺省按原版默认。 */
    record HurricaneConfig(BlockPos pos, int radius, double height, boolean persistent,
                           int spawnIntervalSeconds, int durationSeconds) {
        static HurricaneConfig of(BlockPos pos, NbtCompound entity) {
            int radius = entity.contains("Radius") ? MathHelper.clamp(entity.getInt("Radius"), 1, 100) : 6;
            double height = entity.contains("Height") ? MathHelper.clamp(entity.getDouble("Height"), 2.0D, 325.0D) : 8.0D;
            boolean persistent = !entity.contains("Persistent") || entity.getBoolean("Persistent");
            int interval = entity.contains("SpawnIntervalSeconds") ? entity.getInt("SpawnIntervalSeconds") : 20;
            int duration = entity.contains("DurationSeconds") ? entity.getInt("DurationSeconds") : 12;
            return new HurricaneConfig(pos, radius, height, persistent,
                    MathHelper.clamp(interval, 1, 3600), MathHelper.clamp(duration, 1, 3600));
        }
    }

    static SceneMarkers parse(Map<BlockPos, NbtCompound> markers) {
        SceneMarkers result = new SceneMarkers();
        markers.forEach((pos, entry) -> {
            String name = entry.getCompound("state").getString("Name");
            NbtCompound entity = entry.getCompound("originalEntity");
            switch (name) {
                case SCENE_DUST -> result.dust.add(pos);
                case POISON_ZONE -> result.poisonZones.add(pos);
                case FOG_ZONE -> result.fogZones.add(pos);
                case SCENE_GATE -> result.gates.add(pos);
                case WATER_VALVE -> result.valves.add(pos);
                case WATER_PUMP -> result.pumps.add(pos);
                case COFFIN -> {
                    // One coffin spans a foot and a head block; index it once, at the foot.
                    // 一口棺材占脚、头两格；只按脚端登记一次。
                    var properties = entry.getCompound("state").getCompound("Properties");
                    BlockPos foot = pos;
                    if ("head".equals(properties.getString("part"))) {
                        var facing = net.minecraft.util.math.Direction.byName(properties.getString("facing"));
                        if (facing != null && facing.getAxis().isHorizontal()) foot = pos.offset(facing.getOpposite());
                    }
                    if (!result.coffins.contains(foot)) result.coffins.add(foot);
                }
                case CELLAR -> result.cellars.add(pos);
                case HURRICANE_DEVICE -> result.hurricanes.add(HurricaneConfig.of(pos, entity));
                default -> { }
            }
        });
        return result;
    }

}
