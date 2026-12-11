package dev.caecorthus.sparkdlc.mapedit;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import dev.caecorthus.sparkdlc.command.SparkDlcPermissions;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

/**
 * The {@code /sparkdlc map edit} entry of the map editor. The class deliberately registers only its own subtree
 * under the shared {@code sparkdlc} root: Brigadier merges same-named root literals, so the map-management agent's
 * root and this subtree meet in one tree without either side ordering after the other. The permission node is the
 * administrator node of every other map tool; the protocol re-checks it on every packet.
 * <p>
 * 地图编辑器的 {@code /sparkdlc map edit} 入口。本类刻意只把自己这棵子树注册到共享的 {@code sparkdlc} 根下：Brigadier 会合并
 * 同名根 literal，因此地图管理代理的根与子树在此汇合为一棵树，任何一方都不需要排在另一方之后。权限节点与其他地图工具同为管理员
 * 节点；协议在每个数据包上重新校验它。
 */
public final class MapEditCommand {
    private static final String KEY_PREFIX = "commands.sparkdlc.mapedit.";

    private MapEditCommand() {
    }

    /**
     * Registers the {@code map edit} subtree for the shared {@code /sparkdlc} root. Called by the command
     * coordinator from the one command hub.
     * 为共享的 {@code /sparkdlc} 根注册 {@code map edit} 子树。由命令协调方在唯一的命令注册中心调用。
     */
    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("sparkdlc")
                .then(CommandManager.literal("map")
                        .then(CommandManager.literal("edit")
                                .requires(SparkDlcPermissions.admin())
                                .executes(context -> openEditor(context.getSource())))));
    }

    private static int openEditor(ServerCommandSource source) {
        ServerPlayerEntity player = source.getPlayer();
        if (player == null) {
            source.sendError(Text.translatableWithFallback(KEY_PREFIX + "players_only",
                    "Only a player can open the map editor"));
            return 0;
        }
        MapEditService.openEditorScreen(player);
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "opening",
                "Opening the map editor"), false);
        return Command.SINGLE_SUCCESS;
    }
}
