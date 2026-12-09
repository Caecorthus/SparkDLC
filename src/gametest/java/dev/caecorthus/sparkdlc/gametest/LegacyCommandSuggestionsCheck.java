package dev.caecorthus.sparkdlc.gametest;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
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
 * It reports and never throws, so a mistake here cannot hide the mixin audit's own result.
 *
 * 旧命令写法的客户端部分：聊天框会提示什么。服务器在命令树中保留每一种旧写法（因此它们能被识别、参数能够补全），客户端则从补全中
 * 去掉旧的“根”名字（{@link LegacyCommandSuggestions}，由 {@code ChatInputSuggestorLegacyCommandMixin} 应用，其注入由 mixin 审计证明）。
 * 本检查在一棵与真实命令树形状相同的小树上运行该过滤：在命令根位置——命令开头以及 {@code execute run} 之后——冒号根节点
 * {@code sparkdlc:xxx}、{@code wathe:xxx} 与旧模组根节点消失，规范根节点保留；其他位置不丢弃任何内容，因此看起来像旧根节点的
 * id 参数（作为取值的 {@code sparkdlc:setMana}）仍能补全。本检查只报告、从不抛出，因此这里的错误不会掩盖 mixin 审计自身的结果。
 */
final class LegacyCommandSuggestionsCheck {
    private static final Logger LOGGER = LoggerFactory.getLogger("sparkdlc_gametest");
    private static final List<String> SHOWN_ROOTS = List.of("sparkdlc", "wathe", "replay", "execute");
    private static final List<String> VALUES = List.of("sparkdlc:setMana", "wathe:start", "sparkdlc:anxiety");

    private LegacyCommandSuggestionsCheck() {
    }

    static void run() {
        List<String> problems = new ArrayList<>();
        try {
            CommandDispatcher<Object> dispatcher = new CommandDispatcher<>();
            List<String> roots = new ArrayList<>(List.of("sparkdlc", "wathe", "replay", "wathe:start",
                    "wathe:gameSettings"));
            roots.addAll(LegacyCommandAliases.names().keySet());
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
            for (String typed : List.of("sparkdlc ", "sparkdlc:setMana ", "sparkwitch:setMana ", "wathe:start ",
                    "execute run sparkstength:voteTime ")) {
                expect(problems, dispatcher, typed, VALUES);
            }
        } catch (RuntimeException | LinkageError failure) {
            LOGGER.error("[SparkDLC client audit] old command spellings: the check itself failed", failure);
            return;
        }
        if (problems.isEmpty()) {
            LOGGER.info("[SparkDLC client audit] old command spellings: {} old roots and Wathe's colon roots are hidden"
                    + " from command-root completion; argument values are untouched",
                    LegacyCommandAliases.names().size());
        } else {
            LOGGER.error("[SparkDLC client audit] old command spellings: WRONG completion: {}", problems);
        }
    }

    private static void expect(List<String> problems, CommandDispatcher<Object> dispatcher, String typed,
            List<String> expected) {
        ParseResults<Object> parse = dispatcher.parse(typed, new Object());
        Suggestions all = dispatcher.getCompletionSuggestions(parse, typed.length()).join();
        Set<String> offered = new TreeSet<>();
        for (Suggestion suggestion : LegacyCommandSuggestions.withoutLegacyNames(all, parse, typed.length())
                .getList()) {
            offered.add(suggestion.getText());
        }
        if (!offered.equals(new TreeSet<>(expected))) {
            problems.add("'" + typed + "' offers " + offered + " instead of " + new TreeSet<>(expected));
        }
    }
}
