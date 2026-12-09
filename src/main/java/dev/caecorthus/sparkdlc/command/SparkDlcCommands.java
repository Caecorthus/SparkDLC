package dev.caecorthus.sparkdlc.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.caecorthus.sparkdlc.command.admin.AntiFastRoundCommand;
import dev.caecorthus.sparkdlc.command.admin.CooldownCommand;
import dev.caecorthus.sparkdlc.command.admin.MapControlCommand;
import dev.caecorthus.sparkdlc.command.admin.SanityCommand;
import dev.caecorthus.sparkdlc.command.admin.SlimeMapCommand;
import dev.caecorthus.sparkdlc.command.admin.TaskCommand;
import dev.caecorthus.sparkdlc.command.replay.ReplayCommand;
import dev.caecorthus.sparkdlc.command.trait.TraitCommands;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.command.ServerCommandSource;

/**
 * The one place where SparkDLC registers commands. Every command of the mod is a child of the one {@code /sparkdlc}
 * root ({@code /sparkdlc setMana <amount>}, ...); the tree, permission requirement and feedback of each subcommand
 * are still built by its own class, which receives the root node and hangs its builders on it, and
 * {@link #registerAll} lists them in the order the five former mods registered their own roots before the fusion.
 * Until the fusion each of the five mods hooked {@code CommandRegistrationCallback} on its own (five listeners in
 * five classes); now there is one listener.
 *
 * <p>{@code /replay} is the one exception: it is a root of its own (the shortcut players already type) and also the
 * {@code /sparkdlc replay} subcommand, the very same node hanging under both parents (see
 * {@link ReplayCommand#register}).</p>
 *
 * <p>Two branches are not in this list because they belong to Wathe's own command tree:
 * {@code /wathe gameSettings set roleDividend third_faction} and {@code ... ghost} are attached by
 * {@code GameSettingsCommandThirdFactionMixin} when Wathe registers its command, and the list output of
 * {@code /wathe gameSettings listRoles} is a mixin into Wathe's command. Wathe's own roots
 * ({@code wathe:gameSettings}, ...) become children of the one {@code /wathe} root after all registration;
 * see {@link WatheCommandTree}.</p>
 *
 * SparkDLC 注册命令的唯一位置。本模组的所有命令都是唯一 {@code /sparkdlc} 根节点的子命令
 * （{@code /sparkdlc setMana <amount>} 等）；每条子命令的命令树、权限要求和反馈仍由它自己的类构建——类接收根节点并把自己的
 * 构建器挂在上面，{@link #registerAll} 按融合前五个模组注册各自根节点的顺序列出它们。融合之前五个模组各自监听
 * {@code CommandRegistrationCallback}（五个类里共五个监听器）；现在只有一个监听器。
 *
 * <p>{@code /replay} 是唯一的例外：它既是独立的根节点（玩家已经习惯的快捷入口），也是 {@code /sparkdlc replay}
 * 子命令，同一个节点挂在两个父节点下（见 {@link ReplayCommand#register}）。</p>
 *
 * <p>有两个分支不在此列表中，因为它们属于 Wathe 自己的命令树：{@code /wathe gameSettings set roleDividend third_faction}
 * 与 {@code ... ghost} 由 {@code GameSettingsCommandThirdFactionMixin} 在 Wathe 注册命令时挂接；
 * {@code /wathe gameSettings listRoles} 的列表输出则是对 Wathe 命令的 mixin。Wathe 自己的根节点
 * （{@code wathe:gameSettings} 等）在全部注册结束后成为唯一 {@code /wathe} 根节点的子命令，见 {@link WatheCommandTree}。</p>
 */
public final class SparkDlcCommands {
    private SparkDlcCommands() {
    }

    /** The one root literal every subcommand of the mod hangs under. / 本模组所有子命令挂载的唯一根字面量。 */
    public static final String ROOT = "sparkdlc";

    /** Hooks the one listener; called once from {@code SparkDLC#onInitialize}. / 挂接唯一的监听器；由 {@code SparkDLC#onInitialize} 调用一次。 */
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                registerAll(dispatcher));
    }

    /** Registers every command of the mod under the one {@code /sparkdlc} root. / 把本模组的全部命令注册到唯一 {@code /sparkdlc} 根节点下。 */
    public static void registerAll(CommandDispatcher<ServerCommandSource> dispatcher) {
        LiteralCommandNode<ServerCommandSource> sparkdlc =
                dispatcher.register(LiteralArgumentBuilder.literal(ROOT));

        // Replay: /replay chat, players only, no permission node; the same node is also a root of its own.
        // 回放：/replay chat，仅限玩家，无权限节点；同一个节点同时也是独立的根节点。
        ReplayCommand.register(dispatcher, sparkdlc);

        // Administrator tools of the faction layer (node sparkdlc.command.admin).
        // 阵营层的管理工具（节点 sparkdlc.command.admin）。
        CooldownCommand.register(sparkdlc);
        TaskCommand.register(sparkdlc);
        SanityCommand.register(sparkdlc);
        AntiFastRoundCommand.register(sparkdlc);
        MapControlCommand.register(sparkdlc);
        SlimeMapCommand.register(sparkdlc);

        // Tablet, detective and player-state commands (op level 2).
        // 平板、侦探与玩家状态命令（2 级 OP）。
        RoleKitCommands.register(sparkdlc);

        // Trait commands (op level 2; listTraits and the traitSlotRollChance query are open).
        // 词条命令（2 级 OP；listTraits 与 traitSlotRollChance 的查询不设限制）。
        TraitCommands.register(sparkdlc);

        // Witch faction commands, one permission node each.
        // 魔女阵营命令，各有一个权限节点。
        SetManaCommand.register(sparkdlc);
        ForceAbilityCommand.register(sparkdlc);
        ForcePromotionCommand.register(sparkdlc);
        ForceAccompliceRoleCommand.register(sparkdlc);
        GhostSettingsCommand.register(sparkdlc);
        ThirdFactionSettingsCommand.register(sparkdlc);
        WitchFactorCommand.register(sparkdlc);

        // Body-health mode switch and body-health editing (node sparkdlc.command.admin).
        // 部位血量模式开关与部位血量编辑（节点 sparkdlc.command.admin）。
        HealthModeCommand.register(sparkdlc);

        // The map editor entry (node sparkdlc.mapedit). It registers its own subtree onto the shared sparkdlc
        // root literal, which Brigadier merges into the one above.
        // 地图编辑器入口（节点 sparkdlc.mapedit）。它把自己的子树注册到共享的 sparkdlc 根字面量上，
        // Brigadier 会将其并入上面那棵树。
        dev.caecorthus.sparkdlc.mapedit.MapEditCommand.register(dispatcher);
    }

    /**
     * A second literal called {@code name} that is the same command as {@code current}: its executor, requirement
     * and redirect settings, and its children as shared node objects. Brigadier nodes hold no parent pointer, so a
     * node may sit under two parents (vanilla does the same through redirects); sharing is how {@code /replay} and
     * {@code /sparkdlc replay} stay one command without a second registration run.
     * 一个名为 {@code name}、与 {@code current} 是同一条命令的字面量：带有其执行器、权限要求与 redirect 设置，子节点为
     * 共用的节点对象。Brigadier 节点没有父指针，同一节点可以挂在两个父节点下（原版的 redirect 也是如此）；共享使
     * {@code /replay} 与 {@code /sparkdlc replay} 无需第二次注册即为同一条命令。
     */
    public static LiteralCommandNode<ServerCommandSource> share(String name,
            LiteralCommandNode<ServerCommandSource> current) {
        LiteralCommandNode<ServerCommandSource> shared = new LiteralCommandNode<>(name, current.getCommand(),
                current.getRequirement(), current.getRedirect(), current.getRedirectModifier(), current.isFork());
        for (CommandNode<ServerCommandSource> child : current.getChildren()) {
            shared.addChild(child);
        }
        return shared;
    }
}
