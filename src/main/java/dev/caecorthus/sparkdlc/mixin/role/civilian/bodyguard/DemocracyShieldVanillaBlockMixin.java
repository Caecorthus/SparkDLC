package dev.caecorthus.sparkdlc.mixin.role.civilian.bodyguard;

import dev.caecorthus.sparkdlc.role.civilian.bodyguard.BodyguardProtectionService;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The Democracy Shield's price for a hit that vanilla itself blocks. The shield's use action is {@code BLOCK}, so
 * vanilla's {@code LivingEntity.damage} already stops a frontal hit with it (its own front rule, its own sound) before
 * {@code applyDamage}, where the body-health pool would take the hit; that block used to be free. Here, right where
 * vanilla takes the block ({@code damageShield}, called only when {@code blockedByShield} said yes and the amount is
 * positive), {@link BodyguardProtectionService#onVanillaShieldBlock} charges it in body-health mode like any hit the
 * shield takes (owner 2026-11-30). It never changes whether vanilla blocks; with health mode off it does nothing.
 * 民主盾牌为原版自身挡下的一击付出的代价。盾的使用动作是 {@code BLOCK}，因此原版的 {@code LivingEntity.damage} 早在
 * {@code applyDamage}（部位血量池在那里接管受击）之前就已用它挡下正面受击（按原版自己的前方规则与音效）；这种格挡以往不花任何
 * 代价。这里恰在原版承受格挡之处（{@code damageShield}，仅在 {@code blockedByShield} 为真且伤害为正时调用），由
 * {@link BodyguardProtectionService#onVanillaShieldBlock} 在部位血量模式下像盾承受的任何一击那样收取代价（所有者 2026-11-30）。
 * 它从不改变原版是否格挡；血量模式关闭时不做任何事。
 */
@Mixin(LivingEntity.class)
public abstract class DemocracyShieldVanillaBlockMixin {
    @Inject(method = "damage",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;damageShield(F)V"),
            require = 1, allow = 1)
    private void sparkdlc$chargeDemocracyShieldBlock(DamageSource source, float amount,
                                                      CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ServerPlayerEntity holder) {
            BodyguardProtectionService.onVanillaShieldBlock(holder, source, amount);
        }
    }
}
