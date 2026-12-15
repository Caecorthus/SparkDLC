package dev.caecorthus.sparkdlc.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.caecorthus.sparkdlc.command.settings.ThirdFactionDividendCommand;
import dev.caecorthus.sparkdlc.component.WitchWorldComponent;
import dev.doctor4t.wathe.Wathe;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The mod's own ghost dividend branch of Wathe's game settings tree:
 * {@code /wathe gameSettings set roleDividend ghost <dividend>}. The node is grafted onto Wathe's own
 * {@code roleDividend} node (by {@code GameSettingsCommandThirdFactionMixin} while Wathe builds the tree), so Wathe's
 * permission requirement on the settings command still guards it, exactly like the third-faction dividend beside it.
 * 本模组为 Wathe 游戏设置树添加的幽灵除数分支：{@code /wathe gameSettings set roleDividend ghost <dividend>}。
 * 该节点由 {@code GameSettingsCommandThirdFactionMixin} 在 Wathe 构建命令树时挂到 Wathe 自己的 {@code roleDividend}
 * 节点下，因此与旁边的第三方阵营除数一样，仍受设置命令上 Wathe 权限要求的保护。
 */
public final class WatheGhostDividendCommand {
    private static final Logger LOGGER = LoggerFactory.getLogger("SparkDLC/WatheGhostDividendCommand");
    /** The permission node Wathe puts on its settings command root. / Wathe 放在其设置命令根节点上的权限节点。 */
    public static final String WATHE_PERMISSION = "wathe.command.gamesettings";

    private WatheGhostDividendCommand() {
    }

    /**
     * Adds {@code ghost <dividend>} under Wathe's {@code gameSettings set roleDividend}. Fails closed: when Wathe's
     * tree lacks a node it logs one WARN and adds nothing.
     * 在 Wathe 的 {@code gameSettings set roleDividend} 下添加 {@code ghost <dividend>}。失败即关闭：Wathe 命令树缺少节点时
     * 记录一条 WARN 并且不添加任何内容。
     *
     * @return whether the node was attached 是否已挂载
     */
    public static boolean attach(CommandDispatcher<ServerCommandSource> dispatcher) {
        CommandNode<ServerCommandSource> roleDividend = child(child(child(dispatcher.getRoot(),
                ThirdFactionDividendCommand.ROOT), ThirdFactionDividendCommand.SET),
                ThirdFactionDividendCommand.ROLE_DIVIDEND);
        if (roleDividend == null) {
            LOGGER.warn("Wathe's roleDividend node is missing; the ghost dividend command is not available. "
                    + "缺少 Wathe 的 roleDividend 节点，幽灵除数命令不可用。");
            return false;
        }
        roleDividend.addChild(node());
        return true;
    }

    /** The {@code ghost <dividend>} node, ready to hang under {@code roleDividend}. / 可挂到 {@code roleDividend} 下的 {@code ghost <dividend>} 节点。 */
    public static LiteralCommandNode<ServerCommandSource> node() {
        return CommandManager.literal("ghost")
                .then(CommandManager.argument("dividend", IntegerArgumentType.integer(1))
                        .executes(context -> setDividend(
                                context.getSource(),
                                IntegerArgumentType.getInteger(context, "dividend"))))
                .build();
    }

    /** The server's ghost dividend, which a map may override. / 服务器的幽灵除数，地图可以覆盖它。 */
    public static int dividend(MinecraftServer server) {
        return WitchWorldComponent.wraithSettingsStore(server).getWraithSettings().dividend();
    }

    private static int setDividend(ServerCommandSource source, int dividend) {
        return Wathe.executeSupporterCommand(source, () -> {
            WitchWorldComponent.wraithSettingsStore(source.getServer()).setWraithDividend(dividend);
            source.sendFeedback(() -> Text.translatable(
                    "command.sparkdlc.ghost_dividend.success", dividend), true);
        });
    }

    private static @Nullable CommandNode<ServerCommandSource> child(
            @Nullable CommandNode<ServerCommandSource> parent,
            String name
    ) {
        return parent == null ? null : parent.getChild(name);
    }
}
