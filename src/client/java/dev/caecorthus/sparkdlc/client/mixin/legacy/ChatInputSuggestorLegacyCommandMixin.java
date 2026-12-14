package dev.caecorthus.sparkdlc.client.mixin.legacy;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.suggestion.Suggestions;
import dev.caecorthus.sparkdlc.client.legacy.LegacyCommandSuggestions;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.screen.ChatInputSuggestor;
import net.minecraft.command.CommandSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Compatibility layer for old names: drops the old command roots ({@code sparkdlc:setMana}, {@code wathe:start},
 * {@code sparkwitch:setMana}, ...) and the old literal of a subcommand that moved inside the tree
 * ({@code attackers} under {@code sparkdlc teamFight}, now {@code sparkdlc demolition attackers}) from the
 * suggestions of the chat box and of command block screens, which both complete through this class. Closes the gap
 * that neither Brigadier nor the command tree packet can mark a literal as hidden (see
 * {@link LegacyCommandSuggestions}). The call is wrapped rather than its result modified because the filter needs
 * the parse and the cursor the suggestions were asked for: only the suggestions for a command root and for the
 * children of a moved subcommand's old parent are filtered.
 * Display only: parsing and execution are untouched, so the old names keep working if this mixin is ever removed,
 * they merely show up in tab completion again. Remove it together with the command aliases.
 *
 * 旧名称兼容层：从聊天框与命令方块界面（两者都通过该类补全）的补全结果里去掉旧的命令根节点（{@code sparkdlc:setMana}、
 * {@code wathe:start}、{@code sparkwitch:setMana} 等），以及在命令树里换了位置的子命令的旧字面量
 * （{@code sparkdlc teamFight} 下的 {@code attackers}，现为 {@code sparkdlc demolition attackers}）。弥补的缺口是
 * Brigadier 和命令树数据包都无法把字面量标记为隐藏（见 {@link LegacyCommandSuggestions}）。这里包裹调用而不是修改其结果，
 * 因为过滤需要请求补全时的解析结果与光标位置：只过滤命令根位置的补全，以及已移动子命令的旧父节点之下的补全。只影响显示：
 * 解析与执行不受影响，因此即使移除本 mixin，旧名字仍然可用，只是会重新出现在 Tab 补全中。应与命令别名一起移除。
 */
@Mixin(ChatInputSuggestor.class)
public abstract class ChatInputSuggestorLegacyCommandMixin {
    @WrapOperation(
            method = "refresh",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/brigadier/CommandDispatcher;getCompletionSuggestions(Lcom/mojang/brigadier/ParseResults;I)Ljava/util/concurrent/CompletableFuture;",
                    remap = false
            ),
            require = 1
    )
    private CompletableFuture<Suggestions> sparkdlc$hideLegacyCommandNames(
            CommandDispatcher<CommandSource> dispatcher,
            ParseResults<CommandSource> parse,
            int cursor,
            Operation<CompletableFuture<Suggestions>> original
    ) {
        return original.call(dispatcher, parse, cursor)
                .thenApply(suggestions -> LegacyCommandSuggestions.withoutLegacyNames(suggestions, parse, cursor));
    }
}
