package dev.caecorthus.sparkdlc.client.mixin.item.blade;

import dev.caecorthus.sparkdlc.client.item.blade.BladeStancePose;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * First-person pose of a raised blade ({@code BladeStancePose}; body-health mode only). While the use key holds the
 * blade up vanilla draws its charged pose itself and nothing is added. Once the key is let go and the stance keeps
 * the blade raised, vanilla is in its idle branch, and the charged pose is added on top of it, right before the
 * general item branch's {@code renderItem} (ordinal 1, the hook of the M16A4's and the M1903A4's aim poses): the idle
 * branch has applied the equip and swing offsets, so the stab's hand swing moves the raised blade. Keyed on the stack
 * this hand is drawing, either hand (the off hand when only it holds a blade), and each of those hooks answers for its
 * own item only.
 * 举起的刀的第一人称姿势（{@code BladeStancePose}；仅部位血量模式）。使用键把刀举着时，原版自己绘制蓄满姿势，这里不添加任何东西。
 * 松开按键而架势让刀保持举起时，原版处于闲置分支，此时在其之上叠加蓄满姿势，位置在通用物品分支的 {@code renderItem} 之前
 * （序号 1，即 M16A4 与 M1903A4 瞄准姿势所用的注入点）：闲置分支已经应用了装备偏移与挥手偏移，因此刺击时的挥手会带动举起的刀。
 * 判定依据是这只手正在绘制的物品堆，任一只手皆可（只有副手持刀时即副手）；该注入点上的各个钩子只对各自的物品作答。
 */
@Mixin(HeldItemRenderer.class)
public abstract class BladeStanceFirstPersonMixin {
    @Inject(
            method = "renderFirstPersonItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/item/HeldItemRenderer;renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/render/model/json/ModelTransformationMode;ZLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
                    ordinal = 1,
                    shift = At.Shift.BEFORE
            )
    )
    private void sparkdlc$keepBladeRaised(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand,
                                          float swingProgress, ItemStack item, float equipProgress,
                                          MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
                                          CallbackInfo ci) {
        if (!BladeStancePose.isRaised(player, hand, item)) {
            return;
        }
        // Vanilla's own branches: the charged pose while this hand's use runs, the riptide spin.
        // 原版自己的分支：这只手的使用进行时的蓄满姿势，以及激流旋转。
        if (player.isUsingItem() && player.getItemUseTimeLeft() > 0 && player.getActiveHand() == hand
                || player.isUsingRiptide()) {
            return;
        }
        // The off hand's blade is drawn on the other arm, as vanilla draws that hand's charge.
        // 副手的刀画在另一条手臂上，与原版绘制该手蓄力时一致。
        Arm arm = BladeStancePose.armOf(player, hand);
        BladeStancePose.applyRaisedSpear(matrices, arm, player.age + tickDelta);
    }
}
