package dev.caecorthus.sparkdlc.mixin.role.neutral.vulture;

import dev.caecorthus.sparkdlc.role.neutral.vulture.VultureEatPose;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The Vulture's eating pose (owner 2026-12-13, Dio's feed model: {@code PlayerEntityDioFeedMixin}), common side: the
 * server and the eater's own client (vanilla target). Observers never run it for a remote player
 * ({@code OtherClientPlayerEntity#updatePose} is an empty override): their copy shows the pose the server syncs.
 * <ul>
 *   <li>{@code updatePose} HEAD: while the eat channel runs the player is put in {@link EntityPose#SWIMMING} and the
 *   rest is skipped, so the pose returns to vanilla's choice on the first tick after the channel.</li>
 *   <li>{@code jump} HEAD: no hop while eating (walking is stopped by a movement-speed modifier,
 *   {@code VultureEatService}).</li>
 * </ul>
 * Players who are not eating never take a branch; Dio's own mixin answers for Dio.
 * 秃鹫的进食姿势（所有者 2026-12-13，沿用迪奥吸食的模式：{@code PlayerEntityDioFeedMixin}），通用端：服务端与进食者自己的客户端
 * （原版目标）。旁观者不会为远程玩家运行它（{@code OtherClientPlayerEntity#updatePose} 是空覆写）：他们看到的是服务端同步的姿势。
 * <ul>
 *   <li>{@code updatePose} HEAD：进食引导进行时玩家被置为 {@link EntityPose#SWIMMING} 并跳过其余部分，因此引导结束后的第一刻
 *   姿势就回到原版的选择。</li>
 *   <li>{@code jump} HEAD：进食时不能跳（行走由移动速度修饰符阻止，见 {@code VultureEatService}）。</li>
 * </ul>
 * 没有在进食的玩家不会进入任何分支；迪奥由他自己的 mixin 处理。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityVultureEatMixin {
    @Inject(method = "updatePose", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$holdVultureEatPose(CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (VultureEatPose.holds(self)) {
            self.setPose(EntityPose.SWIMMING);
            ci.cancel();
        }
    }

    @Inject(method = "jump", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$blockVultureEatJump(CallbackInfo ci) {
        if (VultureEatPose.holds((PlayerEntity) (Object) this)) {
            ci.cancel();
        }
    }
}
