/*
 * Derived from StarRailExpress SackGhostModel at commit 0b90bbf (GPL-3.0-only). SparkDLC adaptations are
 * AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost.fx;

import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;

/**
 * The ghost of the Sack Ghost's effects (Wail, Parasite, Effigy, the afterimage's shadow): a sack hood with a hem, two
 * eye slits and a mouth, a spine, two long clawed arms and five rags, on the 64 x 64 texture
 * {@code textures/entity/sack_ghost.png}. Built here from its own model data and posed by hand: it belongs to no
 * entity, so no pack model replaces it (entity render protocol). The eyes are a separate pass, drawn full bright.
 * 布袋鬼特效（怨声、寄生、草人、残影的影子）中的厉鬼：带裂边的布袋头、两道眼缝与嘴、脊柱、两条带爪长臂和五条破布，使用 64 x 64 贴图
 * {@code textures/entity/sack_ghost.png}。在此由自身的模型数据构建并手动摆姿：它不属于任何实体，因此不会被资源包模型替换
 * （实体渲染协议）。眼睛单独一遍绘制，全亮。
 */
final class SackGhostModel {
    private final ModelPart root;
    private final ModelPart hood;
    private final ModelPart eyes;
    private final ModelPart mouth;
    private final ModelPart leftArm;
    private final ModelPart rightArm;
    private final ModelPart[] rags = new ModelPart[5];

    SackGhostModel() {
        root = modelData().createModel();
        hood = root.getChild("hood");
        eyes = hood.getChild("eyes");
        mouth = hood.getChild("mouth");
        leftArm = root.getChild("left_arm");
        rightArm = root.getChild("right_arm");
        for (int i = 0; i < rags.length; i++) {
            rags[i] = root.getChild("rag" + i);
        }
    }

    private static TexturedModelData modelData() {
        ModelData mesh = new ModelData();
        ModelPartData root = mesh.getRoot();
        ModelPartData hood = root.addChild("hood", ModelPartBuilder.create().uv(0, 0)
                .cuboid(-4.3F, -3.0F, -3.5F, 8.6F, 8.4F, 7.0F), ModelTransform.pivot(0.0F, -1.0F, 0.0F));
        // A gathered sack with two short torn flaps. / 收口的布袋与两片短裂边。
        hood.addChild("hem", ModelPartBuilder.create().uv(40, 0)
                .cuboid(-4.45F, 2.8F, -3.7F, 1.3F, 3.4F, 0.65F)
                .cuboid(2.8F, 3.4F, -3.65F, 1.45F, 2.5F, 0.65F), ModelTransform.NONE);
        hood.addChild("eyes", ModelPartBuilder.create().uv(60, 60)
                .cuboid(-2.8F, -0.3F, -3.62F, 1.55F, 0.4F, 0.08F)
                .cuboid(1.2F, -0.6F, -3.62F, 1.55F, 0.4F, 0.08F), ModelTransform.NONE);
        hood.addChild("mouth", ModelPartBuilder.create().uv(56, 56)
                .cuboid(-0.85F, 0.0F, -3.65F, 1.7F, 1.3F, 0.08F), ModelTransform.pivot(0.0F, 1.3F, 0.0F));
        root.addChild("spine", ModelPartBuilder.create().uv(0, 32)
                .cuboid(-3.1F, 0.0F, -1.85F, 6.2F, 10.8F, 3.7F), ModelTransform.pivot(0.0F, 4.3F, 0.0F));
        root.addChild("left_arm", arm(), ModelTransform.pivot(3.3F, 5.0F, 0.0F));
        root.addChild("right_arm", arm(), ModelTransform.pivot(-3.3F, 5.0F, 0.0F));
        for (int i = 0; i < 5; i++) {
            root.addChild("rag" + i, ModelPartBuilder.create().uv(34 + i * 4, 32)
                            .cuboid(-0.85F, 0.0F, -0.12F, 1.7F, 5.7F + i % 3 * 0.65F, 0.65F)
                            .cuboid(-0.5F, 5.3F + i % 3 * 0.65F, -0.1F, 1.0F, 2.1F, 0.55F),
                    ModelTransform.pivot((i - 2) * 1.15F, 14.0F + i % 2 * 0.6F, 0.3F));
        }
        return TexturedModelData.of(mesh, 64, 64);
    }

    private static ModelPartBuilder arm() {
        return ModelPartBuilder.create().uv(18, 32).cuboid(-0.8F, 0.0F, -0.8F, 1.6F, 8.0F, 1.6F)
                .uv(28, 32).cuboid(-1.2F, 7.5F, -0.85F, 2.4F, 3.0F, 1.5F)
                .cuboid(-1.2F, 10.0F, -0.85F, 0.5F, 2.5F, 0.7F)
                .cuboid(-0.25F, 10.0F, -0.85F, 0.5F, 3.0F, 0.7F)
                .cuboid(0.7F, 10.0F, -0.85F, 0.5F, 2.2F, 0.7F);
    }

    /**
     * Poses the ghost: {@code yaw} / {@code pitch} of the hood in degrees, {@code scream} 0..1 opens the mouth and
     * spreads the arms, {@code reach} 0..1 raises the arms forward.
     * 摆出厉鬼的姿态：布袋头的 {@code yaw} / {@code pitch}（度），{@code scream} 0..1 张开嘴并展开双臂，{@code reach} 0..1 把双臂向前抬起。
     */
    void animate(float time, float yaw, float pitch, float scream, float reach) {
        hood.yaw = yaw * MathHelper.RADIANS_PER_DEGREE;
        hood.pitch = pitch * MathHelper.RADIANS_PER_DEGREE + MathHelper.sin(time * 0.035F) * 0.015F;
        hood.roll = MathHelper.sin(time * 0.045F) * 0.018F;
        mouth.yScale = 0.14F + scream * 0.9F;
        leftArm.pitch = -reach * 1.3F - scream * 0.15F + MathHelper.sin(time * 0.035F) * 0.035F;
        rightArm.pitch = -reach * 1.3F - scream * 0.15F - MathHelper.sin(time * 0.04F) * 0.035F;
        leftArm.roll = -0.08F - scream * 0.25F;
        rightArm.roll = 0.08F + scream * 0.25F;
        for (int i = 0; i < rags.length; i++) {
            rags[i].pitch = 0.12F + MathHelper.sin(time * 0.045F + i * 1.9F) * 0.07F;
            rags[i].roll = MathHelper.sin(time * 0.035F + i) * 0.04F;
        }
    }

    /** Everything but the eyes. / 除眼睛外的全部。 */
    void render(MatrixStack matrices, VertexConsumer vertices, int light, int overlay, int color) {
        eyes.visible = false;
        root.render(matrices, vertices, light, overlay, color);
        eyes.visible = true;
    }

    /** The eye slits alone, full bright. / 仅眼缝，全亮。 */
    void renderEyes(MatrixStack matrices, VertexConsumer vertices, int color) {
        matrices.push();
        hood.rotate(matrices);
        eyes.render(matrices, vertices, LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, color);
        matrices.pop();
    }
}
