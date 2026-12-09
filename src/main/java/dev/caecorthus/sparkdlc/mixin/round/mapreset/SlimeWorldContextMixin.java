package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeWorldContext;
import java.util.function.BooleanSupplier;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ServerWorld.class)
public abstract class SlimeWorldContextMixin {
    @WrapMethod(method = "tick")
    private void sparkdlc$worldDataContext(BooleanSupplier keepTicking, Operation<Void> original) {
        try (var ignored = SlimeWorldContext.enter((ServerWorld) (Object) this)) {
            original.call(keepTicking);
        }
    }

}
