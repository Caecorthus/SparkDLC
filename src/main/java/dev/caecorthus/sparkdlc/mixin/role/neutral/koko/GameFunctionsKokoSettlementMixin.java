package dev.caecorthus.sparkdlc.mixin.role.neutral.koko;

import dev.caecorthus.sparkdlc.role.neutral.koko.KokoWinService;
import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawayWinScope;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * External seam (pinned Wathe {@code 1.5.6-spark-1.21.1}), owner spec 2026-12-13 ("泽渡可可现在不再会夺取胜利"): during the
 * Stowaway's {@link StowawayWinScope} around Wathe's win dispatch (the one scope for "inside the win check"), a Koko is
 * not alive for any caller in the win path, Schrödinger's Cat's seam, so she blocks no win (the witch faction's "only
 * witches alive", the Corrupt Cop's last-one-alive count, every solo neutral). Outside that scope the host answer is
 * untouched, so her stream, tasks, targeting and the round-end row keep her real living state. Server only.
 * 外部接缝（固定 Wathe {@code 1.5.6-spark-1.21.1}），所有者规格 2026-12-13（“泽渡可可现在不再会夺取胜利”）：在偷渡客的
 * {@link StowawayWinScope}（即“胜负判定内”的唯一作用域）包裹的 Wathe 胜负分发期间，可可对胜利路径上的所有调用者都不算存活，
 * 沿用薛定谔之猫的接缝，因此她不阻挡任何胜利（魔女阵营的“只剩魔女存活”、黑警的最后存活者计数、所有独自获胜的中立）。作用域之外
 * 保持宿主原判定，因此她的直播、任务、索敌与结算行仍看到真实存活状态。仅服务端。
 */
@Mixin(value = GameFunctions.class, remap = false)
public abstract class GameFunctionsKokoSettlementMixin {
    @Inject(method = "isPlayerPlayingAndAlive(Lnet/minecraft/entity/player/PlayerEntity;)Z", at = @At("HEAD"),
            cancellable = true, require = 1, allow = 1)
    private static void sparkdlc$kokoCountsAsDeadDuringWinCheck(
            PlayerEntity player,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (StowawayWinScope.isActive() && KokoWinService.isHiddenFromWinCheck(player)) {
            cir.setReturnValue(false);
        }
    }
}
