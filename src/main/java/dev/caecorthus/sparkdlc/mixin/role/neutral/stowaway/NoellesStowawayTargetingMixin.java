package dev.caecorthus.sparkdlc.mixin.role.neutral.stowaway;

import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.packet.AssassinGuessRoleC2SPacket;
import org.agmas.noellesroles.packet.MorphC2SPacket;
import org.agmas.noellesroles.packet.SwapperC2SPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Verifies NoellesRoles' selected-player requests before they spend a skill or change a target.
 * 在 NoellesRoles 的选择玩家请求消耗技能或作用于目标之前校验。 */
@Mixin(value = Noellesroles.class, remap = false)
public abstract class NoellesStowawayTargetingMixin {
    @Inject(method = "lambda$registerPackets$4(Lorg/agmas/noellesroles/packet/SwapperC2SPacket;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$checkSwapTargets(SwapperC2SPacket payload, ServerPlayNetworking.Context context, CallbackInfo ci) {
        if (!DirectSkillTargeting.allows(context.player(), payload.player())
                || !DirectSkillTargeting.allows(context.player(), payload.player2())) ci.cancel();
    }

    @Inject(method = "lambda$registerPackets$0(Lorg/agmas/noellesroles/packet/MorphC2SPacket;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$checkMorphTarget(MorphC2SPacket payload, ServerPlayNetworking.Context context, CallbackInfo ci) {
        if (!DirectSkillTargeting.allows(context.player(), payload.player())) ci.cancel();
    }

    @Inject(method = "lambda$registerPackets$6(Lorg/agmas/noellesroles/packet/AssassinGuessRoleC2SPacket;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$checkAssassinTarget(AssassinGuessRoleC2SPacket payload, ServerPlayNetworking.Context context, CallbackInfo ci) {
        if (!DirectSkillTargeting.allows(context.player(), payload.targetPlayer(), DirectSkillTargeting.Selection.VERDICT)) {
            ci.cancel();
        }
    }
}
