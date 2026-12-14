package dev.caecorthus.sparkdlc.mixin.faction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.faction.economy.FactionEconomyRules;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A death that a {@code KillRewardExemption} names pays no Wathe kill money to the killer (the first
 * {@code addToBalance} of {@code killPlayer}, 100 after {@code canUseKillerFeatures}); the faction core's own payment
 * for custom factions asks the same rules in {@code FactionKillRewardAdapter}. The living teammates' share and the
 * civilian-death pool (the second and third invokes) are untouched. Bookkeeping only.
 * <p>Its entry in the mixin config stands after {@code GameFunctionsBlackRavenWalletMixin} on purpose: a later wrap is
 * the outer one, so the exemption is asked before a disguised Black Raven's reward is routed to its stashed wallet.</p>
 * {@code KillRewardExemption} 指明的死亡不向击杀者支付 Wathe 的击杀奖金（{@code killPlayer} 中第一处 {@code addToBalance}，
 * 即 {@code canUseKillerFeatures} 之后的 100）；阵营核心给自定义阵营的那一笔在 {@code FactionKillRewardAdapter} 中询问同一组规则。
 * 存活队友的分成与平民死亡奖池（第二、第三处调用）不受影响。只做记账。
 * <p>它在 mixin 配置中的条目有意排在 {@code GameFunctionsBlackRavenWalletMixin} 之后：后应用的包裹在外层，因此会先询问豁免，
 * 再轮到把伪装黑羽鸦的奖励转入其存档钱包。</p>
 */
@Mixin(value = GameFunctions.class, remap = false)
public abstract class GameFunctionsKillRewardExemptionMixin {
    @WrapOperation(
            method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At(value = "INVOKE", target = "Ldev/doctor4t/wathe/cca/PlayerShopComponent;addToBalance(I)V",
                    ordinal = 0)
    )
    private static void sparkdlc$exemptDeathsPayNoKillMoney(PlayerShopComponent shop, int amount,
            Operation<Void> original, @Local(argsOnly = true, ordinal = 0) ServerPlayerEntity victim,
            @Local(argsOnly = true) Identifier deathReason) {
        if (!FactionEconomyRules.paysNoKillReward(victim, deathReason)) {
            original.call(shop, amount);
        }
    }
}
