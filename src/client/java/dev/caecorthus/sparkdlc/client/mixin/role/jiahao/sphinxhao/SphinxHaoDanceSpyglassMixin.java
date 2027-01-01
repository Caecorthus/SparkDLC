package dev.caecorthus.sparkdlc.client.mixin.role.jiahao.sphinxhao;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.client.role.jiahao.sphinxhao.SphinxHaoDanceRenderer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.feature.PlayerHeldItemFeatureRenderer;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Vanilla attaches an active spyglass to the head. Dancers need the usual third-person arm path instead,
 * including its held-item visibility rules. First-person zoom does not pass through this layer.
 * 原版把使用中的望远镜固定在头部。街舞期间沿用第三人称手臂绘制及其手持物可见性规则，第一人称缩放不经过此层。
 */
@Mixin(PlayerHeldItemFeatureRenderer.class)
public abstract class SphinxHaoDanceSpyglassMixin {
    @ModifyExpressionValue(method = "renderItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/item/ItemStack;isOf(Lnet/minecraft/item/Item;)Z"))
    private boolean sparkdlc$attachSpyglassToHead(boolean spyglass, LivingEntity entity) {
        return spyglass && (!(entity instanceof AbstractClientPlayerEntity player)
                || SphinxHaoDanceRenderer.remaining(player) == 0);
    }
}
