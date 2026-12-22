package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.Difficulty;
import net.minecraft.world.WorldAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Vanilla dimensions share save properties. Override the map's difficulty read, not the save's locked value.
 * 原版维度共用存档属性。只覆盖地图读取的难度，不改存档锁定的难度。 */
@Mixin(WorldAccess.class)
public interface MapDifficultyMixin {
    @ModifyReturnValue(method = "getDifficulty", at = @At("RETURN"))
    private Difficulty sparkdlc$peacefulMaps(Difficulty original) {
        return original != Difficulty.PEACEFUL && this instanceof ServerWorld world && SlimeMaps.isPeacefulMap(world)
                ? Difficulty.PEACEFUL : original;
    }
}
