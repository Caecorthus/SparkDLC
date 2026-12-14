package dev.caecorthus.sparkdlc.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.caecorthus.sparkdlc.health.ward.Wards;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.Collection;

/**
 * {@code /sparkdlc ward} (administrators, node {@code sparkdlc.command.admin}; owner 2026-12-13): reads and edits the
 * ward of players ({@code health.ward}), the body points in front of the body in body-health mode. Until the owner
 * adds the mechanics that grant a ward, this command is the only thing that does.
 * <ul>
 *     <li>{@code get <targets>}: each target's ward.</li>
 *     <li>{@code set <targets> <points>}: sets it ({@code 0} takes it away; there is no upper limit).</li>
 *     <li>{@code add <targets> <points>}: adds to it; wards stack. A negative amount takes away, never below 0.</li>
 *     <li>{@code clear <targets>}: takes it away.</li>
 * </ul>
 * Not gated on health mode or a round: the ward is stored either way and only matters where a hit lands on the pool.
 * <p>
 * {@code /sparkdlc ward}（管理员，节点 {@code sparkdlc.command.admin}；所有者 2026-12-13）：读取与编辑玩家的灵障
 * （{@code health.ward}），即部位血量模式下挡在身体之前的部位伤害点。在所有者加入给予灵障的机制之前，只有这条指令能给予灵障。
 * <ul>
 *     <li>{@code get <targets>}：每个目标的灵障。</li>
 *     <li>{@code set <targets> <points>}：设置（{@code 0} 即清空；没有上限）。</li>
 *     <li>{@code add <targets> <points>}：增加；灵障可以叠加。负数即扣除，不低于 0。</li>
 *     <li>{@code clear <targets>}：清空。</li>
 * </ul>
 * 不判断血量模式与对局：灵障无论如何都会保存，只在受击落到血量池上时起作用。
 */
public final class WardCommand {
    private static final String KEY_PREFIX = "commands.sparkdlc.ward.";

    private WardCommand() {
    }

    public static void register(LiteralCommandNode<ServerCommandSource> sparkdlc) {
        sparkdlc.addChild(CommandManager.literal("ward")
                .requires(SparkDlcPermissions.admin())
                .then(CommandManager.literal("get")
                        .then(CommandManager.argument("targets", EntityArgumentType.players())
                                .executes(WardCommand::get)))
                .then(CommandManager.literal("set")
                        .then(CommandManager.argument("targets", EntityArgumentType.players())
                                .then(CommandManager.argument("points", IntegerArgumentType.integer(0))
                                        .executes(context -> set(context,
                                                IntegerArgumentType.getInteger(context, "points"))))))
                .then(CommandManager.literal("add")
                        .then(CommandManager.argument("targets", EntityArgumentType.players())
                                .then(CommandManager.argument("points", IntegerArgumentType.integer())
                                        .executes(WardCommand::add))))
                .then(CommandManager.literal("clear")
                        .then(CommandManager.argument("targets", EntityArgumentType.players())
                                .executes(context -> set(context, 0)))).build());
    }

    private static int get(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerCommandSource source = context.getSource();
        int total = 0;
        for (ServerPlayerEntity target : EntityArgumentType.getPlayers(context, "targets")) {
            int points = Wards.points(target);
            total = (int) Math.min(Integer.MAX_VALUE, (long) total + points);
            Text name = target.getDisplayName();
            source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "get",
                    "%s has a ward of %s", name, points), false);
        }
        return total;
    }

    private static int set(CommandContext<ServerCommandSource> context, int points) throws CommandSyntaxException {
        ServerCommandSource source = context.getSource();
        Collection<ServerPlayerEntity> targets = EntityArgumentType.getPlayers(context, "targets");
        for (ServerPlayerEntity target : targets) {
            Wards.set(target, points);
        }
        if (targets.size() == 1) {
            Text name = targets.iterator().next().getDisplayName();
            source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "set.single",
                    "Set the ward of %s to %s", name, points), true);
        } else {
            source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "set.multiple",
                    "Set the ward of %s players to %s", targets.size(), points), true);
        }
        return targets.size();
    }

    private static int add(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerCommandSource source = context.getSource();
        int points = IntegerArgumentType.getInteger(context, "points");
        Collection<ServerPlayerEntity> targets = EntityArgumentType.getPlayers(context, "targets");
        int last = 0;
        for (ServerPlayerEntity target : targets) {
            last = Wards.grant(target, points);
        }
        if (targets.size() == 1) {
            Text name = targets.iterator().next().getDisplayName();
            int now = last;
            source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "add.single",
                    "Added %2$s to the ward of %1$s, now %3$s", name, points, now), true);
        } else {
            source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "add.multiple",
                    "Added %2$s to the ward of %1$s players", targets.size(), points), true);
        }
        return targets.size();
    }
}
