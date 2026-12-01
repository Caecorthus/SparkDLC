package dev.caecorthus.sparkdlc.client.item.blade;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.UseAction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * How a raised blade is drawn while its holder is not (or no longer) holding the use key: exactly as vanilla draws
 * the item while it is in use and fully charged, which is what sharpening already looks like. Only blades whose use
 * action is {@code SPEAR} are covered (the Wathe knife and every weapon that copies its raise); a blade with another
 * use action keeps vanilla's idle pose in the stance until its pose is added here.
 * 举起的刀在持有者没有（或不再）按住使用键时如何绘制：与原版绘制“使用中且已蓄满”的该物品完全一致，也就是磨刀本来的样子。
 * 只覆盖使用动作为 {@code SPEAR} 的刀（Wathe 小刀以及所有照搬其举刀方式的武器）；其他使用动作的刀在架势中保持原版的闲置姿势，
 * 直到在这里补上它的姿势为止。
 */
public final class BladeStancePose {
    private BladeStancePose() {
    }

    /**
     * Whether {@code shown}, the stack drawn in {@code holder}'s {@code hand}, is drawn raised: that hand is the one
     * the stance is in ({@link BladeStanceClient#isRaisedIn}; the off hand when only it holds a blade).
     * {@code holder} 的 {@code hand} 中所绘制的物品堆 {@code shown} 是否按举起绘制：那只手就是架势所在的手
     * （{@link BladeStanceClient#isRaisedIn}；只有副手持刀时即副手）。
     */
    public static boolean isRaised(PlayerEntity holder, Hand hand, ItemStack shown) {
        return BladeStanceClient.isRaisedIn(holder, hand, shown) && shown.getUseAction() == UseAction.SPEAR;
    }

    /**
     * The arm that holds {@code hand}'s item: the main arm for the main hand, the other one for the off hand.
     * 持有 {@code hand} 物品的那条手臂：主手为惯用臂，副手为另一条。
     */
    public static Arm armOf(PlayerEntity holder, Hand hand) {
        return hand == Hand.MAIN_HAND ? holder.getMainArm() : holder.getMainArm().getOpposite();
    }

    /**
     * The first-person transform of a fully charged {@code SPEAR} item, the numbers of vanilla's
     * {@code HeldItemRenderer.renderFirstPersonItem} at full charge and without its leading equip offset: the caller
     * is vanilla's idle branch, which has applied the equip and swing offsets already, so a hand swing moves the
     * raised blade and at rest the result is vanilla's charged pose to the last digit. {@code clock} is a running
     * time in ticks for the small tremor of a held charge.
     * 已蓄满的 {@code SPEAR} 物品的第一人称变换，即原版 {@code HeldItemRenderer.renderFirstPersonItem} 在蓄满时的数值，去掉开头的
     * 装备偏移：调用方是原版的闲置分支，它已经应用了装备偏移与挥手偏移，因此挥手会带动举起的刀，而静止时的结果与原版的蓄满姿势
     * 分毫不差。{@code clock} 是以刻为单位的连续时间，用于蓄力保持时的轻微颤动。
     */
    public static void applyRaisedSpear(MatrixStack matrices, Arm arm, float clock) {
        int side = arm == Arm.RIGHT ? 1 : -1;
        matrices.translate(side * -0.5F, 0.7F, 0.1F);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-55.0F));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 35.3F));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * -9.785F));
        // Vanilla's tremor at full charge: sin((ticks - 0.1) * 1.3) * (1 - 0.1) * 0.004 upwards.
        // 原版蓄满时的颤动：向上 sin((刻数 - 0.1) * 1.3) * (1 - 0.1) * 0.004。
        matrices.translate(0.0F, MathHelper.sin((clock - 0.1F) * 1.3F) * 0.9F * 0.004F, 0.0F);
        matrices.translate(0.0F, 0.0F, 0.2F);
        matrices.scale(1.0F, 1.0F, 1.2F);
        matrices.multiply(RotationAxis.NEGATIVE_Y.rotationDegrees(side * 45.0F));
    }
}
