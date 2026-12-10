package dev.caecorthus.sparkdlc.mixin.item.tomato;

import dev.caecorthus.sparkdlc.item.tomato.TomatoEffects;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player a tomato tripped lies in the crawl pose ({@link TomatoEffects#forcesCrawl}): the three hooks of the Sphinx
 * Hao's forced crawl ({@code PlayerEntitySphinxHaoCrawlMixin}), kept as a mixin of the Tomato's own so that neither
 * feature reaches into the other. It runs on the server, whose pose every observer is sent through vanilla's pose
 * data ({@code OtherClientPlayerEntity#updatePose} is an empty override), and on the tripped player's own client,
 * which has the trip's end tick in its synced component. {@code updatePose} HEAD forces
 * {@link EntityPose#SWIMMING} (vanilla's crawl: a 0.6-high box and sneak-speed input); a sprint already running is
 * cleared at {@code tickMovement} HEAD; {@code jump} HEAD is cancelled. Two forced crawls at once set the same pose.
 * 被西红柿绊倒的玩家保持匍匐姿势（{@link TomatoEffects#forcesCrawl}）：与狮身豪强制陆泳（{@code PlayerEntitySphinxHaoCrawlMixin}）
 * 相同的三个钩子，作为西红柿自己的 mixin 保留，使两个功能互不深入对方内部。它在服务端运行（其姿势经原版姿势数据同步给所有观察者，
 * {@code OtherClientPlayerEntity#updatePose} 是空重写），也在被绊倒者自己的客户端运行（其同步组件中有摔倒结束刻）。
 * {@code updatePose} HEAD 强制 {@link EntityPose#SWIMMING}（原版匍匐：0.6 高的碰撞箱与潜行速度的输入）；{@code tickMovement} HEAD
 * 清除已在进行的疾跑；{@code jump} HEAD 被取消。两种强制匍匐同时存在时设置的是同一个姿势。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityTomatoTripMixin {
    @Inject(method = "updatePose", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$forceTomatoTripCrawl(CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (TomatoEffects.forcesCrawl(self)) {
            self.setPose(EntityPose.SWIMMING);
            ci.cancel();
        }
    }

    @Inject(method = "tickMovement", at = @At("HEAD"))
    private void sparkdlc$clearTomatoTripSprint(CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (self.isSprinting() && TomatoEffects.forcesCrawl(self)) {
            self.setSprinting(false);
        }
    }

    @Inject(method = "jump", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$blockTomatoTripJump(CallbackInfo ci) {
        if (TomatoEffects.forcesCrawl((PlayerEntity) (Object) this)) {
            ci.cancel();
        }
    }
}
