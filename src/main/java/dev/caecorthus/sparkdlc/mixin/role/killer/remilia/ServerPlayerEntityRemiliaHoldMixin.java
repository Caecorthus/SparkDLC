package dev.caecorthus.sparkdlc.mixin.role.killer.remilia;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaConversionService;
import net.minecraft.entity.Entity;
import net.minecraft.network.message.SentMessage;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Holds the view of a player Remilia's kill marked, until they answer the servant question (owner 2026-12-12, "类似
 * 假死"): written like {@code ServerPlayerEntityLoneWalkerWatcherMixin}. Vanilla changes a spectator's camera in
 * several places (the sneak key in {@code tick}, a dead or removed target, {@code teleport}, {@code attack} on another
 * entity, {@code changeGameMode}); all of them end in {@code setCameraEntity}, so the requested entity is replaced
 * here: their corpse while it lies where it fell, otherwise themselves. Everyone else's argument is passed through
 * unchanged ({@link RemiliaConversionService#heldCamera}).
 * <p>The same player is sent no player chat meanwhile (owner 2026-12-16: "将无法看到聊天框"): every signed or unsigned
 * player line (public chat, {@code /msg}, {@code /me}, {@code /say}, {@code /teammsg}) reaches a recipient through
 * {@code sendChatMessage}, where vanilla already leaves out a client whose chat is switched off
 * ({@code acceptsChatMessage}); that answer is narrowed here, so the line is in no chat history of theirs either.
 * Only a line with a player as its sender ({@code SentMessage.Chat}) is withheld: the same commands run by the console,
 * a command block or a function pass here without one ({@code SentMessage.Profileless}) and still arrive, like the
 * system lines, which do not pass here at all. The client half hides the chat itself
 * ({@code RemiliaHeldChatMixin}).</p>
 * 把被蕾米莉亚的击杀标记的玩家的视角固定住，直到其答复是否成为仆从（所有者 2026-12-12，“类似假死”）：写法同
 * {@code ServerPlayerEntityLoneWalkerWatcherMixin}。原版在多处更换旁观者的镜头（{@code tick} 中的潜行键、目标死亡或被移除、
 * {@code teleport}、对别的实体 {@code attack}、{@code changeGameMode}）；它们最终都走 {@code setCameraEntity}，因此在这里替换
 * 所请求的实体：尸体仍躺在倒下之处时为尸体，否则为其自身。其他所有人的参数原样通过（{@link RemiliaConversionService#heldCamera}）。
 * <p>同一名玩家在此期间也收不到玩家聊天（所有者 2026-12-16：“将无法看到聊天框”）：每一条已签名或未签名的玩家发言（公共聊天、
 * {@code /msg}、{@code /me}、{@code /say}、{@code /teammsg}）都经 {@code sendChatMessage} 到达接收者，原版本就在这里跳过关闭了聊天的
 * 客户端（{@code acceptsChatMessage}）；这里收窄该结果，因此这些发言也不会进入他的聊天记录。只扣下以玩家为发送者的发言
 * （{@code SentMessage.Chat}）：由控制台、命令方块或函数执行的同样命令经过这里时没有发送者（{@code SentMessage.Profileless}），
 * 照常送达，与根本不经过这里的系统消息一样。聊天框本身由客户端部分隐藏（{@code RemiliaHeldChatMixin}）。</p>
 */
@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerEntityRemiliaHoldMixin {
    @ModifyVariable(method = "setCameraEntity", at = @At("HEAD"), argsOnly = true)
    private @Nullable Entity sparkdlc$holdRemiliaMarkedCamera(@Nullable Entity requested) {
        return RemiliaConversionService.heldCamera((ServerPlayerEntity) (Object) this, requested);
    }

    @ModifyExpressionValue(
            method = "sendChatMessage",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/server/network/ServerPlayerEntity;acceptsChatMessage()Z"))
    private boolean sparkdlc$withholdChatFromRemiliaMarked(boolean accepts,
            @Local(argsOnly = true) SentMessage message) {
        return accepts && !(message instanceof SentMessage.Chat
                && RemiliaConversionService.isCutOff((ServerPlayerEntity) (Object) this));
    }
}
