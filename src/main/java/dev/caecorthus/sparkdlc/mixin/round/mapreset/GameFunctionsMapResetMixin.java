package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.round.mapcontrol.LegacyMapMode;
import dev.caecorthus.sparkdlc.round.mapreset.LobbyMapReset;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.MapEffect;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.List;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps Wathe's vote and round logic while Slime owns arena reset and lifetime.
 * 保留原有投票和对局流程，地图恢复与副本生命周期交由 Slime 后端。
 */
@Mixin(value = GameFunctions.class, remap = false)
public abstract class GameFunctionsMapResetMixin {
    @Inject(
            method = "startGame(Lnet/minecraft/server/world/ServerWorld;Ldev/doctor4t/wathe/api/GameMode;Ldev/doctor4t/wathe/api/MapEffect;I)V",
            at = @At("HEAD"), cancellable = true
    )
    private static void sparkdlc$prepareArenaBeforeStart(ServerWorld world, GameMode mode,
                                                       MapEffect effect, int time, CallbackInfo ci) {
        if (LegacyMapMode.enabled(world)) {
            // Old rounds: the original lobby reset flow starts the round in this very world. / 旧版开局：原来的大厅重置流程直接在本世界开局。
            if (LobbyMapReset.interceptStart(world, mode, effect, time)) ci.cancel();
            return;
        }
        if (SlimeMaps.interceptStart(world, mode, effect, time)) ci.cancel();
    }

    @WrapMethod(method = "initializeGame")
    private static void sparkdlc$transferOnlyUnderBlackFade(ServerWorld world, Operation<Void> original) {
        if (LegacyMapMode.enabled(world) || !SlimeMaps.interceptInitialize(world)) original.call(world);
    }

    @Inject(method = "finalizeVoting", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$prepareSelectedMap(ServerWorld world, Identifier dimension, CallbackInfo ci) {
        if (LegacyMapMode.enabled(world)) return;
        SlimeMaps.selected(world.getServer(), dimension);
        ci.cancel();
    }

    @Inject(method = "getReadyPlayerList", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$useLobbyRoster(ServerWorld world, CallbackInfoReturnable<List<ServerPlayerEntity>> cir) {
        if (LegacyMapMode.enabled(world)) return;
        List<ServerPlayerEntity> roster = SlimeMaps.lockedStartPlayers(world);
        if (roster != null) {
            cir.setReturnValue(roster);
            return;
        }
        // The vanilla roster counts everyone in the ready area who is not a spectator. A tool user standing
        // there — the membership covers the whole loading window before the copy is ready — is configuring
        // maps, not joining the round: dealing them in would rip them out of the editing session.
        // 原版名单计入准备区内所有非旁观玩家。站在那里的工具用户——成员资格覆盖副本就绪前的整个加载窗口——
        // 是在配置地图而不是加入比赛：把他们发牌进局会把他们从编辑会话中拽走。
        var readyArea = MapVariablesWorldComponent.KEY.get(world).getReadyArea();
        if (readyArea == null) return;
        List<ServerPlayerEntity> filtered = new java.util.ArrayList<>();
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (!readyArea.contains(player.getPos()) || player.isSpectator() || player.isCreative()) continue;
            if (dev.caecorthus.sparkdlc.round.mapreset.VoteParticipation.isToolUser(player)) continue;
            filtered.add(player);
        }
        cir.setReturnValue(filtered);
    }

    /**
     * The ready count feeds Wathe's auto-start countdown and the minimum-player gate of a manual start. A tool
     * user standing in the ready area is configuring the maps, not joining the round: without this filter one
     * editor alone in the lobby could arm the countdown and be dealt into a match.
     * 就绪计数驱动 Wathe 的自动开局倒计时与手动开局的最低人数门槛。站在准备区里的工具用户在配置地图而
     * 不是在加入比赛：没有这个过滤器，一名独自在大厅的编辑者就能武装倒计时并被发牌进局。
     */
    @Inject(method = "getReadyPlayerCount", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$excludeToolUsersFromReadyCount(net.minecraft.world.World world, CallbackInfoReturnable<Integer> cir) {
        if (LegacyMapMode.enabled(world)) return;
        var areas = MapVariablesWorldComponent.KEY.get(world);
        var readyArea = areas.getReadyArea();
        if (readyArea == null) {
            cir.setReturnValue(0);
            return;
        }
        int count = 0;
        for (net.minecraft.entity.player.PlayerEntity player : world.getPlayers()) {
            if (!readyArea.contains(player.getPos()) || player.isSpectator() || player.isCreative()) continue;
            if (player instanceof ServerPlayerEntity serverPlayer
                    && dev.caecorthus.sparkdlc.round.mapreset.VoteParticipation.isToolUser(serverPlayer)) continue;
            count++;
        }
        cir.setReturnValue(count);
    }

    @WrapOperation(method = "baseInitialize", at = @At(value = "INVOKE",
            target = "Ldev/doctor4t/wathe/cca/MapVariablesWorldComponent;getPlayAreaOffset()Lnet/minecraft/util/math/Vec3i;", remap = true))
    private static Vec3i sparkdlc$keepAbsoluteEntryPoint(MapVariablesWorldComponent variables, Operation<Vec3i> original,
                                                        ServerWorld world) {
        if (LegacyMapMode.enabled(world)) return original.call(variables);
        return SlimeMaps.lockedStartPlayers(world) == null ? original.call(variables) : null;
    }

    @WrapMethod(method = "stopGame")
    private static void sparkdlc$stopArenaFromSharedLobby(ServerWorld world, Operation<Void> original) {
        if (LegacyMapMode.enabled(world)) original.call(world);
        else if (!SlimeMaps.cancelBoarding(world)) original.call(SlimeMaps.roundCommandWorld(world));
    }

    @WrapMethod(method = "tryResetTrain")
    private static boolean sparkdlc$useCleanSlimeArena(ServerWorld world, Operation<Boolean> original) {
        if (LegacyMapMode.enabled(world)) {
            // Old rounds: Wathe's own copy runs (narrowed below on a prepared world); the legacy reset's prepared
            // state is consumed after it.
            // 旧版开局：Wathe 自己的复制照常运行（已准备的世界上由下方缩小），结束后照旧消耗旧重置的“已准备”状态。
            boolean retry = original.call(world);
            LobbyMapReset.onWatheCopyFinished(world, retry);
            return retry;
        }
        // The one paste still let through on a managed world: the migration cleaning a legacy source before its
        // first capture (LegacyMapMigration.SourceReset).
        // 受管世界上唯一仍放行的粘贴：迁移在旧原图首次捕获前清理它（LegacyMapMigration.SourceReset）。
        if (!SlimeMaps.isManaged(world) || SlimeMaps.pastesLegacyReset()) return original.call(world);
        // The complete snapshot already contains the play area, scenery and entities. Never paste the old box.
        // 完整快照已经包含游玩区、外景和实体，避免旧复制路径覆盖已恢复的地图。
        return false;
    }

    /**
     * Old rounds only: on a world the lobby map reset has just prepared, Wathe's start-of-round copy is narrowed to
     * one probe block instead of copying the whole template a second time. Every template read of the copy is
     * narrowed alike, so its corners, offset and size stay consistent.
     * 仅旧版开局：在大厅地图重置刚准备好的世界上，Wathe 开局时的复制被缩小为一个探针方块，而不是把整个模板再复制一遍。
     * 复制中每次读取模板都同样缩小，角点、偏移与尺寸保持一致。
     */
    @WrapOperation(method = "tryResetTrain", at = @At(value = "INVOKE",
            target = "Ldev/doctor4t/wathe/cca/MapVariablesWorldComponent;getResetTemplateArea()Lnet/minecraft/util/math/Box;", remap = true))
    private static Box sparkdlc$narrowPreparedCopy(MapVariablesWorldComponent areas, Operation<Box> original,
                                                   ServerWorld world) {
        Box template = original.call(areas);
        return LegacyMapMode.enabled(world) ? LobbyMapReset.templateForWatheCopy(world, areas, template) : template;
    }

    @Inject(method = "teleportPlayer", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$routeSharedLobbyJoin(ServerPlayerEntity player, CallbackInfo ci) {
        if (LegacyMapMode.enabled(player.getServer())) return;
        SlimeMaps.joined(player);
        ci.cancel();
    }
}
