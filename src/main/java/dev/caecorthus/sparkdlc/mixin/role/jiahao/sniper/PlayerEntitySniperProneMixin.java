package dev.caecorthus.sparkdlc.mixin.role.jiahao.sniper;

import dev.caecorthus.sparkdlc.role.jiahao.sniper.SniperComponent;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A Sniper who lies prone (owner 2026-12-16, {@link SniperComponent#forcesCrawl}) is held in the crawl pose: the
 * three hooks of the Sphinx Hao's forced crawl ({@code PlayerEntitySphinxHaoCrawlMixin}), kept as a mixin of the
 * Sniper's own, as the Tomato's is, so that neither feature reaches into the other. It runs on the server, whose pose
 * every observer is sent through vanilla's pose data ({@code OtherClientPlayerEntity#updatePose} is an empty
 * override), and on the Sniper's own client, which has the flag in its synced component. {@code updatePose} HEAD
 * forces {@link EntityPose#SWIMMING} (vanilla's crawl: a 0.6-high box and sneak-speed input); a sprint already running
 * is cleared at {@code tickMovement} HEAD; {@code jump} HEAD is cancelled. Two forced crawls at once set the same
 * pose. Once the flag is off the rest of {@code updatePose} runs again, and vanilla keeps the crawl while there is no
 * room to stand.
 * 趴下的狙击手（所有者 2026-12-16，{@link SniperComponent#forcesCrawl}）被保持在匍匐姿势：与狮身豪强制陆泳
 * （{@code PlayerEntitySphinxHaoCrawlMixin}）相同的三个钩子，像西红柿那样作为狙击手自己的 mixin 保留，使各功能互不深入对方内部。
 * 它在服务端运行（其姿势经原版姿势数据同步给所有观察者，{@code OtherClientPlayerEntity#updatePose} 是空重写），也在狙击手自己的
 * 客户端运行（其同步组件中有该标记）。{@code updatePose} HEAD 强制 {@link EntityPose#SWIMMING}（原版匍匐：0.6 高的碰撞箱与
 * 潜行速度的输入）；{@code tickMovement} HEAD 清除已在进行的疾跑；{@code jump} HEAD 被取消。两种强制匍匐同时存在时设置的是同一个
 * 姿势。标记关闭后 {@code updatePose} 的其余部分恢复执行，没有空间站立时原版会保持匍匐。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntitySniperProneMixin {
    @Inject(method = "updatePose", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$forceSniperProneCrawl(CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (SniperComponent.forcesCrawl(self)) {
            self.setPose(EntityPose.SWIMMING);
            ci.cancel();
        }
    }

    @Inject(method = "tickMovement", at = @At("HEAD"))
    private void sparkdlc$clearSniperProneSprint(CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (self.isSprinting() && SniperComponent.forcesCrawl(self)) {
            self.setSprinting(false);
        }
    }

    @Inject(method = "jump", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$blockSniperProneJump(CallbackInfo ci) {
        if (SniperComponent.forcesCrawl((PlayerEntity) (Object) this)) {
            ci.cancel();
        }
    }
}
