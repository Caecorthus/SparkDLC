package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.brigadier.ParseResults;
import dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * A command an editor types inside an editing copy ({@code /fill}, {@code /setblock}, {@code /clone}) edits the map as
 * the editor: its block writes enter the change ledger and count as unsaved work, like a block placed by hand.
 * 编辑者在编辑副本内输入的命令（{@code /fill}、{@code /setblock}、{@code /clone}）以该编辑者的身份改动地图：其方块写入进入
 * 改动账本并计为未保存工作，与亲手放置的方块相同。
 */
@Mixin(CommandManager.class)
abstract class CommandManagerMapEditLedgerMixin {
    @WrapMethod(method = "execute(Lcom/mojang/brigadier/ParseResults;Ljava/lang/String;)V")
    private void sparkdlc$attributeCommandEdits(ParseResults<ServerCommandSource> parseResults, String command,
                                                Operation<Void> original) {
        if (parseResults.getContext().getSource().getEntity() instanceof ServerPlayerEntity editor
                && SlimeMapEdits.isEditingCopy(editor.getWorld())) {
            try (var scope = MapEditChangeLedger.begin(editor)) {
                original.call(parseResults, command);
            }
            return;
        }
        original.call(parseResults, command);
    }
}
