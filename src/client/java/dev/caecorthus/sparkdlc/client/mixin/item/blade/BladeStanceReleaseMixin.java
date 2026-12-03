package dev.caecorthus.sparkdlc.client.mixin.item.blade;

import dev.caecorthus.sparkdlc.client.item.blade.BladeStanceClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The release of the use key, seen where it is really sent ({@code BladeStanceClient.onRelease}; body-health mode
 * only): at the {@code sendPacket} call of {@code stopUsingItem}, so behind every HEAD cancel of that method (Control
 * Expert stun, Seeker remote, Raven Form crow, M67, Last Escape), which send nothing and therefore raise nothing on
 * the server, and while the item use still runs on the client, so its hand, stack and age can be read. Reads only;
 * the packet and vanilla's own {@code stopUsingItem} follow unchanged.
 * 松开使用键——在它真正被发送的位置观察（{@code BladeStanceClient.onRelease}；仅部位血量模式）：位于 {@code stopUsingItem} 中
 * {@code sendPacket} 调用处，因此在该方法所有 HEAD 取消（控场专家眩晕、搜寻者遥控、化鸦乌鸦、M67、脱险）之后——它们不发送任何
 * 内容，服务端也就不会举起任何架势；此时客户端上的物品使用仍在进行，因此可以读取其所用的手、物品堆与已用时长。只读取状态；
 * 数据包与原版自身的 {@code stopUsingItem} 照常执行。
 */
@Mixin(ClientPlayerInteractionManager.class)
public abstract class BladeStanceReleaseMixin {
    @Inject(method = "stopUsingItem",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/network/ClientPlayNetworkHandler;sendPacket(Lnet/minecraft/network/packet/Packet;)V"))
    private void sparkdlc$expectStanceFromRelease(PlayerEntity player, CallbackInfo ci) {
        BladeStanceClient.onRelease(player);
    }
}
