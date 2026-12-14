package dev.caecorthus.sparkdlc.mixin.round.mapvote;

import dev.caecorthus.sparkdlc.round.mapvote.MapVoteTracker;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Records which map the roulette picked and who had voted for it, at the moment the pick lands, so the replay built at
 * the end of the round can name those voters. The vote itself keeps no history: {@code reset()} clears both the list
 * and the per-player votes, so the tail of {@code finishSelection} is the last point where both are still readable.
 * 在抽中地图落定的那一刻记下抽中的地图与投过它的人，供本局结束时构建的回放点名这些玩家。投票本身不留历史：{@code reset()}
 * 会同时清空列表与每名玩家的票，因此 {@code finishSelection} 的末尾是二者都还读得到的最后一个时点。
 */
@Mixin(value = MapVotingComponent.class, remap = false)
public abstract class MapVotingComponentMapVoteRecordMixin {
    @Shadow
    @Final
    private Map<UUID, Integer> playerVotes;

    @Shadow
    public abstract int getSelectedMapIndex();

    @Shadow
    public abstract List<MapVotingComponent.VotingMapEntry> getAvailableMaps();

    @Inject(method = "startVoting", at = @At("HEAD"))
    private void sparkdlc$clearMapVote(CallbackInfo ci) {
        MapVoteTracker.clear();
    }

    @Inject(method = "finishSelection", at = @At("TAIL"))
    private void sparkdlc$recordMapVote(CallbackInfo ci) {
        int index = getSelectedMapIndex();
        List<MapVotingComponent.VotingMapEntry> maps = getAvailableMaps();
        if (index < 0 || index >= maps.size()) {
            return;
        }
        Identifier map = maps.get(index).dimensionId();
        List<UUID> voters = new ArrayList<>();
        for (Map.Entry<UUID, Integer> entry : playerVotes.entrySet()) {
            if (entry.getValue() != null && entry.getValue() == index) {
                voters.add(entry.getKey());
            }
        }
        MapVoteTracker.record(map, voters);
    }
}
