package dev.caecorthus.sparkdlc.mixin.role.neutral.lonewalker;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.LoneWalkerMomentManager;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.RefugeeComponent;
import net.minecraft.entity.Entity;
import net.minecraft.network.message.SentMessage;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Holds the view of a player killed during a Lone Walker Moment on the Lone Walker (owner 2026-12-11). Vanilla changes
 * a spectator's camera in several places (the sneak key in {@code tick}, a dead or removed target, {@code teleport},
 * {@code attack} on another entity, {@code changeGameMode}); all of them end in {@code setCameraEntity}, so the
 * requested entity is replaced here, once, and a request for the view already held sends nothing. Everyone else's
 * argument is passed through unchanged ({@link LoneWalkerMomentManager#heldCamera}).
 * 把在孤行者时刻中被杀的玩家的视角固定在孤行者身上（所有者 2026-12-11）。原版在多处更换旁观者的镜头（{@code tick} 中的潜行键、目标死亡
 * 或被移除、{@code teleport}、对别的实体 {@code attack}、{@code changeGameMode}）；它们最终都走 {@code setCameraEntity}，因此在这里
 * 统一替换所请求的实体，请求的若已是当前视角则不会发出任何包。其他所有人的参数原样通过（{@link LoneWalkerMomentManager#heldCamera}）。
 */
@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerEntityLoneWalkerWatcherMixin {
    @ModifyVariable(method = "setCameraEntity", at = @At("HEAD"), argsOnly = true)
    private @Nullable Entity sparkdlc$holdLoneWalkerMomentCamera(@Nullable Entity requested) {
        return LoneWalkerMomentManager.heldCamera((ServerPlayerEntity) (Object) this, requested);
    }

    // Per recipient, including private messages. Keep the console and other chat restrictions intact.
    // 逐接收者过滤，包括私聊。保留控制台消息和其他聊天限制。
    @ModifyExpressionValue(method = "sendChatMessage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerPlayerEntity;acceptsChatMessage()Z"))
    private boolean sparkdlc$filterMomentChat(boolean accepts, @Local(argsOnly = true) SentMessage message) {
        return accepts && !(message instanceof SentMessage.Chat chat && RefugeeComponent.blocksDeadChat(
                (ServerPlayerEntity) (Object) this, chat.message().getSender()));
    }
}
