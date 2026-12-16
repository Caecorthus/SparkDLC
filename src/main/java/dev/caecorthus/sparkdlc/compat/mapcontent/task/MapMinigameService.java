package dev.caecorthus.sparkdlc.compat.mapcontent.task;

import java.util.*;
import dev.caecorthus.sparkdlc.item.handcuffs.Handcuffs;
import dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration;
import dev.caecorthus.sparkdlc.compat.mapcontent.scene.SceneClimate;
import dev.caecorthus.sparkdlc.compat.mapcontent.scene.SceneSabotage;
import dev.caecorthus.sparkdlc.round.mapreset.api.MapEditBlockEdits;
import dev.caecorthus.sparkdlc.round.mapreset.api.MapEditScreenEdits;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

/** One bounded, validated gameplay/configuration session per player. */
public final class MapMinigameService {
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private record CooldownKey(UUID round, long pos) { }
    private static final Map<UUID, Map<CooldownKey,Long>> COOLDOWNS = new HashMap<>();
    private static boolean registered;
    private static final class Session {
        final UUID id = UUID.randomUUID(), player, round;
        final ServerWorld world; final BlockPos pos; final MapQuestBlock.QuestEntity entity;
        final boolean editing, rewarded, sabotage; final String type; final MapMinigame game;
        final long start; int sequence;
        Session(ServerPlayerEntity player, MapQuestBlock.QuestEntity entity, boolean editing, boolean rewarded) {
            this.player=player.getUuid(); world=player.getServerWorld(); pos=entity.getPos().toImmutable(); this.entity=entity;
            this.editing=editing; this.rewarded=rewarded; type=entity.minigame(); start=world.getTime();
            sabotage=rewarded && entity.sabotage();
            round=rewarded?MapTaskService.roundId(player):null; game=editing?null:new MapMinigame(type,world.getRandom().nextLong(),start);
        }
    }
    private MapMinigameService() { }
    public static void register() {
        if (registered) return; registered=true;
        PayloadTypeRegistry.playC2S().register(MapMinigameActionC2SPacket.ID,MapMinigameActionC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(MapMinigameStateS2CPacket.ID,MapMinigameStateS2CPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(MapMinigameActionC2SPacket.ID,(packet,context)->context.server().execute(()->act(context.player(),packet)));
        ServerTickEvents.END_SERVER_TICK.register(server->{
            for (var session:new ArrayList<>(SESSIONS.values())) {
                var player=server.getPlayerManager().getPlayer(session.player);
                if (player==null) { SESSIONS.remove(session.player); continue; }
                if (!valid(player,session)) { close(player,session,"cancelled"); continue; }
                if (!session.editing) {
                    session.game.advance(session.world.getTime());
                    if (session.game.failed()) close(player,session,"failed");
                    else if (session.game.complete()) finish(player,session);
                    else if (session.game.realtime() && session.world.getTime()%2==0) send(player,session,false,"playing");
                }
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->{ SESSIONS.remove(handler.player.getUuid()); });
        ServerLifecycleEvents.SERVER_STOPPING.register(server->{SESSIONS.clear(); COOLDOWNS.clear();});
    }
    private static boolean editor(ServerPlayerEntity player) {
        var editing=dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.current(player);
        return dev.caecorthus.sparkdlc.command.SparkDlcPermissions.admin().test(player.getCommandSource()) && player.isCreative()
                && editing!=null && editing.world()==player.getServerWorld();
    }
    public static boolean open(ServerPlayerEntity player, BlockPos pos) {
        var world=player.getServerWorld();
        if (!world.isChunkLoaded(pos) || player.squaredDistanceTo(pos.toCenterPos())>49 || player.isSpectator()
                || !(world.getBlockEntity(pos) instanceof MapQuestBlock.QuestEntity entity)) return false;
        boolean editing=editor(player);
        if (!editing && (!MapTaskConfiguration.MINIGAMES.contains(entity.minigame()) || entity.sabotage() && !canSabotage(player, entity))) {
            player.sendMessage(Text.translatable("message.sparkdlc.map_tasks.unsupported",entity.minigame()),true); return false;
        }
        boolean active=GameWorldComponent.KEY.get(world).getGameStatus()==GameWorldComponent.GameStatus.ACTIVE;
        var config=MapTaskService.configuration(world);
        if (!editing && active && !entity.sabotage()) {
            var state=MapTaskPlayerComponent.KEY.get(player);
            if (!MapTaskService.eligible(player) || !MapTaskConfiguration.enabled(config,MapTaskConfiguration.Feature.MINIGAMES)
                    || !MapTaskConfiguration.minigameEnabled(config,entity.minigame()) || state.taskId()==null
                    || !("minigame:"+entity.minigame()).equals(state.scene())) return false;
            long cooldown=COOLDOWNS.getOrDefault(player.getUuid(),Map.of()).getOrDefault(new CooldownKey(MapTaskService.roundId(player),pos.asLong()),0L);
            if (world.getTime()<cooldown) return false;
        }
        var session=new Session(player,entity,editing,active&&!editing);
        SESSIONS.put(player.getUuid(),session);
        if (session.rewarded && !session.sabotage) {
            var until=COOLDOWNS.computeIfAbsent(player.getUuid(),ignored->new HashMap<>());
            if (until.size()>=1024) until.entrySet().removeIf(e->e.getValue()<=world.getTime());
            if (until.size()>=1024) {SESSIONS.remove(player.getUuid()); return false;}
            until.put(new CooldownKey(session.round,pos.asLong()),world.getTime()+MapTaskConfiguration.number(config,MapTaskConfiguration.NumberField.COOLDOWN_SECONDS)*20L);
        }
        send(player,session,true,editing?"configure":"playing"); return true;
    }
    private static boolean canSabotage(ServerPlayerEntity player, MapQuestBlock.QuestEntity tile) {
        var world=player.getServerWorld();
        var game=GameWorldComponent.KEY.get(world);
        var role=game.getRole(player);
        return "memory_match".equals(tile.minigame()) && SceneClimate.of(world)!=null
                && game.getGameStatus()==GameWorldComponent.GameStatus.ACTIVE
                && role!=null && role.canUseKiller() && !player.isCreative() && !player.isSpectator()
                && dev.doctor4t.wathe.game.GameFunctions.isPlayerPlayingAndAlive(player)
                && MapTaskConfiguration.enabled(MapTaskService.configuration(world),MapTaskConfiguration.Feature.MINIGAMES)
                && SceneSabotage.available(world);
    }
    // Cuffed hands play no minigame: a panel left open when the cuffs go on closes on the next tick.
    // 被铐的双手玩不了小游戏：戴上手铐时仍开着的面板在下一刻关闭。
    private static boolean valid(ServerPlayerEntity player,Session session) {
        return player.isAlive() && !player.isSpectator() && !Handcuffs.isCuffed(player)
                && player.getServerWorld()==session.world
                && session.world.isChunkLoaded(session.pos) && session.world.getBlockEntity(session.pos)==session.entity
                && player.squaredDistanceTo(session.pos.toCenterPos())<=49
                && session.world.getTime()-session.start<=2400
                && (session.editing?editor(player):session.entity.minigame().equals(session.type))
                && (!session.rewarded || (session.sabotage ? canSabotage(player,session.entity) : MapTaskService.eligible(player))
                        && session.round.equals(MapTaskService.roundId(player)));
    }
    public static boolean act(ServerPlayerEntity player,MapMinigameActionC2SPacket action) {
        var session=SESSIONS.get(player.getUuid());
        if (session==null || !session.id.equals(action.session()) || !session.pos.equals(action.pos())) return false;
        if (action.action().equals("cancel")) { close(player,session,"cancelled"); return true; }
        // Continuous inputs stream without waiting for each acknowledgement, so any newer sequence counts;
        // only a stale or replayed one is dropped. / 连续输入不等逐条确认就成流发送，因此更新的序号都算数；
        // 只有过期或重放的才被丢弃。
        if (action.sequence()<session.sequence || action.sequence()==Integer.MAX_VALUE || action.sequence()-session.sequence>64) return false;
        if (!valid(player,session)) {close(player,session,"cancelled"); return false;}
        if (session.editing) {
            if (!action.action().equals("configure") || action.first()<0 || action.first()>=MapTaskConfiguration.MINIGAMES.size()
                    || action.second()<0 || action.second()>1) return false;
            // The quest block changes only now, not when its screen was opened: the editor's own edit of the copy,
            // unsaved work and one entry of the personal undo list. / 任务方块此刻才改变，而不是在打开界面时：这是编辑者
            // 自己对副本的编辑，计为未保存工作，并成为个人撤销列表中的一条。
            MapEditScreenEdits.count(player);
            try (var edit=MapEditScreenEdits.begin(player)) {
                MapEditBlockEdits.beforeBlockEntityEdit(session.world,session.pos);
                session.entity.configure(MapTaskConfiguration.MINIGAMES.get(action.first()),action.second()==1);
            }
            session.sequence++; send(player,session,false,"configure"); return true;
        }
        // A rejected move still consumes its sequence number, so the client never drifts out of the window.
        // 被拒的操作同样消耗序号，客户端永远不会漂出窗口。
        if (!session.game.act(action.action(),action.first(),action.second(),session.world.getTime())) { session.sequence=action.sequence()+1; send(player,session,false,"playing"); return false; }
        session.sequence=action.sequence()+1;
        if (session.game.complete()) finish(player,session);
        else if (session.game.failed()) close(player,session,"failed");
        else send(player,session,false,"playing");
        return true;
    }
    private static void finish(ServerPlayerEntity player,Session session) {
        if (!SESSIONS.remove(player.getUuid(),session)) return;
        if (session.sabotage) {
            var state=session.entity.settings();
            SceneSabotage.begin(session.world,state.getInt("SabotageDuration"),state.getInt("SabotageCooldown"));
        } else if (session.rewarded) MapTaskService.finishMinigame(player,session.type);
        send(player,session,false,"complete");
    }
    private static void close(ServerPlayerEntity player,Session session,String reason) {
        if (SESSIONS.remove(player.getUuid(),session)) send(player,session,false,reason);
    }
    private static void send(ServerPlayerEntity player,Session session,boolean open,String status) {
        NbtCompound view=session.editing?session.entity.settings():session.game.snapshot();
        view.putBoolean("open",open); view.putString("status",status);
        view.putBoolean("editing",session.editing); view.putInt("tokens",MapTaskPlayerComponent.KEY.get(player).tokens());
        if (ServerPlayNetworking.canSend(player,MapMinigameStateS2CPacket.ID))
            ServerPlayNetworking.send(player,new MapMinigameStateS2CPacket(session.id,session.pos,session.sequence,view));
    }
    public static MapMinigameStateS2CPacket snapshot(ServerPlayerEntity player) {
        var session=SESSIONS.get(player.getUuid());
        if (session==null) return null;
        var state=session.editing?session.entity.settings():session.game.snapshot();
        state.putBoolean("editing",session.editing); state.putString("status",session.editing?"configure":"playing");
        return new MapMinigameStateS2CPacket(session.id,session.pos,session.sequence,state);
    }
    public static void clearPlayer(ServerPlayerEntity player) {
        var session=SESSIONS.remove(player.getUuid());
        COOLDOWNS.remove(player.getUuid());
        if (session!=null) send(player,session,false,"cancelled");
    }
    public static int sessions() {return SESSIONS.size();}
}
