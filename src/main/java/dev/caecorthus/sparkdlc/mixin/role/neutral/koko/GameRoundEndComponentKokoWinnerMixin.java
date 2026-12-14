package dev.caecorthus.sparkdlc.mixin.role.neutral.koko;

import dev.caecorthus.sparkdlc.role.neutral.koko.KokoRules;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoWinService;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * External seam (pinned Wathe {@code 1.5.6-spark-1.21.1}), the Stowaway's and the Rival Blades' seam, owner spec
 * 2026-12-13 ("流量达标后跟随好人/杀手/魔女/嘉豪阵营获胜"): a Koko who reached her threshold and is alive at the round's end
 * wins with the civilians, the killers or Team Jiahao. Every writer of the round-end rows ends in {@code sync()}, so the
 * rows are completed at its HEAD on the server ({@link KokoWinService#completeRoundEndRows}), after the Team Jiahao
 * credit (injected before the same {@code sync()}), and a Koko row then decides {@code didWin} by its own flag (the
 * witch faction's win already names her through its co-winner rule). Priority 520: after the Stowaway's (500) and the
 * Rival Blades' (510), so winning Koko rows end up last; before the faction core's and the traits' HEADs on
 * {@code didWin}. Server only: the client component has no server and only reads the synced rows.
 * 外部接缝（固定 Wathe {@code 1.5.6-spark-1.21.1}），与偷渡客、对立双刃相同的接缝，所有者规格 2026-12-13（“流量达标后跟随
 * 好人/杀手/魔女/嘉豪阵营获胜”）：达到过阈值且对局结束时存活的可可随好人、杀手或嘉豪阵营获胜。所有结算行写入方都以
 * {@code sync()} 结束，因此在服务端于其 HEAD 补全结算行（{@link KokoWinService#completeRoundEndRows}），此时嘉豪阵营的计入
 * （注入在同一 {@code sync()} 之前）已经完成；可可行的 {@code didWin} 随后由该行自身的标记决定（魔女阵营的胜利已通过其共同赢家
 * 规则列出她）。优先级 520：在偷渡客（500）与对立双刃（510）之后，使获胜的可可行排在最后；在阵营核心与天赋在 {@code didWin}
 * 上的 HEAD 之前。仅服务端：客户端组件没有服务器，只读取已同步的行。
 */
@Mixin(value = GameRoundEndComponent.class, remap = false, priority = 520)
public abstract class GameRoundEndComponentKokoWinnerMixin {
    @Shadow
    @Final
    private List<GameRoundEndComponent.RoundEndData> players;

    @Shadow
    private GameFunctions.WinStatus winStatus;

    @Shadow
    @Final
    private MinecraftServer server;

    @Inject(method = "sync()V", at = @At("HEAD"), require = 1, allow = 1)
    private void sparkdlc$kokoJoinsTheWinningSide(CallbackInfo ci) {
        if (server != null) {
            KokoWinService.completeRoundEndRows(server, players, winStatus);
        }
    }

    @Inject(method = "didWin(Ljava/util/UUID;)Z", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void sparkdlc$kokoRowDecidesItsOwnWin(UUID uuid, CallbackInfoReturnable<Boolean> cir) {
        if (winStatus == GameFunctions.WinStatus.NONE) {
            return;
        }
        for (GameRoundEndComponent.RoundEndData row : players) {
            if (row.player().getId().equals(uuid)) {
                if (KokoRules.ROLE_ID.equals(row.role())) {
                    cir.setReturnValue(row.isWinner());
                }
                return;
            }
        }
    }
}
