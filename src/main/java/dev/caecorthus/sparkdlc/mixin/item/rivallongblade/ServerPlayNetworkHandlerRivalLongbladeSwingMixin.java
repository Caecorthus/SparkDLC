package dev.caecorthus.sparkdlc.mixin.item.rivallongblade;

import dev.caecorthus.sparkdlc.role.neutral.rivalblades.combat.RivalBladeCombat;
import net.minecraft.network.packet.c2s.play.HandSwingC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The awakened longblade's air swing: a main-hand swing packet reaches {@link RivalBladeCombat#onSwing}, which keeps
 * the clash input, the step-3 lunge and the swing effects (it re-checks the held item and the duel state, and drops the
 * swing that follows a strike). TAIL, after vanilla forced the handling onto the server thread.
 * 觉醒长刀的空挥：主手挥手包交给 {@link RivalBladeCombat#onSwing}，由它处理拼刀输入、第 3 段突进与挥刀效果（它会重新检查手持
 * 物品与决斗状态，并丢弃出招之后的那一挥）。注入在 TAIL，此时原版已把处理切到服务端线程。
 */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPlayNetworkHandlerRivalLongbladeSwingMixin {
    @Shadow
    public ServerPlayerEntity player;

    @Inject(method = "onHandSwing", at = @At("TAIL"))
    private void sparkdlc$rivalLongbladeSwing(HandSwingC2SPacket packet, CallbackInfo ci) {
        if (packet.getHand() == Hand.MAIN_HAND) {
            RivalBladeCombat.onSwing(player);
        }
    }
}
