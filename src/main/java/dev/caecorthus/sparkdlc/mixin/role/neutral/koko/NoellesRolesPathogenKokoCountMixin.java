package dev.caecorthus.sparkdlc.mixin.role.neutral.koko;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoWinService;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * External seam (pinned NoellesRoles {@code 1.7.6-h1.5.6-spark}), owner spec 2026-12-13 (「病原体让所有玩家感染上病毒后获胜」):
 * a Koko without the Virus still keeps the Pathogen's "every other living player carries the Virus" win waiting, although
 * {@code GameFunctionsKokoSettlementMixin} hides her from every other win check. Wraps only the per-player
 * {@code isPlayerPlayingAndAlive} check of that inner loop in the win listener {@code lambda$registerEvents$14}
 * (ordinal 3, the same call {@code NoellesRolesPathogenBlackRavenSettlementMixin} wraps) and opens
 * {@link KokoWinService#enterPathogenWinCount()} around it, so the settlement seam answers her real living state there.
 * Additive {@code @WrapOperation}, never {@code @Redirect}. Server only.
 * 外部接缝（固定 NoellesRoles {@code 1.7.6-h1.5.6-spark}），所有者规格 2026-12-13（「病原体让所有玩家感染上病毒后获胜」）：
 * 没有病毒的可可仍让病原体的“其他存活玩家全部携带病毒”胜利等待，尽管 {@code GameFunctionsKokoSettlementMixin} 在其他所有胜负判定中隐藏她。
 * 只包装胜利监听器 {@code lambda$registerEvents$14} 中该内层循环的逐人 {@code isPlayerPlayingAndAlive} 判断（序号 3，
 * 与 {@code NoellesRolesPathogenBlackRavenSettlementMixin} 包装的是同一调用），并在其外围打开
 * {@link KokoWinService#enterPathogenWinCount()}，使结算接缝在那里回答她真实的存活状态。叠加式 {@code @WrapOperation}，
 * 绝不使用 {@code @Redirect}。仅服务端。
 */
@Mixin(targets = "org.agmas.noellesroles.Noellesroles", remap = false)
public abstract class NoellesRolesPathogenKokoCountMixin {
    @WrapOperation(
            method = "lambda$registerEvents$14",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/game/GameFunctions;isPlayerPlayingAndAlive(Lnet/minecraft/entity/player/PlayerEntity;)Z",
                    ordinal = 3
            ),
            require = 1,
            allow = 1
    )
    private static boolean sparkdlc$pathogenWinCountsKoko(PlayerEntity player, Operation<Boolean> original) {
        boolean previous = KokoWinService.enterPathogenWinCount();
        try {
            return original.call(player);
        } finally {
            KokoWinService.exitPathogenWinCount(previous);
        }
    }
}
