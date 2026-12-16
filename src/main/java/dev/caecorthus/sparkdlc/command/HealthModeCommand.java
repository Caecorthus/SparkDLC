package dev.caecorthus.sparkdlc.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.Dynamic2CommandExceptionType;
import com.mojang.brigadier.exceptions.Dynamic3CommandExceptionType;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.health.vitality.VitalityComponent;
import dev.caecorthus.sparkdlc.health.vitality.VitalityService;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.Collection;
import java.util.concurrent.CompletableFuture;

/**
 * {@code /sparkdlc healthMode [on|off | set <targets> <part> <value> | reset <targets>]}: shows or changes the
 * server-wide switch of the body-health system, and edits the stored body health of players. {@code set} and
 * {@code reset} work whether the switch is on or off, because the values are kept either way. {@code set} refuses 0
 * for a vital part (head, chest): the pool would be lethal with nobody killed, and the next hit of any kind, a bleed
 * tick included, would kill with that hit's reason. {@code reset} is what Wathe's {@code ResetPlayer} does to the
 * body and nothing of the round: every part and maximum back to its base ({@link BodyHealthComponent#restoreAll})
 * and every condition cleared (bleeding, fractures, pain; {@link BodyConditionService#reset}). A player whose life is
 * one number ({@code health.vitality}) has no parts to edit: {@code set} refuses it and names {@link VitalityCommand},
 * {@code reset} fills that life up. Administrator tool
 * (node {@code sparkdlc.command.admin}); it sits outside {@code command.admin} because that package is shared core
 * and must not name this feature. Feedback uses translation keys with English fallbacks so dedicated-server consoles
 * stay readable.
 * {@code /sparkdlc healthMode [on|off | set <targets> <part> <value> | reset <targets>]}：查看或修改部位血量系统的全服
 * 开关，并编辑玩家已存储的部位血量。{@code set} 与 {@code reset} 不受开关影响，因为无论开关如何数值都会保留。{@code set} 拒绝把
 * 要害部位（头部、胸部）设为 0：那样血量池已处于致死状态却没有人被击杀，下一次任何受击（包括一次出血）都会以那次受击的死因击杀。
 * {@code reset} 做的是 Wathe 的 {@code ResetPlayer} 对身体所做的事，不涉及对局：所有部位与上限恢复为基础值
 * （{@link BodyHealthComponent#restoreAll}），所有伤病状态清空（出血、骨折、疼痛；{@link BodyConditionService#reset}）。生命是单一
 * 数值的玩家（{@code health.vitality}）没有可编辑的部位：{@code set} 会拒绝并指向 {@link VitalityCommand}，{@code reset} 则把那条
 * 生命补满。属于管理
 * 工具（节点 {@code sparkdlc.command.admin}）；它不放在 {@code command.admin} 中，因为该包属于共享核心，不得引用本功能。
 * 反馈使用带英文回退的翻译键，保证专用服务器控制台可读。
 */
public final class HealthModeCommand {
    private static final String KEY_PREFIX = "commands.sparkdlc.healthmode.";
    private static final DynamicCommandExceptionType UNKNOWN_PART = new DynamicCommandExceptionType(
            part -> Text.translatableWithFallback(KEY_PREFIX + "unknown_part", "Unknown body part: %s", part));
    private static final Dynamic3CommandExceptionType OUT_OF_RANGE = new Dynamic3CommandExceptionType(
            (part, max, value) -> Text.translatableWithFallback(
                    KEY_PREFIX + "out_of_range",
                    "The health of %s must be between 0 and %s, got %s",
                    part, max, value
            ));
    private static final Dynamic2CommandExceptionType VITAL_ZERO = new Dynamic2CommandExceptionType(
            (part, max) -> Text.translatableWithFallback(
                    KEY_PREFIX + "vital_zero",
                    "%s is a vital part: its health must be between 1 and %s (kill the player instead)",
                    part, max
            ));
    private static final DynamicCommandExceptionType NO_PARTS = new DynamicCommandExceptionType(
            name -> Text.translatableWithFallback(KEY_PREFIX + "no_parts",
                    "The life of %s is one number, not body parts: use /sparkdlc vitality", name));

    private HealthModeCommand() {
    }

    public static void register(LiteralCommandNode<ServerCommandSource> sparkdlc) {
        sparkdlc.addChild(CommandManager.literal("healthMode")
                .requires(SparkDlcPermissions.admin())
                .executes(context -> showStatus(context.getSource()))
                .then(CommandManager.literal("on")
                        .executes(context -> setEnabled(context.getSource(), true)))
                .then(CommandManager.literal("off")
                        .executes(context -> setEnabled(context.getSource(), false)))
                .then(CommandManager.literal("set")
                        .then(CommandManager.argument("targets", EntityArgumentType.players())
                                .then(CommandManager.argument("part", StringArgumentType.word())
                                        .suggests(HealthModeCommand::suggestParts)
                                        // The upper bound depends on the part, so it is checked in setHealth.
                                        // 上限取决于部位，因此在 setHealth 中校验。
                                        .then(CommandManager.argument("value", IntegerArgumentType.integer(0))
                                                .executes(HealthModeCommand::setHealth)))))
                .then(CommandManager.literal("reset")
                        .then(CommandManager.argument("targets", EntityArgumentType.players())
                                .executes(context -> reset(
                                        context.getSource(),
                                        EntityArgumentType.getPlayers(context, "targets")
                                )))).build());
    }

    private static int showStatus(ServerCommandSource source) {
        if (mode(source).isEnabled()) {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "status.enabled",
                    "Health mode is on"
            ), false);
        } else {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "status.disabled",
                    "Health mode is off"
            ), false);
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int setEnabled(ServerCommandSource source, boolean enabled) {
        mode(source).setEnabled(enabled);
        if (enabled) {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "enabled",
                    "Health mode turned on"
            ), true);
        } else {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "disabled",
                    "Health mode turned off"
            ), true);
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int setHealth(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerCommandSource source = context.getSource();
        // Part and value (against the highest maximum a part may have, BodyHealthRules#maxCeiling) are checked before
        // the selector runs, so a mistyped part or a value no player could hold is reported as such even when the
        // selector finds nobody.
        // 先校验部位与数值（按部位可能拥有的最高上限，BodyHealthRules#maxCeiling）再解析选择器，这样即使选择器没有选中任何人，
        // 写错的部位或任何玩家都不可能拥有的数值也会如实报错。
        BodyPart part = part(context);
        int value = IntegerArgumentType.getInteger(context, "value");
        // A round may have given its players a base above that ceiling (BodyHealthComponent#baseMaxHealth, team fight):
        // a value above the ceiling passes when every target's own maximum allows it. With nobody selected the ceiling
        // is the bound.
        // 对局可能给其玩家设定高于该最高上限的基础上限（BodyHealthComponent#baseMaxHealth，团队战）：只要每个目标自己的上限
        // 允许，超过该最高上限的数值就可以通过。没有选中任何人时仍以该最高上限为界。
        int ceiling = BodyHealthRules.maxCeiling(part);
        if (!BodyHealthRules.isWithin(ceiling, value) && !withinEveryTargetMaximum(context, part, value)) {
            throw OUT_OF_RANGE.create(part.id(), ceiling, value);
        }
        if (part.vital() && value == 0) {
            throw VITAL_ZERO.create(part.id(), part.maxHealth());
        }
        Collection<ServerPlayerEntity> targets = EntityArgumentType.getPlayers(context, "targets");
        // Each target's own maximum may be lower or higher than the base (BodyHealthComponent#maxHealth), and in a round
        // with its own base higher than the ceiling above: every target is checked before anyone is changed, and the
        // lowest maximum is the one named. 每个目标自己的上限可能低于或高于基础上限，在自带基础上限的对局中还可能高于上面的
        // 最高上限：先校验全部目标再修改，报错时给出最低的那个上限。
        int lowestMax = Integer.MAX_VALUE;
        for (ServerPlayerEntity target : targets) {
            if (VitalityService.active(target)) {
                throw NO_PARTS.create(target.getDisplayName());
            }
            lowestMax = Math.min(lowestMax, BodyHealthComponent.KEY.get(target).maxHealth(part));
        }
        if (!BodyHealthRules.isWithin(lowestMax, value)) {
            throw OUT_OF_RANGE.create(part.id(), lowestMax, value);
        }
        for (ServerPlayerEntity target : targets) {
            BodyHealthComponent.KEY.get(target).setHealth(part, value);
        }
        int shownMax = lowestMax;
        if (targets.size() == 1) {
            Text name = targets.iterator().next().getDisplayName();
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "set.single",
                    "Set the %s health of %s to %s/%s",
                    part.id(), name, value, shownMax
            ), true);
        } else {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "set.multiple",
                    "Set the %s health of %s players to %s/%s",
                    part.id(), targets.size(), value, shownMax
            ), true);
        }
        return targets.size();
    }

    private static int reset(ServerCommandSource source, Collection<ServerPlayerEntity> targets) {
        for (ServerPlayerEntity target : targets) {
            BodyHealthComponent.KEY.get(target).restoreAll();
            BodyConditionService.reset(target);
            VitalityComponent life = VitalityComponent.KEY.get(target);
            if (life.active()) {
                VitalityService.start(target, life.maxHp(), life.maxShield());
            }
        }
        if (targets.size() == 1) {
            Text name = targets.iterator().next().getDisplayName();
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "reset.single",
                    "Restored the body health of %s",
                    name
            ), true);
        } else {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "reset.multiple",
                    "Restored the body health of %s players",
                    targets.size()
            ), true);
        }
        return targets.size();
    }

    private static HealthModeComponent mode(ServerCommandSource source) {
        return HealthModeComponent.KEY.get(source.getServer().getScoreboard());
    }

    private static boolean withinEveryTargetMaximum(CommandContext<ServerCommandSource> context, BodyPart part,
                                                    int value) {
        if (value < 0) {
            return false;
        }
        try {
            for (ServerPlayerEntity target : EntityArgumentType.getPlayers(context, "targets")) {
                if (value > BodyHealthComponent.KEY.get(target).maxHealth(part)) {
                    return false;
                }
            }
            return true;
        } catch (CommandSyntaxException nobody) {
            return false;
        }
    }

    private static BodyPart part(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        String raw = StringArgumentType.getString(context, "part");
        BodyPart part = BodyPart.byId(raw);
        if (part == null) {
            throw UNKNOWN_PART.create(raw);
        }
        return part;
    }

    private static CompletableFuture<Suggestions> suggestParts(
            CommandContext<ServerCommandSource> context,
            SuggestionsBuilder builder
    ) {
        for (BodyPart part : BodyPart.values()) {
            if (part.id().startsWith(builder.getRemainingLowerCase())) {
                builder.suggest(part.id());
            }
        }
        return builder.buildFuture();
    }
}
