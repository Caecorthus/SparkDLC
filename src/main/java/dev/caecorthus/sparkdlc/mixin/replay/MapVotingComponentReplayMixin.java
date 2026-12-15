package dev.caecorthus.sparkdlc.mixin.replay;

import dev.caecorthus.sparkdlc.replay.ReplayMapVote;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tells the replay which map the roulette drew and who had voted for what, from three places of Wathe's vote.
 * <ul>
 * <li>{@code endVoting} draws the map and starts the 8-second roulette. The ballots are copied at its tail, the moment
 * they decided the draw: during the roulette the vote still withdraws the ballot of a player who opens the map editor,
 * and that player did vote for the map. The two early returns (no server, too few players) skip the tail.</li>
 * <li>{@code finishSelection} hands the result and every ballot over at its tail, after {@code finalizeVoting}: its
 * early returns (no server, invalid index, which resets the vote) skip it.</li>
 * <li>{@code startVoting} picks the map itself when exactly one is eligible, without a ballot: the round that follows
 * has no voters, so a result still waiting for a round is void. Seen as: this call got as far as clearing the old
 * ballots (the only {@code Map.clear} of the method) and returned with one map and no vote running. Nothing else
 * voids a waiting result: a vote that is refused, finds no eligible map or is still running leaves the map selected
 * as it was, and a round may yet start on it (a start a game mode holds is not stopped by a new vote).</li>
 * </ul>
 * 从 Wathe 投票的三处把轮盘抽中的地图与每个人投了什么告诉回放。
 * {@code endVoting} 抽出地图并开始 8 秒轮盘，选票在其末尾、也就是它们决定结果的那一刻被复制：轮盘期间，打开地图编辑器的玩家的
 * 选票仍会被撤出，而这名玩家确实投过这张图；它的两处提前返回（没有服务器、人数不足）不经过末尾。
 * {@code finishSelection} 在其末尾（{@code finalizeVoting} 之后）交出结果与每一张选票；它的提前返回（没有服务器、索引无效并重置投票）不经过末尾。
 * {@code startVoting} 在恰好只有一张地图可选时不经投票直接定图：随后的那一局没有投票者，所以仍在等待对局的结果作废。判定方式：
 * 这次调用走到了清空旧选票（该方法中唯一的 {@code Map.clear}），并且返回时只有一张地图、没有进行中的投票。除此之外没有什么会让
 * 等待中的结果作废：被拒绝、找不到可选地图或仍在进行的投票都不改变已选中的地图，仍可能有一局在其上开始（游戏模式持有的开局不会
 * 被新投票拦下）。
 */
@Mixin(value = MapVotingComponent.class, remap = false)
public abstract class MapVotingComponentReplayMixin {
    @Shadow
    @Final
    private Map<UUID, Integer> playerVotes;

    @Shadow
    @Final
    private List<MapVotingComponent.VotingMapEntry> availableMaps;

    @Shadow
    private int selectedMapIndex;

    @Shadow
    private boolean votingActive;

    @Shadow
    private MinecraftServer server;

    /** Every ballot as it stood at the draw; not saved, so null after a restart mid-roulette. 抽出时的全部选票。 */
    @Unique
    private @Nullable Map<UUID, Integer> sparkdlc$drawnBallots;

    /** This {@code startVoting} call passed its guards and is rebuilding the lists. 本次 startVoting 已通过前置检查并在重建列表。 */
    @Unique
    private boolean sparkdlc$rebuildingVote;

    @Inject(method = "startVoting()V", at = @At(value = "INVOKE", target = "Ljava/util/Map;clear()V"))
    private void sparkdlc$noteVoteRebuild(CallbackInfo ci) {
        sparkdlc$rebuildingVote = true;
        sparkdlc$drawnBallots = null;
    }

    @Inject(method = "startVoting()V", at = @At("RETURN"))
    private void sparkdlc$voidResultOnSingleMap(CallbackInfo ci) {
        if (!sparkdlc$rebuildingVote) {
            return;
        }
        sparkdlc$rebuildingVote = false;
        if (!votingActive && availableMaps.size() == 1) {
            ReplayMapVote.decidedWithoutBallots();
        }
    }

    @Inject(method = "endVoting()V", at = @At("TAIL"))
    private void sparkdlc$freezeDrawnMapVoters(CallbackInfo ci) {
        sparkdlc$drawnBallots = new HashMap<>(playerVotes);
    }

    @Inject(method = "finishSelection()V", at = @At("TAIL"))
    private void sparkdlc$recordDrawnMap(CallbackInfo ci) {
        int index = selectedMapIndex;
        Map<UUID, Integer> ballots = sparkdlc$drawnBallots != null ? sparkdlc$drawnBallots : playerVotes;
        sparkdlc$drawnBallots = null;
        // finalizeVoting has run by now; trust nothing it may have touched. 此时 finalizeVoting 已执行，不假定它没动过状态。
        if (index < 0 || index >= availableMaps.size()) {
            return;
        }
        Map<UUID, Identifier> byMap = new HashMap<>();
        for (Map.Entry<UUID, Integer> entry : ballots.entrySet()) {
            Integer choice = entry.getValue();
            if (choice != null && choice >= 0 && choice < availableMaps.size()) {
                byMap.put(entry.getKey(), availableMaps.get(choice).dimensionId());
            }
        }
        ReplayMapVote.balloted(server, availableMaps.get(index).dimensionId(), byMap);
    }
}
