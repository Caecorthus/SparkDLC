/*
 * Derived from StarRailExpress PriestSpeedMixin at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.mixin.role.civilian.priest;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestMobility;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The Priest's speed ramp, on both sides (StarRailExpress {@code PriestSpeedMixin}): the player's final movement speed
 * is multiplied by {@link PriestMobility#speedMultiplier}, 1 for everyone who is not a living Priest. Wathe overrides
 * the same return value with its own base speed times the ratio "returned speed / vanilla expected speed", so the
 * product is the same whichever of the two hooks runs first, and an attribute modifier would be folded into that ratio
 * just the same; the multiplier is applied here, from the side's own ramp, so the owning client needs no attribute
 * sync to predict its speed.
 * 神父的加速累计，两端一致（StarRailExpress {@code PriestSpeedMixin}）：玩家的最终移速乘以
 * {@link PriestMobility#speedMultiplier}，不是存活神父的任何人倍率为 1。Wathe 用自己的基础速度乘以“返回速度 / 原版预期速度”的
 * 比值覆写同一个返回值，因此两个钩子无论谁先执行乘积都相同，属性修饰符同样会被折进那个比值；倍率在这里按本端自己的累计施加，
 * 因此本人客户端无需属性同步即可预测自己的速度。
 */
@Mixin(PlayerEntity.class)
public abstract class PriestSpeedMixin {
    @ModifyReturnValue(method = "getMovementSpeed", at = @At("RETURN"))
    private float sparkdlc$priestSpeedRamp(float original) {
        float multiplier = PriestMobility.speedMultiplier((PlayerEntity) (Object) this);
        return multiplier == 1.0F ? original : original * multiplier;
    }
}
