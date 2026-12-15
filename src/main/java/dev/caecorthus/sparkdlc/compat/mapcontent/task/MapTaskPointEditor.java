package dev.caecorthus.sparkdlc.compat.mapcontent.task;

import dev.caecorthus.sparkdlc.command.SparkDlcPermissions;
import dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration;
import dev.caecorthus.sparkdlc.mapedit.net.MapTaskPointPackets;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

/** Bounded loaded-terrain editing; only an administrator standing in the real creative copy may act. */
public final class MapTaskPointEditor {
    private static final Map<UUID,Job> JOBS=new HashMap<>();
    private static final Map<UUID,Long> LAST=new HashMap<>();
    private static final Map<UUID,List<MapTaskPointPackets.Point>> ISSUED=new HashMap<>();
    private static final class Job {
        final ServerPlayerEntity player; final SlimeMapEdits.Session session; final MapTaskPointPackets.Action request; final BlockPos center;
        int steps;
        Job(ServerPlayerEntity p,SlimeMapEdits.Session s,MapTaskPointPackets.Action r){player=p;session=s;request=r;center=p.getBlockPos();}
    }
    private MapTaskPointEditor() { }
    public static void register() {
        PayloadTypeRegistry.playC2S().register(MapTaskPointPackets.Action.ID,MapTaskPointPackets.Action.CODEC);
        PayloadTypeRegistry.playS2C().register(MapTaskPointPackets.State.ID,MapTaskPointPackets.State.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(MapTaskPointPackets.Action.ID,(r,c)->c.server().execute(()->handle(c.player(),r)));
        ServerTickEvents.END_SERVER_TICK.register(server->{
            for(var entry:new ArrayList<>(JOBS.entrySet())) {
                var job=entry.getValue();var p=job.player;
                if(server.getPlayerManager().getPlayer(p.getUuid())!=p || !authorized(p) || SlimeMapEdits.current(p)!=job.session) {JOBS.remove(entry.getKey());ISSUED.remove(entry.getKey());continue;}
                job.steps+=MapTaskPoints.scanLoaded(p.getServerWorld(),job.center,8);
                int total=25*p.getServerWorld().countVerticalSections();
                if(server.getTicks()%4==0 || job.steps>=total)send(p,job.request,job.steps>=total,Math.min(job.steps,total),total,"");
                if(job.steps>=total)JOBS.remove(entry.getKey());
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->{var id=handler.player.getUuid();JOBS.remove(id);LAST.remove(id);ISSUED.remove(id);});
        ServerLifecycleEvents.SERVER_STOPPED.register(server->{JOBS.clear();LAST.clear();ISSUED.clear();});
    }
    public static boolean authorized(ServerPlayerEntity player) {
        var session=SlimeMapEdits.current(player);
        return session!=null && session.ready() && !session.closed() && session.world()==player.getServerWorld()
                && player.isCreative() && SparkDlcPermissions.admin().test(player.getCommandSource());
    }
    public static void handle(ServerPlayerEntity player,MapTaskPointPackets.Action request) {
        if(!authorized(player))return;
        var session=SlimeMapEdits.current(player);
        if(!session.mapId().equals(request.map()) || !player.getServerWorld().getRegistryKey().getValue().equals(request.world())
                || request.request()<=LAST.getOrDefault(player.getUuid(),0L))return;
        LAST.put(player.getUuid(),request.request());JOBS.remove(player.getUuid());
        if(request.action()==MapTaskPointPackets.QUERY) {
            JOBS.put(player.getUuid(),new Job(player,session,request));send(player,request,false,0,25*player.getServerWorld().countVerticalSections(),"");return;
        }
        String result="";
        // Placing or removing a task point is the editor's own block edit. / 放置或移除任务点是编辑者自己的方块编辑。
        try(var edit=dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.begin(player)) {
        if(request.action()==MapTaskPointPackets.ADD)result=add(player,request.kind());
        else {
            var known=ISSUED.getOrDefault(player.getUuid(),List.of()).stream().filter(point->point.pos().equals(request.pos()) && point.kind().equals(request.kind()) && point.stamp()==request.stamp()).findFirst();
            if(known.isEmpty() || !player.getServerWorld().isChunkLoaded(request.pos()) || stamp(player,request.pos())!=request.stamp())result="stale";
            else if(request.action()==MapTaskPointPackets.LOCATE)result=locate(player,request.pos());
            else if(!request.confirmed())result="confirm";
            else {player.getServerWorld().setBlockState(request.pos(),player.getServerWorld().getFluidState(request.pos()).getBlockState(),Block.NOTIFY_ALL);result="removed";}
        }
        }
        send(player,request,true,0,0,result);
        if(result.equals("added"))JOBS.put(player.getUuid(),new Job(player,session,request));
    }
    private static String add(ServerPlayerEntity player,String kind) {
        var world=player.getServerWorld();
        if(!(player.raycast(6,1,false) instanceof BlockHitResult hit) || hit.getType()!=net.minecraft.util.hit.HitResult.Type.BLOCK)return "aim";
        BlockPos pos=hit.getBlockPos().offset(hit.getSide());
        if(!world.isInBuildLimit(pos) || !world.getWorldBorder().contains(pos) || !world.isChunkLoaded(pos) || !world.getBlockState(pos).isAir()
                || !world.getFluidState(pos).isEmpty() || player.getBoundingBox().intersects(new Box(pos)) || !world.getOtherEntities(player,new Box(pos)).isEmpty())return "occupied";
        if(!MapTaskPoints.SINGLE_POINT_SCENES.containsKey(kind) && !kind.equals("transport_start") && !kind.equals("transport_end") && !(kind.startsWith("minigame:") && MapTaskConfiguration.MINIGAMES.contains(kind.substring(9))))return "kind";
        String blockId=MapTaskPoints.SINGLE_POINT_SCENES.getOrDefault(kind,kind.startsWith("transport_")?"noellesroles:transport_point":"starrailexpress:minigame_quest_block");
        var block=Registries.BLOCK.getOrEmpty(Identifier.of(blockId)).orElse(null);
        if(block==null)return "kind";
        var state=block.getDefaultState();
        if(kind.startsWith("transport_"))state=state.with(dev.caecorthus.sparkdlc.compat.mapcontent.MapTransportPointBlock.END,kind.endsWith("end"));
        // The folk fixtures face whoever places them, as placing their item would. / 民俗任务台朝向放置者，与手放物品一致。
        if(state.contains(net.minecraft.state.property.Properties.HORIZONTAL_FACING))state=state.with(net.minecraft.state.property.Properties.HORIZONTAL_FACING,player.getHorizontalFacing().getOpposite());
        world.setBlockState(pos,state,Block.NOTIFY_ALL);
        if(kind.startsWith("minigame:") && world.getBlockEntity(pos) instanceof MapQuestBlock.QuestEntity quest)quest.configure(kind.substring(9),true);
        return "added";
    }
    private static String locate(ServerPlayerEntity player,BlockPos point) {
        var world=player.getServerWorld();
        for(int radius=1;radius<=3;radius++)for(int dy=0;dy<=2;dy++)for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++) {
            if(Math.abs(dx)!=radius && Math.abs(dz)!=radius)continue;
            var pos=point.add(dx,dy,dz);
            if(world.isInBuildLimit(pos.up()) && world.getWorldBorder().contains(pos) && world.isChunkLoaded(pos) && world.getBlockState(pos).isAir() && world.getBlockState(pos.up()).isAir()) {
                player.getAbilities().flying=true;player.sendAbilitiesUpdate();player.teleport(world,pos.getX()+0.5,pos.getY(),pos.getZ()+0.5,player.getYaw(),player.getPitch());return "located";
            }
        }
        return "unsafe";
    }
    private static int stamp(ServerPlayerEntity p,BlockPos pos) {
        var world=p.getServerWorld();var entity=world.getBlockEntity(pos);
        return 31*world.getBlockState(pos).hashCode()+(entity==null?0:entity.createNbt(world.getRegistryManager()).hashCode());
    }
    private static void send(ServerPlayerEntity p,MapTaskPointPackets.Action request,boolean complete,int scanned,int total,String message) {
        var world=p.getServerWorld();var data=new NbtCompound();var points=new NbtList();
        var nearby=MapTaskPoints.snapshot(world).stream().filter(point->p.squaredDistanceTo(point.pos().toCenterPos())<=128*128)
                .sorted(Comparator.comparingDouble(point->p.squaredDistanceTo(point.pos().toCenterPos()))).limit(256).toList();
        var issued=new ArrayList<MapTaskPointPackets.Point>();
        for(var point:nearby) {
            int stamp=stamp(p,point.pos());issued.add(new MapTaskPointPackets.Point(point.kind(),point.pos(),stamp));
            var tag=new NbtCompound();tag.putString("kind",point.kind());tag.putLong("pos",point.pos().asLong());tag.putInt("stamp",stamp);points.add(tag);
        }
        ISSUED.put(p.getUuid(),List.copyOf(issued));data.put("points",points);data.putBoolean("complete",complete);data.putInt("scanned",scanned);data.putInt("total",total);
        data.putString("message",message);data.putBoolean("limited",nearby.size()>=256);
        if(ServerPlayNetworking.canSend(p,MapTaskPointPackets.State.ID))ServerPlayNetworking.send(p,new MapTaskPointPackets.State(request.map(),request.world(),request.request(),data));
    }
}
