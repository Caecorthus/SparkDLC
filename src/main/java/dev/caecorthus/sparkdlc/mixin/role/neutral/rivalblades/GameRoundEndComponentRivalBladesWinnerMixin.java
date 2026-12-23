package dev.caecorthus.sparkdlc.mixin.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.component.FactionRoundEndComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesFactions;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.UUID;

/**
 * External seam (pinned Wathe {@code 1.5.6-spark-1.21.1}), the Stowaway's seam: a Rival Blades who won its duel and
 * picked a non-killer side wins with that side (the killer pick is a real Killer and needs
 * nothing here). Every writer of the round-end rows ends in {@code sync()}, so the rows are completed at its HEAD on
 * the server from the duel table ({@link RivalBladesFactions#completeRoundEndRows}), and a Rival Blades row then
 * decides {@code didWin} by its own flag. Priority 510: after the Stowaway's (500), before the faction core's and the
 * traits' HEADs on {@code didWin}. Server only: the client component has no server and only reads the synced rows.
 * 外部接缝（固定 Wathe {@code 1.5.6-spark-1.21.1}），与偷渡客相同的接缝：赢下决斗并选择杀手以外阵营的对立双刃随该方获胜
 * （选择杀手者已是真正的杀手，此处无需处理）。所有结算行写入方都以 {@code sync()} 结束，因此在服务端于其 HEAD
 * 按决斗表补全结算行（{@link RivalBladesFactions#completeRoundEndRows}），对立双刃行的 {@code didWin} 随后由该行自身的标记
 * 决定。优先级 510：在偷渡客（500）之后、阵营核心与天赋在 {@code didWin} 上的 HEAD 之前。仅服务端：客户端组件没有服务器，
 * 只读取已同步的行。
 */
@Mixin(value = GameRoundEndComponent.class, remap = false, priority = 510)
public abstract class GameRoundEndComponentRivalBladesWinnerMixin {
    @Shadow
    @Final
    private List<GameRoundEndComponent.RoundEndData> players;

    @Shadow
    private GameFunctions.WinStatus winStatus;

    @Shadow
    @Final
    private MinecraftServer server;

    @Inject(method = "sync", at = @At("HEAD"), require = 1, allow = 1)
    private void sparkdlc$rivalBladesWinnersJoinTheWin(CallbackInfo ci) {
        if (server != null) {
            RivalBladesFactions.completeRoundEndRows(server.getWorlds(), players, winStatus,
                    FactionRoundEndComponent.KEY.get(server.getScoreboard()).getWinningFaction());
        }
    }

    @Inject(method = "didWin", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void sparkdlc$rivalBladesRowDecidesItsOwnWin(UUID uuid, CallbackInfoReturnable<Boolean> cir) {
        if (winStatus == GameFunctions.WinStatus.NONE) {
            return;
        }
        for (GameRoundEndComponent.RoundEndData row : players) {
            if (row.player().getId().equals(uuid)) {
                if (RivalBladesRules.ROLE_ID.equals(row.role())) {
                    cir.setReturnValue(row.isWinner());
                }
                return;
            }
        }
    }
}
