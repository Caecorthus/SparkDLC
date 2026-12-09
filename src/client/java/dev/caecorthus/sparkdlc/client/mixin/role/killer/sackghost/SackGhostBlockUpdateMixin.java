/*
 * Derived from StarRailExpress SackGhostBlockUpdateMixin at commit 0b90bbfdc5e942873045db1d8da532369792826f
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.role.killer.sackghost;

import dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm.SackGhostBlockChanges;
import net.minecraft.block.BlockState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A native client block update always wins over the Sack Ghost realm's local look: at the HEAD of the three ways a
 * block of the client world changes (a server block update, the prediction sync after an acknowledged action, and a
 * local {@code setBlockState}), a retextured block is handed back to its original first. It intercepts no packet and
 * cancels nothing; outside a realm each hook is one null check.
 * 原生的客户端方块更新始终优先于布袋鬼里世界的本地外观：在客户端世界方块变化的三条路径（服务端方块更新、动作确认后的预测同步、本地
 * {@code setBlockState}）的 HEAD，先把被换肤的方块还原。不拦截数据包，不取消任何调用；没有里世界时每个钩子只是一次空判断。
 */
@Mixin(ClientWorld.class)
public abstract class SackGhostBlockUpdateMixin {
    @Inject(method = "handleBlockUpdate(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;I)V",
            at = @At("HEAD"))
    private void sparkdlc$sackGhostServerUpdate(BlockPos pos, BlockState state, int flags, CallbackInfo ci) {
        SackGhostBlockChanges.beforeNativeUpdate((ClientWorld) (Object) this, pos);
    }

    @Inject(method = "processPendingUpdate(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;"
            + "Lnet/minecraft/util/math/Vec3d;)V", at = @At("HEAD"))
    private void sparkdlc$sackGhostPredictionSync(BlockPos pos, BlockState state, Vec3d playerPos,
                                                  CallbackInfo ci) {
        SackGhostBlockChanges.beforeNativeUpdate((ClientWorld) (Object) this, pos);
    }

    @Inject(method = "setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;II)Z",
            at = @At("HEAD"))
    private void sparkdlc$sackGhostLocalUpdate(BlockPos pos, BlockState state, int flags, int maxUpdateDepth,
                                               CallbackInfoReturnable<Boolean> cir) {
        SackGhostBlockChanges.beforeNativeUpdate((ClientWorld) (Object) this, pos);
    }
}
