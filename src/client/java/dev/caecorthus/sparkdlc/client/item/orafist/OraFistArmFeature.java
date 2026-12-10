/*
 * Derived from StarRailExpress OraGoldArmRenderer, OraGoldArmFeatureRenderer and the jojo client mixins at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.item.orafist;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;

/**
 * Third-person gold layer on the arm that holds an Ora Fist (both arms during a rush), on every player renderer.
 * Reads the held stack and the synced rush side only.
 * 第三人称下持有欧拉一拳的那条手臂上的金色层（连打时为双臂），挂在每个玩家渲染器上。只读取手持物品与同步的连打状态。
 */
public final class OraFistArmFeature
        extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {
    public OraFistArmFeature(
            FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> context) {
        super(context);
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
                       AbstractClientPlayerEntity player, float limbAngle, float limbDistance, float tickDelta,
                       float animationProgress, float headYaw, float headPitch) {
        if (player.isInvisible()) {
            return;
        }
        PlayerEntityModel<AbstractClientPlayerEntity> model = getContextModel();
        if (OraFistArms.isGold(player, Arm.RIGHT)) {
            OraFistArms.renderGold(matrices, vertexConsumers, light, player, model.rightArm, model.rightSleeve,
                    animationProgress);
        }
        if (OraFistArms.isGold(player, Arm.LEFT)) {
            OraFistArms.renderGold(matrices, vertexConsumers, light, player, model.leftArm, model.leftSleeve,
                    animationProgress);
        }
    }
}
