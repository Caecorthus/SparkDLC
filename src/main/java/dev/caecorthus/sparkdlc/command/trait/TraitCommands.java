package dev.caecorthus.sparkdlc.command.trait;

import com.mojang.brigadier.tree.LiteralCommandNode;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.command.WatheForcedRoles;
import dev.caecorthus.sparkdlc.trait.api.Trait;
import dev.caecorthus.sparkdlc.trait.api.TraitRegistry;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.caecorthus.sparkdlc.legacy.LegacyCommandIds;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.command.argument.IdentifierArgumentType;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;
import dev.caecorthus.sparkdlc.trait.selection.TraitRules;
import dev.caecorthus.sparkdlc.trait.selection.TraitSlotRollChance;

public final class TraitCommands {
    private static final DynamicCommandExceptionType UNKNOWN_TRAIT = new DynamicCommandExceptionType(id -> Text.literal("Unknown trait: " + id));

    private TraitCommands() {
    }

    /** Called by {@code SparkDlcCommands}, the one registration entry point. / 由唯一的注册入口 {@code SparkDlcCommands} 调用。 */
    public static void register(LiteralCommandNode<ServerCommandSource> sparkdlc) {
        sparkdlc.addChild(listTraitsCommand("listTraits").build());
        sparkdlc.addChild(enableTraitCommand("enableTrait", true).build());
        sparkdlc.addChild(enableTraitCommand("disableTrait", false).build());
        sparkdlc.addChild(playerTraitCommand("addTrait", PlayerTraitAction.ADD).build());
        sparkdlc.addChild(playerTraitCommand("removeTrait", PlayerTraitAction.REMOVE).build());
        sparkdlc.addChild(clearTraitsCommand("clearTraits").build());
        sparkdlc.addChild(listPlayerTraitsCommand("listPlayerTraits").build());
        sparkdlc.addChild(traitSlotRollChanceCommand("traitSlotRollChance").build());
    }

    private static LiteralArgumentBuilder<ServerCommandSource> listTraitsCommand(String literalName) {
        return literal(literalName)
                .executes(context -> {
                    TraitWorldComponent worldTraits = TraitWorldComponent.KEY.get(context.getSource().getWorld());
                    if (TraitRegistry.values().isEmpty()) {
                        context.getSource().sendFeedback(() -> Text.literal("No traits registered."), false);
                        return 0;
                    }
                    for (Trait trait : TraitRegistry.values()) {
                        boolean enabled = worldTraits.isTraitEnabled(trait.id());
                        context.getSource().sendFeedback(() -> Text.literal((enabled ? "[enabled] " : "[disabled] ") + trait.id()), false);
                    }
                    return TraitRegistry.values().size();
                });
    }

    private static LiteralArgumentBuilder<ServerCommandSource> enableTraitCommand(String literalName, boolean enabled) {
        return literal(literalName)
                .requires(source -> source.hasPermissionLevel(2))
                .then(argument("trait", IdentifierArgumentType.identifier())
                        .suggests(TraitCommands::suggestTraits)
                        .executes(context -> {
                            Identifier traitId = getTraitId(context);
                            requireTrait(traitId);
                            TraitWorldComponent.KEY.get(context.getSource().getWorld()).setTraitEnabled(traitId, enabled);
                            context.getSource().sendFeedback(() -> Text.literal((enabled ? "Enabled " : "Disabled ") + traitId), true);
                            return 1;
                        }));
    }

    private static LiteralArgumentBuilder<ServerCommandSource> playerTraitCommand(String literalName, PlayerTraitAction action) {
        return literal(literalName)
                .requires(source -> source.hasPermissionLevel(2))
                .then(argument("trait", IdentifierArgumentType.identifier())
                        .suggests(TraitCommands::suggestTraits)
                        .then(argument("players", EntityArgumentType.players())
                                .executes(context -> executePlayerTraitAction(
                                        context.getSource(),
                                        requireTrait(getTraitId(context)),
                                        EntityArgumentType.getPlayers(context, "players"),
                                        action
                                ))));
    }

    private static LiteralArgumentBuilder<ServerCommandSource> clearTraitsCommand(String literalName) {
        return literal(literalName)
                .requires(source -> source.hasPermissionLevel(2))
                .then(argument("players", EntityArgumentType.players())
                        .executes(context -> {
                            int changed = 0;
                            for (ServerPlayerEntity player : EntityArgumentType.getPlayers(context, "players")) {
                                TraitPlayerComponent component = TraitPlayerComponent.KEY.get(player);
                                List<Identifier> pending = TraitLockValidationService.nextRoundTraits(player);
                                if (pending.isEmpty()) {
                                    continue;
                                }
                                if (pending.size() == component.getPendingTraitIds().size()) {
                                    component.clearPendingTraits();
                                } else {
                                    pending.forEach(component::removePendingTrait);
                                }
                                changed++;
                            }
                            int finalChanged = changed;
                            context.getSource().sendFeedback(() -> Text.literal("Cleared pending traits for " + finalChanged + " player(s)."), true);
                            return finalChanged;
                        }));
    }

    private static LiteralArgumentBuilder<ServerCommandSource> listPlayerTraitsCommand(String literalName) {
        return literal(literalName)
                .requires(source -> source.hasPermissionLevel(2))
                .then(argument("players", EntityArgumentType.players())
                        .executes(context -> {
                            int count = 0;
                            for (ServerPlayerEntity player : EntityArgumentType.getPlayers(context, "players")) {
                                TraitPlayerComponent component = TraitPlayerComponent.KEY.get(player);
                                context.getSource().sendFeedback(() -> Text.literal(
                                        player.getName().getString()
                                                + " active=" + component.getActiveTraitIds()
                                                + " pending=" + TraitLockValidationService.nextRoundTraits(player)
                                ), false);
                                count++;
                            }
                            return count;
                        }));
    }

    private static LiteralArgumentBuilder<ServerCommandSource> traitSlotRollChanceCommand(String literalName) {
        return literal(literalName)
                .executes(context -> {
                    float chance = TraitWorldComponent.KEY.get(context.getSource().getWorld()).getTraitSlotRollChance();
                    context.getSource().sendFeedback(() -> formatTraitSlotRollChanceFeedback(chance), false);
                    return traitSlotRollChanceToPercent(chance);
                })
                .then(argument("percent", IntegerArgumentType.integer(0, 100))
                        .requires(source -> source.hasPermissionLevel(2))
                        .executes(context -> {
                            float chance = traitSlotRollChanceFromPercent(IntegerArgumentType.getInteger(context, "percent"));
                            TraitWorldComponent.KEY.get(context.getSource().getWorld()).setTraitSlotRollChance(chance);
                            context.getSource().sendFeedback(() -> formatTraitSlotRollChanceSetFeedback(chance), true);
                            return traitSlotRollChanceToPercent(chance);
                        }));
    }

    private static int executePlayerTraitAction(ServerCommandSource source, Trait trait, Collection<ServerPlayerEntity> players, PlayerTraitAction action) {
        int changed = 0;
        String singleChangedPlayerName = null;
        for (ServerPlayerEntity player : players) {
            TraitPlayerComponent component = TraitPlayerComponent.KEY.get(player);
            List<Identifier> pending = TraitLockValidationService.nextRoundTraits(player);
            if (action == PlayerTraitAction.ADD) {
                AddResult result = canAddPending(source, player, pending, trait);
                if (!result.ok()) {
                    source.sendFeedback(() -> Text.literal("Skipped " + player.getGameProfile().getName() + ": " + result.message()), false);
                    continue;
                }
                makeRoomForPending(component, pending, trait);
                if (component.addPendingTrait(trait.id())) {
                    changed++;
                    singleChangedPlayerName = player.getGameProfile().getName();
                }
            } else if (pending.contains(trait.id()) && component.removePendingTrait(trait.id())) {
                changed++;
                singleChangedPlayerName = player.getGameProfile().getName();
            }
        }
        int finalChanged = changed;
        String finalSingleChangedPlayerName = finalChanged == 1 ? singleChangedPlayerName : null;
        source.sendFeedback(() -> formatPlayerTraitActionFeedback(trait, action, finalChanged, finalSingleChangedPlayerName), true);
        return finalChanged;
    }

    static Text formatPlayerTraitActionFeedback(Trait trait, PlayerTraitAction action, int changed, String singleChangedPlayerName) {
        MutableText message = Text.literal(action.feedbackVerb + " a pending trait ")
                .append(Text.literal(TraitLockValidationService.formatTraitId(trait.id())).withColor(trait.color()))
                .append(Text.literal(" " + action.targetPreposition + " "));
        if (changed == 1 && singleChangedPlayerName != null) {
            return message.append(Text.literal(singleChangedPlayerName + "."));
        }
        return message.append(Text.literal(changed + " player(s)."));
    }

    static Text formatTraitSlotRollChanceFeedback(float chance) {
        return Text.literal("Trait slot roll chance is " + traitSlotRollChanceToPercent(chance) + "%.");
    }

    static Text formatTraitSlotRollChanceSetFeedback(float chance) {
        return Text.literal("Trait slot roll chance set to " + traitSlotRollChanceToPercent(chance) + "%.");
    }

    static float traitSlotRollChanceFromPercent(int percent) {
        return TraitSlotRollChance.fromPercent(percent);
    }

    static int traitSlotRollChanceToPercent(float chance) {
        return TraitSlotRollChance.toPercent(chance);
    }

    // One saved set serves both rounds. Keep reservations for a cancelled opening unless the new lock displaces them.
    // 两局共用一份存档。保留本局锁定以备开局取消，只有新请求覆盖、互斥或占满槽位时才让位。
    private static void makeRoomForPending(TraitPlayerComponent component, List<Identifier> pending, Trait trait) {
        Identifier lastReservedSlot = null;
        for (Identifier id : component.getPendingTraitIds()) {
            if (pending.contains(id)) {
                continue;
            }
            Trait reserved = TraitRegistry.get(id);
            if (id.equals(trait.id()) || (reserved != null && TraitRules.areIncompatible(trait, reserved))) {
                component.removePendingTrait(id);
            } else if (TraitRules.occupiesTraitSlot(id)) {
                lastReservedSlot = id;
            }
        }
        if (lastReservedSlot != null && trait.occupiesTraitSlot()
                && TraitRules.occupiedTraitSlots(component.getPendingTraitIds()) >= TraitPlayerComponent.MAX_TRAITS) {
            component.removePendingTrait(lastReservedSlot);
        }
    }

    private static AddResult canAddPending(ServerCommandSource source, ServerPlayerEntity player,
                                            List<Identifier> pending, Trait trait) {
        if (pending.contains(trait.id())) {
            return AddResult.failure("trait is already pending");
        }
        if (trait.occupiesTraitSlot() && TraitRules.occupiedTraitSlots(pending) >= TraitPlayerComponent.MAX_TRAITS) {
            return AddResult.failure("pending trait slots are full");
        }
        if (!TraitRules.isCompatibleWithAll(trait, pending)) {
            return AddResult.failure("trait is incompatible with another pending trait");
        }
        TraitLockValidationService.RoleConflict conflict = TraitLockValidationService.findAudienceConflict(
                trait,
                WatheForcedRoles.forcedRoleFor(source, player)
        );
        if (conflict != null) {
            return AddResult.failure(TraitLockValidationService.addTraitRoleConflictMessage(trait, conflict.role()));
        }
        ServerPlayerEntity uniqueOwner = TraitLockValidationService.findOtherPendingUniqueTraitOwner(source.getServer(), player, trait);
        if (uniqueOwner != null) {
            return AddResult.failure(TraitLockValidationService.lockUniqueTraitConflictMessage(uniqueOwner, trait));
        }
        return AddResult.OK;
    }

    private static Identifier getTraitId(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        Identifier parsed = IdentifierArgumentType.getIdentifier(context, "trait");
        if (parsed.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)) {
            return SparkDLC.id(parsed.getPath());
        }
        // An id typed in the former namespace (sparktraits:x) means today's trait. / 以旧命名空间输入的 id（sparktraits:x）指现在的词条。
        return LegacyCommandIds.trait(parsed);
    }

    private static Trait requireTrait(Identifier traitId) throws CommandSyntaxException {
        Trait trait = TraitRegistry.get(traitId);
        if (trait == null) {
            throw UNKNOWN_TRAIT.create(traitId);
        }
        return trait;
    }

    private static CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestTraits(CommandContext<ServerCommandSource> context, com.mojang.brigadier.suggestion.SuggestionsBuilder builder) {
        for (Trait trait : TraitRegistry.values()) {
            builder.suggest(TraitLockValidationService.formatTraitId(trait.id()));
        }
        return builder.buildFuture();
    }

    enum PlayerTraitAction {
        ADD("Added", "to"),
        REMOVE("Removed", "from");

        private final String feedbackVerb;
        private final String targetPreposition;

        PlayerTraitAction(String feedbackVerb, String targetPreposition) {
            this.feedbackVerb = feedbackVerb;
            this.targetPreposition = targetPreposition;
        }
    }

    private record AddResult(boolean ok, String message) {
        private static final AddResult OK = new AddResult(true, "ok");

        private static AddResult failure(String message) {
            return new AddResult(false, message);
        }
    }
}
