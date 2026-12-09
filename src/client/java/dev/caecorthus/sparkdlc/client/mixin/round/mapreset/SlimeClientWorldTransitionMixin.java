package dev.caecorthus.sparkdlc.client.mixin.round.mapreset;

import dev.caecorthus.sparkdlc.client.round.mapreset.SlimeTransitionClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.GameJoinS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRespawnS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public abstract class SlimeClientWorldTransitionMixin {
    private static final String FORCE_MAIN_THREAD = "Lnet/minecraft/network/NetworkThreadUtils;forceMainThread("
            + "Lnet/minecraft/network/packet/Packet;Lnet/minecraft/network/listener/PacketListener;"
            + "Lnet/minecraft/util/thread/ThreadExecutor;)V";

    @Inject(method = "onPlayerRespawn", at = @At(value = "INVOKE", target = FORCE_MAIN_THREAD, shift = At.Shift.AFTER))
    private void sparkdlc$captureOpaqueStart(PlayerRespawnS2CPacket packet, CallbackInfo ci) {
        SlimeTransitionClient.capture(packet.commonPlayerSpawnInfo().dimension());
    }

    @Inject(method = "onPlayerRespawn", at = @At("TAIL"))
    private void sparkdlc$carryStartFade(PlayerRespawnS2CPacket packet, CallbackInfo ci) {
        SlimeTransitionClient.restoreFade();
    }

    @Inject(method = "onGameJoin", at = @At(value = "INVOKE", target = FORCE_MAIN_THREAD, shift = At.Shift.AFTER))
    private void sparkdlc$clearPreviousConnection(GameJoinS2CPacket packet, CallbackInfo ci) {
        SlimeTransitionClient.reset();
    }
}
