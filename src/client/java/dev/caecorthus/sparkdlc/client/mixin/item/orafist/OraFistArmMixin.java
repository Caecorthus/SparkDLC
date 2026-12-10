/*
 * Derived from StarRailExpress OraGoldArmRenderer, OraGoldArmFeatureRenderer and the jojo client mixins at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.item.orafist;

import dev.caecorthus.sparkdlc.client.item.orafist.OraFistArms;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The first-person gold arm: once vanilla has posed and drawn the bare arm of a player whose main hand holds an Ora
 * Fist, the same arm and sleeve are drawn again as the gold layer. Does nothing for any other held item.
 * 第一人称金色手臂：原版为主手持欧拉一拳的玩家摆好并画完裸露手臂之后，把同一手臂与袖子再画一遍作为金色层。手持其他物品时什么都
 * 不做。
 */
@Mixin(PlayerEntityRenderer.class)
public abstract class OraFistArmMixin {
    @Inject(method = "renderArm", at = @At("TAIL"))
    private void sparkdlc$goldArm(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
                                  AbstractClientPlayerEntity player, ModelPart arm, ModelPart sleeve,
                                  CallbackInfo ci) {
        if (OraFistArms.isFist(player.getMainHandStack())) {
            OraFistArms.renderGold(matrices, vertexConsumers, light, player, arm, sleeve,
                    player.age + MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(true));
        }
    }
}
