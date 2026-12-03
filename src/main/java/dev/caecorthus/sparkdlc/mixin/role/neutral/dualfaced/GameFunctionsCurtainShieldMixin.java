package dev.caecorthus.sparkdlc.mixin.role.neutral.dualfaced;

import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedService;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Same non-forced, non-piercing gate as Wathe's psycho armour. In the kill of a hit on the body-health pool that the
 * shields have already answered ({@code attack.api.AttackScope}) it spends nothing: one ask per hit.
 * 与疯魔护盾共用非强制、非穿透入口。在部位血量池上一次护盾已作过答的受击的击杀中（{@code attack.api.AttackScope}）它不消耗任何
 * 东西：每次受击只问一次。 */
@Mixin(value = GameFunctions.class, remap = false)
public abstract class GameFunctionsCurtainShieldMixin {
    @Inject(method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At(value = "INVOKE", target = "Ldev/doctor4t/wathe/cca/PlayerPsychoComponent;getPsychoTicks()I", ordinal = 0),
            cancellable = true, require = 1, allow = 1)
    private static void sparkdlc$absorbCurtainHit(ServerPlayerEntity victim, boolean spawnBody,
            @Nullable ServerPlayerEntity killer, Identifier reason, boolean force, CallbackInfo ci) {
        if (!force && !AttackScope.answered(victim, AttackScope.Stage.SHIELDS)
                && DualFacedService.absorbCurtainHit(victim, killer, reason)) ci.cancel();
    }
}
