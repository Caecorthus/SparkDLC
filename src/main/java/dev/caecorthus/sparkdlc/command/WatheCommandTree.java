package dev.caecorthus.sparkdlc.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.caecorthus.sparkdlc.mixin.minecraft.CommandNodeChildrenAccessor;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.command.ServerCommandSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The one {@code /wathe} root. Wathe's jar cannot be edited, and it registers every command of its own as a
 * namespaced root ({@code wathe:gameSettings}, {@code wathe:mapVariables}, ...) from a
 * {@code CommandRegistrationCallback} listener. {@link #reshape} runs after all listeners
 * ({@code DataPackContentsCommandTreeMixin}, at the end of the constructor that builds the command manager, so it
 * fires again after every reload, exactly once per dispatcher) and rewrites the tree the callbacks produced:
 *
 * <ul>
 * <li>every root literal beginning with {@code wathe:} is detached and re-attached under a new {@code wathe} root
 * literal with the {@code wathe:} prefix cut off ({@code /wathe gameSettings} for {@code wathe:gameSettings}, and
 * {@code wathe:mapvote} becomes {@code /wathe mapvote}). The node objects move as they are: executors, requirements,
 * argument types, suggestion providers and the branches the mod grafts in its mixins all come along, and the
 * colon-shaped roots are gone rather than merely hidden;</li>
 * <li>the write branches Wathe keeps for per-map variables that no longer have any effect — every map is a per-map
 * Slime copy now, whose geometry comes from its own template — are removed from
 * {@code /wathe mapVariables set}: {@code readyArea}, {@code playAreaOffset}, {@code resetTemplateArea} and
 * {@code resetPasteOffset}. The other variables (spawn positions, playArea, game mode, snowflake collider) stay
 * writable.</li>
 * </ul>
 *
 * <p>The rewrite is idempotent by construction: run on an already rewritten dispatcher it finds no {@code wathe:}
 * root and no stale branch, so a repeated invocation changes nothing. The child tables of a Brigadier node are
 * private; detaching reaches them through {@link CommandNodeChildrenAccessor}, which is why the move keeps insertion
 * order.
 *
 * 唯一的 {@code /wathe} 根节点。Wathe 的 jar 不可修改，而它把自己的每条命令都作为带命名空间的根节点注册
 * （{@code wathe:gameSettings}、{@code wathe:mapVariables} 等），注册方式是一个 {@code CommandRegistrationCallback}
 * 监听器。{@link #reshape} 在所有监听器之后运行（{@code DataPackContentsCommandTreeMixin}，挂在构建命令管理器的构造器末尾，
 * 因此每次重载后都会恰好对每个分发器触发一次），改写回调产生的命令树：
 *
 * <ul>
 * <li>每个以 {@code wathe:} 开头的根字面量被摘下并重新挂到新的 {@code wathe} 根字面量下，名字去掉 {@code wathe:}
 * 前缀（{@code wathe:gameSettings} 变为 {@code /wathe gameSettings}，{@code wathe:mapvote} 变为 {@code /wathe mapvote}）。
 * 节点对象原样移动：执行器、权限要求、参数类型、补全来源以及本模组通过 mixin 挂接的分支都随之移动，冒号形态的根节点
 * 是真正消失，而不是仅仅隐藏；</li>
 * <li>Wathe 为每图变量保留的、已不再生效的写入分支——现在每张地图都是一份独立的 Slime 副本，其几何由各自的模板决定——
 * 从 {@code /wathe mapVariables set} 下移除：{@code readyArea}、{@code playAreaOffset}、{@code resetTemplateArea} 与
 * {@code resetPasteOffset}。其余变量（出生点、playArea、游戏模式、雪花碰撞区）仍可写入。</li>
 * </ul>
 *
 * <p>改写按构造幂等：在已经改写过一次的分发器上再运行时找不到任何 {@code wathe:} 根节点或失效分支，因此重复调用不会有任何
 * 变化。Brigadier 节点的子表是私有的；摘下节点经由 {@link CommandNodeChildrenAccessor} 访问，这也正是移动后仍保持插入顺序
 * 的原因。
 */
public final class WatheCommandTree {
    /** The one root every Wathe command hangs under after the rewrite. / 改写后所有 Wathe 命令挂载的唯一根节点。 */
    public static final String ROOT = "wathe";
    /** The namespace prefix of Wathe's own command roots. / Wathe 自己的命令根节点的命名空间前缀。 */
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

    private static final Logger LOGGER = LoggerFactory.getLogger("SparkDLC/WatheCommandTree");
    /**
     * How unit tests reach the child tables instead of the mixin accessor (a bare test JVM applies no mixin);
     * production never sets it. / 单元测试替代 mixin 访问器读取子表的方式（裸测试 JVM 不应用任何 mixin）；生产环境从不设置它。
     */
    static volatile NodeTablesReader tablesReader;

    private WatheCommandTree() {
    }

    /** Reader seam of {@link #tablesReader}. / {@link #tablesReader} 的读取器接缝。 */
    interface NodeTablesReader {
        NodeTables tables(CommandNode<?> node);
    }

    /**
     * The three private lookup tables of a Brigadier node: {@code children} is the master map, {@code literals} and
     * {@code arguments} are the indexes parsing reads. Removing a node takes it out of all three — the parse of the
     * old input consults the indexes, so a node dropped only from {@code children} would still execute.
     * Brigadier 节点的三张私有查找表：{@code children} 是主映射，{@code literals} 与 {@code arguments} 是解析时读取的索引。
     * 移除节点须从三张表全部摘除——旧输入的解析查询的是索引，只从 {@code children} 摘除的节点仍然能够执行。
     */
    record NodeTables(Map<String, ?> children, Map<String, ?> literals, Map<String, ?> arguments) {
    }

    /**
     * Rewrites the dispatcher as described on the class and returns how many {@code wathe:} roots moved. Safe to
     * call again on the same dispatcher: with nothing left to move it returns 0 and touches nothing.
     * 按类文档所述改写分发器，返回移动了多少个 {@code wathe:} 根节点。对同一分发器重复调用是安全的：
     * 没有可移动的节点时返回 0 且不改动任何内容。
     */
    public static int reshape(CommandDispatcher<ServerCommandSource> dispatcher) {
        int moved = moveWatheRoots(dispatcher);
        pruneStaleMapVariableWrites(dispatcher);
        return moved;
    }

    /** The rewrite, free of the accessor: child tables are handed in so tests can drive it on a bare tree. / 改写本身，与访问器解耦：子表由参数传入，测试可以在裸树上驱动它。 */
    static int moveWatheRoots(CommandDispatcher<ServerCommandSource> dispatcher) {
        CommandNode<ServerCommandSource> root = dispatcher.getRoot();

        // Collect first, detach after: the iteration must not see the map change under it.
        // 先收集再摘下：迭代过程中不能看到映射在脚下变化。
        Map<String, CommandNode<ServerCommandSource>> namespaced = new LinkedHashMap<>();
        for (CommandNode<ServerCommandSource> child : root.getChildren()) {
            if (child instanceof LiteralCommandNode<ServerCommandSource> && child.getName().startsWith(PREFIX)) {
                namespaced.put(child.getName().substring(PREFIX.length()), child);
            }
        }
        if (namespaced.isEmpty()) {
            return 0;
        }

        CommandNode<ServerCommandSource> wathe = root.getChild(ROOT);
        if (wathe == null) {
            wathe = LiteralArgumentBuilder.<ServerCommandSource>literal(ROOT).build();
            root.addChild(wathe);
        }
        for (Map.Entry<String, CommandNode<ServerCommandSource>> entry : namespaced.entrySet()) {
            detach(root, entry.getValue());
            wathe.addChild(rename(entry.getKey(), entry.getValue()));
        }
        LOGGER.info("Moved {} wathe: command roots under /{}: {}", namespaced.size(), ROOT,
                String.join(", ", namespaced.keySet()));
        return namespaced.size();
    }

    /**
     * Removes the stale per-map write branches. A missing node (Wathe absent, an unexpected tree, a dispatcher that
     * was already pruned) ends the walk quietly; the removal is logged once with every branch it took.
     * 移除失效的每图写入分支。缺少节点（Wathe 不存在、命令树形状出乎意料、分发器已修剪过）时安静地结束查找；
     * 发生移除时记录一次日志，列出所移除的分支。
     */
    static int pruneStaleMapVariableWrites(CommandDispatcher<ServerCommandSource> dispatcher) {
        CommandNode<ServerCommandSource> node = dispatcher.getRoot().getChild(ROOT);
        for (String next : List.of(MAP_VARIABLES, SET)) {
            node = node == null ? null : node.getChild(next);
        }
        if (node == null) {
            return 0;
        }
        int removed = 0;
        for (String branch : STALE_MAP_VARIABLE_WRITES) {
            CommandNode<ServerCommandSource> stale = node.getChild(branch);
            if (stale != null) {
                detach(node, stale);
                removed++;
            }
        }
        if (removed > 0) {
            LOGGER.info("Removed {} stale per-map write branches of /{} {} {}", removed, ROOT, MAP_VARIABLES, SET);
        }
        return removed;
    }

    /**
     * The node under a new literal: a fresh {@link LiteralCommandNode} with the moved executor, requirement and
     * redirect settings, and the children as the very same node objects (a Brigadier node has no parent pointer, so
     * nothing below needs to know it moved).
     * 换新字面量后的节点：新的 {@link LiteralCommandNode}，带有移来的执行器、权限要求与 redirect 设置，子节点为同一批节点对象
     * （Brigadier 节点没有父指针，因此下方的一切都无需知道自己被移动了）。
     */
    private static <S> LiteralCommandNode<S> rename(String name, CommandNode<S> node) {
        LiteralCommandNode<S> renamed = new LiteralCommandNode<>(name, node.getCommand(), node.getRequirement(),
                node.getRedirect(), node.getRedirectModifier(), node.isFork());
        for (CommandNode<S> child : node.getChildren()) {
            renamed.addChild(child);
        }
        return renamed;
    }

    /**
     * Detaches {@code node} from its parent in every table parsing could consult. Brigadier merges a repeated
     * literal into the one already present, so a same-named child that legitimately coexists never shares the node
     * object; removing by name only would tear that sibling down too. {@code literals} and {@code arguments} are
     * disjoint by construction, but removing the entry from both costs nothing and keeps the rewrite independent of
     * what the child is.
     * 把 {@code node} 从父节点中摘下，解析可能查询的每一张表都处理。Brigadier 会把重复的字面量并入已存在的那个，
     * 因此同名的合法共存子节点不会共享节点对象；只按名字移除会把那个兄弟节点也一并拆掉。{@code literals} 与
     * {@code arguments} 按构造互不相交，但两张表都移除条目毫无成本，也使改写无需关心子节点的类别。
     */
    @SuppressWarnings("unchecked")
    static <S> void detach(CommandNode<S> parent, CommandNode<S> node) {
        NodeTables tables = tablesOf(parent);
        ((Map<String, CommandNode<S>>) tables.children()).remove(node.getName(), node);
        ((Map<String, CommandNode<S>>) tables.literals()).remove(node.getName(), node);
        ((Map<String, CommandNode<S>>) tables.arguments()).remove(node.getName(), node);
    }

    /**
     * The live lookup tables of a node, through the mixin accessor. The accessor's wildcard maps are the very maps
     * Brigadier itself writes, so edits through them land in the node.
     * 节点的活跃查找表，经 mixin 访问器取得。访问器返回的通配映射正是 Brigadier 自身写入的那几张表，
     * 通过它们做的修改会落回节点本身。
     */
    static <S> NodeTables tablesOf(CommandNode<S> node) {
        NodeTablesReader reader = tablesReader;
        if (reader != null) {
            return reader.tables(node);
        }
        CommandNodeChildrenAccessor accessor = (CommandNodeChildrenAccessor) node;
        return new NodeTables(accessor.sparkdlc$children(), accessor.sparkdlc$literals(), accessor.sparkdlc$arguments());
    }
}
