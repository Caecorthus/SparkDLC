package dev.caecorthus.sparkdlc.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightService;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.command.CommandManager;

/**
 * {@code /sparkdlc loadOut} (every player, no permission node; owner 2026-12-05): opens the screen in which a
 * player composes the kit they start a team fight with. What may be chosen is decided by the server
 * ({@code TeamFightLoadouts}), and the choice is kept with the player.
 * {@code /sparkdlc loadOut}（所有玩家，无权限节点；所有者 2026-12-05）：打开让玩家编排团队战初始装备的界面。可选内容由服务端决定
 * （{@code TeamFightLoadouts}），所选配装随玩家保存。
 */
public final class LoadOutCommand {
    private LoadOutCommand() {
    }

    public static void register(LiteralCommandNode<ServerCommandSource> sparkdlc) {
        sparkdlc.addChild(CommandManager.literal("loadOut")
                .executes(context -> {
                    TeamFightService.openLoadout(context.getSource().getPlayerOrThrow());
                    return Command.SINGLE_SUCCESS;
                }).build());
    }
}
