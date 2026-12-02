package dev.caecorthus.sparkdlc.mixin.sabotage;

import dev.caecorthus.sparkdlc.sabotage.BlackoutBlindnessLedger;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Observes, without changing anything, where a player's Blindness comes from and when it leaves, for blackout line
 * vision ({@link BlackoutBlindnessLedger}).
 * 只观察、不改变：玩家的失明从何而来、何时离开，供熄灯线条视野使用（见 BlackoutBlindnessLedger）。
 *
 * <p>{@code onApplied} is the last step of {@code addStatusEffect}, reached whether the effect was added, lengthened
 * or absorbed by a longer one of its kind, and never when {@code canHaveStatusEffect} refused it or a HEAD injector
 * (the Wraith isolation) cancelled the call. {@code onStatusEffectRemoved} runs for expiry, removal and clearing alike,
 * and not when the Wraith keeps its own Blindness.
 * onApplied 是 addStatusEffect 的最后一步：无论效果是新加、被延长还是被同类更长效果吸收都会到达；canHaveStatusEffect
 * 拒绝或 HEAD 注入器（冤魂隔离）取消调用时则不会到达。onStatusEffectRemoved 在到期、移除与清空时都会运行，冤魂保留自身
 * 失明时则不运行。</p>
 */
@Mixin(LivingEntity.class)
public abstract class BlackoutBlindnessObserverMixin {
    @Inject(method = "addStatusEffect(Lnet/minecraft/entity/effect/StatusEffectInstance;Lnet/minecraft/entity/Entity;)Z",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/entity/effect/StatusEffectInstance;onApplied(Lnet/minecraft/entity/LivingEntity;)V"))
    private void sparkdlc$observeBlindnessReached(StatusEffectInstance effect, Entity source,
                                                  CallbackInfoReturnable<Boolean> cir) {
        BlackoutBlindnessLedger.reached((LivingEntity) (Object) this, effect);
    }

    @Inject(method = "onStatusEffectRemoved", at = @At("HEAD"))
    private void sparkdlc$observeBlindnessRemoved(StatusEffectInstance effect, CallbackInfo ci) {
        BlackoutBlindnessLedger.removed((LivingEntity) (Object) this, effect);
    }
}
