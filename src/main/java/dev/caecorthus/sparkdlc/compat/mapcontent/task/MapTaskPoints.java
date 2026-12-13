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
    private static String kind(BlockState state) {
        String id=Registries.BLOCK.getId(state.getBlock()).toString();
        return switch (id) {
            case "noellesroles:scene_statue" -> "pray";
            case "noellesroles:transport_point" -> state.get(dev.caecorthus.sparkdlc.compat.mapcontent.MapTransportPointBlock.END)?"transport_end":"transport_start";
            case "starrailexpress:minigame_quest_block", "starrailexpress:minigame_quest_panel" -> "minigame";
            default -> "";
        };
    }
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
        if (present.contains("pray")) result.add("pray");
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
