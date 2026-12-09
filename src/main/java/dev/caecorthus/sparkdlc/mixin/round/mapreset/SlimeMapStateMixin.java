package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Map items and idcounts in a match belong to that world, never the persistent source/overworld data. */
@Mixin(ServerWorld.class)
public abstract class SlimeMapStateMixin {
    @WrapOperation(method = {"getMapState", "putMapState", "increaseAndGetMapId"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/MinecraftServer;getOverworld()Lnet/minecraft/server/world/ServerWorld;"))
    private ServerWorld sparkdlc$instanceMapData(MinecraftServer server, Operation<ServerWorld> original) {
        ServerWorld world = (ServerWorld) (Object) this;
        return NativeSlimeWorld.isRuntime(world) ? world : original.call(server);
    }
}
