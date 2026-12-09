package dev.caecorthus.sparkdlc.gametest;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import dev.caecorthus.sparkdlc.legacy.LegacyCommandIds;
import dev.caecorthus.sparkdlc.legacy.LegacyIds;
import dev.caecorthus.sparkdlc.legacy.LegacyPermissions;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillRegistry;
import dev.caecorthus.sparkdlc.tablet.TabletWorldComponent;
import dev.caecorthus.sparkdlc.trait.api.TraitRegistry;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import io.netty.buffer.Unpooled;
import me.lucko.fabric.api.permissions.v0.PermissionCheckEvent;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.command.CommandRegistryAccess;
import net.minecraft.command.CommandSource;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.s2c.play.CommandTreeS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.CommandOutput;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.IntPredicate;

/**
 * Commands against the real server dispatcher: the full list of what the mod registers (pinned, so a change is
 * deliberate), the one {@code /sparkdlc} root with {@code /replay} as the same command under both of its names, the
 * one {@code /wathe} root Wathe's commands are re-rooted under, and the compatibility layer for typed ids and
 * permission nodes: an id typed in a former namespace resolves, and a permission provider that still grants or
 * denies a former node is honoured.
 * 针对真实服务器分发器的命令测试：本模组注册的完整命令列表（固定下来，任何改动都必须是有意的）、唯一的 {@code /sparkdlc} 根节点、
 * 在两个名字下是同一条命令的 {@code /replay}、Wathe 命令被重挂到的唯一 {@code /wathe} 根节点，以及输入 id 与权限节点的兼容层：
 * 以旧命名空间输入的 id 能够解析，仍在授予或拒绝旧节点的权限提供者继续生效。
 */
public final class SparkDlcCommandTest implements FabricGameTest {
    /**
     * Every executable path of the mod's own commands, in registration order: the subcommands of the one
     * {@code /sparkdlc} root (the order the five mods registered their own roots in before the fusion, with
     * {@code slimeMap} after the anti-fast-round command, then {@code healthMode}), and the
     * {@code /replay} root, which shares its node with {@code /sparkdlc replay}.
     * 本模组自有命令的全部可执行路径，按注册顺序排列：唯一 {@code /sparkdlc} 根节点的子命令（即融合前五个模组注册各自根节点的顺序，
     * 防速通命令之后是 {@code slimeMap}，然后是 {@code healthMode}），以及与 {@code /sparkdlc replay}
     * 共用节点的 {@code /replay} 根节点。
     */
    private static final List<String> CURRENT_COMMANDS = List.of(
            "sparkdlc replay",
            "sparkdlc replay chat",
            "sparkdlc clearCooldown",
            "sparkdlc clearCooldown <targets>",
            "sparkdlc addTask <task>",
            "sparkdlc addTask <task> <targets>",
            "sparkdlc deleteTask <task>",
            "sparkdlc deleteTask <task> <targets>",
            "sparkdlc completeTask <task>",
            "sparkdlc completeTask <task> <targets>",
            "sparkdlc setSanity <value>",
            "sparkdlc setSanity <value> <targets>",
            "sparkdlc antifastround",
            "sparkdlc antifastround <enabled>",
            "sparkdlc antifastround <enabled> <seconds>",
            "sparkdlc slimeMap",
            "sparkdlc slimeMap status",
            "sparkdlc slimeMap status <map>",
            "sparkdlc slimeMap save",
            "sparkdlc slimeMap save <map>",
            "sparkdlc slimeMap retry",
            "sparkdlc slimeMap retry <map>",
            "sparkdlc slimeMap scan",
            "sparkdlc emergencyMeetingChances <num>",
            "sparkdlc voteTime <sec>",
            "sparkdlc detectiveCaseLimit",
            "sparkdlc detectiveCaseLimit <num>",
            "sparkdlc tabletChatInterval",
            "sparkdlc tabletChatInterval <sec>",
            "sparkdlc setPlayerAlive <player>",
            "sparkdlc setPlayerDead <player>",
            "sparkdlc listTraits",
            "sparkdlc enableTrait <trait>",
            "sparkdlc disableTrait <trait>",
            "sparkdlc addTrait <trait> <players>",
            "sparkdlc removeTrait <trait> <players>",
            "sparkdlc clearTraits <players>",
            "sparkdlc listPlayerTraits <players>",
            "sparkdlc traitSlotRollChance",
            "sparkdlc traitSlotRollChance <percent>",
            "sparkdlc setMana <amount>",
            "sparkdlc setMana <amount> <targets>",
            "sparkdlc forceAbility <ability> <players>",
            "sparkdlc forcePromotion <promotionRole> <players>",
            "sparkdlc forceAccompliceRole <role> <players>",
            "sparkdlc ghostChance <chance>",
            "sparkdlc ghostMinRequirement <players>",
            "sparkdlc thirdFactionMinRequirement <players>",
            "sparkdlc witchFactor",
            "sparkdlc witchFactor Rule Divide",
            "sparkdlc witchFactor Rule MaxCarrier",
            "sparkdlc witchFactor DivideMode <num>",
            "sparkdlc witchFactor MaxCarrierMode unlimited",
            "sparkdlc witchFactor MaxCarrierMode <num>",
            "sparkdlc healthMode",
            "sparkdlc healthMode on",
            "sparkdlc healthMode off",
            "sparkdlc healthMode set <targets> <part> <value>",
            "sparkdlc healthMode reset <targets>",
            "sparkdlc map edit",
            "replay",
            "replay chat");

    /** The two dividend branches the mod adds under Wathe's role-dividend node. / 本模组挂在 Wathe 职业除数节点下的两个除数分支。 */
    private static final List<String> WATHE_DIVIDEND_BRANCHES = List.of(
            "wathe gameSettings set roleDividend third_faction <dividend>",
            "wathe gameSettings set roleDividend ghost <dividend>");

    /**
     * The namespaced roots Wathe 1.5.6 registers, expected as children of the one {@code /wathe} root after the
     * re-rooting, in registration order (bytecode order of the registration lambda of {@code Wathe#onInitialize}).
     * {@code UpdateDoorsCommand} ships in the jar but is never registered, so no {@code updateDoors} node exists.
     * Wathe 1.5.6 注册的带命名空间根节点，重挂之后应作为唯一 {@code /wathe} 根节点的子节点存在，按注册顺序排列
     * （{@code Wathe#onInitialize} 注册 lambda 的字节码顺序）。{@code UpdateDoorsCommand} 虽在 jar 中但从未被注册，
     * 因此不存在 {@code updateDoors} 节点。
     */
    private static final List<String> WATHE_SUBCOMMANDS = List.of(
            "mapVariables", "gameSettings", "config", "giveRoomKey", "start", "stop", "setVisual", "forceRole",
            "setTimer", "setMoney", "mapvote");

    /**
     * The per-map write branches of {@code wathe mapVariables set} that must be gone: the Slime world layout made
     * them meaningless.
     * {@code wathe mapVariables set} 下必须消失的每图写入分支：Slime 世界布局使它们失去了意义。
     */
    private static final List<String> RETIRED_MAP_VARIABLE_WRITES = List.of(
            "readyArea", "playAreaOffset", "resetTemplateArea", "resetPasteOffset");

    /**
     * One input per shape of every current {@code /sparkdlc} command. Selectors only have to parse; nothing here is
     * executed.
     * 每条当前 {@code /sparkdlc} 命令的每种形态各一条输入。选择器只需能解析；这里不执行任何命令。
     */
    private static final List<String> SAMPLE_INPUTS = List.of(
            "sparkdlc clearCooldown", "sparkdlc clearCooldown @a",
            "sparkdlc addTask Sleep", "sparkdlc addTask All @a",
            "sparkdlc deleteTask Eat", "sparkdlc deleteTask Drink @a",
            "sparkdlc completeTask outside", "sparkdlc completeTask Breathe_Air @a",
            "sparkdlc setSanity 50", "sparkdlc setSanity -12.5 @a",
            "sparkdlc antifastround", "sparkdlc antifastround true", "sparkdlc antifastround false 30",
            "sparkdlc emergencyMeetingChances 1",
            "sparkdlc voteTime 60",
            "sparkdlc detectiveCaseLimit", "sparkdlc detectiveCaseLimit 2",
            "sparkdlc tabletChatInterval", "sparkdlc tabletChatInterval 1.5",
            "sparkdlc setPlayerAlive @p", "sparkdlc setPlayerDead @p",
            "sparkdlc listTraits",
            "sparkdlc enableTrait anxiety", "sparkdlc disableTrait sparkdlc:anxiety",
            "sparkdlc addTrait anxiety @a", "sparkdlc removeTrait sparktraits:anxiety @a",
            "sparkdlc clearTraits @a", "sparkdlc listPlayerTraits @a",
            "sparkdlc traitSlotRollChance", "sparkdlc traitSlotRollChance 50",
            "sparkdlc setMana 5", "sparkdlc setMana 5 @a",
            "sparkdlc forceAbility bell_echo @a",
            "sparkdlc forcePromotion curser @a",
            "sparkdlc forceAccompliceRole accomplice @a",
            "sparkdlc ghostChance 50", "sparkdlc ghostMinRequirement 4",
            "sparkdlc thirdFactionMinRequirement 4",
            "sparkdlc witchFactor", "sparkdlc witchFactor Rule Divide", "sparkdlc witchFactor Rule MaxCarrier",
            "sparkdlc witchFactor DivideMode 3", "sparkdlc witchFactor MaxCarrierMode unlimited",
            "sparkdlc witchFactor MaxCarrierMode 2",
            "sparkdlc map edit");

    /**
     * Current permission node to the subcommands it guards. The nodes and their former names come from the legacy
     * table; which subcommand asks which node is pinned here.
     * 当前权限节点到它所守护子命令的映射。节点及其旧名字来自对照表；哪条子命令询问哪个节点固定在这里。
     */
    private static final Map<String, List<String>> NODE_COMMANDS = Map.of(
            "sparkdlc.command.admin", List.of("clearCooldown", "addTask", "deleteTask",
                    "completeTask", "setSanity", "antifastround",
                    "slimeMap", "healthMode"),
            "sparkdlc.command.setmana", List.of("setMana"),
            "sparkdlc.command.forceability", List.of("forceAbility"),
            "sparkdlc.command.forcepromotion", List.of("forcePromotion"),
            "sparkdlc.command.forceaccomplicerole", List.of("forceAccompliceRole"),
            "sparkdlc.command.ghostchance", List.of("ghostChance"),
            "sparkdlc.command.ghostminrequirement", List.of("ghostMinRequirement"),
            "sparkdlc.command.thirdfactionminrequirement", List.of("thirdFactionMinRequirement"),
            "sparkdlc.command.witch_factor", List.of("witchFactor"));
    /** The one renamed node that guards an item instead of a command. / 唯一保护物品而非命令的改名节点。 */
    private static final String ITEM_NODE = "sparkdlc.item.riftgateremover";
    /** Commands that never had a permission node: only the op level decides. / 从来没有权限节点的命令：只由 OP 等级决定。 */
    private static final List<String> COMMANDS_WITHOUT_A_NODE = List.of(
            "emergencyMeetingChances", "voteTime", "detectiveCaseLimit",
            "tabletChatInterval", "setPlayerAlive", "setPlayerDead",
            "enableTrait", "disableTrait", "addTrait", "removeTrait",
            "clearTraits", "listPlayerTraits");

    /**
     * Stand-in for a permission provider such as LuckPerms: answers only for the probe source of this class, from
     * {@link #PROVIDER_ANSWERS}, falling back to {@link #providerDefault}.
     * 代替 LuckPerms 之类的权限提供者：只对本类的探测命令源作答，答案取自 {@link #PROVIDER_ANSWERS}，否则为
     * {@link #providerDefault}。
     */
    private static final String PROBE_NAME = "SparkDlcCommandTest permission probe";
    private static final Map<String, TriState> PROVIDER_ANSWERS = new HashMap<>();
    private static TriState providerDefault = TriState.DEFAULT;
    private static boolean providerRegistered;

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCommandListIsPinned(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        CommandDispatcher<ServerCommandSource> dispatcher = server.getCommandManager().getDispatcher();
        List<String> own = new ArrayList<>();
        List<String> all = List.of(dispatcher.getAllUsage(dispatcher.getRoot(), server.getCommandSource(), false));
        for (String command : all) {
            String root = rootOf(command);
            if (root.equals("replay") || root.equals("sparkdlc")) {
                own.add(command);
            }
        }
        if (!own.equals(CURRENT_COMMANDS)) {
            Set<String> missing = new TreeSet<>(CURRENT_COMMANDS);
            own.forEach(missing::remove);
            Set<String> unexpected = new TreeSet<>(own);
            CURRENT_COMMANDS.forEach(unexpected::remove);
            throw new GameTestException("the commands of the mod changed (or their order). Missing: " + missing
                    + "; not pinned: " + unexpected + "; registered: " + own);
        }
        for (String branch : WATHE_DIVIDEND_BRANCHES) {
            if (!all.contains(branch)) {
                throw new GameTestException("missing " + branch);
            }
        }
        context.complete();
    }

    /**
     * No colon-shaped command of this migration may survive: no {@code sparkdlc:xxx}, no former-mod root
     * ({@code sparkwitch:setMana}, the three misspelt role-kit roots) and no {@code wathe:xxx}. Typing one is an
     * unknown command. Another mod's namespaced root ({@code noellesroles:heliumbuzz}) is not this migration's to
     * move and stays out of the check.
     * 迁移之后不得残留本次迁移的冒号形态命令：没有 {@code sparkdlc:xxx}、没有旧模组的根节点
     * （{@code sparkwitch:setMana} 与三个拼写错误的职业套件根节点），也没有 {@code wathe:xxx}。
     * 输入其中任何一个都是未知命令。其他模组的带命名空间根节点（{@code noellesroles:heliumbuzz}）
     * 不属于本次迁移的移动范围，不在检查之列。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void noColonCommandSurvives(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        CommandDispatcher<ServerCommandSource> dispatcher = server.getCommandManager().getDispatcher();
        List<String> colonRoots = new ArrayList<>();
        for (CommandNode<ServerCommandSource> node : dispatcher.getRoot().getChildren()) {
            String name = node.getName();
            if (name.startsWith("sparkdlc:") || name.startsWith("wathe:") || name.startsWith("sparkwitch:")
                    || name.startsWith("sparkstrength:") || name.startsWith("sparkStrength:")
                    || name.startsWith("sparkstength:") || name.startsWith("sparktraits:")
                    || name.startsWith("sparkfactionapi:")) {
                colonRoots.add(name);
            }
        }
        if (!colonRoots.isEmpty()) {
            throw new GameTestException("colon-shaped command roots survived: " + colonRoots);
        }
        ServerCommandSource source = server.getCommandSource();
        for (String input : List.of("sparkdlc:setMana 5", "sparkwitch:setMana 5", "sparkstength:voteTime 60",
                "wathe:gameSettings help", "sparkdlc:map edit")) {
            ParseResults<ServerCommandSource> parse = dispatcher.parse(input, source);
            if (!parse.getExceptions().isEmpty() || parse.getContext().getCommand() == null
                    || parse.getReader().canRead()) {
                continue;
            }
            throw new GameTestException("'" + input + "' still parses as a command");
        }
        context.complete();
    }

    /**
     * {@code /replay} and {@code /sparkdlc replay} are the same command, not a look-alike: the same executor and
     * requirement objects on the node, the same child nodes, and the same parse for every input. The packet the
     * client receives copes with the shared node, and the rebuilt client tree knows both names with the same shape.
     * {@code /replay} 与 {@code /sparkdlc replay} 是同一条命令，而不是相似的另一条：节点上是同一个执行器与权限要求对象，
     * 子节点相同，并且每条输入的解析结果相同。客户端收到的命令树数据包能处理共享节点，重建出的客户端命令树以相同结构包含两个名字。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void replayIsTheSameCommandUnderBothNames(TestContext context) throws ReflectiveOperationException {
        MinecraftServer server = context.getWorld().getServer();
        CommandManager commands = server.getCommandManager();
        CommandDispatcher<ServerCommandSource> dispatcher = commands.getDispatcher();
        CommandNode<ServerCommandSource> sparkdlc = dispatcher.getRoot().getChild("sparkdlc");
        CommandNode<ServerCommandSource> subcommand = sparkdlc == null ? null : sparkdlc.getChild("replay");
        CommandNode<ServerCommandSource> root = dispatcher.getRoot().getChild("replay");
        if (subcommand == null || root == null) {
            throw new GameTestException("missing one of the replay entries: subcommand " + subcommand
                    + ", root " + root);
        }
        if (root.getCommand() != subcommand.getCommand() || root.getRequirement() != subcommand.getRequirement()
                || root.getRedirect() != null
                || !sameNodes(List.copyOf(root.getChildren()), List.copyOf(subcommand.getChildren()))) {
            throw new GameTestException("/replay is not the same command as /sparkdlc replay");
        }

        // What a client is sent: the tree built for a player and the command tree packet must cope with the shared
        // nodes, and the tree a client rebuilds from the packet must know both names with the same shape. The tree is
        // filtered by what the source may use, and /replay requires a player, so the source here is a mock player at
        // operator level — the server console would see neither replay entry at all.
        // 客户端收到的内容：为玩家构建的命令树和命令树数据包必须能处理共享节点；客户端根据数据包重建的命令树必须以相同结构
        // 包含两个名字。命令树按命令源可用的内容过滤，而 /replay 仅限玩家，因此这里的命令源是 OP 级别的模拟玩家——
        // 服务器控制台根本看不到任何 replay 入口。
        var player = net.fabricmc.fabric.api.entity.FakePlayer.get(context.getWorld(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "CommandTreeProbe"));
        ServerCommandSource source = player.getCommandSource().withLevel(4);
        RootCommandNode<CommandSource> built = new RootCommandNode<>();
        Map<CommandNode<ServerCommandSource>, CommandNode<CommandSource>> builtNodes = new HashMap<>();
        builtNodes.put(dispatcher.getRoot(), built);
        Method makeTreeForSource = CommandManager.class.getDeclaredMethod("makeTreeForSource", CommandNode.class,
                CommandNode.class, ServerCommandSource.class, Map.class);
        makeTreeForSource.setAccessible(true);
        makeTreeForSource.invoke(commands, dispatcher.getRoot(), built, source, builtNodes);

        PacketByteBuf buffer = new PacketByteBuf(Unpooled.buffer());
        CommandTreeS2CPacket.CODEC.encode(buffer, new CommandTreeS2CPacket(built));
        RootCommandNode<CommandSource> received = CommandTreeS2CPacket.CODEC.decode(buffer).getCommandTree(
                CommandRegistryAccess.of(server.getRegistryManager(), server.getSaveProperties().getEnabledFeatures()));
        CommandNode<CommandSource> clientRoot = received.getChild("replay");
        CommandNode<CommandSource> clientSparkdlc = received.getChild("sparkdlc");
        CommandNode<CommandSource> clientSubcommand = clientSparkdlc == null ? null : clientSparkdlc.getChild("replay");
        if (clientRoot == null || clientSubcommand == null
                || (clientRoot.getCommand() == null) != (clientSubcommand.getCommand() == null)
                || !List.copyOf(clientRoot.getChildren()).equals(List.copyOf(clientSubcommand.getChildren()))) {
            throw new GameTestException("the client sees /replay and /sparkdlc replay with different shapes");
        }
        CommandDispatcher<CommandSource> client = new CommandDispatcher<>(received);
        for (String input : List.of("sparkdlc clearCooldown @a", "sparkdlc addTask Sleep", "replay",
                "replay chat", "sparkdlc replay", "sparkdlc replay chat",
                "sparkdlc enableTrait anxiety", "sparkdlc setMana 5 @a")) {
            ParseResults<CommandSource> parse = client.parse(input, source);
            if (parse.getReader().canRead() || !parse.getExceptions().isEmpty()
                    || parse.getContext().getCommand() == null) {
                throw new GameTestException("a client would show '" + input + "' as an unknown command");
            }
        }
        context.complete();
    }

    /**
     * Wathe's commands hang under the one {@code /wathe} root: every subcommand Wathe registers is there with its
     * own permission requirement and executable shape, the mod's two dividend branches sit in the settings tree, and
     * the per-map write branches the Slime layout retired are gone while the other variables stay.
     * Wathe 的命令挂在唯一的 {@code /wathe} 根节点下：Wathe 注册的每条子命令都带着自己的权限要求与可执行形态存在，
     * 本模组的两个除数分支位于设置树中，被 Slime 布局淘汰的每图写入分支已经消失，其余变量仍在。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void watheCommandsAreUnderTheWatheRoot(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        CommandDispatcher<ServerCommandSource> dispatcher = server.getCommandManager().getDispatcher();
        CommandNode<ServerCommandSource> wathe = dispatcher.getRoot().getChild("wathe");
        if (wathe == null) {
            throw new GameTestException("the /wathe root is missing");
        }
        List<String> children = new ArrayList<>();
        for (CommandNode<ServerCommandSource> child : wathe.getChildren()) {
            children.add(child.getName());
        }
        if (!children.equals(WATHE_SUBCOMMANDS)) {
            throw new GameTestException("the /wathe subcommands changed: expected " + WATHE_SUBCOMMANDS
                    + ", found " + children);
        }
        for (CommandNode<ServerCommandSource> child : wathe.getChildren()) {
            if (child.getChildren().isEmpty() && child.getCommand() == null) {
                throw new GameTestException("wathe " + child.getName() + " lost its shape in the move");
            }
        }

        CommandNode<ServerCommandSource> set = child(child(wathe, "mapVariables"), "set");
        if (set == null) {
            throw new GameTestException("wathe mapVariables has no set branch");
        }
        for (String retired : RETIRED_MAP_VARIABLE_WRITES) {
            if (set.getChild(retired) != null) {
                throw new GameTestException("wathe mapVariables set " + retired + " should be retired");
            }
        }
        for (String kept : List.of("spawnPosition", "playArea", "gameModeAndMapEffect")) {
            if (set.getChild(kept) == null) {
                throw new GameTestException("wathe mapVariables set " + kept + " should still exist");
            }
        }

        CommandNode<ServerCommandSource> roleDividend = child(child(child(wathe, "gameSettings"), "set"),
                "roleDividend");
        if (roleDividend == null || roleDividend.getChild("third_faction") == null
                || roleDividend.getChild("ghost") == null) {
            throw new GameTestException("the dividend branches of wathe gameSettings set roleDividend are missing");
        }

        // The re-rooted tree must still parse: one playable input per representative command.
        // 重挂后的命令树必须仍能解析：每条代表性命令各一条可执行输入。
        ServerCommandSource source = server.getCommandSource();
        for (String input : List.of("wathe gameSettings help", "wathe mapVariables help", "wathe mapvote")) {
            ParseResults<ServerCommandSource> parse = dispatcher.parse(input, source);
            if (parse.getContext().getCommand() == null || !parse.getExceptions().isEmpty()) {
                throw new GameTestException("'" + input + "' does not parse after the re-rooting: "
                        + parse.getExceptions());
            }
        }
        for (String input : List.of("wathe mapVariables set readyArea 0 0 0 1 1 1",
                "wathe mapVariables set resetPasteOffset 0 0 0")) {
            ParseResults<ServerCommandSource> parse = dispatcher.parse(input, source);
            if (parse.getExceptions().isEmpty() && parse.getContext().getCommand() != null
                    && !parse.getReader().canRead()) {
                throw new GameTestException("'" + input + "' still parses; the branch should be retired");
            }
        }
        context.complete();
    }

    /**
     * End to end through {@code CommandManager}: a subcommand that is executable by itself, a query, and a change
     * made through the tree that a second query reads back. Each run answers exactly once.
     * 经由 {@code CommandManager} 的端到端执行：本身可执行的子命令、一次查询，以及通过命令树做出、再由第二次查询读回的修改。
     * 每次执行恰好应答一次。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theNewCommandsRunEndToEnd(TestContext context) {
        ServerWorld world = context.getWorld();
        TraitWorldComponent traits = TraitWorldComponent.KEY.get(world);
        float chanceBefore = traits.getTraitSlotRollChance();
        // The tablet commands set every world; each world gets its own values back. / 平板命令会设置所有世界；各世界恢复各自的值。
        Map<ServerWorld, int[]> tabletBefore = new HashMap<>();
        for (ServerWorld each : world.getServer().getWorlds()) {
            TabletWorldComponent tablet = TabletWorldComponent.KEY.get(each);
            tabletBefore.put(each, new int[]{tablet.chatIntervalTicks(), tablet.meetingDurationTicks()});
        }
        try {
            expectSingleAnswer(world, "sparkdlc antifastround");
            expectSingleAnswer(world, "sparkdlc traitSlotRollChance");
            expectSingleAnswer(world, "sparkdlc detectiveCaseLimit");
            expectSingleAnswer(world, "sparkdlc witchFactor");

            List<String> interval = run(world, "sparkdlc tabletChatInterval 2.5");
            List<String> intervalBack = run(world, "sparkdlc tabletChatInterval");
            if (interval.size() != 1 || !interval.getFirst().contains("2.5") || intervalBack.size() != 1
                    || !intervalBack.getFirst().contains("2.5")) {
                throw new GameTestException("sparkdlc tabletChatInterval 2.5 answered " + interval
                        + ", then sparkdlc tabletChatInterval answered " + intervalBack);
            }

            List<String> set = run(world, "sparkdlc traitSlotRollChance 37");
            List<String> readBack = run(world, "sparkdlc traitSlotRollChance");
            if (set.size() != 1 || !set.getFirst().contains("37") || readBack.size() != 1
                    || !readBack.getFirst().contains("37")) {
                throw new GameTestException("sparkdlc traitSlotRollChance 37 answered " + set
                        + ", then sparkdlc traitSlotRollChance answered " + readBack);
            }
        } finally {
            traits.setTraitSlotRollChance(chanceBefore);
            tabletBefore.forEach((each, values) -> {
                TabletWorldComponent.KEY.get(each).setChatIntervalTicks(values[0]);
                TabletWorldComponent.KEY.get(each).setMeetingDurationTicks(values[1]);
            });
        }
        context.complete();
    }

    /**
     * A trait, skill or role id typed in a former namespace gives the same result as the current id; an unknown old
     * id is reported, not guessed; suggestions offer current ids only.
     * 以旧命名空间输入的词条、技能或职业 id 与当前 id 结果相同；未知的旧 id 会报错而不是被猜测；补全只提供当前 id。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void typedOldIdsResolveToCurrentIds(TestContext context) throws CommandSyntaxException {
        ServerWorld world = context.getWorld();
        MinecraftServer server = world.getServer();
        CommandDispatcher<ServerCommandSource> dispatcher = server.getCommandManager().getDispatcher();
        ServerCommandSource source = server.getCommandSource();

        int traits = 0;
        for (Map.Entry<String, String> trait : LegacyIds.renamed("trait").entrySet()) {
            Identifier current = Identifier.of(trait.getValue());
            if (TraitRegistry.contains(current)) {
                expectResolved(LegacyCommandIds.trait(Identifier.of(trait.getKey())), current);
                traits++;
            }
        }
        int skills = 0;
        for (Map.Entry<String, String> skill : LegacyIds.renamed("skill").entrySet()) {
            Identifier current = Identifier.of(skill.getValue());
            if (WitchSkillRegistry.get(current) != null) {
                expectResolved(LegacyCommandIds.skill(Identifier.of(skill.getKey())), current);
                skills++;
            }
        }
        if (traits < 40 || skills < 15) {
            throw new GameTestException("expected the traits and skills that existed before the rename, found "
                    + traits + " traits and " + skills + " skills with an old id");
        }

        // Saved state: the trait toggle stores the id it was given. / 持久化状态：词条开关保存的是传入的 id。
        Identifier anxiety = Identifier.of("sparkdlc", "anxiety");
        TraitWorldComponent worldTraits = TraitWorldComponent.KEY.get(world);
        boolean enabledBefore = worldTraits.isTraitEnabled(anxiety);
        try {
            run(world, "sparkdlc disableTrait sparktraits:anxiety");
            if (worldTraits.isTraitEnabled(anxiety)) {
                throw new GameTestException("sparkdlc disableTrait sparktraits:anxiety did not disable " + anxiety);
            }
            run(world, "sparkdlc enableTrait sparktraits:anxiety");
            if (!worldTraits.isTraitEnabled(anxiety)) {
                throw new GameTestException("sparkdlc enableTrait sparktraits:anxiety did not enable " + anxiety);
            }
            run(world, "sparkdlc disableTrait anxiety");
            if (worldTraits.isTraitEnabled(anxiety)) {
                throw new GameTestException("sparkdlc disableTrait anxiety did not disable " + anxiety);
            }
        } finally {
            worldTraits.setTraitEnabled(anxiety, enabledBefore);
        }

        // With nobody online a command whose id resolved stops at the player selector; an unknown id stops earlier.
        // 没有玩家在线时，id 解析成功的命令会停在玩家选择器；未知 id 则更早失败。
        for (String command : List.of(
                "sparkdlc addTrait sparktraits:anxiety @a",
                "sparkdlc removeTrait sparktraits:anxiety @a",
                "sparkdlc removeTrait sparkdlc:anxiety @a",
                "sparkdlc forceAbility sparkwitch:bell_echo @a",
                "sparkdlc forceAbility bell_echo @a",
                "sparkdlc forcePromotion sparkwitch:curser @a",
                "sparkdlc forcePromotion sparkwitch:wind_spirit @a",
                "sparkdlc forcePromotion sparkdlc:vendetta @a",
                "sparkdlc forceAccompliceRole sparkwitch:accomplice @a",
                "sparkdlc forceAccompliceRole accomplice @a")) {
            CommandSyntaxException failure = failureOf(dispatcher, command, source);
            if (failure == null || failure.getType() != EntityArgumentType.PLAYER_NOT_FOUND_EXCEPTION) {
                throw new GameTestException("'" + command + "' should resolve its id and stop at the empty player"
                        + " selector, but: " + (failure == null ? "it ran" : failure.getMessage()));
            }
        }
        for (String command : List.of(
                "sparkdlc addTrait sparktraits:no_such_trait @a",
                "sparkdlc addTrait sparktraits:wraith @a",
                "sparkdlc enableTrait sparkwitch:anxiety",
                "sparkdlc forceAbility sparktraits:bell_echo @a",
                "sparkdlc forcePromotion sparkwitch:no_such_role @a",
                "sparkdlc forceAccompliceRole sparktraits:accomplice @a")) {
            CommandSyntaxException failure = failureOf(dispatcher, command, source);
            if (failure == null || failure.getType() == EntityArgumentType.PLAYER_NOT_FOUND_EXCEPTION) {
                throw new GameTestException("'" + command + "' names no current id and must be rejected as unknown");
            }
        }

        for (String command : List.of("sparkdlc enableTrait ", "sparkdlc addTrait ", "sparkdlc forceAbility ",
                "sparkdlc forcePromotion ", "sparkdlc forceAccompliceRole ", "sparkdlc addTask ")) {
            List<String> suggestions = suggestions(dispatcher, command, source);
            if (suggestions.isEmpty()) {
                throw new GameTestException("'" + command + "' offers no suggestions");
            }
            for (String suggestion : suggestions) {
                int colon = suggestion.indexOf(':');
                if (colon > 0 && LegacyIds.isLegacyNamespace(suggestion.substring(0, colon))) {
                    throw new GameTestException("'" + command + "' suggests the old id " + suggestion);
                }
            }
        }
        context.complete();
    }

    /**
     * Every sample input parses through the real dispatcher: the pinned tree shape accepts exactly the inputs the
     * pin list promises, selector arguments included. Nothing is executed, so no player has to be online.
     * 每条示例输入都能通过真实的分发器解析：固定的树形恰好接受 pin 列表承诺的输入，包括选择器参数。
     * 这里不执行任何命令，因此无需玩家在线。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePinnedSampleInputsParse(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        CommandDispatcher<ServerCommandSource> dispatcher = server.getCommandManager().getDispatcher();
        ServerCommandSource source = server.getCommandSource();
        for (String input : SAMPLE_INPUTS) {
            ParseResults<ServerCommandSource> parse = dispatcher.parse(input, source);
            if (parse.getContext().getCommand() == null || !parse.getExceptions().isEmpty()
                    || parse.getReader().canRead()) {
                throw new GameTestException("'" + input + "' does not parse fully: exceptions "
                        + parse.getExceptions() + ", remainder '"
                        + parse.getReader().getString().substring(parse.getReader().getCursor()) + "'");
            }
        }
        context.complete();
    }

    /**
     * The map editor entry {@code /sparkdlc map edit} asks the administrator node with its legacy fallback chain,
     * like every other administrator command: an operator passes, a plain user is refused, and a permission
     * provider's answer on the current or the former node decides in between. The bare {@code map} literal carries
     * no requirement of its own, so the check targets the executable {@code edit} leaf.
     * 地图编辑器入口 {@code /sparkdlc map edit} 与其他管理员命令一样，要求管理员节点及其旧名回退链：
     * 管理员通过，普通用户被拒绝，权限提供者对当前或旧节点的回答决定中间情形。裸 {@code map} 字面量自身不带权限要求，
     * 因此检查针对可执行的 {@code edit} 叶子。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theMapEditEntryIsAdminGuarded(TestContext context) {
        ServerWorld world = context.getWorld();
        CommandNode<ServerCommandSource> sparkdlc = world.getServer().getCommandManager().getDispatcher()
                .getRoot().getChild("sparkdlc");
        CommandNode<ServerCommandSource> edit = child(child(sparkdlc, "map"), "edit");
        if (edit == null) {
            throw new GameTestException("missing /sparkdlc map edit");
        }
        if (edit.getCommand() == null) {
            throw new GameTestException("/sparkdlc map edit has no executor");
        }
        registerProvider();
        String node = "sparkdlc.command.admin";
        String formerNode = LegacyPermissions.legacyNodes(node).getFirst();
        Check check = new Check("map edit", level -> edit.canUse(probe(world, level)));
        try {
            expect(check, 0, false, "no provider answer, not an operator");
            expect(check, 2, true, "no provider answer, operator");
            PROVIDER_ANSWERS.put(formerNode, TriState.TRUE);
            expect(check, 0, true, "former node " + formerNode + " granted");
            PROVIDER_ANSWERS.put(formerNode, TriState.FALSE);
            expect(check, 4, false, "former node " + formerNode + " denied to an operator");
            PROVIDER_ANSWERS.put(node, TriState.TRUE);
            expect(check, 0, true, "current node granted, former node denied");
            PROVIDER_ANSWERS.put(node, TriState.FALSE);
            PROVIDER_ANSWERS.put(formerNode, TriState.TRUE);
            expect(check, 4, false, "current node denied, former node granted");
        } finally {
            PROVIDER_ANSWERS.clear();
        }
        context.complete();
    }

    /**
     * A permission provider is simulated through fabric-permissions-api's own event. For every renamed node, on the
     * subcommand that asks it: the current node decides when set, otherwise the former node, otherwise the op
     * level; an explicit deny on the former node also stops an operator. Commands that never had a node still
     * ignore every provider.
     * 通过 fabric-permissions-api 自身的事件模拟权限提供者。对每个改名的节点、在询问它的子命令上：当前节点已设置时由它决定，
     * 否则由旧节点决定，再否则由 OP 等级决定；旧节点上的明确拒绝同样能拦住管理员。从来没有节点的命令仍然不理会任何权限提供者。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void formerPermissionNodesAreStillHonoured(TestContext context) {
        ServerWorld world = context.getWorld();
        CommandDispatcher<ServerCommandSource> dispatcher = world.getServer().getCommandManager().getDispatcher();
        CommandNode<ServerCommandSource> sparkdlc = dispatcher.getRoot().getChild("sparkdlc");
        if (sparkdlc == null) {
            throw new GameTestException("the /sparkdlc root is missing");
        }
        registerProvider();
        Set<String> renamedNodes = new TreeSet<>(LegacyIds.renamed("permission").values());
        Set<String> pinnedNodes = new TreeSet<>(NODE_COMMANDS.keySet());
        pinnedNodes.add(ITEM_NODE);
        if (!renamedNodes.equals(pinnedNodes)) {
            throw new GameTestException("the permission rows of legacy-ids.tsv changed: " + renamedNodes);
        }
        try {
            for (String node : renamedNodes) {
                List<String> formerNodes = LegacyPermissions.legacyNodes(node);
                if (formerNodes.size() != 1) {
                    throw new GameTestException(node + " should have one former name, has " + formerNodes);
                }
                String formerNode = formerNodes.getFirst();
                List<Check> checks = new ArrayList<>();
                checks.add(new Check(node, level -> LegacyPermissions.check(probe(world, level), node, 2)));
                for (String command : NODE_COMMANDS.getOrDefault(node, List.of())) {
                    CommandNode<ServerCommandSource> subcommand = sparkdlc.getChild(command);
                    if (subcommand == null) {
                        throw new GameTestException("missing /sparkdlc " + command);
                    }
                    checks.add(new Check(command, level -> subcommand.canUse(probe(world, level))));
                }
                for (Check check : checks) {
                    expect(check, 0, false, "no provider answer, not an operator");
                    expect(check, 2, true, "no provider answer, operator");
                    PROVIDER_ANSWERS.put(formerNode, TriState.TRUE);
                    expect(check, 0, true, "former node " + formerNode + " granted");
                    PROVIDER_ANSWERS.put(formerNode, TriState.FALSE);
                    expect(check, 4, false, "former node " + formerNode + " denied to an operator");
                    PROVIDER_ANSWERS.put(node, TriState.TRUE);
                    expect(check, 0, true, "current node granted, former node denied");
                    PROVIDER_ANSWERS.put(node, TriState.FALSE);
                    PROVIDER_ANSWERS.put(formerNode, TriState.TRUE);
                    expect(check, 4, false, "current node denied, former node granted");
                    PROVIDER_ANSWERS.clear();
                }
            }
            for (String command : COMMANDS_WITHOUT_A_NODE) {
                CommandNode<ServerCommandSource> subcommand = sparkdlc.getChild(command);
                if (subcommand == null) {
                    throw new GameTestException("missing /sparkdlc " + command);
                }
                Check check = new Check(command, level -> subcommand.canUse(probe(world, level)));
                providerDefault = TriState.TRUE;
                expect(check, 0, false, "a provider that grants everything, not an operator");
                providerDefault = TriState.FALSE;
                expect(check, 2, true, "a provider that denies everything, operator");
                providerDefault = TriState.DEFAULT;
            }
        } finally {
            PROVIDER_ANSWERS.clear();
            providerDefault = TriState.DEFAULT;
        }
        context.complete();
    }

    private record Check(String what, IntPredicate allowedAtLevel) {
    }

    private static void expect(Check check, int level, boolean allowed, String situation) {
        if (check.allowedAtLevel().test(level) != allowed) {
            throw new GameTestException(check.what() + " must be " + (allowed ? "allowed" : "refused") + " at op level "
                    + level + ": " + situation);
        }
    }

    private static void registerProvider() {
        if (!providerRegistered) {
            providerRegistered = true;
            PermissionCheckEvent.EVENT.register((source, permission) ->
                    source instanceof ServerCommandSource server && PROBE_NAME.equals(server.getName())
                            ? PROVIDER_ANSWERS.getOrDefault(permission, providerDefault)
                            : TriState.DEFAULT);
        }
    }

    private static ServerCommandSource probe(ServerWorld world, int level) {
        return source(world, level, PROBE_NAME, new ArrayList<>());
    }

    /** A command source that records what it is told instead of broadcasting it. / 记录收到的消息而不广播的命令源。 */
    private static ServerCommandSource source(ServerWorld world, int level, String name, List<String> answers) {
        CommandOutput output = new CommandOutput() {
            @Override
            public void sendMessage(Text message) {
                answers.add(message.getString());
            }

            @Override
            public boolean shouldReceiveFeedback() {
                return true;
            }

            @Override
            public boolean shouldTrackOutput() {
                return true;
            }

            @Override
            public boolean shouldBroadcastConsoleToOps() {
                return false;
            }
        };
        return new ServerCommandSource(output, Vec3d.ZERO, Vec2f.ZERO, world, level, name, Text.literal(name),
                world.getServer(), null);
    }

    /** Runs a command the way the server does and returns everything it answered. / 按服务器的方式执行命令，返回它的全部应答。 */
    private static List<String> run(ServerWorld world, String command) {
        List<String> answers = new ArrayList<>();
        world.getServer().getCommandManager()
                .executeWithPrefix(source(world, 4, "SparkDlcCommandTest", answers), command);
        return answers;
    }

    private static void expectSingleAnswer(ServerWorld world, String command) {
        List<String> answers = run(world, command);
        if (answers.size() != 1 || answers.getFirst().isBlank()) {
            throw new GameTestException("'" + command + "' answered " + answers);
        }
    }

    private static void expectResolved(Identifier resolved, Identifier current) {
        if (!current.equals(resolved)) {
            throw new GameTestException("an old id resolved to " + resolved + " instead of " + current);
        }
    }

    private static CommandNode<ServerCommandSource> child(CommandNode<ServerCommandSource> parent, String name) {
        return parent == null ? null : parent.getChild(name);
    }

    private static CommandSyntaxException failureOf(CommandDispatcher<ServerCommandSource> dispatcher, String command,
            ServerCommandSource source) {
        try {
            dispatcher.execute(command, source);
            return null;
        } catch (CommandSyntaxException failure) {
            return failure;
        }
    }

    private static List<String> suggestions(CommandDispatcher<ServerCommandSource> dispatcher, String input,
            ServerCommandSource source) {
        List<String> texts = new ArrayList<>();
        for (Suggestion suggestion : dispatcher.getCompletionSuggestions(dispatcher.parse(input, source)).join()
                .getList()) {
            texts.add(suggestion.getText());
        }
        return texts;
    }

    /** Element-wise identity: the very same node objects in the same order. / 逐个比较引用：同一批节点对象且顺序相同。 */
    private static boolean sameNodes(List<CommandNode<ServerCommandSource>> left,
            List<CommandNode<ServerCommandSource>> right) {
        if (left.size() != right.size()) {
            return false;
        }
        for (int index = 0; index < left.size(); index++) {
            if (left.get(index) != right.get(index)) {
                return false;
            }
        }
        return true;
    }

    private static String rootOf(String command) {
        int space = command.indexOf(' ');
        return space < 0 ? command : command.substring(0, space);
    }
}
