package dev.caecorthus.sparkdlc.mixin.health;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A player's melee hit is worth what a {@link dev.caecorthus.sparkdlc.health.VanillaHitRule} says. The amount is
 * replaced where {@code PlayerEntity.attack} hands it to {@code target.damage}, not later at {@code applyDamage}: the
 * hurt cooldown compares and remembers this very number, so a flat hit stays one hit per invulnerability window, and
 * the traits' knockback through that cooldown ({@code mixin.trait.KnifeCooldownKnockbackMixin}, a {@code @Redirect}
 * of this same call, which this {@code @WrapOperation} wraps) judges the hit by the same number as vanilla. With
 * health mode off, for a target the pool does not cover, and for a hit no rule covers, the amount is vanilla's.
 * 玩家近战命中的伤害量由 {@link dev.caecorthus.sparkdlc.health.VanillaHitRule} 决定。数值在 {@code PlayerEntity.attack} 把它交给
 * {@code target.damage} 的地方替换，而不是之后的 {@code applyDamage}：受击冷却比较并记住的正是这个数，因此固定伤害的命中在每个
 * 无敌窗口内仍只算一次；词条穿过该冷却的击退（{@code mixin.trait.KnifeCooldownKnockbackMixin}，对同一调用的
 * {@code @Redirect}，被本 {@code @WrapOperation} 包在里面）也与原版用同一个数判断这次命中。血量模式关闭、目标不在血量池覆盖
 * 范围内、或没有规则涉及这次命中时，数值即原版数值。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityVanillaHitAmountMixin {
    @WrapOperation(
            method = "attack",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/entity/Entity;damage(Lnet/minecraft/entity/damage/DamageSource;F)Z"),
            require = 1,
            allow = 1
    )
    private boolean sparkdlc$ruleAmountOfTheHit(Entity target, DamageSource source, float amount,
                                               Operation<Boolean> original) {
        return original.call(target, source, BodyDamageService.vanillaHitAmount(target, source, amount));
    }
}
