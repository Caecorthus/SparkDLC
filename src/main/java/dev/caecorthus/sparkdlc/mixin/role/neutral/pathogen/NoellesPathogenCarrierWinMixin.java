package dev.caecorthus.sparkdlc.mixin.role.neutral.pathogen;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenMomentService;
import org.agmas.noellesroles.pathogen.InfectedPlayerComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * External seam (pinned NoellesRoles {@code 1.7.6-h1.5.6-spark}), owner 2026-12-14
 * (「胜利条件应该是让所有人感染商店买的病毒」): the Pathogen wins once every other living player carries the shop Virus, not
 * once they are merely infected. NoellesRoles' win listener {@code lambda$registerEvents$14} asks
 * {@code InfectedPlayerComponent.isInfected()} once, for each other living player of the Pathogen's loop; that one
 * answer becomes "carries the Virus, or is a Pathogen" ({@code PathogenMomentService.countsTowardWin}). Who the loop
 * asks about is untouched: the Black Raven is still skipped and Koko still counted by their own wraps of the alive
 * check before it. The original is still called, so any other wrap of this call keeps running. Selected by name only,
 * as the other wraps of this lambda; {@code require = 1} fails loading on a renumbered lambda. Server only.
 * 外部接缝（固定 NoellesRoles {@code 1.7.6-h1.5.6-spark}），所有者 2026-12-14（「胜利条件应该是让所有人感染商店买的病毒」）：
 * 其他存活玩家全部携带商店病毒时病原体才获胜，仅仅被感染不够。NoellesRoles 的胜利监听器 {@code lambda$registerEvents$14} 只调用一次
 * {@code InfectedPlayerComponent.isInfected()}，即病原体循环中对其他每名存活玩家的询问；这一个回答改为“携带病毒，或本身是病原体”
 * （{@code PathogenMomentService.countsTowardWin}）。循环询问谁不变：黑羽鸦仍被跳过、可可仍被计入，由它们各自对此前存活判断的
 * 包装决定。原调用仍会执行，因此对这一调用的其他包装照常运行。只按名称选择，与该 lambda 上的其他包装相同；lambda 重新编号时
 * {@code require = 1} 让加载失败。仅服务端。
 */
@Mixin(targets = "org.agmas.noellesroles.Noellesroles", remap = false)
public abstract class NoellesPathogenCarrierWinMixin {
    @WrapOperation(
            method = "lambda$registerEvents$14",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/agmas/noellesroles/pathogen/InfectedPlayerComponent;isInfected()Z"
            ),
            require = 1,
            allow = 1
    )
    private static boolean sparkdlc$pathogenWinNeedsTheVirus(InfectedPlayerComponent infected,
                                                             Operation<Boolean> original) {
        original.call(infected);
        return PathogenMomentService.countsTowardWin(infected);
    }
}
