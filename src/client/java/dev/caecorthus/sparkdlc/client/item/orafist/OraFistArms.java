/*
 * Derived from StarRailExpress OraGoldArmRenderer, OraGoldArmFeatureRenderer and the jojo client mixins at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.item.orafist;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.item.orafist.OraFistHold;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;

/**
 * The look of a held Ora Fist, for whoever holds it (iron rule: every decision here reads the held stack or the synced
 * rush side of {@code sparkdlc:ora_fist}, never a role). The item itself is not drawn in the hand: the holder shows a
 * bare arm with a pulsing gold layer over it, in first and in third person; while his rush runs, both arms flurry.
 * Colours and the flurry are StarRailExpress's.
 * 手持欧拉一拳的外观，对任何持有者都一样（铁令：这里的每个判定只读取手持物品或 {@code sparkdlc:ora_fist} 同步的连打状态，绝不
 * 读取职业）。物品本身不画在手里：持有者露出手臂，上面覆盖一层脉动的金色，第一、第三人称皆然；连打进行时双臂连打。颜色与连打
 * 动作取自 StarRailExpress。
 */
public final class OraFistArms {
    /** Flurry speed, radians per tick of entity age. / 连打速度，每个实体年龄刻的弧度。 */
    private static final float FLURRY_SPEED = 1.85F;

    private OraFistArms() {
    }

    public static boolean isFist(ItemStack stack) {
        return stack != null && stack.isOf(SparkDlcItems.oraFist());
    }

    /** What the hand shows for {@code stack}: nothing for the fist. / 手里为 {@code stack} 显示什么：欧拉一拳显示为空手。 */
    public static ItemStack shownInHand(ItemStack stack) {
        return isFist(stack) ? ItemStack.EMPTY : stack;
    }

    /** Whether {@code arm} of {@code entity} carries the gold layer. / {@code entity} 的 {@code arm} 是否带金色层。 */
    public static boolean isGold(LivingEntity entity, Arm arm) {
        if (entity instanceof PlayerEntity player && OraFistHold.isRushing(player)) {
            return true;
        }
        Hand hand = entity.getMainArm() == arm ? Hand.MAIN_HAND : Hand.OFF_HAND;
        return isFist(entity.getStackInHand(hand));
    }

    public static boolean isRushing(LivingEntity entity) {
        return entity instanceof PlayerEntity player && OraFistHold.isRushing(player);
    }

    /** First-person swing of a rushing arm, 0..1; the off hand runs half a beat behind. / 连打手臂的第一人称挥动进度。 */
    public static float flurrySwing(float age, boolean offHand) {
        return (MathHelper.sin(age * FLURRY_SPEED + (offHand ? MathHelper.PI : 0.0F)) + 1.0F) * 0.5F;
    }

    /** Third-person pose of a rushing arm. / 连打手臂的第三人称姿势。 */
    public static void poseFlurry(ModelPart arm, float age, boolean right) {
        arm.pitch = -2.05F + MathHelper.sin(age * FLURRY_SPEED + (right ? 0.0F : MathHelper.PI)) * 1.35F;
        arm.roll = right ? 0.18F : -0.18F;
        arm.yaw = right ? -0.12F : 0.12F;
    }

    /**
     * Draws the gold layer over an arm that is already posed and drawn: the arm itself, then its sleeve a little paler
     * and thinner.
     * 在已摆好姿势并画完的手臂上叠加金色层：先是手臂本身，再是略浅、略淡的袖子。
     */
    public static void renderGold(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
                                  AbstractClientPlayerEntity player, ModelPart arm, ModelPart sleeve, float age) {
        VertexConsumer buffer = vertexConsumers.getBuffer(
                RenderLayer.getEntityTranslucent(player.getSkinTextures().texture()));
        float inner = (MathHelper.sin(age * 0.22F) + 1.0F) * 0.5F;
        float outer = (MathHelper.sin(age * 0.22F + 1.2F) + 1.0F) * 0.5F;
        arm.render(matrices, buffer, light, OverlayTexture.DEFAULT_UV,
                argb(lerp(150, 220, inner), 255, lerp(168, 230, inner), lerp(24, 90, inner)));
        sleeve.render(matrices, buffer, light, OverlayTexture.DEFAULT_UV,
                argb(lerp(80, 140, outer), 255, lerp(200, 248, outer), lerp(80, 160, outer)));
    }

    private static int lerp(int from, int to, float amount) {
        return Math.round(from + (to - from) * amount);
    }

    private static int argb(int alpha, int red, int green, int blue) {
        return alpha << 24 | red << 16 | green << 8 | blue;
    }
}
