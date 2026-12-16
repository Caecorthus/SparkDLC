package dev.caecorthus.sparkdlc.legacy;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps every command spelling the mod ever published working. The canonical spelling is a subcommand of the one
 * {@code /sparkdlc} root ({@code /sparkdlc setMana}); each older spelling is a literal of its own that the legacy
 * table maps to the command it stands for. Most of them are root literals:
 * <ul>
 * <li>the colon roots the fused mod published in 2.0.1 ({@code /sparkdlc:setMana}, one per subcommand that existed
 * then; subcommands added later, such as {@code slimeMap} and {@code map}, never had one and get none);</li>
 * <li>the roots of the five former mods ({@code /sparkwitch:setMana}, ...): the other rows of kind
 * {@code command};</li>
 * <li>the rows of kind {@code command_alias}: the three misspelt roots SparkStrength always registered beside its
 * commands ({@code /sparkstength:voteTime}, {@code /sparkStrength:detectiveCaseLimit},
 * {@code /sparkStrength:tabletChatInterval}).</li>
 * </ul>
 * The other old spellings are no roots: a subcommand that moved to another place of the tree (the rows of kind
 * {@code command_path}, old path to current path). {@code /sparkdlc teamFight attackers <team>}, which builds of the
 * team fight branch had from 2026-12-11 (and under the colon root {@code /sparkdlc:teamFight} from 2026-12-06), is
 * {@code /sparkdlc demolition attackers <team>} since the demolition mode got its own command on 2026-12-13. The alias of such a row is the last literal of the old path, added under the
 * old parent ({@link #moved()}); an old root of that parent shares the parent's children, so
 * {@code /sparkdlc:teamFight attackers <team>} is the same command too. {@code /sparkdlc rainVillage spawnPoint
 * surface operators} (and {@code souls}, and both under {@code underworld}) is {@code /sparkdlc rainVillage spawnPoint
 * operators} since 2026-12-15, when the spawn points stopped depending on the world: there the old parent itself is
 * gone, so it is put back as a bare word that holds nothing but its aliases.
 *
 * <p>Command blocks, data-pack functions (one unparseable line makes Minecraft drop the whole function), server scripts
 * and admins' habits use these spellings, so none of them may ever stop parsing.</p>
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
 * pointer, so a node may sit under two parents (vanilla does the same through redirects). An old root carries the
 * requirement object of its current node. The alias of a moved subcommand sits under another parent than the
 * current node does, so it asks every requirement on the current path instead: it is usable only by a source that
 * may use the current spelling.</p>
 *
 * <p>Call {@link #register(CommandDispatcher)} after the current commands are registered. Being aliases, the old
 * names are hidden from tab completion on the client ({@code LegacyCommandSuggestions}: {@link #isOldRoot} for a
 * root, {@link #movedNamesUnder} for a moved subcommand) but keep running. Wathe's own colon roots
 * ({@code /wathe:start}) are not rows of the table: Wathe registers them itself and they simply stay in the tree
 * beside {@code /wathe start} ({@code command.WatheCommandTree}); {@link #isOldRoot} knows them too, so they are
 * hidden the same way.</p>
 *
 * 让本模组发布过的每一种命令写法继续可用。规范写法是唯一 {@code /sparkdlc} 根节点的子命令（{@code /sparkdlc setMana}）；
 * 每一种更早的写法都是一个独立的字面量，由对照表映射到它所代表的命令。其中大多数是根字面量：
 * <ul>
 * <li>融合后的模组在 2.0.1 发布的冒号根节点（{@code /sparkdlc:setMana}，当时存在的每条子命令各一个；之后新增的子命令，
 * 如 {@code slimeMap} 与 {@code map}，从未有过冒号写法，也不会得到）；</li>
 * <li>五个旧模组的根节点（{@code /sparkwitch:setMana} 等）：其余的 {@code command} 行；</li>
 * <li>{@code command_alias} 行：SparkStrength 一直在其命令旁注册的三个拼写别名（{@code /sparkstength:voteTime}、
 * {@code /sparkStrength:detectiveCaseLimit}、{@code /sparkStrength:tabletChatInterval}）。</li>
 * </ul>
 * 其余的旧写法不是根节点，而是在命令树里换了位置的子命令（{@code command_path} 行，旧路径到当前路径）。团队战分支的构建自
 * 2026-12-11 起提供的 {@code /sparkdlc teamFight attackers <team>}（冒号根节点 {@code /sparkdlc:teamFight} 之下自 2026-12-06 起），
 * 在 2026-12-13 爆破模式有了自己的命令之后是
 * {@code /sparkdlc demolition attackers <team>}。这类行的别名是旧路径的最后一个字面量，挂在旧的父节点下（{@link #moved()}）；
 * 该父节点的旧根节点与它共用子节点，因此 {@code /sparkdlc:teamFight attackers <team>} 同样是这条命令。自 2026-12-15 出生点不再
 * 区分世界起，{@code /sparkdlc rainVillage spawnPoint surface operators}（以及 {@code souls}，还有 {@code underworld} 之下的
 * 两者）是 {@code /sparkdlc rainVillage spawnPoint operators}：此时旧父节点本身已不存在，因此把它作为一个只装着别名的空词放回去。
 *
 * <p>命令方块、数据包函数（只要有一行无法解析，Minecraft 就会丢弃整个函数）、服务器脚本和管理员的习惯都在使用这些写法，
 * 因此其中任何一种都不能停止解析。</p>
 *
 * <p>别名是一个独立的字面量节点，带有当前节点的执行器与权限要求，并与当前节点共用子节点（同一批节点对象）。它既不是
 * Brigadier 的 {@code redirect}，也不是第二份命令树：</p>
 * <ul>
 * <li>redirect 不会进入它指向的节点，因此单独输入旧名时不会执行本身可执行的命令（{@code antifastround}、
 * {@code witchFactor}、{@code listTraits} 等），也不会检查它的权限要求；</li>
 * <li>第二份命令树需要按名字把每个命令类各调用一次，副作用会因此重复，两棵树也会逐渐不一致。</li>
 * </ul>
 * <p>共用子节点后，新旧名字在结构上就是同一条命令：同样的执行器、同样的参数级权限要求、同样的补全来源，只需维护一份节点。
 * Brigadier 节点没有父指针，同一节点可以挂在两个父节点下（原版的 redirect 也是如此）。旧根节点带有当前节点的权限要求对象。
 * 换了位置的子命令，其别名所在的父节点与当前节点的父节点不同，因此它询问的是当前路径上的每一个权限要求：只有能使用当前写法的
 * 命令源才能使用它。</p>
 *
 * <p>在当前命令注册完之后调用 {@link #register(CommandDispatcher)}。作为别名，旧名字在客户端的 Tab 补全中被隐藏
 * （{@code LegacyCommandSuggestions}：根节点用 {@link #isOldRoot}，换了位置的子命令用 {@link #movedNamesUnder}），
 * 但仍可执行。Wathe 自己的冒号根节点（{@code /wathe:start}）不是表中的行：它们由 Wathe 自行注册，只是与
 * {@code /wathe start} 并存于树中（{@code command.WatheCommandTree}）；{@link #isOldRoot} 同样认得它们，因此以相同方式隐藏。</p>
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
    /** The subcommands that moved inside the tree. / 在命令树里换了位置的子命令。 */
    private static final String MOVED_KIND = "command_path";
    private static final Map<String, String> NAMES = names(LegacyIds.renamed(KIND), LegacyIds.renamed(MISSPELT_KIND));
    private static final Map<String, String> MOVED = LegacyIds.renamed(MOVED_KIND);
    /**
     * Every spelling of an old parent to the literals that moved away from under it: the parent path of each
     * {@link #MOVED} row, and the same path typed through each old root of {@link #NAMES} that stands for its
     * beginning ({@code sparkdlc teamFight} and {@code sparkdlc:teamFight} both hold {@code attackers}).
     * 旧父节点的每一种写法到从它下面移走的字面量：每条 {@link #MOVED} 行的父路径，以及经由 {@link #NAMES} 中代表其开头的每个旧
     * 根节点输入的同一路径（{@code sparkdlc teamFight} 与 {@code sparkdlc:teamFight} 下都有 {@code attackers}）。
     */
    private static final Map<String, Map<String, String>> MOVED_UNDER = movedUnder(MOVED, NAMES);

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
     * Old command path to the current path of the same command, both written from the root
     * ({@code "sparkdlc teamFight attackers"} to {@code "sparkdlc demolition attackers"}): the {@code command_path}
     * rows in table order. The last literal of the old path is the alias, under the node at the rest of the path.
     * 旧命令路径到同一条命令的当前路径，两者都从根节点写起（{@code "sparkdlc teamFight attackers"} 到
     * {@code "sparkdlc demolition attackers"}）：{@code command_path} 行，保持表内顺序。旧路径的最后一个字面量是别名，
     * 位于路径其余部分所指的节点之下。
     */
    public static Map<String, String> moved() {
        return MOVED;
    }

    /**
     * Old parent path (by its current spelling and through every old root) to the old literals under it, each with
     * the current path of its command.
     * 旧父节点路径（当前写法以及经由每个旧根节点的写法）到其下的旧字面量，每个字面量带着该命令的当前路径。
     */
    static Map<String, Map<String, String>> movedUnder(Map<String, String> moved, Map<String, String> names) {
        Map<String, Map<String, String>> under = new LinkedHashMap<>();
        for (Map.Entry<String, String> row : moved.entrySet()) {
            String old = row.getKey();
            String target = row.getValue();
            int cut = old.lastIndexOf(' ');
            if (cut < 0) {
                // A row without a parent path is reported when the aliases are registered. / 没有父路径的行在注册别名时报告。
                continue;
            }
            String parent = old.substring(0, cut);
            String name = old.substring(cut + 1);
            under.computeIfAbsent(parent, path -> new LinkedHashMap<>()).put(name, target);
            names.forEach((oldRoot, current) -> {
                if (parent.equals(current) || parent.startsWith(current + " ")) {
                    under.computeIfAbsent(oldRoot + parent.substring(current.length()), path -> new LinkedHashMap<>())
                            .put(name, target);
                }
            });
        }
        return under;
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
     * The literal names among the children of {@code parent} that only exist so that the old path of a moved
     * subcommand keeps working, for the tree under {@code root}: the last literal of every {@link #moved()} row whose
     * old parent is that very node (compared by identity), reached by its current path or through an old root
     * ({@code attackers} under both {@code sparkdlc teamFight} and {@code sparkdlc:teamFight}). Empty for every other
     * node, the parent of the current spelling included. Such a literal is in the command tree a client is sent but
     * is not offered by tab completion. A literal is named only when its current path is in that tree as well: on a
     * server from before the move the old path is the only spelling there is (and still a current one), so a newer
     * client must keep offering it. A word that holds nothing but such literals ({@code surface} under
     * {@code sparkdlc rainVillage spawnPoint}) is one of them itself.
     * {@code parent} 的子节点中仅为让已移动子命令的旧路径继续可用而存在的字面量名，针对以 {@code root} 为根的命令树：
     * {@link #moved()} 中旧父节点正是该节点（按引用比较）的每一行的最后一个字面量，旧父节点可以按当前路径到达，也可以经由旧根节点
     * 到达（{@code sparkdlc teamFight} 与 {@code sparkdlc:teamFight} 下的 {@code attackers}）。其他任何节点（包括当前写法的
     * 父节点）都返回空集。这样的字面量位于发给客户端的命令树中，但不会出现在 Tab 补全里。只有当前路径同样存在于这棵树中时才返回该字面量：
     * 在移动之前的服务器上，旧路径是唯一的写法（仍是当前写法），较新的客户端必须继续提示它。只装着这类字面量的词
     * （{@code sparkdlc rainVillage spawnPoint} 之下的 {@code surface}）自身也算在内。
     */
    public static <S> Set<String> movedNamesUnder(CommandNode<S> root, CommandNode<S> parent) {
        Set<String> names = new LinkedHashSet<>(movedLiteralsUnder(root, parent));
        for (CommandNode<S> child : parent.getChildren()) {
            if (child.getCommand() != null || child.getChildren().isEmpty()) {
                continue;
            }
            Set<String> moved = movedLiteralsUnder(root, child);
            if (child.getChildren().stream().allMatch(literal -> moved.contains(literal.getName()))) {
                names.add(child.getName());
            }
        }
        return names;
    }

    private static <S> Set<String> movedLiteralsUnder(CommandNode<S> root, CommandNode<S> parent) {
        Set<String> names = Set.of();
        for (Map.Entry<String, Map<String, String>> under : MOVED_UNDER.entrySet()) {
            if (find(root, under.getKey()) != parent) {
                continue;
            }
            for (Map.Entry<String, String> literal : under.getValue().entrySet()) {
                if (find(root, literal.getValue()) == null) {
                    continue;
                }
                if (names.isEmpty()) {
                    names = new LinkedHashSet<>();
                }
                names.add(literal.getKey());
            }
        }
        return names;
    }

    /**
     * Adds every missing alias to the dispatcher and returns how many were added. Safe to call again: a name that
     * is already a root is left alone (never merged into), so nothing is registered twice; the same holds for the
     * old literal of a moved subcommand under its old parent.
     * 把尚未存在的别名加入分发器，返回新增数量。可重复调用：已是根节点的名字保持原样（不会合并进去），因此不会重复注册；
     * 已移动子命令在旧父节点下的旧字面量同样如此。
     */
    public static <S> int register(CommandDispatcher<S> dispatcher) {
        CommandNode<S> root = dispatcher.getRoot();
        // Moved subcommands first: an old root shares the children its current node has when the root is added, so
        // `sparkdlc:teamFight attackers` exists only if `sparkdlc teamFight` already holds the old literal.
        // 先处理已移动的子命令：旧根节点共用的是添加它时当前节点已有的子节点，因此只有 `sparkdlc teamFight` 已经带有旧字面量，
        // `sparkdlc:teamFight attackers` 才会存在。
        int added = registerMoved(root, moved());
        return added + register(root, names());
    }

    /**
     * Adds the old literal of every moved subcommand under its old parent and returns how many were added. A literal
     * the old parent already has is left alone (never merged into).
     * 把每条已移动子命令的旧字面量加到它的旧父节点下，返回新增数量。旧父节点已有的字面量保持原样（不会合并进去）。
     */
    static <S> int registerMoved(CommandNode<S> root, Map<String, String> moved) {
        int added = 0;
        for (Map.Entry<String, String> path : moved.entrySet()) {
            int cut = path.getKey().lastIndexOf(' ');
            List<CommandNode<S>> current = nodes(root, path.getValue());
            if (current == null) {
                // A table row without its command: the alias cannot exist, the server must still start.
                // 表中有行但命令不存在：别名无法建立，但服务器仍须正常启动。
                LOGGER.error("No command '{}' to alias as '{}'; the old name will not work", path.getValue(),
                        path.getKey());
                continue;
            }
            CommandNode<S> parent = cut < 0 ? null : oldParent(root, path.getKey().substring(0, cut));
            if (parent == null) {
                // The command the old path began with is gone (or the row names no parent): nowhere to put the alias.
                // 旧路径开头的那条命令已不存在（或该行没有父路径）：别名无处可挂。
                LOGGER.error("No command to keep the old path '{}' of '{}' under; the old name will not work",
                        path.getKey(), path.getValue());
                continue;
            }
            String name = path.getKey().substring(cut + 1);
            if (parent.getChild(name) != null) {
                continue;
            }
            parent.addChild(alias(name, current.getLast(), usableAlong(current)));
            added++;
        }
        return added;
    }

    /**
     * The node at {@code path}. When only its last literal is gone, because everything under it moved away, that word
     * is put back; it runs nothing, and each alias under it asks the requirements of its own command.
     * 位于 {@code path} 的节点。若只缺最后一个字面量（其下的一切都已移走），则把这个词放回去；它自身不执行任何命令，其下每个别名
     * 各自询问所代表命令的权限要求。
     */
    private static <S> @Nullable CommandNode<S> oldParent(CommandNode<S> root, String path) {
        CommandNode<S> node = find(root, path);
        int cut = path.lastIndexOf(' ');
        if (node != null || cut < 0) {
            return node;
        }
        CommandNode<S> above = find(root, path.substring(0, cut));
        if (above == null) {
            return null;
        }
        LiteralCommandNode<S> word = new LiteralCommandNode<>(path.substring(cut + 1), null, source -> true, null,
                null, false);
        above.addChild(word);
        return word;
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
     * The nodes along {@code path}, from the child of {@code root} down to the node at {@code path}, or null when a
     * literal of the path is missing.
     * {@code path} 上的各个节点，从 {@code root} 的子节点到位于 {@code path} 的节点；路径中有字面量不存在时为 null。
     */
    static <S> List<CommandNode<S>> nodes(CommandNode<S> root, String path) {
        List<CommandNode<S>> nodes = new ArrayList<>();
        CommandNode<S> node = root;
        for (String name : List.of(path.split(" "))) {
            node = node.getChild(name);
            if (node == null) {
                return null;
            }
            nodes.add(node);
        }
        return nodes;
    }

    /**
     * Usable exactly when every node of {@code path} is: what Brigadier asks, literal by literal, of a source that
     * types the path. The requirements are asked when the alias is, not copied now.
     * 恰好在 {@code path} 上的每个节点都可用时可用：这正是 Brigadier 对输入该路径的命令源逐个字面量询问的内容。
     * 各节点的权限要求在询问别名时才询问，而不是现在复制。
     */
    private static <S> Predicate<S> usableAlong(List<CommandNode<S>> path) {
        List<CommandNode<S>> nodes = List.copyOf(path);
        return source -> {
            for (CommandNode<S> node : nodes) {
                if (!node.canUse(source)) {
                    return false;
                }
            }
            return true;
        };
    }

    /**
     * A literal called {@code name} that behaves exactly like {@code current}: its executor, requirement and
     * redirect settings, and its children as shared node objects.
     * 名为 {@code name}、行为与 {@code current} 完全一致的字面量节点：带有其执行器、权限要求与 redirect 设置，子节点为共用的
     * 节点对象。
     */
    static <S> LiteralCommandNode<S> alias(String name, CommandNode<S> current) {
        return alias(name, current, current.getRequirement());
    }

    /**
     * {@link #alias(String, CommandNode)} with a requirement of its own, for an alias that does not sit beside the
     * node it stands for.
     * 带有自身权限要求的 {@link #alias(String, CommandNode)}，用于不与所代表节点并列的别名。
     */
    static <S> LiteralCommandNode<S> alias(String name, CommandNode<S> current, Predicate<S> requirement) {
        LiteralCommandNode<S> alias = new LiteralCommandNode<>(name, current.getCommand(), requirement,
                current.getRedirect(), current.getRedirectModifier(), current.isFork());
        for (CommandNode<S> child : current.getChildren()) {
            alias.addChild(child);
        }
        return alias;
    }
}
