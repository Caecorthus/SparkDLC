package dev.caecorthus.sparkdlc.mixin.replay;

import dev.caecorthus.sparkdlc.replay.ReplayMapVote;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tells the replay which map the roulette drew and who had voted for it, in three steps of Wathe's vote.
 * <ul>
 * <li>{@code startVoting} clears the old ballots (the only {@code Map.clear} of the method): a result still waiting for
 * its round is void from that call on. A vote the map lifecycle refuses at the head of the method never reaches it.</li>
 * <li>{@code endVoting} draws the map and starts the 8-second roulette. The ballots are copied at its tail, the moment
 * they decided the draw: during the roulette the vote still withdraws the ballot of a player who opens the map editor,
 * and that player did vote for the map. The two early returns (no server, too few players) skip the tail.</li>
 * <li>{@code finishSelection} hands the result over at its tail, after {@code finalizeVoting}: its early returns (no
 * server, invalid index, which resets the vote) skip it, and the single-map shortcut of {@code startVoting} never runs
 * the method, so a round nobody voted for records nothing.</li>
 * </ul>
 * 分三步把轮盘抽中的地图与投过它的人告诉回放，对应 Wathe 投票的三个环节：
 * {@code startVoting} 清空旧选票（该方法中唯一的 {@code Map.clear}），从这次调用起，仍在等待对局的结果作废；被地图生命周期在
 * 方法开头拒绝的投票到不了这里。{@code endVoting} 抽出地图并开始 8 秒轮盘，选票在其末尾、也就是它们决定结果的那一刻被复制：
 * 轮盘期间，打开地图编辑器的玩家的选票仍会被撤出，而这名玩家确实投过这张图；它的两处提前返回（没有服务器、人数不足）不经过末尾。
 * {@code finishSelection} 在其末尾（{@code finalizeVoting} 之后）交出结果：它的提前返回（没有服务器、索引无效并重置投票）不经过
 * 末尾，{@code startVoting} 在只有一张地图时的捷径根本不执行该方法，所以没人投票的一局什么都不记录。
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
    private MinecraftServer server;

    /** Ballots for the drawn map as they stood at the draw; not saved, so null after a restart mid-roulette. 抽出时投给该图的选票。 */
    @Unique
    private @Nullable List<UUID> sparkdlc$drawnMapVoters;

    @Inject(method = "startVoting()V", at = @At(value = "INVOKE", target = "Ljava/util/Map;clear()V"))
    private void sparkdlc$forgetPreviousMapVote(CallbackInfo ci) {
        sparkdlc$drawnMapVoters = null;
        ReplayMapVote.voteOpened();
    }

    @Inject(method = "endVoting()V", at = @At("TAIL"))
    private void sparkdlc$freezeDrawnMapVoters(CallbackInfo ci) {
        sparkdlc$drawnMapVoters = sparkdlc$votersOf(selectedMapIndex);
    }

    @Inject(method = "finishSelection()V", at = @At("TAIL"))
    private void sparkdlc$recordDrawnMap(CallbackInfo ci) {
        int index = selectedMapIndex;
        List<UUID> voters = sparkdlc$drawnMapVoters;
        sparkdlc$drawnMapVoters = null;
        // finalizeVoting has run by now; trust nothing it may have touched. 此时 finalizeVoting 已执行，不假定它没动过状态。
        if (index < 0 || index >= availableMaps.size()) {
            return;
        }
        ReplayMapVote.drawn(server, availableMaps.get(index).dimensionId(),
                voters != null ? voters : sparkdlc$votersOf(index));
    }

    @Unique
    private List<UUID> sparkdlc$votersOf(int index) {
        List<UUID> voters = new ArrayList<>();
        for (Map.Entry<UUID, Integer> entry : playerVotes.entrySet()) {
            if (entry.getValue() != null && entry.getValue() == index) {
                voters.add(entry.getKey());
            }
        }
        return voters;
    }
}
