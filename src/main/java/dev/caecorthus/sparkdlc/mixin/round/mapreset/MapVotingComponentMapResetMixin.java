package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.round.mapcontrol.LegacyMapMode;
import dev.caecorthus.sparkdlc.round.mapreset.LobbyMapReset;
import dev.caecorthus.sparkdlc.round.mapreset.VoteParticipation;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Voting and round participation stay exclusive to players who are actually part of the round population.
 * A player editing a map is in tool mode for the whole membership — loading, editing and the close-save window —
 * so for them a vote never counts them as population, never accepts their ballot, freezes instead of finishing
 * while they are the only ones online, and withdraws a vote they cast before entering the session. Wathe counts
 * population by iterating {@code ServerWorld.getPlayers()} inside {@code startVoting}, {@code castVote},
 * {@code endVoting} and {@code onPlayerJoin}; wrapping that single seam filters every count at once.
 * The original reset guard is unchanged: it backs up the command refusal for paths that never reach
 * {@code CommandManager.execute}, such as datapack functions.
 * 投票与比赛参与只属于真正处于比赛人群中的玩家。编辑地图的玩家在整个成员资格期间——加载、编辑与关闭保存窗口——
 * 都处于工具模式，因此对他们来说：投票永不将其计入人数、永不接受其选票、当在线者只剩他们时冻结而不是结束、
 * 并撤出他们在进入会话前投出的选票。Wathe 在 {@code startVoting}、{@code castVote}、{@code endVoting} 与
 * {@code onPlayerJoin} 内通过遍历 {@code ServerWorld.getPlayers()} 统计人数；包装这一个接缝即可同时过滤全部统计。
 * 原有重置守卫不变：为不经过 {@code CommandManager.execute} 的途径（如数据包函数）补上命令拒绝。
 */
@Mixin(value = MapVotingComponent.class, remap = false)
public abstract class MapVotingComponentMapResetMixin {
    @Shadow
    @Final
    private Map<UUID, Integer> playerVotes;

    @Shadow
    private int[] voteCounts;

    @Shadow
    private boolean votingActive;

    @Shadow
    private MinecraftServer server;

    @Shadow
    public abstract void sync();

    /**
     * Refuses a new map vote while the lobby map reset runs: it would move everyone off the map about to start.
     * Also refuses one while nobody but editors is online: a vote with no participant can never conclude fairly,
     * and it would demand a match copy nobody is there to play on.
     * And refuses one while the server stops: the round that shutdown ends is finalized like any other, and Wathe
     * would open a vote nobody can finish and save it as running.
     * A vote that does start first lets the map lifecycle learn every registered map, so a map without a template
     * is listed as unavailable instead of being offered.
     * 大厅地图重置期间拒绝新的地图投票：它会把所有人带离即将开局的地图。在线者只有编辑者时同样拒绝：
     * 没有参与者的投票永远无法公正结束，还会要求一张无人游玩的比赛副本。服务器停止期间也拒绝：关服结束的那一局与其他对局
     * 一样收尾，而 Wathe 会开启一轮没人能投完的投票并把它存成进行中。真正开始的投票会先让地图生命周期认识每张已注册的地图，
     * 这样没有模板的地图会被列为不可用，而不是被拿出来供人选择。
     */
    @Inject(method = "startVoting()V", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$refuseVoteDuringMapReset(CallbackInfo ci) {
        if (LegacyMapMode.enabled(server)) {
            if (LobbyMapReset.refuseVote()) ci.cancel();
            return;
        }
        if (LobbyMapReset.refuseVote() || !VoteParticipation.hasParticipants(server) || SlimeMaps.isStopping(server)) {
            ci.cancel();
            return;
        }
        SlimeMaps.beforeVote(server);
    }

    /** A tool user's ballot never lands: they are outside the round population for the whole membership. */
    @Inject(method = "castVote(Ljava/util/UUID;I)V", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$ignoreEditorBallot(UUID playerId, int mapIndex, CallbackInfo ci) {
        if (server == null || LegacyMapMode.enabled(server)) return;
        ServerPlayerEntity player = VoteParticipation.resolveOnline(server, playerId);
        if (player != null && VoteParticipation.isToolUser(player)) {
            ci.cancel();
        }
    }

    /**
     * While nobody but editors is online the vote holds still instead of finishing: the countdown and the
     * roulette freeze exactly where they are and resume the moment a participant returns. Ballots cast before
     * entering a tool session are withdrawn on the same pass.
     * 在线者只有编辑者时投票原地保持而不是结束：倒计时与转盘精确冻结在当前位置，参与者一回来就继续。
     * 同一趟处理撤出进入工具会话前投出的选票。
     */
    @Inject(method = "serverTick()V", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$holdVoteWithoutParticipants(CallbackInfo ci) {
        if (!votingActive || server == null || LegacyMapMode.enabled(server)) return;
        if (VoteParticipation.pruneEditorVotes(server, playerVotes, voteCounts)) sync();
        if (!VoteParticipation.hasParticipants(server)) ci.cancel();
    }

    /**
     * Every population count inside the vote flows through {@code ServerWorld.getPlayers()}: filtering the seam
     * once keeps map eligibility, the all-voted shortcut and the minimum-player gate honest about who is actually
     * in the round population. The list is only ever read for its size, so a filtered copy is safe.
     * 投票内每次人数统计都流经 {@code ServerWorld.getPlayers()}：在此接缝过滤一次，使地图人数门槛、
     * 全员投票捷径与最低人数门槛都如实反映真正处于比赛人群中的人。该列表只会被读取大小，因此过滤副本是安全的。
     */
    @WrapOperation(
            method = {"startVoting()V", "castVote(Ljava/util/UUID;I)V", "endVoting()V", "onPlayerJoin()V"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/world/ServerWorld;getPlayers()Ljava/util/List;", remap = true)
    )
    private List<ServerPlayerEntity> sparkdlc$excludeToolUsersFromPopulation(ServerWorld world, Operation<List<ServerPlayerEntity>> original) {
        List<ServerPlayerEntity> players = original.call(world);
        if (LegacyMapMode.enabled(world)) return players;
        return VoteParticipation.filterParticipants(players);
    }
}
