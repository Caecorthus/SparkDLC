package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Feeds block writes of an editing copy to the change ledger and to the copy's edit counter. Only a write an editor
 * made counts as an edit, or any write while the copy runs its environment: scheduled ticks, block entities, chunk
 * post-processing and timed scene devices otherwise move the world by themselves and must not leave unsaved work or a
 * recovery copy behind. Every other world (the lobby, round copies, client worlds) leaves through one volatile read
 * and no allocation: block writes are hot, and nothing here concerns them.
 * 把编辑副本内的方块写入交给改动账本与副本的编辑计数。只有编辑者做出的写入才算编辑，开启环境运行时则任何写入都算：否则计划刻、
 * 方块实体、区块后处理和定时场景装置会让世界自己变化，不应留下未保存工作或恢复副本。其他任何世界（大厅、对局副本、客户端世界）
 * 只经过一次 volatile 读取、不产生任何分配就离开：方块写入是热路径，这里的一切都与它们无关。
 */
@Mixin(World.class)
public abstract class WorldMapEditLedgerMixin {
    @WrapMethod(method = "setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;II)Z")
    private boolean sparkdlc$captureBlockEdit(BlockPos pos, BlockState state, int flags, int depth,
                                              Operation<Boolean> original) {
        if (!SlimeMapEdits.isEditingCopy((World) (Object) this)) return original.call(pos, state, flags, depth);
        ServerWorld world = (ServerWorld) (Object) this;
        if (SlimeMapEdits.resetFrozen(world)) return false;
        MapEditChangeLedger.beforeBlockWrite(world, pos);
        boolean changed = original.call(pos, state, flags, depth);
        MapEditChangeLedger.afterBlockWrite(world, pos, changed);
        if (changed && (MapEditChangeLedger.attributes(world) || SlimeMapEdits.simulating(world))) {
            SlimeMapEdits.markWorldChanged(world);
        }
        return changed;
    }
}
