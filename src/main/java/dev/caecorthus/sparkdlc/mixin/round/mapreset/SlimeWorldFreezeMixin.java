package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import java.util.function.BooleanSupplier;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Prepared worlds settle chunk/entity loading but do not simulate until the actual round initializes.
 * 已准备的副本只推进区块与实体加载队列，正式开局前不推进环境、计划刻或实体行为。
 */
@Mixin(ServerWorld.class)
public abstract class SlimeWorldFreezeMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$freezePreparedMap(BooleanSupplier shouldKeepTicking, CallbackInfo ci) {
        ServerWorld world = (ServerWorld) (Object) this;
        NativeSlimeWorld instance = NativeSlimeWorld.find(world);
        if (instance == null || !instance.frozen()) return;
        world.getChunkManager().tick(shouldKeepTicking, false);
        ((SlimeServerWorldAccessor) world).sparkdlc$getEntityManager().tick();
        ci.cancel();
    }
}
