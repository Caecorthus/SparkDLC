package dev.caecorthus.sparkdlc.mixin.item.orafist;

import dev.caecorthus.sparkdlc.item.orafist.OraFistHold;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player bound by an Ora Fist rush is carried in front of the holder at the holder's height for up to 6 s, also
 * through the air (a holder who jumps or stands at an edge). Vanilla's "flying is not enabled" check would count that
 * as floating on a server without {@code allow-flight}. While bound, the floating counter is held at zero before each
 * check, so the count starts afresh once the rush ends; the check is unchanged for everyone else. (The static rope's
 * mixin, for the same reason.)
 * 被欧拉一拳连打绑定的玩家最多 6 秒被带在持有者前方、与持有者同高，也可能悬空（持有者跳起或站在边缘）。在未开启
 * {@code allow-flight} 的服务器上，原版的“未启用飞行”检查会把它记为悬空。绑定期间在每次检查前把悬空计数归零，连打结束后从零重新
 * 计数；其他玩家仍按原检查处理。（与静力绳的 mixin 出于同样的原因。）
 */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class OraFistNetworkHandlerMixin {
    @Shadow
    public ServerPlayerEntity player;

    @Shadow
    private int floatingTicks;

    @Inject(method = "tick", at = @At("HEAD"))
    private void sparkdlc$noFloatingKickWhileBound(CallbackInfo ci) {
        if (OraFistHold.isHeld(player)) {
            floatingTicks = 0;
        }
    }
}
