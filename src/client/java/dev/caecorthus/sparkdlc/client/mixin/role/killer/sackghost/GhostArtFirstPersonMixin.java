/*
 * Derived from StarRailExpress ItemInHandRendererMixin (the AllowItemShowInHand substitution) at commit 0b90bbf
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.role.killer.sackghost;

import dev.caecorthus.sparkdlc.client.role.killer.sackghost.GhostArtHandVisibility;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * First person: a held ghost art is drawn as an empty hand. The stack argument of
 * {@code renderFirstPersonItem} (the method's only {@code ItemStack}) becomes empty at HEAD, so vanilla takes its own
 * empty-hand branch: the bare arm for the main hand (not while the player is invisible), nothing for the off hand. The
 * real stack in the inventory is untouched, so the hotbar icon, the use action and the equip animation keep working.
 * Decided by the item only ({@link GhostArtHandVisibility}); every other item passes through unchanged, and the other
 * hooks of this method each answer for their own item.
 * 第一人称：手持的诡物按空手绘制。{@code renderFirstPersonItem} 的物品堆参数（该方法唯一的 {@code ItemStack}）在 HEAD 处变为空，
 * 于是原版走它自己的空手分支：主手画空手臂（玩家隐身时不画），副手什么都不画。背包里的真实物品堆不受影响，因此快捷栏图标、使用动作与
 * 切换动画照常工作。只由物品决定（{@link GhostArtHandVisibility}）；其他物品原样通过，本方法上的其他钩子各自只对自己的物品作答。
 */
@Mixin(HeldItemRenderer.class)
public abstract class GhostArtFirstPersonMixin {
    @ModifyVariable(method = "renderFirstPersonItem", at = @At("HEAD"), argsOnly = true)
    private ItemStack sparkdlc$ghostArtShowsEmptyHand(ItemStack item) {
        return GhostArtHandVisibility.shownInHand(item);
    }
}
