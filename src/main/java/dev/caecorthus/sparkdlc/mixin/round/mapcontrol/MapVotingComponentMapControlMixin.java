package dev.caecorthus.sparkdlc.mixin.round.mapcontrol;

import dev.caecorthus.sparkdlc.round.mapcontrol.MapControl;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Keeps administrator-closed maps out of Wathe's map vote. {@code startVoting} fills {@code availableMaps} and
 * {@code unavailableMaps} from the map registry, then sizes the vote counts with {@code availableMaps.size()} (the
 * second {@code List.size} call of the method; the first counts players), then cancels the vote for an empty list or
 * finalizes a single map directly. Injecting just before that size call makes all three paths see the filtered list.
 * 让管理员关闭的地图不进入 Wathe 的地图投票。{@code startVoting} 先从地图注册表填好 {@code availableMaps} 与
 * {@code unavailableMaps}，再用 {@code availableMaps.size()}（方法中第二次 {@code List.size} 调用；第一次是统计玩家数）
 * 确定票数数组大小，随后在列表为空时取消投票、只有一张地图时直接定图。在这次 size 调用之前注入，使三条路径都看到过滤后的列表。
 */
@Mixin(value = MapVotingComponent.class, remap = false)
public abstract class MapVotingComponentMapControlMixin implements AutoSyncedComponent {
    @Shadow
    @Final
    private List<MapVotingComponent.VotingMapEntry> availableMaps;

    @Shadow
    @Final
    private List<MapVotingComponent.UnavailableMapEntry> unavailableMaps;

    @Shadow
    private MinecraftServer server;

    @Inject(method = "startVoting()V",
            at = @At(value = "INVOKE", target = "Ljava/util/List;size()I", ordinal = 1))
    private void sparkdlc$removeClosedMaps(CallbackInfo ci) {
        MapControl.removeClosedMaps(server, availableMaps, unavailableMaps);
        MapControl.applyVoteRules(availableMaps, unavailableMaps,
                dev.caecorthus.sparkdlc.round.mapreset.LobbyRules.recent(dev.caecorthus.sparkdlc.round.mapreset.LobbyRules.avoidRecent()),
                dev.caecorthus.sparkdlc.round.mapreset.LobbyRules.voteCandidates(), new java.util.Random());
    }

    @Unique
    private boolean sparkdlc$hasHiddenCandidate() {
        for (var map : availableMaps) {
            if (MapControl.hiddenFromVote(server, map.dimensionId())) return true;
        }
        return false;
    }

    // Ballots, counts and the roulette all reference list indices. Restart a changed ballot as a unit.
    // 选票、计票和轮盘共用候选下标。候选失效时重开投票，避免把旧票转给另一张地图。
    @Inject(method = "serverTick()V", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$refreshVote(CallbackInfo ci) {
        var vote = (MapVotingComponent) (Object) this;
        if (server == null || !vote.isVotingActive()) return;
        if (sparkdlc$hasHiddenCandidate()) {
            vote.reset();
            vote.startVoting();
            ci.cancel();
        } else if (unavailableMaps.removeIf(entry -> MapControl.hiddenFromVote(server, entry))) {
            vote.sync();
        }
    }

    @Inject(method = "castVote(Ljava/util/UUID;I)V", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$rejectStaleBallot(CallbackInfo ci) {
        if (server != null && ((MapVotingComponent) (Object) this).isVotingActive() && sparkdlc$hasHiddenCandidate()) ci.cancel();
    }

    /**
     * CCA can sync a saved vote to a joining player before the next tick. Send only a valid active ballot,
     * leaving the previous selection and the full save on the server.
     * 新玩家可能在下一次 tick 前收到旧投票。只同步有效的进行中投票，上次选图和完整存档留在服务端。
     */
    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        var vote = (MapVotingComponent) (Object) this;
        NbtCompound data = new NbtCompound();
        if (server != null && vote.isVotingActive() && !sparkdlc$hasHiddenCandidate()) {
            vote.writeToNbt(data, buf.getRegistryManager());
            data.remove("LastSelectedDimension");
            var unavailable = data.getList("UnavailableMaps", NbtElement.COMPOUND_TYPE);
            for (int i = unavailableMaps.size() - 1; i >= 0; i--) {
                if (MapControl.hiddenFromVote(server, unavailableMaps.get(i))) unavailable.remove(i);
            }
        } else {
            data.putInt("SelectedMapIndex", -1);
        }
        buf.writeNbt(data);
    }

    /** The lobby's vote length replaces Wathe's fixed 600 ticks. / 大厅投票时长替换 Wathe 固定的 600 tick。 */
    @org.spongepowered.asm.mixin.injection.ModifyConstant(method = {"startVoting()V", "endVoting()V", "onPlayerJoin()V"},
            constant = @org.spongepowered.asm.mixin.injection.Constant(intValue = 600))
    private int sparkdlc$voteLength(int original) {
        return dev.caecorthus.sparkdlc.round.mapreset.LobbyRules.voteTicks();
    }

    /** The lobby's fewest players replaces Wathe's fixed six. / 大厅最少人数替换 Wathe 固定的 6 人。 */
    @org.spongepowered.asm.mixin.injection.ModifyConstant(method = {"endVoting()V", "onPlayerJoin()V"},
            constant = @org.spongepowered.asm.mixin.injection.Constant(intValue = 6))
    private int sparkdlc$voteMinimum(int original) {
        return dev.caecorthus.sparkdlc.round.mapreset.LobbyRules.minPlayers();
    }
}
