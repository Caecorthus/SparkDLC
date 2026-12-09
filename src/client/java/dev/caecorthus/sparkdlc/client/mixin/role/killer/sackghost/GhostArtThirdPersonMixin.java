/*
 * Derived from StarRailExpress HeldItemFeatureRendererMixin (the AllowItemShowInHand substitution) at commit 0b90bbf
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.role.killer.sackghost;

import dev.caecorthus.sparkdlc.client.role.killer.sackghost.GhostArtHandVisibility;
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
 * Third person: a ghost art in either hand draws no item model, for every viewer. Other living players already receive
 * an empty hand (the arts are in {@code NoellesHiddenEquipmentRegistry}); this covers the viewers that filter does not
 * reach: the holder's own third-person view and inventory doll, and spectators. The per-hand {@code renderItem} is
 * hooked rather than the whole {@code render}, so the other hand's item still draws; the stack tested is the one about
 * to be drawn, after Wathe's display substitution, so an item Wathe shows instead is left alone. Decided by the item
 * only ({@link GhostArtHandVisibility}); {@code PlayerHeldItemFeatureRenderer} reaches this method through
 * {@code super}.
 * 第三人称：任一只手中的诡物对所有观察者都不绘制物品模型。其他存活玩家本来就只收到空手（诡物已在
 * {@code NoellesHiddenEquipmentRegistry} 中）；这里补上该过滤覆盖不到的观察者：持有者自己的第三人称视角与背包人物模型，以及旁观者。
 * 钩住的是逐手的 {@code renderItem} 而不是整个 {@code render}，因此另一只手的物品照常绘制；判断的是即将绘制的物品堆，位于 Wathe 的
 * 显示替换之后，所以 Wathe 换上去的物品不受影响。只由物品决定（{@link GhostArtHandVisibility}）；
 * {@code PlayerHeldItemFeatureRenderer} 经由 {@code super} 进入本方法。
 */
@Mixin(HeldItemFeatureRenderer.class)
public abstract class GhostArtThirdPersonMixin {
    @Inject(
            method = "renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/render/model/json/ModelTransformationMode;Lnet/minecraft/util/Arm;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void sparkdlc$hideHeldGhostArt(LivingEntity entity, ItemStack stack,
                                           ModelTransformationMode transformationMode, Arm arm, MatrixStack matrices,
                                           VertexConsumerProvider vertexConsumers, int light, CallbackInfo ci) {
        if (GhostArtHandVisibility.hidesInHand(stack)) {
            ci.cancel();
        }
    }
}
