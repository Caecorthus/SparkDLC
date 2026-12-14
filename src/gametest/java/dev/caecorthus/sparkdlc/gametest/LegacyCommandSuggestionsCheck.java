package dev.caecorthus.sparkdlc.gametest;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.caecorthus.sparkdlc.client.legacy.LegacyCommandSuggestions;
import dev.caecorthus.sparkdlc.legacy.LegacyCommandAliases;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client half of the old command spellings: what the chat box offers. The server keeps every old spelling in the
 * command tree (so it is recognised and its arguments are completed), and the client drops the old ROOT names from
 * the suggestions ({@link LegacyCommandSuggestions}, applied by {@code ChatInputSuggestorLegacyCommandMixin}, whose
 * injection the mixin audit proves). This check runs the filter on a small tree shaped like the real one: at a
 * command root — the start of a command and after {@code execute run} — the colon roots {@code sparkdlc:xxx} and
 * {@code wathe:xxx} and the former-mod roots are gone while the canonical roots stay; anywhere else nothing is
 * dropped, so an id argument that looks like an old root ({@code sparkdlc:setMana} as a value) is still completed.
 * The old literal of a subcommand that moved inside the tree ({@code sparkdlc teamFight attackers}, now
 * {@code sparkdlc demolition attackers}) is gone from what is offered under its old parent, typed by its current
 * path or through its old root, while that parent's other children and the current spelling stay.
 * A wrong completion fails the audit run (the mixin audit has reported by the time this check runs, so its own result
 * is in the log either way).
 *
 * 旧命令写法的客户端部分：聊天框会提示什么。服务器在命令树中保留每一种旧写法（因此它们能被识别、参数能够补全），客户端则从补全中
 * 去掉旧的“根”名字（{@link LegacyCommandSuggestions}，由 {@code ChatInputSuggestorLegacyCommandMixin} 应用，其注入由 mixin 审计证明）。
 * 本检查在一棵与真实命令树形状相同的小树上运行该过滤：在命令根位置——命令开头以及 {@code execute run} 之后——冒号根节点
 * {@code sparkdlc:xxx}、{@code wathe:xxx} 与旧模组根节点消失，规范根节点保留；其他位置不丢弃任何内容，因此看起来像旧根节点的
 * id 参数（作为取值的 {@code sparkdlc:setMana}）仍能补全。在命令树里换了位置的子命令（{@code sparkdlc teamFight attackers}，
 * 现为 {@code sparkdlc demolition attackers}）的旧字面量不再出现在其旧父节点之下的提示中——无论旧父节点是按当前路径还是经由
 * 它的旧根节点输入——而该父节点的其他子节点与当前写法保留。补全结果不对时审计运行失败
 * （本检查运行时 mixin 审计已经报告完毕，因此它自身的结果无论如何都在日志里）。
 */
final class LegacyCommandSuggestionsCheck {
    private static final Logger LOGGER = LoggerFactory.getLogger("sparkdlc_gametest");
    private static final List<String> SHOWN_ROOTS = List.of("sparkdlc", "wathe", "replay", "execute");
    private static final List<String> VALUES = List.of("sparkdlc:setMana", "wathe:start", "sparkdlc:anxiety");
    /**
     * The moved subcommand this check builds its tree for, as the legacy table must list it, and the old root of
     * its old parent.
     * 本检查为之构建命令树的已移动子命令（对照表必须如此列出它），以及其旧父节点的旧根节点。
     */
    private static final String MOVED_FROM = "sparkdlc teamFight attackers";
    private static final String MOVED_TO = "sparkdlc demolition attackers";
    private static final String OLD_PARENT_ROOT = "sparkdlc:teamFight";

    private LegacyCommandSuggestionsCheck() {
    }

    static void run() {
        List<String> problems = new ArrayList<>();
        try {
            CommandDispatcher<Object> dispatcher = new CommandDispatcher<>();
            List<String> roots = new ArrayList<>(List.of("sparkdlc", "wathe", "replay", "wathe:start",
                    "wathe:gameSettings"));
            roots.addAll(LegacyCommandAliases.names().keySet());
            roots.remove(OLD_PARENT_ROOT);
            for (String root : roots) {
                dispatcher.register(LiteralArgumentBuilder.<Object>literal(root)
                        .then(RequiredArgumentBuilder.<Object, String>argument("id", StringArgumentType.greedyString())
                                .suggests((context, builder) -> {
                                    VALUES.forEach(builder::suggest);
                                    return builder.buildFuture();
                                })));
            }
            dispatcher.register(LiteralArgumentBuilder.<Object>literal("execute")
                    .then(LiteralArgumentBuilder.<Object>literal("run").redirect(dispatcher.getRoot())));
            // The moved subcommand, shaped as on the server: the old literal `attackers` stays under the old parent
            // `sparkdlc teamFight` beside a child that did not move, the old root of that parent shares its children
            // (the very same nodes), and the current spelling is `sparkdlc demolition attackers`.
            // 已移动的子命令，形状与服务器上相同：旧字面量 `attackers` 留在旧父节点 `sparkdlc teamFight` 之下，旁边是一个没有
            // 移动的子节点；该父节点的旧根节点与它共用子节点（同一批节点对象）；当前写法是 `sparkdlc demolition attackers`。
            CommandNode<Object> sparkdlc = dispatcher.getRoot().getChild("sparkdlc");
            LiteralCommandNode<Object> teamFight = LiteralArgumentBuilder.<Object>literal("teamFight")
                    .then(LiteralArgumentBuilder.<Object>literal("teams"))
                    .then(LiteralArgumentBuilder.<Object>literal("attackers"))
                    .build();
            sparkdlc.addChild(teamFight);
            sparkdlc.addChild(LiteralArgumentBuilder.<Object>literal("demolition")
                    .then(LiteralArgumentBuilder.<Object>literal("attackers"))
                    .build());
            LiteralCommandNode<Object> oldParentRoot = LiteralArgumentBuilder.<Object>literal(OLD_PARENT_ROOT).build();
            teamFight.getChildren().forEach(oldParentRoot::addChild);
            dispatcher.getRoot().addChild(oldParentRoot);
            if (!MOVED_TO.equals(LegacyCommandAliases.moved().get(MOVED_FROM))
                    || !LegacyCommandAliases.names().containsKey(OLD_PARENT_ROOT)) {
                problems.add("legacy-ids.tsv no longer lists '" + MOVED_FROM + "' as '" + MOVED_TO + "' or '"
                        + OLD_PARENT_ROOT + "' as an old root: " + LegacyCommandAliases.moved());
            }

            expect(problems, dispatcher, "", SHOWN_ROOTS);
            expect(problems, dispatcher, "spark", List.of("sparkdlc"));
            expect(problems, dispatcher, "wath", List.of("wathe"));
            // Brigadier never offers what is already typed in full, so nothing is left once the root is complete:
            // without the filter `wathe:start` and `sparkdlc:setMana` would be listed here.
            // Brigadier 不会提示已经完整输入的内容，因此根节点输入完整后不再有任何提示：没有过滤的话，这里会列出
            // `wathe:start` 与 `sparkdlc:setMana`。
            expect(problems, dispatcher, "wathe", List.of());
            expect(problems, dispatcher, "sparkdlc", List.of());
            expect(problems, dispatcher, "execute run ", SHOWN_ROOTS);
            expect(problems, dispatcher, "execute run sparkdlc:", List.of());
            for (String typed : List.of("wathe ", "sparkdlc:setMana ", "sparkwitch:setMana ", "wathe:start ",
                    "execute run sparkstength:voteTime ")) {
                expect(problems, dispatcher, typed, VALUES);
            }
            // Under /sparkdlc the two subcommands are offered beside the values: neither is an old name.
            // 在 /sparkdlc 之下，两条子命令与取值一同被提示：它们都不是旧名字。
            List<String> underSparkdlc = new ArrayList<>(VALUES);
            underSparkdlc.addAll(List.of("teamFight", "demolition"));
            expect(problems, dispatcher, "sparkdlc ", underSparkdlc);
            // The moved subcommand. The tree itself offers the old literal under the old parent (so the typed old
            // path is recognised); the filter drops it there, under either spelling of that parent, and nowhere else.
            // 已移动的子命令。命令树本身会在旧父节点下提示旧字面量（因此输入的旧路径能被识别）；过滤只在那里去掉它——旧父节点的
            // 两种写法之下都是如此——其他位置不受影响。
            for (String oldParent : List.of("sparkdlc teamFight ", OLD_PARENT_ROOT + " ",
                    "execute run sparkdlc teamFight ", "execute run " + OLD_PARENT_ROOT + " ")) {
                if (!offered(dispatcher, oldParent, false).equals(Set.of("attackers", "teams"))) {
                    problems.add("the tree of this check should offer attackers and teams after '" + oldParent
                            + "' before the filter, but offers " + offered(dispatcher, oldParent, false));
                }
                expect(problems, dispatcher, oldParent, List.of("teams"));
                expect(problems, dispatcher, oldParent + "att", List.of());
                expect(problems, dispatcher, oldParent + "te", List.of("teams"));
            }
            expect(problems, dispatcher, "sparkdlc demolition ", List.of("attackers"));
            expect(problems, dispatcher, "sparkdlc demolition att", List.of("attackers"));
            expect(problems, dispatcher, "execute run sparkdlc demolition ", List.of("attackers"));
            // A server from before the move (it declares the same mod version): its tree has no `sparkdlc demolition`,
            // so `teamFight attackers` is the only spelling there is and a newer client keeps offering it.
            // 移动之前的服务器（声明的模组版本相同）：它的命令树里没有 `sparkdlc demolition`，`teamFight attackers` 是唯一的
            // 写法，较新的客户端必须继续提示它。
            CommandDispatcher<Object> before = new CommandDispatcher<>();
            LiteralCommandNode<Object> oldTeamFight = LiteralArgumentBuilder.<Object>literal("teamFight")
                    .then(LiteralArgumentBuilder.<Object>literal("teams"))
                    .then(LiteralArgumentBuilder.<Object>literal("attackers"))
                    .build();
            before.register(LiteralArgumentBuilder.<Object>literal("sparkdlc"));
            before.getRoot().getChild("sparkdlc").addChild(oldTeamFight);
            LiteralCommandNode<Object> oldRoot = LiteralArgumentBuilder.<Object>literal(OLD_PARENT_ROOT).build();
            oldTeamFight.getChildren().forEach(oldRoot::addChild);
            before.getRoot().addChild(oldRoot);
            expect(problems, before, "sparkdlc teamFight ", List.of("attackers", "teams"));
            expect(problems, before, OLD_PARENT_ROOT + " ", List.of("attackers", "teams"));
            expect(problems, before, "sparkdlc teamFight att", List.of("attackers"));
        } catch (RuntimeException failure) {
            LOGGER.error("[SparkDLC client audit] old command spellings: the check itself failed", failure);
            throw failure;
        }
        if (problems.isEmpty()) {
            LOGGER.info("[SparkDLC client audit] old command spellings: {} old roots and Wathe's colon roots are hidden"
                    + " from command-root completion, the old literal of {} moved subcommand(s) under its old parent;"
                    + " argument values are untouched",
                    LegacyCommandAliases.names().size(), LegacyCommandAliases.moved().size());
        } else {
            LOGGER.error("[SparkDLC client audit] old command spellings: WRONG completion: {}", problems);
            throw new IllegalStateException("Old command spellings are completed wrongly: " + problems);
        }
    }

    private static void expect(List<String> problems, CommandDispatcher<Object> dispatcher, String typed,
            List<String> expected) {
        Set<String> offered = offered(dispatcher, typed, true);
        if (!offered.equals(new TreeSet<>(expected))) {
            problems.add("'" + typed + "' offers " + offered + " instead of " + new TreeSet<>(expected));
        }
    }

    /**
     * What is offered after {@code typed}: by the chat box ({@code filtered}) or by the command tree alone.
     * 输入 {@code typed} 之后的提示：聊天框给出的（{@code filtered}），或仅由命令树给出的。
     */
    private static Set<String> offered(CommandDispatcher<Object> dispatcher, String typed, boolean filtered) {
        ParseResults<Object> parse = dispatcher.parse(typed, new Object());
        Suggestions all = dispatcher.getCompletionSuggestions(parse, typed.length()).join();
        Suggestions shown = filtered ? LegacyCommandSuggestions.withoutLegacyNames(all, parse, typed.length()) : all;
        Set<String> offered = new TreeSet<>();
        for (Suggestion suggestion : shown.getList()) {
            offered.add(suggestion.getText());
        }
        return offered;
    }
}
