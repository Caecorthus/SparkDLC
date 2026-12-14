package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.brigadier.ParseResults;
import dev.caecorthus.sparkdlc.mapedit.MapNeutralCommands;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;

/**
 * A command an editor types inside an editing copy counts as unsaved work of that copy, whatever it changed: blocks
 * ({@code /fill}, {@code /setblock}, {@code /clone}), entities ({@code /summon}, {@code /kill}), block entity data
 * ({@code /data}, {@code /item}, {@code /loot}) or the spawn point. Only the commands of {@link MapNeutralCommands}
 * (moving, messaging, reading, the editor's own tool toggle) and a command that did not parse stay out. The copy is
 * the one the editor stood in before the command ran, because the command may move the editor out of it; it is marked
 * in a {@code finally}, so a command that throws half-way still counts.
 * <p>
 * No ledger scope is opened here, on purpose: command changes stay out of the editor's personal undo list. "Discard
 * my unsaved changes" promises not to undo them, and one {@code /fill} would otherwise add up to 32768 entries with
 * block entity data that every autosave serialises again.
 * <p>
 * 编辑者在编辑副本内输入的命令，无论改动了什么，都计为该副本的未保存工作：方块（{@code /fill}、{@code /setblock}、
 * {@code /clone}）、实体（{@code /summon}、{@code /kill}）、方块实体数据（{@code /data}、{@code /item}、{@code /loot}）或
 * 出生点。只有 {@link MapNeutralCommands} 中的命令（移动、发消息、读取信息、编辑器自己的工具开关）以及未能解析的命令不计入。
 * 被标记的是命令执行前编辑者所在的副本，因为命令可能把编辑者移出去；标记放在 {@code finally} 中，因此执行到一半抛出异常的命令
 * 仍然计入。
 * <p>
 * 这里刻意不开启账本作用域：命令造成的改动不进入编辑者的个人撤销列表。“丢弃我未保存的改动”承诺不会撤销它们，否则一条
 * {@code /fill} 就会加入多达 32768 条带方块实体数据的条目，每次自动保存都要重新序列化。
 */
@Mixin(CommandManager.class)
abstract class CommandManagerMapEditLedgerMixin {
    @WrapMethod(method = "execute(Lcom/mojang/brigadier/ParseResults;Ljava/lang/String;)V")
    private void sparkdlc$countCommandEdits(ParseResults<ServerCommandSource> parseResults, String command,
                                            Operation<Void> original) {
        ServerWorld copy = null;
        if (parseResults.getContext().getSource().getEntity() instanceof ServerPlayerEntity editor
                && SlimeMapEdits.isEditingCopy(editor.getWorld())
                // Nothing parsed (unknown command, no permission): nothing will run.
                // 什么都没解析出来（未知命令、没有权限）：不会执行任何东西。
                && !parseResults.getContext().getNodes().isEmpty()
                && MapNeutralCommands.mayChangeMap(command)) {
            copy = editor.getServerWorld();
        }
        if (copy == null) {
            original.call(parseResults, command);
            return;
        }
        try {
            original.call(parseResults, command);
        } finally {
            SlimeMapEdits.markWorldChanged(copy);
        }
    }
}
