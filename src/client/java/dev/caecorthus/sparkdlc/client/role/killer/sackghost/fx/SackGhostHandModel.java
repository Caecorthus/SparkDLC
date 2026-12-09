/*
 * Derived from StarRailExpress SackGhostHandModel at commit 0b90bbf (GPL-3.0-only). SparkDLC adaptations are
 * AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost.fx;

import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;

/**
 * The giant jointed ghost hand of the Veil and the Seize: a palm with a wrist and five two-segment fingers that curl
 * with the grip (0 open, 1 closed). Built from its own model data, like {@link SackGhostModel}.
 * 鬼遮眼与夺魄中带关节的巨大鬼手：带手腕的手掌与五根两节手指，按抓握进度弯曲（0 张开，1 握紧）。与 {@link SackGhostModel} 一样由自身的
 * 模型数据构建。
 */
final class SackGhostHandModel {
    private static final int LIGHT = 0x700070;
    private static final int RGB = 0x493D51;

    private final ModelPart root;
    private final ModelPart[] fingers = new ModelPart[5];

    SackGhostHandModel() {
        ModelData mesh = new ModelData();
        ModelPartData palm = mesh.getRoot().addChild("palm", ModelPartBuilder.create().uv(0, 32)
                .cuboid(-5.0F, -3.0F, -2.0F, 10.0F, 9.0F, 4.0F)
                .cuboid(-3.0F, 5.0F, -1.5F, 6.0F, 12.0F, 3.0F), ModelTransform.NONE);
        for (int i = 0; i < 5; i++) {
            // The fifth is the thumb, set low and turned outward. / 第五根是拇指，位置较低并向外张开。
            float x = i == 4 ? -6.0F : -4.0F + i * 2.6F;
            ModelPartData finger = palm.addChild("finger" + i, ModelPartBuilder.create().uv(18, 32)
                            .cuboid(-0.9F, -7.0F, -1.0F, 1.8F, 7.0F, 2.0F),
                    ModelTransform.of(x, i == 4 ? 2.0F : -3.0F, 0.0F, 0.0F, 0.0F, i == 4 ? -0.9F : 0.0F));
            finger.addChild("tip", ModelPartBuilder.create().uv(26, 32)
                    .cuboid(-0.75F, -6.0F, -0.8F, 1.5F, 6.0F, 1.6F), ModelTransform.pivot(0.0F, -7.0F, 0.0F));
        }
        root = TexturedModelData.of(mesh, 64, 64).createModel().getChild("palm");
        for (int i = 0; i < 5; i++) {
            fingers[i] = root.getChild("finger" + i);
        }
    }

    void render(MatrixStack matrices, VertexConsumerProvider consumers, float grip, float alpha) {
        for (int i = 0; i < fingers.length; i++) {
            fingers[i].pitch = -grip * (i == 4 ? 0.9F : 1.2F);
            fingers[i].getChild("tip").pitch = -grip * 1.3F;
        }
        root.render(matrices, consumers.getBuffer(SackGhostInk.LAYER), LIGHT, OverlayTexture.DEFAULT_UV,
                (MathHelper.clamp((int) (alpha * 255.0F), 0, 255) << 24) | RGB);
    }
}
