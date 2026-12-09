package dev.caecorthus.sparkdlc.mixin.compat.furniture;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.compat.SlimeModStorageCompat;
import dev.caecorthus.sparkdlc.compat.furniture.SlimeFurnitureCompat;
import dev.caecorthus.sparkdlc.round.mapreset.api.SlimeRuntimeAccess;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Routes Immersive Furniture's furniture registry to the world that actually asked for it.
 *
 * <p>Natively {@code ServerFurnitureRegistry.getData(ServerWorld)} ignores its argument's own
 * saved-data manager and unconditionally resolves {@code server.getOverworld()}'s: inside a Slime
 * runtime instance every usage count and hash-to-identifier assignment would be read from and
 * written into the source world's overworld file on real disk. Here the input world substitutes the
 * overworld exactly when it is a runtime instance; every native world keeps the overworld manager,
 * so the source map's own gameplay behaves exactly as before.
 *
 * <p>The input world of an instance is always that instance itself (players in it interact with
 * furniture there), which makes the registry per-copy mutable state, isolated in the instance's
 * in-memory saved data. Descriptors use runtime names because {@code remap = false}: the mod's own
 * members carry no mapping either way.
 * 把家具注册表路由到真正请求它的世界。原生实现无视参数世界自身的 saved-data 管理器而无条件解析 overworld 的，
 * runtime 实例内的读写本会落进源盘 overworld 文件。这里仅当传入世界是 runtime 实例时以它替代 overworld；
 * 原生世界行为完全不变，实例注册表成为逐副本隔离的可变状态。remap = false，描述符使用运行时名。
 *
 * <p>The injector has {@code require = 0} and the handler asks {@link SlimeFurnitureCompat#active()} first: a
 * release of the mod without this target leaves the adapter off instead of crashing the game.
 * 注入器为 {@code require = 0}，处理器先问 {@link SlimeFurnitureCompat#active()}：模组的新版本没有这个目标时适配保持关闭，
 * 而不是让游戏崩溃。
 */
@Pseudo
@Mixin(targets = "net.conczin.immersive_furniture.data.ServerFurnitureRegistry", remap = false)
public abstract class FurnitureRegistryManagerMixin {
    static {
        SlimeModStorageCompat.install();
    }

    @ModifyExpressionValue(
            method = "getData(Lnet/minecraft/class_3218;)Lnet/conczin/immersive_furniture/data/ServerFurnitureRegistry$FurnitureRegistrySavedData;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;method_30002()Lnet/minecraft/class_3218;"),
            require = 0
    )
    private static ServerWorld sparkdlc$useInstanceManager(ServerWorld original, ServerWorld input) {
        if (SlimeFurnitureCompat.active() && input != null && SlimeRuntimeAccess.isInstance(input)) return input;
        return original;
    }
}
