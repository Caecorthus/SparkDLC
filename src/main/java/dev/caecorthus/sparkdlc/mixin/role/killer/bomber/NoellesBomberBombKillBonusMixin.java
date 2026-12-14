package dev.caecorthus.sparkdlc.mixin.role.killer.bomber;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.Noellesroles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * External seam (pinned NoellesRoles {@code 1.7.6-h1.5.6-spark}), owner 2026-12-14 (「定时炸弹击杀玩家奖励改为100金币」): a
 * timed-bomb kill pays the Bomber 100 in all, which is Wathe's own kill money, so NoellesRoles' extra +50 for a Bomber's
 * {@code noellesroles:bomb} kill is no longer paid (150 before). That +50 is the second {@code addToBalance} of its
 * {@code KillPlayer.AFTER} listener {@code lambda$registerEvents$16} (the first is the Serial Killer's target bonus);
 * the wrap skips it only for the bomb reason that branch is guarded by, so a renumbered call pays as before instead of
 * dropping another bounty. The carrier bounties after it (100, or 150 for a fall or an escape, when a carrier of
 * someone's bomb dies of anything else) are untouched. Bookkeeping only; server only.
 * 外部接缝（固定 NoellesRoles {@code 1.7.6-h1.5.6-spark}），所有者 2026-12-14（「定时炸弹击杀玩家奖励改为100金币」）：定时炸弹
 * 击杀一共付给炸弹客 100，即 Wathe 自己的击杀奖金，因此不再支付 NoellesRoles 给炸弹客 {@code noellesroles:bomb} 击杀的额外 +50
 * （此前共 150）。这笔 +50 是其 {@code KillPlayer.AFTER} 监听 {@code lambda$registerEvents$16} 中第二处 {@code addToBalance}
 * （第一处是连环杀手的目标奖励）；包装只在该分支所判断的炸弹死因下跳过它，因此调用被重新编号时照旧付款，而不会吞掉别的赏金。
 * 其后的携弹者赏金（带着某人炸弹的人死于其他原因时付 100，坠车或逃离付 150）不受影响。只做记账；仅服务端。
 */
@Mixin(value = Noellesroles.class, remap = false)
public abstract class NoellesBomberBombKillBonusMixin {
    @WrapOperation(
            method = "lambda$registerEvents$16",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/cca/PlayerShopComponent;addToBalance(I)V",
                    ordinal = 1
            ),
            require = 1,
            allow = 1
    )
    private static void sparkdlc$noExtraBombKillBonus(PlayerShopComponent shop, int amount, Operation<Void> original,
                                                      @Local(argsOnly = true) Identifier deathReason) {
        if (deathReason != Noellesroles.DEATH_REASON_BOMB) {
            original.call(shop, amount);
        }
    }
}
