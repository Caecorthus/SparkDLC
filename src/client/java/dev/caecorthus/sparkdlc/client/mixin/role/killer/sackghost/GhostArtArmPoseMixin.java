/*
 * Derived from StarRailExpress PlayerEntityRendererMixin (the AllowItemShowInHand substitution in getArmPose) at commit
 * 0b90bbf (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.role.killer.sackghost;

import dev.caecorthus.sparkdlc.client.role.killer.sackghost.GhostArtHandVisibility;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Third person: the arm of a hand holding a ghost art hangs like an empty hand's, so the hidden item
 * ({@code GhostArtThirdPersonMixin}) leaves no raised "holding" arm behind. The shown stack is replaced at the STORE
 * of vanilla's only {@code ItemStack} local in {@code getArmPose}, after Wathe's display substitution on the
 * {@code getStackInHand} call (a viewer shown a fake item keeps that item's pose), and vanilla then answers
 * {@code EMPTY} itself. The weapons' pose hooks on this method read the same local and each answer for their own item
 * only, so the order among them does not matter. Decided by the item only ({@link GhostArtHandVisibility}).
 * 第三人称：拿着诡物的那只手的手臂像空手一样垂下，被隐藏的物品（{@code GhostArtThirdPersonMixin}）不会留下一只抬起的“持物”手臂。
 * 显示的物品堆在 {@code getArmPose} 中原版唯一的 {@code ItemStack} 局部变量的 STORE 处被替换，位于 Wathe 对
 * {@code getStackInHand} 调用的显示替换之后（被显示为假物品的观察者保留该物品的姿势），随后原版自己返回 {@code EMPTY}。本方法上各武器的
 * 姿势钩子读取同一个局部变量，且各自只对自己的物品作答，因此它们之间的顺序无关紧要。只由物品决定（{@link GhostArtHandVisibility}）。
 */
@Mixin(PlayerEntityRenderer.class)
public abstract class GhostArtArmPoseMixin {
    @ModifyVariable(method = "getArmPose", at = @At("STORE"))
    private static ItemStack sparkdlc$ghostArtHangsLikeEmptyHand(ItemStack shown) {
        return GhostArtHandVisibility.shownInHand(shown);
    }
}
