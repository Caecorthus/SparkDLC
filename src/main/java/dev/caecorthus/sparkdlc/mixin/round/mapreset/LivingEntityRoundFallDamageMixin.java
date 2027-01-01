package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Apply the match's fall rule before vanilla landing sounds and before either damage mode processes a hit.
 * 在原版播放落地音效、两种伤害模式处理命中之前，应用比赛副本的摔落规则。
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityRoundFallDamageMixin {
    // Vanilla plays both fall sounds before damage(). Keep fall statistics and passenger handling intact.
    // 原版在 damage() 之前就播放摔伤和着地音效；只归零伤害，保留摔落统计和乘客处理。
    @ModifyExpressionValue(method = "handleFallDamage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/LivingEntity;computeFallDamage(FF)I"))
    private int sparkdlc$roundLandingDamage(int amount, float distance, float multiplier, DamageSource source) {
        return amount > 0 && sparkdlc$blocksRoundFall(source) ? 0 : amount;
    }

    // Direct fall hits must also stop before the hurt feedback and body-health conversion.
    // 直接施加的摔落伤害也要在受击反馈和部位伤害转换之前拦下。
    @ModifyReturnValue(method = "isInvulnerableTo", at = @At("RETURN"))
    private boolean sparkdlc$roundFallImmunity(boolean original, DamageSource source) {
        return original || sparkdlc$blocksRoundFall(source);
    }

    @Unique
    private boolean sparkdlc$blocksRoundFall(DamageSource source) {
        if (!((Object) this instanceof ServerPlayerEntity player) || !source.isIn(DamageTypeTags.IS_FALL)) {
            return false;
        }
        NativeSlimeWorld runtime = NativeSlimeWorld.find(player.getServerWorld());
        return runtime != null && runtime.fallDamageDisabled();
    }
}
