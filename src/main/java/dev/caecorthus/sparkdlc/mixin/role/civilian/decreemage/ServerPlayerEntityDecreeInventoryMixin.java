/*
 * Derived from StarRailExpress DecreeServerPlayerMixin at commit 0b90bbfdc5e942873045db1d8da532369792826f
 * (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.mixin.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeHands;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decrees;
import java.util.OptionalInt;
import net.minecraft.screen.NamedScreenHandlerFactory;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 禁止打开背包 on the server: a bound player opens no container screen (chest, barrel, any block or entity
 * inventory), so the decree cannot be walked around through one; the client lock only hides screens. A container that
 * was open when the decree began is closed by {@code DecreeHands#tickBound}. Vanilla target, remap = true.
 * “禁止打开背包”的服务端部分：被约束的玩家无法打开任何容器界面（箱子、木桶及任何方块或实体物品栏），因此无法借容器绕过律令；客户端
 * 的锁只负责隐藏界面。律令开始时已打开的容器由 {@code DecreeHands#tickBound} 关闭。原版目标，remap = true。
 */
@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerEntityDecreeInventoryMixin {
    @Inject(method = "openHandledScreen", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$refuseDecreedContainer(@Nullable NamedScreenHandlerFactory factory,
                                                  CallbackInfoReturnable<OptionalInt> cir) {
        ServerPlayerEntity self = (ServerPlayerEntity) (Object) this;
        if (factory != null && DecreeHands.locksInventory(self)) {
            Decrees.notifyBlocked(self);
            cir.setReturnValue(OptionalInt.empty());
        }
    }
}
