package dev.caecorthus.sparkdlc.mixin.compat.furniture;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.compat.furniture.SlimeFurnitureCompat;
import dev.caecorthus.sparkdlc.round.mapreset.api.SlimeRuntimeAccess;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * Carries the runtime-world context into Immersive Furniture's custom payload handlers.
 *
 * <p>Fabric executes custom payload receivers on the server thread but outside {@code ServerWorld.tick},
 * so the thread-local world context is empty there. These two c2s payloads are exactly the paths that
 * reach the furniture content library or the registry from inside a round: {@code CraftRequest} hands
 * the crafted furniture's data to the player (its later placement persists through the block entity),
 * and {@code FurnitureDataRequest} answers a client with the bytes of one hash entry. Both are wrapped
 * in the sending player's world — the hash read inside a runtime instance must be answered from
 * instance memory, and nothing outside a runtime instance changes behavior because the context only
 * ever matters when it names one.
 * 把 runtime 世界上下文带入家具的自定义 payload 处理器。Fabric 的自定义 payload 接收器运行在服务器线程但在
 * ServerWorld.tick 之外，线程上下文在那里为空。这两个 c2s 包正是对局内触达家具内容库/注册表的入口，
 * 以发送者所在世界包裹执行——runtime 实例内的 hash 读取必须由实例内存回答；实例之外上下文不起任何作用。
 *
 * <p>The wrap has {@code require = 0} and does nothing while {@link SlimeFurnitureCompat#active()} is false: a
 * release of the mod without these handlers leaves the adapter off instead of crashing the game.
 * 包裹为 {@code require = 0}，且在 {@link SlimeFurnitureCompat#active()} 为假时什么都不做：模组的新版本没有这些处理器时
 * 适配保持关闭，而不是让游戏崩溃。
 */
@Pseudo
@Mixin(targets = {
        "net.conczin.immersive_furniture.network.c2s.CraftRequest",
        "net.conczin.immersive_furniture.network.c2s.FurnitureDataRequest"
}, remap = false)
public abstract class FurniturePayloadScopeMixin {
    @WrapMethod(method = "handle(Lnet/minecraft/class_1657;)V", require = 0)
    private void sparkdlc$withWorldContext(PlayerEntity player, Operation<Void> original) {
        if (!SlimeFurnitureCompat.active() || !(player instanceof ServerPlayerEntity serverPlayer)) {
            original.call(player);
            return;
        }
        ServerWorld world = serverPlayer.getServerWorld();
        try (SlimeRuntimeAccess.Scope ignored = SlimeRuntimeAccess.enter(world)) {
            original.call(player);
        }
    }
}
