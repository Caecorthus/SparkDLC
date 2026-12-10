package dev.caecorthus.sparkdlc.client.mixin.role.civilian.tomatohead;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.client.role.civilian.tomatohead.TomatoFormView;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A player in the tomato form casts a ground item's shadow (radius 0.15) instead of a player's (0.5): the dispatcher
 * draws the shadow itself, outside the cancelled {@code PlayerEntityRenderer#render}, with the radius this method
 * answers. Vanilla target, remap = true; every other living entity costs one {@code instanceof}.
 * 处于西红柿形态的玩家投下的是地面物品的影子（半径 0.15），而不是玩家的影子（0.5）：影子由分发器自己绘制，不在被取消的
 * {@code PlayerEntityRenderer#render} 之内，半径取本方法的返回值。原版目标，remap = true；其他生物只花费一次 {@code instanceof}。
 */
@Mixin(LivingEntityRenderer.class)
public abstract class TomatoFormShadowMixin {
    @ModifyReturnValue(method = "getShadowRadius(Lnet/minecraft/entity/LivingEntity;)F", at = @At("RETURN"))
    private float sparkdlc$tomatoFormShadow(float original, LivingEntity entity) {
        return TomatoFormView.shadowRadius(entity, original);
    }
}
