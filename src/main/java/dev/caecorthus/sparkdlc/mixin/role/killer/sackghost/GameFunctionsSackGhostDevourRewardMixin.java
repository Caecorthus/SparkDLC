package dev.caecorthus.sparkdlc.mixin.role.killer.sackghost;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A soul devour pays its own price and nothing else (owner, 2026-12-09: "严格 +50"): Wathe's kill money for the
 * killer (the first {@code addToBalance} of {@code killPlayer}, 100 after {@code canUseKillerFeatures}) is not paid for
 * a death of {@code sparkdlc:soul_devour}; {@code SackGhostService} pays the 50 once the victim is dead. The living
 * teammates' share and the civilian-death pool (the second and third invokes) are untouched. Bookkeeping only.
 * 魂噬只付自己的价码（所有者 2026-12-09：“严格 +50”）：死因为 {@code sparkdlc:soul_devour} 时不支付 Wathe 给击杀者的击杀奖金
 * （{@code killPlayer} 中第一处 {@code addToBalance}，即 {@code canUseKillerFeatures} 之后的 100）；50 金币由
 * {@code SackGhostService} 在受害者确认死亡后支付。存活队友的分成与平民死亡奖池（第二、第三处调用）不受影响。只做记账。
 */
@Mixin(value = GameFunctions.class, remap = false)
public abstract class GameFunctionsSackGhostDevourRewardMixin {
    @WrapOperation(
            method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At(value = "INVOKE", target = "Ldev/doctor4t/wathe/cca/PlayerShopComponent;addToBalance(I)V",
                    ordinal = 0)
    )
    private static void sparkdlc$devourPaysItsOwnPrice(PlayerShopComponent shop, int amount, Operation<Void> original,
            @Local(argsOnly = true) Identifier deathReason) {
        if (!SackGhostRules.replacesKillMoney(deathReason)) {
            original.call(shop, amount);
        }
    }
}
