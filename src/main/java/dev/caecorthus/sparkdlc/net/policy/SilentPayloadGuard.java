package dev.caecorthus.sparkdlc.net.policy;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/**
 * Fabric's receive wrappers select ids on Netty. Wrap only a match and keep even the sender lookup inside the
 * scheduled task: the server must judge the current lock in the same task as the handler, not at packet arrival.
 * Fabric 的 receive 包装器在 Netty 线程按 id 筛选。只包装命中的包，连发送者也要在调度的任务中获取：
 * 服务端必须在执行处理器的同一任务中判断当前是否锁定，而不是在收包时判断。
 */
public final class SilentPayloadGuard {
    private SilentPayloadGuard() {
    }

    public static Runnable unlessLocked(
            @Nullable CustomPayload payload, ServerPlayNetworking.Context context, Runnable handler,
            Predicate<Identifier> blocked, Predicate<ServerPlayerEntity> locked
    ) {
        CustomPayload.Id<?> type = payload == null ? null : payload.getId();
        if (type == null || type.id() == null || !blocked.test(type.id())) {
            return handler;
        }
        return () -> {
            if (!locked.test(context.player())) {
                handler.run();
            }
        };
    }
}
