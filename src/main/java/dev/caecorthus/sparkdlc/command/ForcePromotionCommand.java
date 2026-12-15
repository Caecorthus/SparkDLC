package dev.caecorthus.sparkdlc.command;

import com.mojang.brigadier.tree.LiteralCommandNode;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.legacy.LegacyCommandIds;
import dev.caecorthus.sparkdlc.legacy.LegacyPermissions;
import dev.caecorthus.sparkdlc.component.WitchWorldComponent;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectService;
import dev.caecorthus.sparkdlc.util.RoleDisplayTextRules;
import dev.doctor4t.wathe.Wathe;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.command.CommandSource;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.command.argument.IdentifierArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Registers /sparkdlc forcePromotion for future Wraith promotion locks. */
public final class ForcePromotionCommand {
    private static final DynamicCommandExceptionType UNKNOWN_ROLE = new DynamicCommandExceptionType(
            id -> Text.translatable("command.sparkdlc.force_promotion.unknown_role", id)
    );
    private static final SimpleCommandExceptionType ROUND_RUNNING = new SimpleCommandExceptionType(
            Text.translatable("command.sparkdlc.force_promotion.round_running")
    );
    private static final SimpleCommandExceptionType SELF_SELECT_ROUND = new SimpleCommandExceptionType(
            Text.translatable("command.sparkdlc.force_promotion.self_select_round")
    );
    private static final List<PromotionRole> PROMOTION_ROLES = List.of(
            new PromotionRole(SparkDlcRoles.WIND_SPIRIT_ID, SparkDlcRoles::windSpirit),
            new PromotionRole(SparkDlcRoles.GUARDIAN_ANGEL_ID, SparkDlcRoles::guardianAngel),
            new PromotionRole(SparkDlcRoles.VENDETTA_ID, SparkDlcRoles::vendetta),
            new PromotionRole(SparkDlcRoles.SABOTEUR_ID, SparkDlcRoles::saboteur),
            new PromotionRole(SparkDlcRoles.CURSER_ID, SparkDlcRoles::curser)
    );

    private ForcePromotionCommand() {
    }

    public static void register(LiteralCommandNode<ServerCommandSource> sparkdlc) {
        sparkdlc.addChild(CommandManager.literal("forcePromotion")
                .requires(LegacyPermissions.require(
                        SparkDlcPermissions.COMMAND_FORCE_PROMOTION,
                        SparkDlcPermissions.DEFAULT_COMMAND_LEVEL
                ))
                .then(CommandManager.argument("promotionRole", IdentifierArgumentType.identifier())
                        .suggests(ForcePromotionCommand::suggestPromotionRoles)
                        .then(CommandManager.argument("players", EntityArgumentType.players())
                                .executes(context -> execute(
                                        context.getSource(),
                                        requireRole(normalizeRoleId(IdentifierArgumentType.getIdentifier(
                                                context, "promotionRole"))),
                                        EntityArgumentType.getPlayers(context, "players")
                                )))).build());
    }

    private static int execute(
            ServerCommandSource source,
            Role role,
            Collection<ServerPlayerEntity> players
    ) throws CommandSyntaxException {
        var overworld = source.getServer().getOverworld();
        // In a self-select round the players' own picks decide; an admin promotion lock does nothing there, so it is
        // refused instead of silently kept. / 自选局由玩家自己的选择决定；管理员的晋升锁定在那里不起作用，因此直接拒绝而不是
        // 悄悄保留。
        if (SelfSelectService.isRoundInProgress(source.getServer())) {
            throw SELF_SELECT_ROUND.create();
        }
        if (GameWorldComponent.KEY.get(overworld).isRunning()) {
            throw ROUND_RUNNING.create();
        }
        return Wathe.executeSupporterCommand(source, () -> {
            WitchWorldComponent world = WitchWorldComponent.KEY.get(overworld);
            int changed = 0;
            for (ServerPlayerEntity player : players) {
                if (world.setForcedWraithPromotion(player.getUuid(), role.identifier())) {
                    changed++;
                }
            }
            int finalChanged = changed;
            source.sendFeedback(() -> Text.translatable(
                    "command.sparkdlc.force_promotion.success",
                    finalChanged,
                    Text.translatable(RoleDisplayTextRules.roleTranslationKey(role))
            ), true);
        });
    }

    static Identifier normalizeRoleId(Identifier parsed) {
        // An id typed in the former namespace (sparkwitch:x) means today's role. / 以旧命名空间输入的 id（sparkwitch:x）指现在的职业。
        return parsed.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)
                ? SparkDLC.id(parsed.getPath())
                : LegacyCommandIds.role(parsed);
    }

    private static Role requireRole(Identifier id) throws CommandSyntaxException {
        for (PromotionRole promotionRole : PROMOTION_ROLES) {
            if (promotionRole.id().equals(id)) {
                return promotionRole.role().get();
            }
        }
        throw UNKNOWN_ROLE.create(id);
    }

    static CompletableFuture<Suggestions> suggestPromotionRoles(
            CommandContext<ServerCommandSource> context,
            SuggestionsBuilder builder
    ) {
        for (PromotionRole promotionRole : PROMOTION_ROLES) {
            String suggestion = promotionRole.id().getPath();
            if (CommandSource.shouldSuggest(builder.getRemaining(), suggestion)) {
                builder.suggest(suggestion);
            }
        }
        return builder.buildFuture();
    }

    private record PromotionRole(Identifier id, Supplier<Role> role) {
    }
}
