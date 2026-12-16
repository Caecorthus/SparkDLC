package dev.caecorthus.sparkdlc.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.caecorthus.sparkdlc.merchant.MerchantComponent;
import dev.caecorthus.sparkdlc.merchant.MerchantService;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

/**
 * {@code /sparkdlc merchant} (administrators; owner 2026-12-15): the merchants ({@code merchant}) of the map the
 * command is run in.
 * <ul>
 *     <li>{@code bind <entity>}: makes a mob a merchant and, for a creative-mode operator beside it, opens its
 *     editor.</li>
 *     <li>{@code unbind <entity>}: an ordinary mob again; its goods are gone.</li>
 *     <li>{@code edit <entity>}: opens the editor, as a sneaking click with an empty hand does.</li>
 * </ul>
 * {@code bind} and {@code unbind} are a {@link MapSetupEdit}; {@code edit} changes nothing by itself, the editor's save
 * counts as the edit. A new command: it never had another spelling.
 * <p>
 * {@code /sparkdlc merchant}（管理员；所有者 2026-12-15）：执行命令时所在地图上的商人（{@code merchant}）。
 * <ul>
 *     <li>{@code bind <entity>}：把一个生物变成商人；执行者是它身旁的创造模式管理员时，同时打开它的编辑界面。</li>
 *     <li>{@code unbind <entity>}：恢复为普通生物；货品清空。</li>
 *     <li>{@code edit <entity>}：打开编辑界面，与空手潜行右键相同。</li>
 * </ul>
 * {@code bind} 与 {@code unbind} 是 {@link MapSetupEdit}；{@code edit} 本身不改动任何内容，由编辑界面的保存计为编辑。这是一条新命令：
 * 从未有过别的写法。
 */
public final class MerchantCommand {
    private static final String KEY_PREFIX = "commands.sparkdlc.merchant.";
    private static final SimpleCommandExceptionType NOT_A_MOB = error("not_a_mob",
            "Only a mob in this world can be a merchant");
    private static final SimpleCommandExceptionType ALREADY_BOUND = error("already_bound",
            "This mob already is a merchant");
    private static final SimpleCommandExceptionType NOT_BOUND = error("not_bound", "This mob is no merchant");
    private static final SimpleCommandExceptionType CANNOT_EDIT = error("cannot_edit",
            "Stand next to the merchant in creative mode to edit its goods");

    private MerchantCommand() {
    }

    public static void register(LiteralCommandNode<ServerCommandSource> sparkdlc) {
        sparkdlc.addChild(CommandManager.literal("merchant")
                .requires(SparkDlcPermissions.admin())
                .then(CommandManager.literal("bind")
                        .then(CommandManager.argument("entity", EntityArgumentType.entity())
                                .executes(MapSetupEdit.of(MerchantCommand::bind))))
                .then(CommandManager.literal("unbind")
                        .then(CommandManager.argument("entity", EntityArgumentType.entity())
                                .executes(MapSetupEdit.of(MerchantCommand::unbind))))
                .then(CommandManager.literal("edit")
                        .then(CommandManager.argument("entity", EntityArgumentType.entity())
                                .executes(MerchantCommand::edit))).build());
    }

    private static int bind(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        MobEntity mob = mob(context);
        MerchantComponent merchant = MerchantComponent.KEY.get(mob);
        if (merchant.isBound()) {
            throw ALREADY_BOUND.create();
        }
        merchant.bind();
        context.getSource().sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "bound",
                "%s is a merchant now. Sneak and right-click it with an empty hand in creative mode to stock it",
                mob.getDisplayName()), true);
        ServerPlayerEntity player = context.getSource().getPlayer();
        if (player != null) {
            MerchantService.openEditor(player, mob);
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int unbind(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        MobEntity mob = merchant(context);
        MerchantComponent.KEY.get(mob).unbind();
        context.getSource().sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "unbound",
                "%s is no merchant any more; its goods are gone", mob.getDisplayName()), true);
        return Command.SINGLE_SUCCESS;
    }

    private static int edit(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        MobEntity mob = merchant(context);
        if (!MerchantService.openEditor(context.getSource().getPlayerOrThrow(), mob)) {
            throw CANNOT_EDIT.create();
        }
        return Command.SINGLE_SUCCESS;
    }

    /** A selector can also find a mob of another world, which is no part of this map. / 选择器也能找到其他世界的生物，它不属于这张地图。 */
    private static MobEntity mob(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        Entity entity = EntityArgumentType.getEntity(context, "entity");
        if (!(entity instanceof MobEntity mob) || mob.getWorld() != context.getSource().getWorld()) {
            throw NOT_A_MOB.create();
        }
        return mob;
    }

    private static MobEntity merchant(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        MobEntity mob = mob(context);
        if (!MerchantComponent.isMerchant(mob)) {
            throw NOT_BOUND.create();
        }
        return mob;
    }

    private static SimpleCommandExceptionType error(String key, String fallback) {
        return new SimpleCommandExceptionType(Text.translatableWithFallback(KEY_PREFIX + key, fallback));
    }
}
