/*
 * Derived from StarRailExpress OraGoldArmRenderer, OraGoldArmFeatureRenderer and the jojo client mixins at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.item.orafist;

import dev.caecorthus.sparkdlc.client.item.orafist.OraFistArms;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * First person with an Ora Fist: the stack is shown as an empty hand, so vanilla draws the bare main arm (the gold
 * layer is added by {@link OraFistArmMixin}); while the local player's rush runs, the main arm's swing is the flurry
 * instead of the single swings. Reads the stack and the synced rush side only.
 * 手持欧拉一拳的第一人称：该物品按空手显示，于是原版画出裸露的主手臂（金色层由 {@link OraFistArmMixin} 添加）；本地玩家连打进行
 * 时，主手臂的挥动改为连打而不是单次挥动。只读取物品与同步的连打状态。
 */
@Mixin(HeldItemRenderer.class)
public abstract class OraFistFirstPersonMixin {
    @ModifyVariable(method = "renderFirstPersonItem", at = @At("HEAD"), argsOnly = true)
    private ItemStack sparkdlc$oraFistShowsEmptyHand(ItemStack item) {
        return OraFistArms.shownInHand(item);
    }

    // The float arguments are tickDelta, pitch, swingProgress, equipProgress: index 2 is the swing.
    // 浮点参数依次为 tickDelta、pitch、swingProgress、equipProgress：下标 2 是挥动进度。
    @ModifyVariable(method = "renderFirstPersonItem", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private float sparkdlc$oraFistFlurry(float swingProgress, AbstractClientPlayerEntity player, float tickDelta,
                                         float pitch, Hand hand) {
        return hand == Hand.MAIN_HAND && OraFistArms.isRushing(player)
                ? OraFistArms.flurrySwing(player.age + tickDelta, false) : swingProgress;
    }
}
