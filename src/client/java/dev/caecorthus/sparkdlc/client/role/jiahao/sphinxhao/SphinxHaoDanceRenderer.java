package dev.caecorthus.sparkdlc.client.role.jiahao.sphinxhao;

import dev.caecorthus.sparkdlc.client.trait.render.ChildishPlayerRendering;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoCrawlPose;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoWorldComponent;
import dev.caecorthus.sparkdlc.trait.global.GlobalTraitService;
import dev.caecorthus.sparkdlc.trait.global.pig.PigTraitService;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/** Third-person only: keep the synced crawl hitbox, movement and camera. / 仅第三人称；沿用陆泳碰撞、移动和镜头。 */
public final class SphinxHaoDanceRenderer {
    private SphinxHaoDanceRenderer() {
    }

    public static int remaining(AbstractClientPlayerEntity player) {
        if (!player.isInSwimmingPose() || !player.isAlive() || player.isFallFlying()
                || !SphinxHaoCrawlPose.forcesCrawl(player)) {
            return 0;
        }
        var world = player.getWorld();
        return SphinxHaoWorldComponent.KEY.get(world).roarRemaining(world.getTime());
    }

    public static @Nullable Runnable pose(AbstractClientPlayerEntity player, PlayerEntityModel<?> model,
                                          MatrixStack matrices, float tickDelta) {
        int ticks = remaining(player);
        if (ticks == 0) {
            return null;
        }
        var pose = SphinxHaoDance.sample(ticks, tickDelta);
        boolean slim = player.getSkinTextures().model() == SkinTextures.Model.SLIM;
        moveRoot(matrices, pose, model.child, slim);

        // Held items inherit the dancing arm. Vanilla swings move the shoulder pivots as well as changing angles.
        // 物品直接随手跳舞；挥动时原版还会移动肩膀支点，因此支点和角度一起借用、还原。
        ModelPart[] parts = { model.head, model.hat, model.body, model.jacket, model.leftArm, model.leftSleeve,
                model.rightArm, model.rightSleeve, model.leftLeg, model.leftPants, model.rightLeg, model.rightPants };
        // ModelPart.setTransform also resets scale; leave the owner's scale alone.
        // setTransform 会重置缩放，只保存和还原此处接管的位置、角度。
        float[] saved = new float[6 * parts.length];
        for (int i = 0; i < parts.length; i++) {
            ModelPart part = parts[i];
            int index = 6 * i;
            saved[index] = part.pivotX;
            saved[index + 1] = part.pivotY;
            saved[index + 2] = part.pivotZ;
            saved[index + 3] = part.pitch;
            saved[index + 4] = part.yaw;
            saved[index + 5] = part.roll;
        }
        model.leftArm.setPivot(5, 2, 0);
        model.rightArm.setPivot(-5, 2, 0);
        joint(model.head, model.hat, pose.nod(), 0);
        joint(model.body, model.jacket, 0, 0);
        joint(model.leftArm, model.leftSleeve, pose.leftArm(), pose.leftReach());
        joint(model.rightArm, model.rightSleeve, pose.rightArm(), pose.rightReach());
        joint(model.leftLeg, model.leftPants, pose.leftLeg(), pose.leftSplit());
        joint(model.rightLeg, model.rightPants, pose.rightLeg(), pose.rightSplit());
        return () -> {
            for (int i = 0; i < parts.length; i++) {
                int index = 6 * i;
                parts[i].setPivot(saved[index], saved[index + 1], saved[index + 2]);
                parts[i].setAngles(saved[index + 3], saved[index + 4], saved[index + 5]);
            }
        };
    }

    private static void joint(ModelPart part, ModelPart outer, float pitch, float roll) {
        part.setAngles((float) Math.toRadians(pitch), 0, (float) Math.toRadians(roll));
        outer.setPivot(part.pivotX, part.pivotY, part.pivotZ);
        outer.setAngles(part.pitch, part.yaw, part.roll);
    }

    private static void moveRoot(MatrixStack matrices, SphinxHaoDance.Pose pose, boolean child, boolean slim) {
        float hip = child ? 18 : 12;
        var rotation = pose.rotation();
        float shift = child ? pose.shift() * 0.5F : pose.shift();
        matrices.translate(shift / 16, (24 - pose.hipHeight(rotation, child, slim)) / 16, 0);
        matrices.multiply(rotation);
        matrices.translate(0, -hip / 16, 0);
    }

    // The fist renders separately, possibly before its owner. Rebuild the same held-item frame at this tick.
    // 拳头实体可能先于玩家绘制，按同一拍还原持物层的手部矩阵，不依赖玩家绘制顺序。
    public static @Nullable Matrix4f handTransform(AbstractClientPlayerEntity player, float tickDelta, float bodyYaw, int side) {
        int ticks = remaining(player);
        if (ticks == 0 || PigTraitService.isPig(player)) {
            return null;
        }
        var pose = SphinxHaoDance.sample(ticks, tickDelta);
        boolean child = GlobalTraitService.hasChildishScale(player);
        boolean slim = player.getSkinTextures().model() == SkinTextures.Model.SLIM;
        var matrices = new MatrixStack();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180 - bodyYaw));
        float scale = player.getScale() * 0.9375F * (child ? ChildishPlayerRendering.BABY_MODEL_FILL_SCALE : 1);
        matrices.scale(-scale, -scale, scale);
        matrices.translate(0, -1.501F, 0);
        moveRoot(matrices, pose, child, slim);
        if (child) {
            ChildishPlayerRendering.applyBabyBodyTransform(matrices);
        }
        matrices.translate(-side * (slim ? 4.5F : 5) / 16, 2F / 16, 0);
        matrices.multiply(pose.handRotation(side));
        return matrices.peek().getPositionMatrix();
    }
}
