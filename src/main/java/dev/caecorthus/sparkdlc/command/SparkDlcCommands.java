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
import dev.caecorthus.sparkdlc.command.replay.MapVoteNamesCommand;
import dev.caecorthus.sparkdlc.command.replay.ReplayCommand;
import dev.caecorthus.sparkdlc.command.trait.TraitCommands;
import dev.caecorthus.sparkdlc.legacy.LegacyCommandAliases;
import java.util.function.Predicate;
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
 * {@code /wathe gameSettings listRoles} is a mixin into Wathe's command. Every root Wathe registers
 * ({@code wathe:gameSettings}, ...) is also a child of the one {@code /wathe} root after all registration;
 * see {@link WatheCommandTree}.</p>
 *
 * <p>The space roots {@code /sparkdlc ...} and {@code /wathe ...} are the canonical spelling. Every spelling that
 * was published before them keeps working as an alias of the legacy layer, added last: the colon roots of 2.0.1
 * ({@code /sparkdlc:setMana}) and the names of the five former mods ({@code /sparkwitch:setMana}); see
 * {@link LegacyCommandAliases}. No command class registers an old name itself.</p>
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
 * {@code /wathe gameSettings listRoles} 的列表输出则是对 Wathe 命令的 mixin。Wathe 注册的每个根节点
 * （{@code wathe:gameSettings} 等）在全部注册结束后同时也是唯一 {@code /wathe} 根节点的子命令，见 {@link WatheCommandTree}。</p>
 *
 * <p>空格形态的根节点 {@code /sparkdlc ...} 与 {@code /wathe ...} 是规范写法。此前发布过的每一种写法都作为兼容层的别名继续可用，
 * 并在最后添加：2.0.1 的冒号根节点（{@code /sparkdlc:setMana}）与五个旧模组的命令名（{@code /sparkwitch:setMana}），见
 * {@link LegacyCommandAliases}。任何命令类都不自行注册旧名字。</p>
 */
public final class SparkDlcCommands {
    private SparkDlcCommands() {
    }

    /** The one root literal every subcommand of the mod hangs under. / 本模组所有子命令挂载的唯一根字面量。 */
    public static final String ROOT = "sparkdlc";
    /** The group literal of the map tools ({@code /sparkdlc map edit}). / 地图工具的分组字面量（{@code /sparkdlc map edit}）。 */
    public static final String MAP_GROUP = "map";

    /** Hooks the one listener; called once from {@code SparkDLC#onInitialize}. / 挂接唯一的监听器；由 {@code SparkDLC#onInitialize} 调用一次。 */
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                registerAll(dispatcher));
    }

    /**
     * Registers every command of the mod under the one {@code /sparkdlc} root, then the old spellings.
     * 把本模组的全部命令注册到唯一 {@code /sparkdlc} 根节点下，然后注册旧写法。
     */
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

        // Map vote names: whether the replay names who voted for the drawn map, and the administrators' log of every
        // vote (node sparkdlc.command.admin).
        // 地图投票实名：回放是否点名把票投给抽中地图的玩家，以及每次投票的管理员日志（节点 sparkdlc.command.admin）。
        MapVoteNamesCommand.register(sparkdlc);

        // The map editor entry (node sparkdlc.command.admin, like every other administrator tool). The `map` group is
        // created here, before the editor registers its subtree onto the shared sparkdlc root literal: Brigadier
        // merges that subtree into the nodes already present, so the group keeps the requirement given here and a
        // player who may use nothing under `/sparkdlc map` is not offered it.
        // 地图编辑器入口（节点 sparkdlc.command.admin，与其他管理工具相同）。`map` 分组在这里创建，早于编辑器把自己的子树注册到
        // 共享的 sparkdlc 根字面量上：Brigadier 会把那棵子树并入已存在的节点，因此分组保留这里给出的权限要求，
        // 对 `/sparkdlc map` 下什么都不能用的玩家不会提示它。
        sparkdlc.addChild(group(MAP_GROUP));
        dev.caecorthus.sparkdlc.mapedit.MapEditCommand.register(dispatcher);

        // Team fight mode (owner 2026-12-05): its set-up (node sparkdlc.command.admin) and every player's loadout
        // screen (no node), appended after every other subcommand. Their colon roots, which only builds of the team
        // fight branch ever had, are old spellings of the legacy layer.
        // 团队战模式（所有者 2026-12-05）：模式设置（节点 sparkdlc.command.admin）与所有玩家的配装界面（无节点），追加在其他
        // 所有子命令之后。它们的冒号根节点只在团队战分支的构建中出现过，属于兼容层的旧写法。
        TeamFightCommand.register(sparkdlc);
        LoadOutCommand.register(sparkdlc);

        // Demolition mode (owner 2026-12-13: its commands are apart from the team fight's): the mode's own set-up of a
        // map (node sparkdlc.command.admin), appended last. Where its attacking team was set before (a subcommand of
        // the team fight's command) is an old spelling of the legacy layer.
        // 爆破模式（所有者 2026-12-13：它的指令与团队战的分开）：该模式自己的地图设置（节点 sparkdlc.command.admin），追加在最后。
        // 此前用来设定其进攻队伍的写法（团队战命令的一条子命令）属于兼容层的旧写法。
        DemolitionCommand.register(sparkdlc);

        // The ward of the body-health system (owner 2026-12-13): reading and editing it (node sparkdlc.command.admin),
        // appended after the modes' set-up commands above. A new command: it has no old spelling.
        // 部位血量系统的灵障（所有者 2026-12-13）：读取与编辑（节点 sparkdlc.command.admin），追加在上面各模式的设置指令之后。新指令：没有旧写法。
        WardCommand.register(sparkdlc);

        // The one-number life of the body-health system: reading and editing it (node sparkdlc.command.admin). A new
        // command: it has no old spelling.
        // 部位血量系统的单条生命：读取与编辑（节点 sparkdlc.command.admin）。新指令：没有旧写法。
        VitalityCommand.register(sparkdlc);

        // Rain-Prayer Village mode (owner 2026-12-13): its set-up on a map (node sparkdlc.command.admin), appended after
        // every other subcommand. A new command, so it has no old spelling.
        // 祈雨村模式（所有者 2026-12-13）：模式在地图上的设置（节点 sparkdlc.command.admin），追加在其他所有子命令之后。
        // 这是一条新命令，因此没有旧写法。
        RainVillageCommand.register(sparkdlc);

        // Merchants (owner 2026-12-15): binding a mob to a shop (node sparkdlc.command.admin). A new command, so it has
        // no old spelling. / 商人（所有者 2026-12-15）：把生物绑定为商店（节点 sparkdlc.command.admin）。新命令，没有旧写法。
        MerchantCommand.register(sparkdlc);

        // Old spellings last: an alias shares the finished node it stands for.
        // 旧写法放在最后：别名共用它所代表的、已经注册完成的节点。
        LegacyCommandAliases.register(dispatcher);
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
    public static <S> LiteralCommandNode<S> share(String name, CommandNode<S> current) {
        LiteralCommandNode<S> shared = new LiteralCommandNode<>(name, current.getCommand(),
                current.getRequirement(), current.getRedirect(), current.getRedirectModifier(), current.isFork());
        for (CommandNode<S> child : current.getChildren()) {
            shared.addChild(child);
        }
        return shared;
    }

    /**
     * A literal that only groups other commands ({@code /wathe}, {@code /sparkdlc map}): not executable itself, and
     * usable by a source exactly when that source may use at least one of its children. The command tree a player is
     * sent is filtered by these requirements, so a player who can use nothing below the group is not offered the
     * group either; whoever may use a child parses through the group exactly as before. The children are read when
     * the requirement is asked, so nodes added to the group later count as well.
     * 只用于给其他命令分组的字面量（{@code /wathe}、{@code /sparkdlc map}）：自身不可执行，命令源恰好在能使用其至少一个子节点时
     * 才能使用它。发给玩家的命令树按这些权限要求过滤，因此对分组下什么都不能用的玩家也不会提示分组本身；能使用某个子节点的命令源
     * 则与以前一样经由分组解析。子节点在询问权限要求时才读取，因此之后加入分组的节点同样计入。
     */
    public static <S> LiteralCommandNode<S> group(String name) {
        Group<S> requirement = new Group<>();
        LiteralCommandNode<S> group = new LiteralCommandNode<>(name, null, requirement, null, null, false);
        requirement.node = group;
        return group;
    }

    /** The requirement of {@link #group}: any child usable. / {@link #group} 的权限要求：任一子节点可用。 */
    private static final class Group<S> implements Predicate<S> {
        private CommandNode<S> node;

        @Override
        public boolean test(S source) {
            for (CommandNode<S> child : node.getChildren()) {
                if (child.canUse(source)) {
                    return true;
                }
            }
            return false;
        }
    }
}
