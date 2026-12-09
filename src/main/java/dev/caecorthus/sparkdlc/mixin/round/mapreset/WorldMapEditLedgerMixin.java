package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(World.class)
public abstract class WorldMapEditLedgerMixin {
    @WrapMethod(method = "setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;II)Z")
    private boolean sparkdlc$captureBlockEdit(BlockPos pos, BlockState state, int flags, int depth,
                                              Operation<Boolean> original) {
        if (!((Object) this instanceof ServerWorld world)) return original.call(pos, state, flags, depth);
        MapEditChangeLedger.beforeBlockWrite(world, pos);
        boolean changed = original.call(pos, state, flags, depth);
        MapEditChangeLedger.afterBlockWrite(world, pos, changed);
        if (changed) dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.markWorldChanged(world);
        return changed;
    }
}
