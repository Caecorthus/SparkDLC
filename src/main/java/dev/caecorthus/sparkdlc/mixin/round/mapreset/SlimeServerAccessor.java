package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import java.util.Map;
import java.util.concurrent.Executor;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import net.minecraft.world.level.storage.LevelStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Access the native runtime-world owner without copying the server's game loop. / 复用原生世界生命周期。 */
@Mixin(MinecraftServer.class)
public interface SlimeServerAccessor {
    @Accessor("session") LevelStorage.Session sparkdlc$getSession();
    @Accessor("worlds") Map<RegistryKey<World>, ServerWorld> sparkdlc$getWorlds();
    @Accessor("workerExecutor") Executor sparkdlc$getWorkerExecutor();
}
