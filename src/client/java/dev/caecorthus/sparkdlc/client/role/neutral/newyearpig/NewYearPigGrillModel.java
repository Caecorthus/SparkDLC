package dev.caecorthus.sparkdlc.client.role.neutral.newyearpig;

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
 * The tray and trestles stay put as the crank turns with the pig. The origin is the axle, 16 pixels above ground.
 * 炭槽和支架固定，摇柄随猪转动。原点在离地 16 像素的烤签上。
 */
final class NewYearPigGrillModel {
    private static final int FRAME_TICKS = 2;
    private final ModelPart frame;
    private final ModelPart spit;
    private final ModelPart[] flames = new ModelPart[4];

    NewYearPigGrillModel() {
        ModelData data = new ModelData();
        ModelPartData root = data.getRoot();
        ModelPartData rack = root.addChild("frame", ModelPartBuilder.create()
                .uv(0, 0).cuboid(-6, 11, -8, 12, 4, 18)
                .uv(0, 22).cuboid(-6, 15, -7, 12, 1, 2)
                .uv(0, 22).cuboid(-6, 15, 7, 12, 1, 2), ModelTransform.NONE);
        trestle(rack, "front", -10.5F);
        trestle(rack, "back", 11.5F);
        root.addChild("spit", ModelPartBuilder.create()
                .uv(8, 37).cuboid(-0.5F, -0.5F, -12, 1, 1, 26)
                .uv(8, 32).cuboid(-0.5F, -0.5F, -13, 1, 4, 1)
                .uv(12, 32).cuboid(-0.5F, 3.5F, -14, 1, 1, 2), ModelTransform.NONE);
        for (int i = 0; i < flames.length; i++) {
            ModelPartData fire = root.addChild("fire" + i, ModelPartBuilder.create(), ModelTransform.NONE);
            flame(fire, -3, i);
            flame(fire, 5, (i + 2) % flames.length);
        }
        ModelPart model = TexturedModelData.of(data, 64, 64).createModel();
        frame = model.getChild("frame");
        spit = model.getChild("spit");
        for (int i = 0; i < flames.length; i++) {
            flames[i] = model.getChild("fire" + i);
        }
    }

    private static void trestle(ModelPartData rack, String name, float z) {
        ModelPartData joint = rack.addChild(name, ModelPartBuilder.create()
                .uv(8, 26).cuboid(-2, -1.5F, -1.5F, 4, 3, 3), ModelTransform.pivot(0, 0, z));
        for (int side = -1; side <= 1; side += 2) {
            joint.addChild("leg" + side, ModelPartBuilder.create().uv(0, 26).cuboid(-1, 0.5F, -1, 2, 16, 2),
                    ModelTransform.of(-side * 0.75F, 0, 0, 0, 0, side * 19 * MathHelper.RADIANS_PER_DEGREE));
        }
    }

    private void flame(ModelPartData fire, int z, int phase) {
        for (int side = -1; side <= 1; side += 2) {
            fire.addChild("flame" + z + "_" + side, ModelPartBuilder.create()
                    .uv(10, 42 + phase * 5).cuboid(-5.5F, -5, 0, 11, 5, 0),
                    ModelTransform.of(0, 11, z, 0, side * MathHelper.PI / 4, 0));
            phase = (phase + 1) % flames.length;
        }
    }

    void render(MatrixStack matrices, VertexConsumer vertices, int age, float angle, int light) {
        frame.render(matrices, vertices, light, OverlayTexture.DEFAULT_UV);
        spit.roll = angle;
        spit.render(matrices, vertices, light, OverlayTexture.DEFAULT_UV);
        flames[age / FRAME_TICKS % flames.length].render(matrices, vertices,
                LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV);
    }
}
