package dev.caecorthus.sparkdlc.mixin.round.mapcontrol;

import dev.caecorthus.sparkdlc.round.mapcontrol.MapControl;
import net.minecraft.network.packet.c2s.common.CommonPongC2SPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerCommonNetworkHandler;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla receives pong on Netty. Queue it behind votes already received on the same connection.
 * 原版在网络线程接收回执。让它排在同一连接已收到的投票之后，在服务端线程处理。 */
@Mixin(ServerCommonNetworkHandler.class)
public abstract class MapVotePongMixin {
    @Shadow @Final protected MinecraftServer server;

    @Inject(method = "onPong", at = @At("HEAD"))
    private void sparkdlc$confirmBallot(CommonPongC2SPacket packet, CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayNetworkHandler handler) {
            server.execute(() -> MapControl.confirmBallot(handler, packet.getParameter()));
        }
    }
}
