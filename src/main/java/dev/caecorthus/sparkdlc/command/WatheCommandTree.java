package dev.caecorthus.sparkdlc.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The one {@code /wathe} root. Wathe's jar cannot be edited, and it registers every command of its own as a
 * namespaced root ({@code wathe:gameSettings}, {@code wathe:mapVariables}, ...) from a
 * {@code CommandRegistrationCallback} listener. {@link #reshape} runs after all listeners
 * ({@code DataPackContentsCommandTreeMixin}, at the end of the constructor that builds the command manager, so it
 * fires again after every reload, exactly once per dispatcher, and before the functions of the data packs are
 * parsed) and completes the tree the callbacks produced:
 *
 * <ul>
 * <li>every root literal beginning with {@code wathe:} also becomes a child of the {@code wathe} root literal, with
 * the {@code wathe:} prefix cut off ({@code /wathe gameSettings} for {@code wathe:gameSettings}, and
 * {@code wathe:mapvote} is also {@code /wathe mapvote}). The child is the same command, not a copy: it carries the
 * root's executor and requirement and shares the root's child nodes ({@link SparkDlcCommands#share}), so argument
 * types, suggestion providers and the branches the mod grafts in its mixins are one node set under both names.
 * {@code /wathe ...} is the canonical spelling; the colon root Wathe registered stays in the tree, because command
 * blocks, data-pack functions and admins' habits written against Wathe use it, and is only hidden from the client's
 * tab completion ({@code client.legacy.LegacyCommandSuggestions});</li>
 * <li>the write branches Wathe keeps for per-map variables that no longer have any effect — every map is a per-map
 * Slime copy now, whose geometry comes from its own template and is edited in the map editor — are retired under
 * {@code mapVariables set}: {@code readyArea}, {@code playAreaOffset}, {@code resetTemplateArea} and
 * {@code resetPasteOffset}. A retired branch keeps its literal and its argument nodes, so a function or command
 * block written for it still parses (one unparseable line makes Minecraft drop the whole function); only its
 * executor is replaced by {@link #RETIRED_WRITE}, which changes nothing and says where the setting is edited now.
 * The other variables (spawn positions, playArea, game mode, snowflake collider) stay writable. The
 * {@code mapVariables} nodes are shared by both spellings, so one replacement covers both.</li>
 * </ul>
 *
 * <p>Both steps are idempotent: a second run on the same dispatcher finds every {@code /wathe} child present and
 * every retired branch already carrying the retired executor. Nothing is detached, so only Brigadier's public API is
 * used: {@code addChild} adds a new node and, for a name that already exists, merges into the existing node, taking
 * over the executor of the node handed in. That merge is how the retired executor lands on Wathe's own nodes.
 *
 * 唯一的 {@code /wathe} 根节点。Wathe 的 jar 不可修改，而它把自己的每条命令都作为带命名空间的根节点注册
 * （{@code wathe:gameSettings}、{@code wathe:mapVariables} 等），注册方式是一个 {@code CommandRegistrationCallback}
 * 监听器。{@link #reshape} 在所有监听器之后运行（{@code DataPackContentsCommandTreeMixin}，挂在构建命令管理器的构造器末尾，
 * 因此每次重载后都会恰好对每个分发器触发一次，并且早于数据包函数的解析），补全回调产生的命令树：
 *
 * <ul>
 * <li>每个以 {@code wathe:} 开头的根字面量同时成为 {@code wathe} 根字面量的子节点，名字去掉 {@code wathe:} 前缀
 * （{@code wathe:gameSettings} 即 {@code /wathe gameSettings}，{@code wathe:mapvote} 即 {@code /wathe mapvote}）。
 * 子节点是同一条命令而不是副本：带有根节点的执行器与权限要求，并与根节点共用子节点（{@link SparkDlcCommands#share}），
 * 因此参数类型、补全来源以及本模组通过 mixin 挂接的分支在两个名字下是同一组节点。{@code /wathe ...} 是规范写法；
 * Wathe 注册的冒号根节点保留在树中——针对 Wathe 编写的命令方块、数据包函数和管理员的习惯都在使用它——只是不出现在客户端的
 * Tab 补全中（{@code client.legacy.LegacyCommandSuggestions}）；</li>
 * <li>Wathe 为每图变量保留的、已不再生效的写入分支——现在每张地图都是一份独立的 Slime 副本，其几何由各自的模板决定并在地图
 * 编辑器中修改——在 {@code mapVariables set} 下退役：{@code readyArea}、{@code playAreaOffset}、{@code resetTemplateArea} 与
 * {@code resetPasteOffset}。退役分支保留其字面量与参数节点，因此为它编写的函数或命令方块仍能解析（只要有一行无法解析，
 * Minecraft 就会丢弃整个函数）；只有执行器被替换为 {@link #RETIRED_WRITE}，它不做任何修改，并说明该设置现在在哪里编辑。
 * 其余变量（出生点、playArea、游戏模式、雪花碰撞区）仍可写入。{@code mapVariables} 的节点由两种写法共用，因此替换一次即可覆盖两者。</li>
 * </ul>
 *
 * <p>两个步骤都是幂等的：对同一分发器再次运行时，每个 {@code /wathe} 子节点都已存在，每个退役分支也已带有退役执行器。
 * 不摘除任何节点，因此只使用 Brigadier 的公开 API：{@code addChild} 添加新节点，对已存在的名字则并入现有节点并接管传入节点的
 * 执行器。退役执行器正是通过这种合并落到 Wathe 自己的节点上的。
 */
public final class WatheCommandTree {
    /** The one root every Wathe command hangs under. / 所有 Wathe 命令挂载的唯一根节点。 */
    public static final String ROOT = "wathe";
    /** The namespace prefix of the command roots Wathe registers. / Wathe 所注册命令根节点的命名空间前缀。 */
    public static final String PREFIX = "wathe:";
    /** The settings/variables literals of Wathe's tree the rewrite navigates. / 改写需要经过的 Wathe 树字面量。 */
    public static final String MAP_VARIABLES = "mapVariables";
    public static final String SET = "set";
    /**
     * Per-map write branches Wathe still registers that a Slime world layout makes meaningless: the offsets were how
     * the one shared reset train was pasted back, and the ready area of a running copy is read from its template.
     * 在 Slime 世界布局下已无意义的、Wathe 仍注册的每图写入分支：这些偏移量原是唯一的共享重置车厢回贴时使用的，
     * 而运行副本的等待区域取自其模板。
     */
    public static final List<String> STALE_MAP_VARIABLE_WRITES =
            List.of("readyArea", "playAreaOffset", "resetTemplateArea", "resetPasteOffset");
    /** Translation key of the answer of a retired write. / 退役写入分支应答的翻译键。 */
    public static final String RETIRED_WRITE_KEY = "commands.sparkdlc.mapvariables.retired";

    /**
     * The executor of every retired write branch: writes nothing, tells the source where the setting lives now and
     * reports no success (result 0), so a command block or {@code execute store} sees that nothing was set.
     * 每个退役写入分支的执行器：不写入任何内容，告诉命令源该设置现在的位置，并且不报告成功（结果为 0），
     * 这样命令方块或 {@code execute store} 能看出没有任何内容被设置。
     */
    public static final Command<ServerCommandSource> RETIRED_WRITE = context -> {
        context.getSource().sendError(Text.translatableWithFallback(RETIRED_WRITE_KEY,
                "This map variable is no longer set by command and nothing was changed: the ready area and the map"
                        + " geometry are edited in the map editor (/sparkdlc map edit)"));
        return 0;
    };

    private static final Logger LOGGER = LoggerFactory.getLogger("SparkDLC/WatheCommandTree");

    private WatheCommandTree() {
    }

    /**
     * Completes the dispatcher as described on the class and returns how many {@code /wathe} children were added.
     * Safe to call again on the same dispatcher: with nothing left to add it returns 0 and changes nothing.
     * 按类文档所述补全分发器，返回新增了多少个 {@code /wathe} 子节点。对同一分发器重复调用是安全的：
     * 没有可新增的节点时返回 0 且不改动任何内容。
     */
    public static int reshape(CommandDispatcher<ServerCommandSource> dispatcher) {
        retireStaleMapVariableWrites(dispatcher, RETIRED_WRITE);
        return shareWatheRoots(dispatcher);
    }

    /**
     * Adds every {@code wathe:<name>} root as {@code /wathe <name>}; a name the {@code wathe} root already has is
     * left alone (never merged into), so nothing is shared twice.
     * 把每个 {@code wathe:<name>} 根节点添加为 {@code /wathe <name>}；{@code wathe} 根节点下已存在的名字保持原样
     * （不会合并进去），因此不会重复共用。
     */
    static <S> int shareWatheRoots(CommandDispatcher<S> dispatcher) {
        CommandNode<S> root = dispatcher.getRoot();
        List<CommandNode<S>> namespaced = new ArrayList<>();
        for (CommandNode<S> child : root.getChildren()) {
            if (child instanceof LiteralCommandNode<S> && child.getName().startsWith(PREFIX)
                    && child.getName().length() > PREFIX.length()) {
                namespaced.add(child);
            }
        }
        if (namespaced.isEmpty()) {
            return 0;
        }

        CommandNode<S> wathe = root.getChild(ROOT);
        if (wathe == null) {
            // Only a group: a source that may use none of Wathe's commands is not offered `/wathe` either.
            // 仅作分组：一条 Wathe 命令都不能使用的命令源也不会被提示 `/wathe`。
            wathe = SparkDlcCommands.group(ROOT);
            root.addChild(wathe);
        }
        List<String> added = new ArrayList<>();
        for (CommandNode<S> node : namespaced) {
            String name = node.getName().substring(PREFIX.length());
            if (wathe.getChild(name) == null) {
                wathe.addChild(SparkDlcCommands.share(name, node));
                added.add(name);
            }
        }
        if (!added.isEmpty()) {
            LOGGER.info("Shared {} wathe: command roots as /{} subcommands: {}", added.size(), ROOT,
                    String.join(", ", added));
        }
        return added.size();
    }

    /**
     * Puts {@code retired} on every executable node of the stale per-map write branches and returns how many
     * branches it found. A missing node (Wathe absent, an unexpected tree) ends the walk quietly.
     * 把 {@code retired} 放到失效的每图写入分支的每个可执行节点上，返回找到的分支数量。缺少节点（Wathe 不存在、
     * 命令树形状出乎意料）时安静地结束查找。
     */
    static <S> int retireStaleMapVariableWrites(CommandDispatcher<S> dispatcher, Command<S> retired) {
        CommandNode<S> set = dispatcher.getRoot().getChild(PREFIX + MAP_VARIABLES);
        set = set == null ? null : set.getChild(SET);
        if (set == null) {
            return 0;
        }
        int found = 0;
        for (String branch : STALE_MAP_VARIABLE_WRITES) {
            CommandNode<S> stale = set.getChild(branch);
            if (stale != null) {
                set.addChild(mirror(stale, retired).build());
                found++;
            }
        }
        return found;
    }

    /**
     * A builder with the names, kinds and argument types of {@code node}'s subtree and {@code command} wherever the
     * subtree is executable. Added to the parent of {@code node}, Brigadier merges it into the existing nodes by
     * name: the nodes, their requirements and suggestion providers stay as they are, and each executable node takes
     * over {@code command}.
     * 一个与 {@code node} 子树同名、同类别、同参数类型的构建器，子树中可执行之处都换成 {@code command}。把它加到 {@code node}
     * 的父节点时，Brigadier 按名字将其并入现有节点：节点本身、其权限要求与补全来源保持不变，每个可执行节点接管 {@code command}。
     */
    private static <S> ArgumentBuilder<S, ?> mirror(CommandNode<S> node, Command<S> command) {
        ArgumentBuilder<S, ?> builder = node instanceof ArgumentCommandNode<S, ?> argument
                ? RequiredArgumentBuilder.<S, Object>argument(argument.getName(), cast(argument))
                : LiteralArgumentBuilder.<S>literal(node.getName());
        if (node.getCommand() != null) {
            builder.executes(command);
        }
        for (CommandNode<S> child : node.getChildren()) {
            builder.then(mirror(child, command));
        }
        return builder;
    }

    @SuppressWarnings("unchecked")
    private static <S> com.mojang.brigadier.arguments.ArgumentType<Object> cast(ArgumentCommandNode<S, ?> argument) {
        return (com.mojang.brigadier.arguments.ArgumentType<Object>) argument.getType();
    }
}
