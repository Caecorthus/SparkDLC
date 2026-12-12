package dev.caecorthus.sparkdlc.compat.mapcontent.task;

import java.util.*;
import net.minecraft.block.BlockState;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.state.property.Properties;

/** Loaded-terrain discovery, one matching section per call; never requests a new chunk or ticket. */
public final class MapTaskPoints {
    private static final Map<ServerWorld, Index> INDEX = new IdentityHashMap<>();
    private static final class Index {
        final Map<Long,Integer> cursors=new LinkedHashMap<>();
        final Map<BlockPos,String> points = new LinkedHashMap<>();
    }
    private MapTaskPoints() { }
    private static String kind(BlockState state) {
        String id=Registries.BLOCK.getId(state.getBlock()).toString();
        return switch (id) {
            case "noellesroles:scene_statue" -> "pray";
            case "noellesroles:transport_point" -> state.get(dev.caecorthus.sparkdlc.compat.mapcontent.MapTransportPointBlock.END)?"transport_end":"transport_start";
            case "starrailexpress:minigame_quest_block" -> "minigame";
            default -> "";
        };
    }
    public record Point(String kind, BlockPos pos) {
        public Point { pos = pos.toImmutable(); }
    }
    public static int scanLoaded(ServerWorld world, BlockPos center, int budget) {
        Index index=INDEX.computeIfAbsent(world,ignored->new Index());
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
                if(!type.isEmpty() && index.points.size()<512)index.points.put(new BlockPos(cx*16+x,world.sectionIndexToCoord(section)*16+y,cz*16+z),type);
            }
        }
        index.cursors.put(centerKey,Math.floorMod(cursor,25*sections));
        index.points.entrySet().removeIf(entry->!world.isChunkLoaded(entry.getKey()) || !kind(world.getBlockState(entry.getKey())).equals(entry.getValue()));
        return advanced;
    }
    public static List<Point> snapshot(ServerWorld world) {
        Index index=INDEX.get(world); if(index==null)return List.of();
        var result=new ArrayList<Point>();
        for(var entry:index.points.entrySet()) {
            if(!world.isChunkLoaded(entry.getKey()) || !kind(world.getBlockState(entry.getKey())).equals(entry.getValue()))continue;
            String type=entry.getValue();
            if(type.equals("minigame")) {
                if(!(world.getBlockEntity(entry.getKey()) instanceof MapQuestBlock.QuestEntity quest) || quest.sabotage())continue;
                type="minigame:"+quest.minigame();
                if(type.length()>64)type="minigame:unsupported";
            }
            result.add(new Point(type,entry.getKey()));
        }
        result.sort(Comparator.comparingLong(point->point.pos().asLong()));
        return List.copyOf(result);
    }
    public static List<String> available(ServerPlayerEntity player) {
        ServerWorld world=player.getServerWorld();
        scanLoaded(world,player.getBlockPos(),1);
        Index index=INDEX.get(world);
        var present=new LinkedHashSet<String>();
        for (var entry:index.points.entrySet()) {
            if (player.squaredDistanceTo(entry.getKey().toCenterPos())>128*128) continue;
            if (entry.getValue().equals("minigame")) {
                if (world.getBlockEntity(entry.getKey()) instanceof MapQuestBlock.QuestEntity quest && !quest.sabotage()
                        && dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration.MINIGAMES.contains(quest.minigame())) present.add("minigame:"+quest.minigame());
            } else present.add(entry.getValue());
        }
        var result=new ArrayList<String>();
        if (present.contains("pray")) result.add("pray");
        if (present.contains("transport_start") && present.contains("transport_end")) result.add("transport");
        present.stream().filter(type->type.startsWith("minigame:")).forEach(result::add);
        return result;
    }
    public static void forget(ServerWorld world) { INDEX.remove(world); }
}
