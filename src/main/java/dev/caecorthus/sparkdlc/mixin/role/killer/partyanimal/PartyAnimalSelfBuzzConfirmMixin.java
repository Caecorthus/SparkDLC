package dev.caecorthus.sparkdlc.mixin.role.killer.partyanimal;

import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartyAnimalSelfBuzz;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.packet.PartyAnimalBuzzC2SPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Holds the Party Animal's voice change on herself for a confirm (owner 2026-12-14): at the HEAD of NoellesRoles'
 * {@code noellesroles:party_animal_buzz} receiver, a press that would take its self branch is dropped and the client is
 * asked instead ({@link PartyAnimalSelfBuzz#holdForConfirm}); 是 runs the branch through
 * {@link PartyAnimalSelfBuzz#confirm}. Every other press (a mark, a release, a refused press) runs the receiver and its
 * other guards unchanged. Listed after the faction and trait guards on the same receiver, and its own gate repeats
 * theirs, so a press they refuse never opens the screen.
 * 让派对狂对自己变声先经确认（所有者 2026-12-14）：在 NoellesRoles {@code noellesroles:party_animal_buzz} 接收器的 HEAD，
 * 将走自身分支的按键作废并改为询问客户端（{@link PartyAnimalSelfBuzz#holdForConfirm}）；选“是”经
 * {@link PartyAnimalSelfBuzz#confirm} 执行该分支。其余按键（标记、释放、被拒绝的按键）照常运行接收器及其他守卫。
 * 在配置中排在同一接收器的阵营与词条守卫之后，且自身门槛重复了它们的判断，因此被它们拒绝的按键绝不会打开界面。
 */
@Mixin(value = Noellesroles.class, remap = false)
public abstract class PartyAnimalSelfBuzzConfirmMixin {
    @Inject(
            method = "lambda$registerPackets$13(Lorg/agmas/noellesroles/packet/PartyAnimalBuzzC2SPacket;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 1,
            remap = false
    )
    private static void sparkdlc$holdSelfBuzzForConfirm(
            PartyAnimalBuzzC2SPacket payload,
            ServerPlayNetworking.Context context,
            CallbackInfo ci
    ) {
        if (PartyAnimalSelfBuzz.holdForConfirm(context.player(), payload.targetPlayer())) {
            ci.cancel();
        }
    }
}
