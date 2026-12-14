package dev.caecorthus.sparkdlc.mixin.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComms;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeHands;
import dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerSpeech;
import java.util.Collection;
import net.minecraft.network.message.SignedMessage;
import net.minecraft.server.command.MessageCommand;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 禁止发言, private messages: {@code /msg}, {@code /tell} and {@code /w} deliver to their targets directly, past
 * Fabric's {@code ALLOW_COMMAND_MESSAGE} (which the chat gate in {@code SparkDLC} uses for {@code /me} and
 * {@code /say}), so a bound sender is refused here, where the three end (vanilla target, remap = true). A source
 * that is no player (console, command block) is never refused.
 * “禁止发言”的私聊部分：{@code /msg}、{@code /tell} 与 {@code /w} 直接投递给目标，不经过 Fabric 的
 * {@code ALLOW_COMMAND_MESSAGE}（{@code SparkDLC} 中的聊天门槛用它处理 {@code /me} 与 {@code /say}），因此在三者共同的终点拒绝
 * 被约束的发送者（原版目标，remap = true）。不是玩家的来源（控制台、命令方块）永不拒绝。
 */
@Mixin(MessageCommand.class)
public abstract class MessageCommandDecreeSpeechMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$refuseDecreedWhisper(ServerCommandSource source,
                                                      Collection<ServerPlayerEntity> targets, SignedMessage message,
                                                      CallbackInfo ci) {
        // The living Cat Killer is muted here too (its chat gate sits on ALLOW_COMMAND_MESSAGE, which this delivery
        // skips), and so is a participant of a self-select opening (owner 2026-12-14: nobody writes to anybody while
        // the killers pick). Only the first refusal tells the sender.
        // 存活的猫娘杀手也在此被禁言（其聊天门槛位于 ALLOW_COMMAND_MESSAGE，此投递不经过它），自选局开局阶段的参与者同样如此
        // （所有者 2026-12-14：杀手自选期间任何人都不能给任何人发消息）。只有第一个拒绝会提示发送者。
        ServerPlayerEntity sender = source.getPlayer();
        if (DecreeHands.refusesText(sender) || sender != null
                && !CatKillerSpeech.mayUseText(sender)
                || SelfSelectComms.refusesPublicText(sender)) {
            ci.cancel();
        }
    }
}
