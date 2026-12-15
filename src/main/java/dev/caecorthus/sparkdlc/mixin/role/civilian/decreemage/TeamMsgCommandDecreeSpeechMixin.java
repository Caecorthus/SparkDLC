package dev.caecorthus.sparkdlc.mixin.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComms;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeHands;
import dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerSpeech;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.network.message.SignedMessage;
import net.minecraft.scoreboard.Team;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.command.TeamMsgCommand;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 禁止发言, team messages: {@code /teammsg} and {@code /tm} deliver directly as well (see
 * {@link MessageCommandDecreeSpeechMixin}); a bound sender is refused where both end. Vanilla target, remap = true.
 * “禁止发言”的队伍消息部分：{@code /teammsg} 与 {@code /tm} 同样直接投递（见 {@link MessageCommandDecreeSpeechMixin}）；在两者共同的
 * 终点拒绝被约束的发送者。原版目标，remap = true。
 */
@Mixin(TeamMsgCommand.class)
public abstract class TeamMsgCommandDecreeSpeechMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$refuseDecreedTeamMessage(ServerCommandSource source, Entity entity, Team team,
                                                          List<ServerPlayerEntity> recipients, SignedMessage message,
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
