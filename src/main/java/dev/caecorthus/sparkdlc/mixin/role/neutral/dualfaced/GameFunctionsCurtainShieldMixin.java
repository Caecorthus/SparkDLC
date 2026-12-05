package dev.caecorthus.sparkdlc.mixin.role.neutral.dualfaced;

import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedService;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The curtain shield's classic kill hook, at the same non-forced, non-piercing gate as Wathe's psycho armour (the
 * step's first {@code getPsychoTicks()}): the shield's rule ({@code DualFacedService.answerCurtainHit}) asked through
 * the classic adapter ({@link ClassicProtection}), which stands down in the kill of an attack already answered and
 * spends the attack's one pierce budget.
 * 谢幕护盾在原模式下的击杀钩子，与疯魔护盾共用非强制、非穿甲入口（该结算点第一次 {@code getPsychoTicks()}）：经原模式适配器
 * （{@link ClassicProtection}）询问护盾规则（{@code DualFacedService.answerCurtainHit}），适配器会在已作答攻击的击杀中让位，并花费
 * 这次攻击唯一的穿透额度。 */
@Mixin(value = GameFunctions.class, remap = false)
public abstract class GameFunctionsCurtainShieldMixin {
    @Inject(method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At(value = "INVOKE", target = "Ldev/doctor4t/wathe/cca/PlayerPsychoComponent;getPsychoTicks()I", ordinal = 0),
            cancellable = true, require = 1, allow = 1)
    private static void sparkdlc$absorbCurtainHit(ServerPlayerEntity victim, boolean spawnBody,
            @Nullable ServerPlayerEntity killer, Identifier reason, boolean force, CallbackInfo ci) {
        if (ClassicProtection.cancels(DualFacedService.CURTAIN_SHIELD_PROTECTION, victim, killer, reason)) ci.cancel();
    }
}
