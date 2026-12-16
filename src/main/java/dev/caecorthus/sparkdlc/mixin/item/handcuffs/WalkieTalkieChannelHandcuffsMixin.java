package dev.caecorthus.sparkdlc.mixin.item.handcuffs;

import dev.caecorthus.sparkdlc.item.handcuffs.Handcuffs;
import dev.doctor4t.wathe.util.WalkieTalkieChannelPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cuffed hands retune no walkie-talkie (Handcuffs, owner 2026-12-16). Wathe's channel screen is a plain screen opened
 * by the item's use, so one left open when the cuffs went on still sends its clicks; Wathe's receiver (server thread)
 * checks only the spectator and the held radio. The channel stays as it was.
 * 被铐的双手不能调对讲机频道（手铐，所有者 2026-12-16）。Wathe 的频道界面是由使用物品打开的普通界面，戴上手铐时仍开着的界面照样
 * 发送点击；Wathe 的接收器（服务端线程）只检查旁观者与手中的对讲机。频道保持不变。
 */
@Mixin(WalkieTalkieChannelPayload.Receiver.class)
public abstract class WalkieTalkieChannelHandcuffsMixin {
    @Inject(method = "receive(Ldev/doctor4t/wathe/util/WalkieTalkieChannelPayload;"
            + "Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At("HEAD"), cancellable = true)
    private void sparkdlc$refuseCuffedRetune(WalkieTalkieChannelPayload payload, ServerPlayNetworking.Context context,
                                             CallbackInfo ci) {
        if (Handcuffs.isCuffed(context.player())) {
            ci.cancel();
        }
    }
}
