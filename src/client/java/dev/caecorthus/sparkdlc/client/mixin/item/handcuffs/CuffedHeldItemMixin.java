package dev.caecorthus.sparkdlc.client.mixin.item.handcuffs;

import dev.caecorthus.sparkdlc.client.item.handcuffs.CuffedPose;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Third person: a cuffed player's hands are behind the back, so neither hand draws its item, for every viewer (the
 * item would hang behind the back, upside down). The per-hand {@code renderItem} is hooked, as
 * {@code GhostArtThirdPersonMixin} does: it comes after Wathe's display substitution, so an item Wathe shows instead
 * (a hallucinated weapon, the psycho bat) is not drawn either; {@code PlayerHeldItemFeatureRenderer} reaches this
 * method through {@code super}.
 * 第三人称：被铐玩家的双手在背后，因此两只手都不绘制物品，对所有观察者生效（否则物品会倒挂在背后）。与
 * {@code GhostArtThirdPersonMixin} 一样钩住逐手的 {@code renderItem}：它位于 Wathe 的显示替换之后，因此 Wathe 换上去的物品
 * （幻觉中的武器、疯魔球棒）同样不绘制；{@code PlayerHeldItemFeatureRenderer} 经由 {@code super} 进入本方法。
 */
@Mixin(HeldItemFeatureRenderer.class)
public abstract class CuffedHeldItemMixin {
    @Inject(
            method = "renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;"
                    + "Lnet/minecraft/client/render/model/json/ModelTransformationMode;Lnet/minecraft/util/Arm;"
                    + "Lnet/minecraft/client/util/math/MatrixStack;"
                    + "Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void sparkdlc$hideCuffedHeldItem(LivingEntity entity, ItemStack stack,
                                             ModelTransformationMode transformationMode, Arm arm, MatrixStack matrices,
                                             VertexConsumerProvider vertexConsumers, int light, CallbackInfo ci) {
        if (CuffedPose.hidesHeldItems(entity)) {
            ci.cancel();
        }
    }
}
