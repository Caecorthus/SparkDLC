package dev.caecorthus.sparkdlc.mixin.role.civilian.tomatohead;

import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadPunchService;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Change only the strength of the shove vanilla chose to apply. A hit during the hurt cooldown can deal the
 * difference without reaching this call. / 只替换原版决定施加的击退力度。受击间隔内的攻击可能只补伤害差额，不经过此处。
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityTomatoPunchMixin {
    @ModifyArg(method = "damage", index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/LivingEntity;takeKnockback(DDD)V"))
    private double sparkdlc$tomatoPunchStrength(double strength, @Local(argsOnly = true) DamageSource source) {
        return TomatoHeadPunchService.knockbackStrength(source, strength);
    }
}
