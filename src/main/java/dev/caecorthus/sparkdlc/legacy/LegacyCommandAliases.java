package dev.caecorthus.sparkdlc.legacy;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps every command spelling the mod ever published working. The canonical spelling is a subcommand of the one
 * {@code /sparkdlc} root ({@code /sparkdlc setMana}); each older spelling is a root literal of its own that the
 * legacy table maps to the command it stands for:
 * <ul>
 * <li>the colon roots the fused mod published in 2.0.1 ({@code /sparkdlc:setMana}, one per subcommand that existed
 * then; subcommands added later, such as {@code slimeMap} and {@code map}, never had one and get none);</li>
 * <li>the roots of the five former mods ({@code /sparkwitch:setMana}, ...): the other rows of kind
 * {@code command};</li>
 * <li>the rows of kind {@code command_alias}: the three misspelt roots SparkStrength always registered beside its
 * commands ({@code /sparkstength:voteTime}, {@code /sparkStrength:detectiveCaseLimit},
 * {@code /sparkStrength:tabletChatInterval}).</li>
 * </ul>
 * Command blocks, data-pack functions (one unparseable line makes Minecraft drop the whole function), server scripts
 * and admins' habits use these spellings, so none of them may ever stop parsing.
 *
 * <p>An alias is a literal of its own that carries the current node's executor and requirement and shares the
 * current node's child nodes (the very same node objects). It is neither a Brigadier {@code redirect} nor a second
 * copy of the tree:</p>
 * <ul>
 * <li>a redirect never enters the node it points to, so the old name typed alone would not run a command that is
 * itself executable ({@code antifastround}, {@code witchFactor}, {@code listTraits}, ...) and would not ask its
 * requirement either;</li>
 * <li>a second copy would have to be built by calling every command class once per name, which is how side effects
 * get doubled and how the two trees drift apart.</li>
 * </ul>
 * <p>With shared children the old and the new name are the same command by construction: same executors, same
 * argument-level requirements, same suggestion providers, one node set to maintain. Brigadier nodes hold no parent
 * pointer, so a node may sit under two parents (vanilla does the same through redirects).</p>
 *
 * <p>Call {@link #register(CommandDispatcher)} after the current commands are registered. Being aliases, the old
 * names are hidden from tab completion on the client ({@code LegacyCommandSuggestions}) but keep running. Wathe's
 * own colon roots ({@code /wathe:start}) are not rows of the table: Wathe registers them itself and they simply stay
 * in the tree beside {@code /wathe start} ({@code command.WatheCommandTree}); {@link #isOldRoot} knows them too, so
 * they are hidden the same way.</p>
 *
 * 让本模组发布过的每一种命令写法继续可用。规范写法是唯一 {@code /sparkdlc} 根节点的子命令（{@code /sparkdlc setMana}）；
 * 每一种更早的写法都是一个独立的根字面量，由对照表映射到它所代表的命令：
 * <ul>
 * <li>融合后的模组在 2.0.1 发布的冒号根节点（{@code /sparkdlc:setMana}，当时存在的每条子命令各一个；之后新增的子命令，
 * 如 {@code slimeMap} 与 {@code map}，从未有过冒号写法，也不会得到）；</li>
 * <li>五个旧模组的根节点（{@code /sparkwitch:setMana} 等）：其余的 {@code command} 行；</li>
 * <li>{@code command_alias} 行：SparkStrength 一直在其命令旁注册的三个拼写别名（{@code /sparkstength:voteTime}、
 * {@code /sparkStrength:detectiveCaseLimit}、{@code /sparkStrength:tabletChatInterval}）。</li>
 * </ul>
 * 命令方块、数据包函数（只要有一行无法解析，Minecraft 就会丢弃整个函数）、服务器脚本和管理员的习惯都在使用这些写法，
 * 因此其中任何一种都不能停止解析。
 *
 * <p>别名是一个独立的字面量节点，带有当前节点的执行器与权限要求，并与当前节点共用子节点（同一批节点对象）。它既不是
 * Brigadier 的 {@code redirect}，也不是第二份命令树：</p>
 * <ul>
 * <li>redirect 不会进入它指向的节点，因此单独输入旧名时不会执行本身可执行的命令（{@code antifastround}、
 * {@code witchFactor}、{@code listTraits} 等），也不会检查它的权限要求；</li>
 * <li>第二份命令树需要按名字把每个命令类各调用一次，副作用会因此重复，两棵树也会逐渐不一致。</li>
 * </ul>
 * <p>共用子节点后，新旧名字在结构上就是同一条命令：同样的执行器、同样的参数级权限要求、同样的补全来源，只需维护一份节点。
 * Brigadier 节点没有父指针，同一节点可以挂在两个父节点下（原版的 redirect 也是如此）。</p>
 *
 * <p>在当前命令注册完之后调用 {@link #register(CommandDispatcher)}。作为别名，旧名字在客户端的 Tab 补全中被隐藏
 * （{@code LegacyCommandSuggestions}），但仍可执行。Wathe 自己的冒号根节点（{@code /wathe:start}）不是表中的行：
 * 它们由 Wathe 自行注册，只是与 {@code /wathe start} 并存于树中（{@code command.WatheCommandTree}）；
 * {@link #isOldRoot} 同样认得它们，因此以相同方式隐藏。</p>
 */
public final class LegacyCommandAliases {
    private static final Logger LOGGER = LoggerFactory.getLogger("sparkdlc");
    private static final String KIND = "command";
    /** The misspelt roots of the role-kit commands. / 职业套件命令的拼写别名。 */
    private static final String MISSPELT_KIND = "command_alias";
    /**
     * The prefix of the roots Wathe registers itself. They are no aliases of this class, only names its client half
     * hides, because {@code /wathe <name>} is the spelling that is offered.
     * Wathe 自行注册的根节点的前缀。它们不是本类添加的别名，只是由客户端部分隐藏的名字，因为提示的写法是 {@code /wathe <name>}。
     */
    private static final String WATHE_COLON_PREFIX = "wathe:";
    private static final Map<String, String> NAMES = names(LegacyIds.renamed(KIND), LegacyIds.renamed(MISSPELT_KIND));

    private LegacyCommandAliases() {
    }

    /**
     * Old root literal to the current command, written as its path from the root ({@code "sparkdlc setMana"}): the
     * {@code command} rows, then the {@code command_alias} rows, each in table order. Old roots look like ids but
     * are not {@code Identifier}s (they are camel case). One current command has several old names
     * ({@code sparkdlc:voteTime}, {@code sparkstrength:voteTime} and {@code sparkstength:voteTime}).
     * 旧根字面量到当前命令的映射，当前命令写作从根节点起的路径（{@code "sparkdlc setMana"}）：先是 {@code command} 行，再是
     * {@code command_alias} 行，各自保持表内顺序。旧根节点看起来像 id，但不是 {@code Identifier}（带驼峰大写）。
     * 一条当前命令可以有多个旧名字。
     */
    public static Map<String, String> names() {
        return NAMES;
    }

    static Map<String, String> names(Map<String, String> renamed, Map<String, String> misspelt) {
        Map<String, String> names = new LinkedHashMap<>(renamed);
        misspelt.forEach((old, current) -> {
            if (names.putIfAbsent(old, current) != null) {
                throw new IllegalStateException("legacy-ids.tsv: the command root " + old + " is listed twice");
            }
        });
        return Collections.unmodifiableMap(names);
    }

    /**
     * Whether {@code name} is a root literal that only exists so that an old spelling keeps working: an alias of
     * this class, or one of the colon roots Wathe registers. Such a root is in the command tree a client is sent
     * (so the typed command is recognised and its arguments are completed) but is not offered by tab completion.
     * {@code name} 是否为仅为让旧写法继续可用而存在的根字面量：本类添加的别名，或 Wathe 注册的冒号根节点。这样的根节点位于发给
     * 客户端的命令树中（因此输入的命令能被识别、参数能够补全），但不会出现在 Tab 补全里。
     */
    public static boolean isOldRoot(String name) {
        return NAMES.containsKey(name)
                || name.startsWith(WATHE_COLON_PREFIX) && name.length() > WATHE_COLON_PREFIX.length();
    }

    /**
     * Adds every missing alias to the dispatcher and returns how many were added. Safe to call again: a name that
     * is already a root is left alone (never merged into), so nothing is registered twice.
     * 把尚未存在的别名加入分发器，返回新增数量。可重复调用：已是根节点的名字保持原样（不会合并进去），因此不会重复注册。
     */
    public static <S> int register(CommandDispatcher<S> dispatcher) {
        return register(dispatcher.getRoot(), names());
    }

    static <S> int register(CommandNode<S> root, Map<String, String> names) {
        int added = 0;
        for (Map.Entry<String, String> name : names.entrySet()) {
            CommandNode<S> current = find(root, name.getValue());
            if (current == null) {
                // A table row without its command: the alias cannot exist, the server must still start.
                // 表中有行但命令不存在：别名无法建立，但服务器仍须正常启动。
                LOGGER.error("No command '{}' to alias as '{}'; the old name will not work", name.getValue(),
                        name.getKey());
                continue;
            }
            if (root.getChild(name.getKey()) != null) {
                continue;
            }
            root.addChild(alias(name.getKey(), current));
            added++;
        }
        return added;
    }

    /** The node at {@code path} (literals separated by one space), or null. / 位于 {@code path}（以单个空格分隔的字面量）的节点，不存在时为 null。 */
    static <S> CommandNode<S> find(CommandNode<S> root, String path) {
        CommandNode<S> node = root;
        for (String name : List.of(path.split(" "))) {
            node = node == null ? null : node.getChild(name);
        }
        return node;
    }

    /**
     * A literal called {@code name} that behaves exactly like {@code current}: its executor, requirement and
     * redirect settings, and its children as shared node objects.
     * 名为 {@code name}、行为与 {@code current} 完全一致的字面量节点：带有其执行器、权限要求与 redirect 设置，子节点为共用的
     * 节点对象。
     */
    static <S> LiteralCommandNode<S> alias(String name, CommandNode<S> current) {
        LiteralCommandNode<S> alias = new LiteralCommandNode<>(name, current.getCommand(), current.getRequirement(),
                current.getRedirect(), current.getRedirectModifier(), current.isFork());
        for (CommandNode<S> child : current.getChildren()) {
            alias.addChild(child);
        }
        return alias;
    }
}
