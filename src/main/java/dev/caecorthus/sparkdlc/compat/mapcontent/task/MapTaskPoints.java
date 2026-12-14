package dev.caecorthus.sparkdlc.compat.mapcontent.task;

import java.util.*;
import dev.caecorthus.sparkdlc.mapedit.MapEditConfig;
import dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import net.minecraft.block.BlockState;
import net.minecraft.nbt.NbtElement;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

/** Loaded-terrain discovery, one matching section per call; never requests a new chunk or ticket. */
public final class MapTaskPoints {
    private static final Map<ServerWorld, Index> INDEX = new IdentityHashMap<>();
    private static final int MAX_POINTS = 512;
    private static final class Index {
        final Map<Long,Integer> cursors=new LinkedHashMap<>();
        final Map<BlockPos,String> points = new LinkedHashMap<>();
        final Set<BlockPos> imported = new LinkedHashSet<>();

        Index(ServerWorld world) {
            var runtime = NativeSlimeWorld.find(world);
            if (runtime == null) return;
            var metadata = runtime.metadata();
            var area = MapEditConfig.playArea(metadata);
            if (area == null) return;
            var config = metadata.getCompound("MapConfiguration");
            var entries = config.getList("sparkdlc_task_points", NbtElement.COMPOUND_TYPE);
            if (!config.contains("sparkdlc_task_points", NbtElement.LIST_TYPE)) {
                entries = metadata.getCompound("SparkDLCImport").getCompound("sourceData")
                        .getList("taskPoints", NbtElement.COMPOUND_TYPE);
            }
            for (int i = 0; i < entries.size() && imported.size() < MAX_POINTS; i++) {
                var point = entries.getCompound(i);
                if (!MapTaskConfiguration.MINIGAMES.contains(point.getString("minigameId"))
                        || !point.contains("x", NbtElement.INT_TYPE) || !point.contains("y", NbtElement.INT_TYPE)
                        || !point.contains("z", NbtElement.INT_TYPE)) continue;
                var pos = new BlockPos(point.getInt("x"), point.getInt("y"), point.getInt("z"));
                if (world.isInBuildLimit(pos) && area.contains(pos.toCenterPos())) imported.add(pos);
            }
        }

        Set<BlockPos> positions() {
            if (imported.isEmpty()) return points.keySet();
            var combined = new LinkedHashSet<>(imported);
            combined.addAll(points.keySet());
            return combined;
        }
    }
    private MapTaskPoints() { }
    /**
     * The scene tasks one point serves on its own, each with the block id of that point; the point kind is the
     * scene id itself. / 单个点位即可承担的场景任务及其点位方块 id；点位类型即场景 id 本身。
     */
    public static final Map<String,String> SINGLE_POINT_SCENES;
    private static final Map<String,String> SCENE_OF_BLOCK = new HashMap<>();
    static {
        var scenes = new LinkedHashMap<String,String>();
        scenes.put("pray", "noellesroles:scene_statue");
        scenes.put("light_stove", "noellesroles:scene_stove");
        scenes.put("prune_bush", "noellesroles:scene_bush");
        scenes.put("harvest_crop", "noellesroles:scene_crop");
        scenes.put("brew_tea", "starrailexpress:jiangnan_tea_stove");
        scenes.put("dye_cloth", "starrailexpress:jiangnan_dye_rack");
        scenes.put("write_scroll", "starrailexpress:jiangnan_calligraphy_desk");
        scenes.put("draw_well_water", "starrailexpress:jiangnan_well_winch");
        scenes.put("strike_gong", "starrailexpress:jiangnan_opera_gong");
        SINGLE_POINT_SCENES = Collections.unmodifiableMap(scenes);
        scenes.forEach((scene, block) -> SCENE_OF_BLOCK.put(block, scene));
    }
    private static String kind(BlockState state) {
        String id=Registries.BLOCK.getId(state.getBlock()).toString();
        String scene = SCENE_OF_BLOCK.get(id);
        if (scene != null) return servesHere(scene, state) ? scene : "";
        return switch (id) {
            case "noellesroles:transport_point" -> state.get(dev.caecorthus.sparkdlc.compat.mapcontent.MapTransportPointBlock.END)?"transport_end":"transport_start";
            case "starrailexpress:minigame_quest_block", "starrailexpress:minigame_quest_panel" -> "minigame";
            default -> "";
        };
    }
    /**
     * Whether this block can serve its scene task here: the statue and the hay mat need no handler of their own, but
     * a stove, bush or folk fixture reports its use only when this module owns the block — a same-id block of the
     * original mod reports to the original's task system instead, so its task could never finish here. / 该方块能否
     * 在此承担其场景任务：雕像与草垫无需自身处理器，而炉灶、灌木与民俗任务台只有在本模块拥有该方块时才上报使用——
     * 原模组的同 id 方块会上报给原作的任务系统，任务在此永远无法完成。
     */
    private static boolean servesHere(String scene, BlockState state) {
        return scene.equals("pray") || scene.equals("harvest_crop")
                || dev.caecorthus.sparkdlc.compat.mapcontent.SceneTaskBlocks.owns(state.getBlock());
    }
    /**
     * Whether the map's own rules let players do what the scene task asks: the hay mat needs jumping, and a
     * right-click fixture must not be on the map's interaction blacklist, which rejects the click before the block
     * sees it. / 地图自身规则是否允许玩家完成该场景任务：草垫需要能跳，右键类任务点不能在地图交互黑名单上——黑名单会在
     * 方块收到点击前将其拒绝。
     */
    private static boolean allowedByMap(ServerWorld world, String scene) {
        var rules = dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent.KEY.get(world);
        if (scene.equals("pray")) return true;
        if (scene.equals("harvest_crop")) return rules.getJumpConfig().allowed();
        var block = Registries.BLOCK.getOrEmpty(net.minecraft.util.Identifier.of(SINGLE_POINT_SCENES.get(scene))).orElse(null);
        return block != null && !rules.getInteractionBlacklistConfig().isBlacklisted(block);
    }
    /** The point kind a block state stands for, or an empty string. / 方块状态所代表的点位类型，否则为空字符串。 */
    static String pointKind(BlockState state) { return kind(state); }
    public record Point(String kind, BlockPos pos) {
        public Point { pos = pos.toImmutable(); }
    }
    public static int scanLoaded(ServerWorld world, BlockPos center, int budget) {
        Index index=INDEX.computeIfAbsent(world, Index::new);
        int sections=world.countVerticalSections(), advanced=0;
        long centerKey=net.minecraft.util.math.ChunkPos.toLong(center.getX()>>4,center.getZ()>>4);
        if(!index.cursors.containsKey(centerKey) && index.cursors.size()>=64)index.cursors.remove(index.cursors.keySet().iterator().next());
        int cursor=index.cursors.getOrDefault(centerKey,0);
        long deadline=System.nanoTime()+1_500_000L;
        for(int scan=0;scan<Math.max(1,Math.min(8,budget));scan++) {
            if(scan>0 && System.nanoTime()>=deadline)break;
            int cell=Math.floorMod(cursor++,25*sections), section=cell%sections, chunk=cell/sections;advanced++;
            int cx=(center.getX()>>4)+chunk%5-2, cz=(center.getZ()>>4)+chunk/5-2;
            var loaded=world.getChunkManager().getWorldChunk(cx,cz);
            if(loaded==null)continue;
            var part=loaded.getSection(section);
            if(part==null || !part.hasAny(state->!kind(state).isEmpty()))continue;
            for(int y=0;y<16;y++)for(int z=0;z<16;z++)for(int x=0;x<16;x++) {
                String type=kind(part.getBlockState(x,y,z));
                if(!type.isEmpty() && index.points.size()<MAX_POINTS)index.points.put(new BlockPos(cx*16+x,world.sectionIndexToCoord(section)*16+y,cz*16+z),type);
            }
        }
        index.cursors.put(centerKey,Math.floorMod(cursor,25*sections));
        index.points.entrySet().removeIf(entry->!world.isChunkLoaded(entry.getKey()) || !kind(world.getBlockState(entry.getKey())).equals(entry.getValue()));
        return advanced;
    }
    public static List<Point> snapshot(ServerWorld world) {
        Index index=INDEX.computeIfAbsent(world, Index::new);
        var result=new ArrayList<Point>();
        for (BlockPos pos : index.positions()) {
            String type = currentKind(world, pos);
            if (!type.isEmpty()) result.add(new Point(type, pos));
        }
        result.sort(Comparator.comparingLong(point->point.pos().asLong()));
        return List.copyOf(result);
    }
    public static List<String> available(ServerPlayerEntity player) {
        ServerWorld world=player.getServerWorld();
        scanLoaded(world,player.getBlockPos(),1);
        Index index=INDEX.get(world);
        var present=new LinkedHashSet<String>();
        for (BlockPos pos : index.positions()) {
            if (player.squaredDistanceTo(pos.toCenterPos()) > 128*128) continue;
            String type = currentKind(world, pos);
            if (!type.isEmpty() && !type.equals("minigame:unsupported")) present.add(type);
        }
        var result=new ArrayList<String>();
        for (String scene : SINGLE_POINT_SCENES.keySet()) if (present.contains(scene) && allowedByMap(world, scene)) result.add(scene);
        if (present.contains("transport_start") && present.contains("transport_end")) result.add("transport");
        present.stream().filter(type->type.startsWith("minigame:")).forEach(result::add);
        return result;
    }

    private static String currentKind(ServerWorld world, BlockPos pos) {
        var chunk = world.getChunkManager().getWorldChunk(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return "";
        String type = kind(chunk.getBlockState(pos));
        if (!type.equals("minigame")) return type;
        if (!(chunk.getBlockEntity(pos) instanceof MapQuestBlock.QuestEntity quest) || quest.sabotage()) return "";
        return MapTaskConfiguration.MINIGAMES.contains(quest.minigame()) ? "minigame:"+quest.minigame() : "minigame:unsupported";
    }
    public static void forget(ServerWorld world) { INDEX.remove(world); }
}
