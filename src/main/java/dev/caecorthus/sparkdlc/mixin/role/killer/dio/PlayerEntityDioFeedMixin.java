package dev.caecorthus.sparkdlc.mixin.role.killer.dio;

import dev.caecorthus.sparkdlc.role.killer.dio.DioFeedPose;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Dio's feeding pose (owner 2026-12-09; StarRailExpress {@code DioSwimPoseMixin}), common side: the server and the
 * feeder's own client (vanilla target). Observers never run it for a remote player
 * ({@code OtherClientPlayerEntity#updatePose} is an empty override): their copy shows the pose the server syncs.
 * <ul>
 *   <li>{@code updatePose} HEAD: vanilla recomputes the pose every tick; while the feed channel runs the player is put
 *   in {@link EntityPose#SWIMMING} and the rest is skipped, so the pose returns to vanilla's choice on the first tick
 *   after the channel.</li>
 *   <li>{@code jump} HEAD: no hop while feeding (walking is stopped by a movement-speed modifier,
 *   {@code DioFeedService}).</li>
 * </ul>
 * Players who are not feeding never take a branch.
 * 迪奥的吸食姿势（所有者 2026-12-09；StarRailExpress {@code DioSwimPoseMixin}），通用端：服务端与吸食者自己的客户端（原版目标）。
 * 旁观者不会为远程玩家运行它（{@code OtherClientPlayerEntity#updatePose} 是空覆写）：他们看到的是服务端同步的姿势。
 * <ul>
 *   <li>{@code updatePose} HEAD：原版每刻重新计算姿势；吸食引导进行时玩家被置为 {@link EntityPose#SWIMMING} 并跳过其余部分，
 *   因此引导结束后的第一刻姿势就回到原版的选择。</li>
 *   <li>{@code jump} HEAD：吸食时不能跳（行走由移动速度修饰符阻止，见 {@code DioFeedService}）。</li>
 * </ul>
 * 没有在吸食的玩家不会进入任何分支。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityDioFeedMixin {
    @Inject(method = "updatePose", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$holdDioFeedPose(CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (DioFeedPose.holds(self)) {
            self.setPose(EntityPose.SWIMMING);
            ci.cancel();
        }
    }

    @Inject(method = "jump", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$blockDioFeedJump(CallbackInfo ci) {
        if (DioFeedPose.holds((PlayerEntity) (Object) this)) {
            ci.cancel();
        }
    }
}
