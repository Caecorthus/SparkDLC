package dev.caecorthus.sparkdlc.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.caecorthus.sparkdlc.health.vitality.VitalityComponent;
import dev.caecorthus.sparkdlc.health.vitality.VitalityService;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.Collection;

/**
 * {@code /sparkdlc vitality} (administrators, node {@code sparkdlc.command.admin}): reads and edits the life that is one
 * HP number behind a recovering shield ({@code health.vitality}), which the Rain-Prayer Village gives its souls.
 * <ul>
 *     <li>{@code get <targets>}: each target's HP and shield with their maxima, or that its life is the nine parts.</li>
 *     <li>{@code set <targets> <hp> <shield>}: a new, full life with these maxima, in body points.</li>
 *     <li>{@code clear <targets>}: back to the nine parts.</li>
 * </ul>
 * Not gated on health mode or a round, like {@link WardCommand}; a death and Wathe's {@code ResetPlayer} end it.
 * <p>
 * {@code /sparkdlc vitality}（管理员，节点 {@code sparkdlc.command.admin}）：读取与编辑挡在可恢复护盾之后、作为单一血量的生命
 * （{@code health.vitality}），祈雨村把它给予怨魂一方。
 * <ul>
 *     <li>{@code get <targets>}：每个目标的血量与护盾及其上限，或说明其生命是九个部位。</li>
 *     <li>{@code set <targets> <hp> <shield>}：以这些上限（部位伤害点）开始一条新的、满的生命。</li>
 *     <li>{@code clear <targets>}：恢复为九个部位。</li>
 * </ul>
 * 与 {@link WardCommand} 一样不判断血量模式与对局；死亡与 Wathe 的 {@code ResetPlayer} 会结束它。
 */
public final class VitalityCommand {
    private static final String KEY_PREFIX = "commands.sparkdlc.vitality.";
    /** Far above any round's numbers, and far below what the shield's recovery could overflow on. / 远高于任何对局的数值，且远低于会使护盾恢复运算溢出的数值。 */
    private static final int MOST_POINTS = 1_000_000;

    private VitalityCommand() {
    }

    public static void register(LiteralCommandNode<ServerCommandSource> sparkdlc) {
        sparkdlc.addChild(CommandManager.literal("vitality")
                .requires(SparkDlcPermissions.admin())
                .then(CommandManager.literal("get")
                        .then(CommandManager.argument("targets", EntityArgumentType.players())
                                .executes(VitalityCommand::get)))
                .then(CommandManager.literal("set")
                        .then(CommandManager.argument("targets", EntityArgumentType.players())
                                .then(CommandManager.argument("hp", IntegerArgumentType.integer(1, MOST_POINTS))
                                        .then(CommandManager.argument("shield",
                                                        IntegerArgumentType.integer(0, MOST_POINTS))
                                                .executes(VitalityCommand::set)))))
                .then(CommandManager.literal("clear")
                        .then(CommandManager.argument("targets", EntityArgumentType.players())
                                .executes(VitalityCommand::clear))).build());
    }

    private static int get(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerCommandSource source = context.getSource();
        int active = 0;
        for (ServerPlayerEntity target : EntityArgumentType.getPlayers(context, "targets")) {
            VitalityComponent life = VitalityComponent.KEY.get(target);
            Text name = target.getDisplayName();
            if (!life.active()) {
                source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "get.none",
                        "The life of %s is the nine body parts", name), false);
                continue;
            }
            active++;
            source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "get",
                    "%s has %s/%s HP and %s/%s Grudge", name, life.hp(), life.maxHp(), life.shield(),
                    life.maxShield()), false);
        }
        return active;
    }

    private static int set(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerCommandSource source = context.getSource();
        int hp = IntegerArgumentType.getInteger(context, "hp");
        int shield = IntegerArgumentType.getInteger(context, "shield");
        Collection<ServerPlayerEntity> targets = EntityArgumentType.getPlayers(context, "targets");
        for (ServerPlayerEntity target : targets) {
            VitalityService.start(target, hp, shield);
        }
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "set",
                "Gave %s player(s) a single life of %s HP and %s Grudge", targets.size(), hp, shield), true);
        return targets.size();
    }

    private static int clear(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerCommandSource source = context.getSource();
        Collection<ServerPlayerEntity> targets = EntityArgumentType.getPlayers(context, "targets");
        for (ServerPlayerEntity target : targets) {
            VitalityService.end(target);
        }
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "clear",
                "Put %s player(s) back on the nine body parts", targets.size()), true);
        return targets.size();
    }
}
