package dev.caecorthus.sparkdlc.mixin.health;

import dev.caecorthus.sparkdlc.health.condition.BodyConditionPenalties;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A destroyed stomach slows stamina regeneration to ×0.6 (owner 2026-12-01), the seam Excellent Physique and
 * Depression use: the stamina is read at {@code tickMovement} HEAD before Wathe's sprint tick ({@code order = 0}), and
 * at TAIL ({@code order = 1100}, after every TAIL injector of the default order, so after Excellent Physique's bonus
 * and Depression's slower recovery) only the positive gain of this tick is scaled
 * ({@link BodyConditionPenalties#slowStaminaRegeneration}). Each scales the gain left by the ones before it, so the
 * factors multiply. Server only, like the other two.
 * 胃部损毁让体力恢复降为 ×0.6（所有者 2026-12-01），沿用体质优异与抑郁的接缝：在 {@code tickMovement} HEAD、Wathe 疾跑刻之前读取
 * 体力（{@code order = 0}），在 TAIL（{@code order = 1100}，排在默认顺序的所有 TAIL 注入之后，即体质优异的额外恢复与抑郁的减慢恢复
 * 之后）只缩放本刻的正向增量（{@link BodyConditionPenalties#slowStaminaRegeneration}）。每一项都缩放前面各项留下的增量，因此系数相乘。与另外两者一样仅服务端。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityDestroyedStomachStaminaMixin {
    @Unique
    private float sparkdlc$stomachPreviousSprintingTicks;

    @Inject(method = "tickMovement", at = @At("HEAD"), order = 0)
    private void sparkdlc$captureStaminaBeforeWathe(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayerEntity player) {
            sparkdlc$stomachPreviousSprintingTicks = PlayerStaminaComponent.KEY.get(player).getSprintingTicks();
        }
    }

    @Inject(method = "tickMovement", at = @At("TAIL"), order = 1100)
    private void sparkdlc$slowRegenerationOfDestroyedStomach(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayerEntity player) {
            BodyConditionPenalties.slowStaminaRegeneration(player, sparkdlc$stomachPreviousSprintingTicks);
        }
    }
}
