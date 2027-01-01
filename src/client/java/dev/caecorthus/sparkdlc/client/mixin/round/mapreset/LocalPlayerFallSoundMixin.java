package dev.caecorthus.sparkdlc.client.mixin.round.mapreset;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.client.mapedit.MapEnvironmentClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.registry.tag.DamageTypeTags;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Vanilla plays both landing sounds locally before damage. The common fall hook only handles server players.
 * 原版在受伤前就在本地播放两种摔伤音效。共用的摔伤钩子只处理服务端玩家。
 */
@Mixin(LivingEntity.class)
public abstract class LocalPlayerFallSoundMixin {
    @ModifyExpressionValue(method = "handleFallDamage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/LivingEntity;computeFallDamage(FF)I"))
    private int sparkdlc$localLandingSound(int amount, float distance, float multiplier, DamageSource source) {
        return amount > 0 && (Object) this instanceof ClientPlayerEntity player && source.isIn(DamageTypeTags.IS_FALL)
                && MapEnvironmentClient.suppressesFallSounds(player) ? 0 : amount;
    }
}
