package dev.caecorthus.sparkdlc.command.admin;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.caecorthus.sparkdlc.command.SparkDlcPermissions;
import dev.caecorthus.sparkdlc.gamemode.OpeningAnimation;
import dev.caecorthus.sparkdlc.round.mapcontrol.MapControl;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;

/**
 * {@code /sparkdlc openingAnimation [on|off]}: shows or changes the server-wide opening animation switch. While off,
 * the round-start faction preview (the boarding platform animation and the 15 s hold behind it) is skipped, so a
 * round starts straight away after the deal; role picks and the self-select sheet are unchanged. The setting is saved
 * with the world and applies from the next round start. Feedback uses translation keys with English fallbacks so
 * dedicated-server consoles stay readable.
 * {@code /sparkdlc openingAnimation [on|off]}：查看或修改全服开场动画开关。关闭时跳过开局阵容展示过场（登车站台动画及其后的
 * 15 秒等待），发牌后直接开局；选角与自选界面不变。设置随存档保存，从下一局开局起生效。反馈使用带英文回退的翻译键，
 * 保证专用服务器控制台可读。
 */
public final class OpeningAnimationCommand {
    public static final String LITERAL = "openingAnimation";
    private static final String KEY_PREFIX = "commands.sparkdlc.openinganimation.";

    private OpeningAnimationCommand() {
    }

    public static void register(LiteralCommandNode<ServerCommandSource> sparkdlc) {
        sparkdlc.addChild(CommandManager.literal(LITERAL)
                .requires(SparkDlcPermissions.admin())
                .executes(context -> showStatus(context.getSource()))
                .then(CommandManager.literal("on")
                        .executes(context -> set(context.getSource(), true)))
                .then(CommandManager.literal("off")
                        .executes(context -> set(context.getSource(), false))).build());
    }

    private static int showStatus(ServerCommandSource source) {
        boolean enabled = OpeningAnimation.enabled(source.getServer());
        source.sendFeedback(() -> Text.translatableWithFallback(
                KEY_PREFIX + (enabled ? "status.on" : "status.off"),
                enabled ? "Opening animation is ON: the faction preview plays before each round"
                        : "Opening animation is OFF: rounds start straight after the deal"), false);
        return enabled ? 1 : 0;
    }

    private static int set(ServerCommandSource source, boolean enabled) {
        MinecraftServer server = source.getServer();
        MapControl.state(server).setOpeningAnimation(enabled);
        source.sendFeedback(() -> Text.translatableWithFallback(
                KEY_PREFIX + (enabled ? "set.on" : "set.off"),
                enabled ? "Opening animation is ON (applies from the next round)"
                        : "Opening animation is OFF: the faction preview and its 15 s wait are skipped from the next round"), false);
        return Command.SINGLE_SUCCESS;
    }
}
