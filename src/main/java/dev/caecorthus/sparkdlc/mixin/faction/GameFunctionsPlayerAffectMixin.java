package dev.caecorthus.sparkdlc.mixin.faction;

import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.faction.target.PlayerAffectGuard;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Applies the shared player-affect veto to every player-attributed Wathe death: the veto's classic kill hook (HEAD,
 * default priority 1000, its config entry the earliest of the immunity hooks at that priority), asking
 * {@code PlayerAffectGuard.answer} through the classic adapter.
 * 对所有可归因到玩家的 Wathe 死亡应用统一玩家影响否决：否决在原模式下的击杀钩子（HEAD，默认优先级 1000，在该优先级的免疫钩子中
 * 配置条目最早），经原模式适配器询问 {@code PlayerAffectGuard.answer}。
 */
@Mixin(value = GameFunctions.class, remap = false)
public abstract class GameFunctionsPlayerAffectMixin {
    @Inject(
            method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void sparkdlc$guardPlayerAttributedDeath(
            ServerPlayerEntity victim,
            boolean spawnBody,
            ServerPlayerEntity killer,
            Identifier deathReason,
            boolean force,
            CallbackInfo ci
    ) {
        if (ClassicProtection.cancels(PlayerAffectGuard.PROTECTION, victim, killer, deathReason)) {
            ci.cancel();
        }
    }
}
