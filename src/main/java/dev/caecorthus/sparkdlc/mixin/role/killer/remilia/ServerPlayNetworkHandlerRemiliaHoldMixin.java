package dev.caecorthus.sparkdlc.mixin.role.killer.remilia;

import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaConversionService;
import net.minecraft.network.packet.c2s.play.SpectatorTeleportC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player held by Remilia's mark is a dead spectator: vanilla would teleport them to any entity on a spectator-menu
 * request, a free look elsewhere before the hold pulls them back. The request is dropped, injected right after
 * {@code NetworkThreadUtils.forceMainThread} like the feigning Fiend's guard, so it runs only on the server thread.
 * Additive; every other spectator is untouched.
 * 被蕾米莉亚的标记固定的玩家是死亡旁观者：原版会按旁观菜单请求把他传送到任意实体处，在固定把他拉回之前白看一眼别处。该请求被丢弃；
 * 与假死魔人的守卫一样注入在 {@code NetworkThreadUtils.forceMainThread} 之后，因此只在服务端线程运行。叠加式；其他旁观者不受影响。
 */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPlayNetworkHandlerRemiliaHoldMixin {
    @Shadow
    public ServerPlayerEntity player;

    @Inject(
            method = "onSpectatorTeleport",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/network/NetworkThreadUtils;forceMainThread(Lnet/minecraft/network/packet/Packet;"
                            + "Lnet/minecraft/network/listener/PacketListener;Lnet/minecraft/server/world/ServerWorld;)V",
                    shift = At.Shift.AFTER),
            cancellable = true
    )
    private void sparkdlc$blockRemiliaHeldSpectatorTeleport(SpectatorTeleportC2SPacket packet, CallbackInfo ci) {
        if (RemiliaConversionService.isHeld(player)) {
            ci.cancel();
        }
    }
}
