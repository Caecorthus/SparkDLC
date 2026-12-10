package dev.caecorthus.sparkdlc.mixin.role.civilian.tomatohead;

import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoForm;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The Tomato Head's tomato form on the player itself, both sides (vanilla target, remap = true; the form is synced to
 * every client, so server and clients agree without a packet of their own):
 * <ul>
 *   <li>{@code getBaseDimensions} HEAD: in the form every pose has the tomato's 0.25 × 0.25 box with its eyes at
 *   0.18 ({@link TomatoForm#dimensions}). The cached dimensions are refreshed where the form flips
 *   ({@code TomatoHeadTransformService} on the server, {@code TomatoHeadComponent#applySyncPacket} on a client).</li>
 *   <li>{@code jump} HEAD: a tomato does not hop. Its keys are locked by the input hold
 *   ({@code ControlExpertStun.isStunned}); this also stops a jump the client had queued.</li>
 * </ul>
 * Players outside the form never take a branch.
 * 特码头的西红柿形态作用在玩家自身上的部分，两端运行（原版目标，remap = true；形态同步给所有客户端，因此服务端与各客户端无需额外
 * 数据包即可一致）：
 * <ul>
 *   <li>{@code getBaseDimensions} HEAD：形态中任何姿势都使用西红柿的 0.25 × 0.25 碰撞箱，眼高 0.18
 *   （{@link TomatoForm#dimensions}）。缓存的尺寸在形态切换处刷新（服务端 {@code TomatoHeadTransformService}，客户端
 *   {@code TomatoHeadComponent#applySyncPacket}）。</li>
 *   <li>{@code jump} HEAD：西红柿不会跳。它的按键由输入定身（{@code ControlExpertStun.isStunned}）锁住；这里同时拦下客户端已排队的
 *   跳跃。</li>
 * </ul>
 * 不在形态中的玩家不会进入任何分支。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityTomatoFormMixin {
    @Inject(method = "getBaseDimensions", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$tomatoFormDimensions(EntityPose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        if (TomatoForm.isInForm((PlayerEntity) (Object) this)) {
            cir.setReturnValue(TomatoForm.dimensions());
        }
    }

    @Inject(method = "jump", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$blockTomatoFormJump(CallbackInfo ci) {
        if (TomatoForm.isInForm((PlayerEntity) (Object) this)) {
            ci.cancel();
        }
    }
}
