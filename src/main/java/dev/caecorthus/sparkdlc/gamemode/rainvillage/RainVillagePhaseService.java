package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightMapComponent.SpawnPoint;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightMapPoints;
import dev.caecorthus.sparkdlc.item.m67.M67RoundService;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneService;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.TrainWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The two worlds of a Rain-Prayer Village round (owner 2026-12-15): how long each lasts, how it looks and where its
 * players stand.
 * <ul>
 *     <li>The surface world ({@link #beginSurface}): {@link RainVillageRules#SURFACE_TICKS} on Wathe's clock, clear
 *     day. Every living online member may vote to leave it early ({@link #vote}, the key is the client's
 *     {@code RainVillageClient}); the votes are counted anew against the living on every tick, so somebody who left
 *     blocks nothing, and the action bar says once a second how it stands, after telling each side its task for the
 *     first {@link RainVillageRules#SURFACE_TASK_TICKS} (Wathe does not draw the chat for the living).</li>
 *     <li>The underworld ({@link #enterUnderworld}): the time of the start command, at night and in the rain, behind
 *     Wathe's own fade. While it lasts the Sack Ghost's stage follows the clock ({@link #raiseGhostStage}).</li>
 *     <li>Places ({@link RainVillageMapComponent#spawnPoints}): the Operators are dealt out to their initial points at
 *     the start only, and enter the underworld exactly where they stand. The souls have one fixed place, the lair:
 *     they begin there, are put back into it when the underworld opens, and come back to life there
 *     ({@link #randomLairPoint}). A side without a usable point stays where it is.</li>
 * </ul>
 * Server only.
 * 一局祈雨村的两个世界（所有者 2026-12-15）：各自持续多久、是什么样子、玩家站在哪里。
 * <ul>
 *     <li>表世界（{@link #beginSurface}）：Wathe 时钟上的 {@link RainVillageRules#SURFACE_TICKS}，晴朗的白天。每名存活的在线成员
 *     都可投票提前离开（{@link #vote}，按键在客户端的 {@code RainVillageClient}）；每个 tick 都按当前存活者重新计票，因此离开的人
 *     不会造成阻碍；动作栏先在最初的 {@link RainVillageRules#SURFACE_TASK_TICKS} 内告诉双方各自要做什么
 *     （Wathe 不为存活者绘制聊天栏），之后每秒显示一次进展。</li>
 *     <li>里世界（{@link #enterUnderworld}）：时长为开局命令的时间，夜晚并下雨，以 Wathe 自身的黑幕过渡。期间布袋鬼的阶段跟随时钟
 *     （{@link #raiseGhostStage}）。</li>
 *     <li>位置（{@link RainVillageMapComponent#spawnPoints}）：干员只在开局时依次分配到各自的初始点，进入里世界时就在原本所站之处。
 *     怨魂有一个固定的地方，即巢穴：在那里开局，里世界开启时被送回那里，死后也在那里归来（{@link #randomLairPoint}）。没有可用
 *     位置的阵营留在原地。</li>
 * </ul>
 * 仅服务端。
 */
public final class RainVillagePhaseService {
    /** The vote key's id, which the action bar names. / 投票按键的 id，动作栏会显示该按键。 */
    public static final String SKIP_KEY = "key.sparkdlc.rain_village_skip";

    private RainVillagePhaseService() {
    }

    static void register() {
        PayloadTypeRegistry.playC2S().register(RainVillageSkipVoteC2SPacket.ID, RainVillageSkipVoteC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(RainVillageSkipVoteC2SPacket.ID,
                (payload, context) -> vote(context.player()));
    }

    // ---- The surface world / 表世界 ----

    static void beginSurface(ServerWorld world, List<ServerPlayerEntity> members) {
        // Wathe has put the start command's time on the clock; it is taken again at the switch.
        // Wathe 已把开局命令的时间放上时钟；切换时会重新采用它。
        GameTimeComponent.KEY.get(world).setTime(RainVillageRules.SURFACE_TICKS);
        look(world, TrainWorldComponent.TimeOfDay.DAY, 6000, false);
        for (RainVillageSide side : RainVillageSide.values()) {
            placeAtSpawns(world, side, members);
        }
    }

    /** A vote to leave the surface world; ignored from anybody who may not vote now. / 离开表世界的一票；此刻无权投票者的票会被忽略。 */
    static void vote(ServerPlayerEntity player) {
        RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(player.getWorld());
        if (round.onSurface() && round.isMember(player) && GameFunctions.isPlayerPlayingAndAlive(player)
                && GameWorldComponent.KEY.get(player.getWorld()).getGameStatus()
                == GameWorldComponent.GameStatus.ACTIVE) {
            round.skipVotes().add(player.getUuid());
        }
    }

    static void tickSurface(ServerWorld world, GameWorldComponent game, RainVillageRoundComponent round) {
        List<ServerPlayerEntity> voters = world.getPlayers(player -> round.isMember(player)
                && GameFunctions.isPlayerPlayingAndAlive(player));
        int votes = 0;
        for (ServerPlayerEntity voter : voters) {
            if (round.skipVotes().contains(voter.getUuid())) {
                votes++;
            }
        }
        int needed = RainVillageRules.votesNeeded(voters.size());
        GameTimeComponent time = GameTimeComponent.KEY.get(world);
        if (votes >= needed || !time.hasTime()) {
            enterUnderworld(world, game, round);
            return;
        }
        if (time.getTime() % 20 == 0) {
            boolean opening = time.getTime() > RainVillageRules.SURFACE_TICKS - RainVillageRules.SURFACE_TASK_TICKS;
            Text state = Text.translatable("message.sparkdlc.rain_village.surface", time.getTime() / 20,
                    Text.keybind(SKIP_KEY), votes, needed).formatted(Formatting.YELLOW);
            for (ServerPlayerEntity voter : voters) {
                // Who has voted already sees the vote count at once. / 已投票者会立即看到票数。
                boolean task = opening && !round.skipVotes().contains(voter.getUuid());
                voter.sendMessage(task ? RainVillageRiteService.task(world, round, round.sideOf(voter)) : state, true);
            }
        }
    }

    // ---- The underworld / 里世界 ----

    static void enterUnderworld(ServerWorld world, GameWorldComponent game, RainVillageRoundComponent round) {
        round.enterUnderworld();
        // Black at once, held for a second and clearing over the next two: it covers the change of the sky and, for
        // the souls, the jump to the lair and its loading.
        // 立即全黑，保持一秒，再用两秒散去：遮住天空的变化，以及怨魂回到巢穴的传送与加载。
        game.setFade(RainVillageRules.SWITCH_FADE);
        game.sync();
        GameTimeComponent.KEY.get(world).reset();
        M67RoundService.endOpening(world);
        DroneService.endOpening(world);
        look(world, TrainWorldComponent.TimeOfDay.NIGHT, 18000, true);
        placeAtSpawns(world, RainVillageSide.VENGEFUL_SOULS, world.getPlayers(round::isMember));
        Text title = Text.translatable("message.sparkdlc.rain_village.underworld").formatted(Formatting.DARK_RED);
        for (ServerPlayerEntity player : world.getPlayers()) {
            RainVillageSide side = round.sideOf(player);
            RainVillageService.title(player, title, side == null ? Text.empty()
                    : RainVillageRiteService.task(world, round, side));
        }
    }

    /**
     * Raises the living Sack Ghosts of the round to the stage the clock has reached; a stage it has is never lowered.
     * 把本局存活的布袋鬼提升到时钟对应的阶段；已有的阶段从不降低。
     */
    static void raiseGhostStage(ServerWorld world, RainVillageRoundComponent round) {
        int stage = ghostStage(world);
        for (ServerPlayerEntity player : world.getPlayers(round::isMember)) {
            SackGhostComponent ghost = SackGhostComponent.KEY.get(player);
            if (ghost.started() && ghost.stage() < stage) {
                ghost.setStage(stage);
            }
        }
    }

    /** The Sack Ghost's stage at this moment of the underworld. / 里世界此刻布袋鬼的阶段。 */
    static int ghostStage(ServerWorld world) {
        GameTimeComponent time = GameTimeComponent.KEY.get(world);
        return RainVillageRules.ghostStage(time.getTime(), time.resetTime);
    }

    // ---- Places / 位置 ----

    // Wathe's train time too: under a train map effect it rewrites the world's time of day on every tick. The
    // weather cycle is off in a match copy, so the rain stays until it is changed.
    // 同时设置 Wathe 的列车时间：在列车类地图效果下，它每 tick 都会重写世界时间。对局副本的天气循环是关闭的，因此雨会一直下到
    // 被更改为止。
    private static void look(ServerWorld world, TrainWorldComponent.TimeOfDay trainTime, long worldTime, boolean rain) {
        TrainWorldComponent.KEY.get(world).setTimeOfDay(trainTime);
        world.setTimeOfDay(worldTime);
        int weatherTicks = GameTimeComponent.KEY.get(world).resetTime;
        world.setWeather(rain ? 0 : weatherTicks, rain ? weatherTicks : 0, rain, false);
    }

    /** Deals the members of {@code side} out to its points, in turn. / 把 {@code side} 的成员依次分配到它的各个点。 */
    private static void placeAtSpawns(ServerWorld world, RainVillageSide side, List<ServerPlayerEntity> members) {
        List<SpawnPoint> points = usablePoints(world, side);
        if (points.isEmpty()) {
            return;
        }
        for (SpawnPoint point : points) {
            // Loaded once here, before anybody arrives. / 在任何人到达之前于此处一次加载。
            world.getChunk(BlockPos.ofFloored(point.x(), point.y(), point.z()));
        }
        RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(world);
        int placed = 0;
        for (ServerPlayerEntity player : members) {
            if (round.sideOf(player) != side) {
                continue;
            }
            SpawnPoint point = points.get(placed % points.size());
            placed++;
            player.stopRiding();
            player.stopUsingItem();
            player.fallDistance = 0.0F;
            // The overload with flags wakes a sleeper and keeps the arrival chunk loaded.
            // 带标志的重载会唤醒睡着的人，并保持落点区块加载。
            player.teleport(world, point.x(), point.y(), point.z(), Set.of(), point.yaw(), point.pitch());
        }
    }

    /** A random point of the souls' lair; the match copy's own start without one. / 怨魂巢穴中的随机一点；没有时取对局副本自身的起点。 */
    static SpawnPoint randomLairPoint(ServerWorld world) {
        List<SpawnPoint> points = usablePoints(world, RainVillageSide.VENGEFUL_SOULS);
        if (!points.isEmpty()) {
            return points.get(world.getRandom().nextInt(points.size()));
        }
        SlimeMaps.EntryPoint start = SlimeMaps.arenaStartAnchor(world);
        return new SpawnPoint(start.x(), start.y(), start.z(), start.yaw(), start.pitch());
    }

    // The play area may have been changed since a point was set; Wathe kills whoever stands below it.
    // 设定出生点之后游玩区域可能已更改；Wathe 会杀死站在其下方的人。
    private static List<SpawnPoint> usablePoints(ServerWorld world, RainVillageSide side) {
        List<SpawnPoint> usable = new ArrayList<>();
        for (SpawnPoint point : RainVillageMapComponent.KEY.get(world).spawnPoints(side)) {
            if (TeamFightMapPoints.inPlayArea(world, point.x(), point.y(), point.z())) {
                usable.add(point);
            }
        }
        return usable;
    }
}
