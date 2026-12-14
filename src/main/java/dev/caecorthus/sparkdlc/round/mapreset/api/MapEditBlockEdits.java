package dev.caecorthus.sparkdlc.round.mapreset.api;

import dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

/**
 * Contract seam for a feature that edits a block entity in place (no block-state write): the map editor's block-write
 * hook never sees such a change, so the feature reports it here before changing anything. Inside a player's action in
 * an editing copy (the interaction manager opens the ledger scope) the edit then counts as unsaved work, can be undone
 * and is saved with the draft; anywhere else this does nothing.
 * 原地修改方块实体（不写方块状态）的功能使用的契约接缝：地图编辑器的方块写入钩子看不到这类修改，因此功能在修改前在这里报告。
 * 在编辑副本内玩家的操作中（交互管理器开启了账本作用域），这次修改会计为未保存的工作、可撤销，并随草稿保存；其他情况下不做任何事。
 */
public final class MapEditBlockEdits {
    private MapEditBlockEdits() {
    }

    /** Call before changing the block entity at {@code pos}. / 在修改 {@code pos} 处的方块实体之前调用。 */
    public static void beforeBlockEntityEdit(ServerWorld world, BlockPos pos) {
        MapEditChangeLedger.beforeBlockWrite(world, pos);
    }
}
