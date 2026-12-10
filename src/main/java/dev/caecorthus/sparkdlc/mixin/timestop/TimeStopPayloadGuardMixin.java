package dev.caecorthus.sparkdlc.mixin.timestop;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.net.policy.GeneratedPayloadPolicy;
import dev.caecorthus.sparkdlc.timestop.TimeStopService;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.impl.networking.server.ServerPlayNetworkAddon;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Security guard: a player frozen by a time stop can't fire, stab, buy or use a role skill. Its own client already
 * reads every key as released for the whole stop; this drops, on the server thread while the sender is frozen, the
 * payloads a stun drops (the STUN column of {@code config/payload-policy/actions.tsv}: Wathe's lethal actions and shop
 * and every known role-skill payload; UI-only payloads stay allowed). Same seam as the stun guards
 * ({@code ControlExpertStunPayloadGuardMixin}, {@code EngineerStunPayloadGuardMixin}); the wrappers chain, and every
 * other payload is scheduled unchanged.
 * 安全闸门：被时停冻结的玩家不能开枪、捅刀、购买或使用职业技能。其客户端在整个时停期间已把所有按键读作未按下；这里在发送者
 * 被冻结期间于服务端主线程丢弃眩晕会丢弃的数据包（{@code config/payload-policy/actions.tsv} 的 STUN 列：Wathe 的致命行为与商店，
 * 以及所有已知的职业技能数据包；仅界面用途的数据包仍放行）。与各定身闸门使用同一接缝（{@code ControlExpertStunPayloadGuardMixin}、
 * {@code EngineerStunPayloadGuardMixin}），各包装串联，其他数据包原样调度。
 *
 * <p>A player a registered hold rule holds is treated the same ({@code TimeStopService#isHeld}, 2026-12-09).
 * 被已登记的定身规则定住的玩家同样处理（{@code TimeStopService#isHeld}，2026-12-09）。</p>
 */
@Mixin(value = ServerPlayNetworkAddon.class, remap = false)
public abstract class TimeStopPayloadGuardMixin {
    @Shadow
    @Final
    private ServerPlayNetworking.Context context;

    @WrapOperation(
            method = "receive(Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$PlayPayloadHandler;"
                    + "Lnet/minecraft/network/packet/CustomPayload;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;execute(Ljava/lang/Runnable;)V")
    )
    private void sparkdlc$dropFrozenPlayerPayload(
            MinecraftServer server,
            Runnable handler,
            Operation<Void> original,
            @Local(argsOnly = true) CustomPayload payload
    ) {
        Identifier payloadId = payload == null || payload.getId() == null ? null : payload.getId().id();
        if (payloadId == null || !GeneratedPayloadPolicy.STUN.contains(payloadId)) {
            original.call(server, handler);
            return;
        }
        original.call(server, (Runnable) () -> {
            if (!TimeStopService.isHeld(context.player())) {
                handler.run();
            }
        });
    }
}
