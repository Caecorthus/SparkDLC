package dev.caecorthus.sparkdlc.mixin.item.staticrope;

import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeService;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player clipped onto a static rope with the power ascender hangs in the air for up to 30 s, which vanilla's
 * "flying is not enabled" check would kick after 80 ticks on a server without {@code allow-flight}. While clipped, the
 * floating counter is held at zero before each check, so the count starts afresh once the player lets go; the check is
 * unchanged for everyone else.
 * 用动力爬绳器扣在静力绳上的玩家最多悬空 30 秒；在未开启 {@code allow-flight} 的服务器上，原版的“未启用飞行”检查会在 80 刻后
 * 将其踢出。扣绳期间在每次检查前把悬空计数归零，松开后从零重新计数；其他玩家仍按原检查处理。
 */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPlayNetworkHandlerStaticRopeMixin {
    @Shadow
    public ServerPlayerEntity player;

    @Shadow
    private int floatingTicks;

    @Inject(method = "tick", at = @At("HEAD"))
    private void sparkdlc$noFloatingKickOnRope(CallbackInfo ci) {
        if (StaticRopeService.isClipped(player)) {
            floatingTicks = 0;
        }
    }
}
