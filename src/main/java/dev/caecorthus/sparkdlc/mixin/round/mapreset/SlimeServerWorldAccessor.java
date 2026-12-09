package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerEntityManager;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Allow entity IO to settle while the prepared world's actual simulation is frozen. / 冻结时仍推进实体加载队列。 */
@Mixin(ServerWorld.class)
public interface SlimeServerWorldAccessor {
    @Accessor("entityManager") ServerEntityManager<Entity> sparkdlc$getEntityManager();
}
