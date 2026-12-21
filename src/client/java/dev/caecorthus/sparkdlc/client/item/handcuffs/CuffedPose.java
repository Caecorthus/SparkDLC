package dev.caecorthus.sparkdlc.client.item.handcuffs;

import dev.caecorthus.sparkdlc.client.item.handcuffs.CuffedPoseRules.ArmPose;
import dev.caecorthus.sparkdlc.item.handcuffs.Handcuffs;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Ties the arms of a cuffed player behind the back, on every client and in every view that poses the player model
 * (world, inventory doll, the Blind's line art and its silhouette). The numbers are {@link CuffedPoseRules}; this only
 * writes them into the two arm bones, relative to the body bone as the rest of {@code setAngles} left it, so a
 * sneaking wearer still leans. No walking swing, no idle sway, and whatever pose an item gave the arms is replaced:
 * the held items themselves are not drawn ({@link #hidesHeldItems}). Reads the synced state only, never a role.
 * 把被铐玩家的双臂反绑在背后，对所有客户端、所有为玩家模型摆姿势的视图（世界、背包人偶、盲人的线稿及其轮廓）生效。数值见
 * {@link CuffedPoseRules}；这里只把它们写入两只手臂骨骼，以 {@code setAngles} 其余部分留下的身体骨骼为基准，因此潜行的佩戴者仍会
 * 前倾。没有行走摆臂与待机晃动，物品给手臂的任何姿势都被替换：手持物品本身不绘制（{@link #hidesHeldItems}）。只读取同步状态，
 * 从不读取职业。
 */
public final class CuffedPose {
    private CuffedPose() {
    }

    /**
     * {@code BipedEntityModel#setAngles} TAIL. It runs for every biped of every model (mobs, armour stands, puppets,
     * corpses), so everything but a cuffed player leaves after one type check and one component read.
     * {@code BipedEntityModel#setAngles} 的 TAIL。所有双足实体的所有模型（生物、盔甲架、皮套、尸体）都会经过这里，因此除被铐玩家
     * 外，其余都在一次类型判断与一次组件读取后返回。
     */
    public static void apply(BipedEntityModel<?> model, LivingEntity entity) {
        if (!(entity instanceof PlayerEntity player) || !Handcuffs.isCuffed(player)) {
            return;
        }
        tie(model.rightArm, model.body, true);
        tie(model.leftArm, model.body, false);
    }

    /**
     * Whether the items in {@code entity}'s hands are left undrawn: the hands are behind the back.
     * 是否不绘制 {@code entity} 手中的物品：双手在背后。
     */
    public static boolean hidesHeldItems(LivingEntity entity) {
        return entity instanceof PlayerEntity player && Handcuffs.isCuffed(player);
    }

    private static void tie(ModelPart arm, ModelPart body, boolean right) {
        ArmPose pose = CuffedPoseRules.arm(right, body.pivotX, body.pivotY, body.pivotZ,
                body.pitch, body.yaw, body.roll);
        arm.setPivot(pose.pivotX(), pose.pivotY(), pose.pivotZ());
        arm.setAngles(pose.pitch(), pose.yaw(), pose.roll());
    }
}
