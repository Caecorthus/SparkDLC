package dev.caecorthus.sparkdlc.mixin.item.handcuffs;

import dev.caecorthus.sparkdlc.item.handcuffs.Handcuffs;
import dev.doctor4t.wathe.util.NoteEditPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cuffed hands write no note (Handcuffs, owner 2026-12-16). Wathe's note screen is a plain screen opened by the item's
 * use, so one left open when the cuffs went on still sends its text; Wathe's receiver (server thread) stores it
 * unchecked. The note stays as it was.
 * 被铐的双手写不了便条（手铐，所有者 2026-12-16）。Wathe 的便条界面是由使用物品打开的普通界面，戴上手铐时仍开着的界面照样发送
 * 文字；Wathe 的接收器（服务端线程）不加检查地保存。便条保持不变。
 */
@Mixin(NoteEditPayload.Receiver.class)
public abstract class NoteEditHandcuffsMixin {
    @Inject(method = "receive(Ldev/doctor4t/wathe/util/NoteEditPayload;"
            + "Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At("HEAD"), cancellable = true)
    private void sparkdlc$refuseCuffedNote(NoteEditPayload payload, ServerPlayNetworking.Context context,
                                           CallbackInfo ci) {
        if (Handcuffs.isCuffed(context.player())) {
            ci.cancel();
        }
    }
}
