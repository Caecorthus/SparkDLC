package dev.caecorthus.sparkdlc.mixin.merchant;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.merchant.MerchantComponent;
import net.minecraft.entity.mob.MobEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A hostile mob bound as a merchant stays in Peaceful, which Wathe sets for the server at every round start. Vanilla
 * removes hostile mobs there before it asks whether they are persistent, so the binding's own flag does not help.
 * 绑定为商人的敌对生物在和平难度下保留；Wathe 每次开局都会把服务器设为和平难度。原版在检查持久化之前就移除敌对生物，因此绑定时
 * 设置的持久化标记不起作用。
 */
@Mixin(MobEntity.class)
abstract class MobEntityMerchantPeacefulMixin {
    @ModifyExpressionValue(method = "checkDespawn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/mob/MobEntity;isDisallowedInPeaceful()Z"))
    private boolean sparkdlc$keepMerchantInPeaceful(boolean disallowed) {
        return disallowed && !MerchantComponent.isMerchant((MobEntity) (Object) this);
    }
}
