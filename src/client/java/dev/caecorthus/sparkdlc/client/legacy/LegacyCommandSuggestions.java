package dev.caecorthus.sparkdlc.client.legacy;

import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import dev.caecorthus.sparkdlc.legacy.LegacyCommandAliases;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Keeps the old command spellings out of tab completion: the colon roots {@code sparkdlc:setMana} and
 * {@code wathe:start} and the names of the five former mods ({@code sparkwitch:setMana}). The server still sends
 * them in the command tree, so a typed {@code /sparkwitch:setMana} or {@code /wathe:start} is recognised (not shown
 * as an unknown command), its arguments are suggested like those of {@code /sparkdlc setMana} and
 * {@code /wathe start}, and it runs; only the old root names themselves are no longer offered, so {@code /} + Tab
 * lists {@code sparkdlc} and {@code wathe} once instead of every command two or three times.
 *
 * <p>Brigadier has no "hidden" flag and the command tree packet has none either: a literal that is in the client's
 * tree is always suggested, and one that is not in the tree gets no argument suggestions. The only place where both
 * can be had is the client's suggestion list, which is what this filters.</p>
 *
 * <p>An old root is filtered only from the suggestions for a command root ({@link #atCommandRoot}). An old root
 * looks like an id, and ids are what many arguments complete ({@code /sparkdlc addTrait sparkdlc:...}, Wathe's role
 * and map ids), so a name is hidden where it is a command name and nowhere else.</p>
 *
 * <p>The old path of a subcommand that moved inside the tree is hidden the same way and just as narrowly:
 * {@code /sparkdlc teamFight attackers} is {@code /sparkdlc demolition attackers} since 2026-12-13, so
 * {@code attackers} is dropped from what is suggested for the children of the old parent
 * ({@code /sparkdlc teamFight } and its old root {@code /sparkdlc:teamFight }) and stays everywhere else, under
 * {@code /sparkdlc demolition } first of all. Which node is an old parent is answered by
 * {@link LegacyCommandAliases#movedNamesUnder} on the client's own command tree.</p>
 *
 * 让旧的命令写法不出现在 Tab 补全中：冒号根节点 {@code sparkdlc:setMana}、{@code wathe:start}，以及五个旧模组的命令名
 * （{@code sparkwitch:setMana}）。服务器仍会在命令树里发送它们，因此输入的 {@code /sparkwitch:setMana} 或 {@code /wathe:start}
 * 能被识别（不会显示为未知命令），参数补全与 {@code /sparkdlc setMana}、{@code /wathe start} 相同，并且可以执行；只是不再提示
 * 旧的根命令名，这样 {@code /} + Tab 只列出一遍 {@code sparkdlc} 与 {@code wathe}，而不是每条命令出现两三次。
 *
 * <p>Brigadier 没有“隐藏”标记，命令树数据包也没有：位于客户端命令树中的字面量一定会被提示，不在树中的字面量则得不到参数补全。
 * 唯一能两者兼得的位置是客户端的补全列表，本类过滤的正是它。</p>
 *
 * <p>旧根节点只在命令根位置的补全中被过滤（{@link #atCommandRoot}）。旧根节点看起来像 id，而许多参数补全的正是 id
 * （{@code /sparkdlc addTrait sparkdlc:...}、Wathe 的职业与地图 id），因此一个名字只在它作为命令名的位置被隐藏。</p>
 *
 * <p>在命令树里换了位置的子命令，其旧路径以同样的方式、同样精确地隐藏：{@code /sparkdlc teamFight attackers} 自 2026-12-13 起是
 * {@code /sparkdlc demolition attackers}，因此只有在补全旧父节点的子节点时（{@code /sparkdlc teamFight } 及其旧根节点
 * {@code /sparkdlc:teamFight }）才去掉 {@code attackers}，其他位置一律保留，首先是 {@code /sparkdlc demolition } 之下。
 * 哪个节点是旧父节点，由 {@link LegacyCommandAliases#movedNamesUnder} 在客户端自己的命令树上回答。</p>
 */
public final class LegacyCommandSuggestions {
    private LegacyCommandSuggestions() {
    }

    /**
     * The suggestions for the text at {@code cursor} without the old command names: the old roots at a command
     * root, and the old literal of a moved subcommand among the children of its old parent. Anything suggested
     * anywhere else, for an argument in particular, is returned as it is.
     * {@code cursor} 处文本的补全结果，去掉旧命令名：命令根位置的旧根节点，以及已移动子命令在其旧父节点的子节点中的旧字面量。
     * 其他任何位置的补全（尤其是为参数给出的补全）原样返回。
     */
    public static Suggestions withoutLegacyNames(Suggestions suggestions, ParseResults<?> parse, int cursor) {
        if (atCommandRoot(parse, cursor)) {
            return withoutLegacyNames(suggestions);
        }
        Set<String> moved = movedNamesAt(parse, cursor);
        return moved.isEmpty() ? suggestions : without(suggestions, moved);
    }

    /** The suggestions without the old command names. / 去掉旧命令名之后的补全结果。 */
    public static Suggestions withoutLegacyNames(Suggestions suggestions) {
        return without(suggestions, LegacyCommandAliases::isOldRoot);
    }

    /**
     * Whether the node whose children are suggested at {@code cursor} is a root of the command tree: the start of
     * the command, or the position after a redirect to the root ({@code execute ... run}). Brigadier answers this
     * itself; when it cannot place the cursor it has no suggestions to filter.
     * 在 {@code cursor} 处被补全子节点的那个节点是否为命令树的根：命令的开头，或重定向回根之后的位置（{@code execute ... run}）。
     * 这由 Brigadier 自己回答；它无法定位光标时也就没有可过滤的补全。
     */
    static boolean atCommandRoot(ParseResults<?> parse, int cursor) {
        try {
            return parse.getContext().findSuggestionContext(cursor).parent instanceof RootCommandNode<?>;
        } catch (IllegalStateException noNodeBeforeCursor) {
            return false;
        }
    }

    /**
     * The literals of moved subcommands not to offer at {@code cursor}: those whose old parent is the node whose
     * children are suggested there, looked up in the tree the text was parsed against. Empty anywhere else, and
     * when Brigadier cannot place the cursor.
     * 在 {@code cursor} 处不应提示的已移动子命令字面量：其旧父节点正是此处被补全子节点的那个节点，在解析该文本所用的命令树中查找。
     * 其他位置以及 Brigadier 无法定位光标时为空。
     */
    static <S> Set<String> movedNamesAt(ParseResults<S> parse, int cursor) {
        CommandNode<S> parent;
        try {
            parent = parse.getContext().findSuggestionContext(cursor).parent;
        } catch (IllegalStateException noNodeBeforeCursor) {
            return Set.of();
        }
        if (parent == null) {
            return Set.of();
        }
        return LegacyCommandAliases.movedNamesUnder(parse.getContext().getDispatcher().getRoot(), parent);
    }

    static Suggestions without(Suggestions suggestions, Set<String> hidden) {
        return without(suggestions, hidden::contains);
    }

    private static Suggestions without(Suggestions suggestions, Predicate<String> hidden) {
        List<Suggestion> kept = new ArrayList<>(suggestions.getList().size());
        for (Suggestion suggestion : suggestions.getList()) {
            if (!hidden.test(suggestion.getText())) {
                kept.add(suggestion);
            }
        }
        return kept.size() == suggestions.getList().size() ? suggestions : new Suggestions(suggestions.getRange(), kept);
    }
}
