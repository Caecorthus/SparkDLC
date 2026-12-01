package dev.caecorthus.sparkdlc.mixin.health.medical;

import dev.caecorthus.sparkdlc.health.medical.MedicalEffects;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vanilla Regeneration heals the body pool on vanilla's own timing (owner revision 2026-12-01): vanilla's
 * {@code StatusEffectInstance.update} calls {@code RegenerationStatusEffect.applyUpdateEffect} exactly when
 * {@code canApplyUpdateEffect(duration, amplifier)} holds ({@code k = 50 >> amplifier}; a pulse when {@code k <= 0}
 * or {@code duration % k == 0}; the entity's age stands for the duration of an infinite effect), so a HEAD hook here
 * is one pulse ({@link MedicalEffects#regenerationPulse}, server players of health mode only; in 1.21.1 a client's
 * prediction of its own effects calls this too, and is ignored there). Nothing is cancelled: vanilla's +1 health
 * still follows. The class is package-private in vanilla, hence the string target.
 * 原版生命恢复按原版自身的节奏治疗部位血量池（所有者修订 2026-12-01）：原版 {@code StatusEffectInstance.update} 恰在
 * {@code canApplyUpdateEffect(duration, amplifier)} 成立时（{@code k = 50 >> amplifier}；{@code k <= 0} 或
 * {@code duration % k == 0} 时一次脉冲；无限时长的效果以实体年龄代替时长）调用 {@code RegenerationStatusEffect.applyUpdateEffect}，
 * 因此这里的 HEAD 钩子就是一次脉冲（{@link MedicalEffects#regenerationPulse}，只对血量模式下的服务端玩家；1.21.1 中客户端对自身效果
 * 的本地预测也会调用此方法，在那里被忽略）。不取消任何东西：原版的 +1 生命照常发生。该类在原版中为包私有，因此使用字符串目标。
 */
@Mixin(targets = "net.minecraft.entity.effect.RegenerationStatusEffect")
public abstract class RegenerationStatusEffectBodyHealMixin {
    @Inject(method = "applyUpdateEffect", at = @At("HEAD"))
    private void sparkdlc$healBodyPool(LivingEntity entity, int amplifier, CallbackInfoReturnable<Boolean> cir) {
        MedicalEffects.regenerationPulse(entity);
    }
}
