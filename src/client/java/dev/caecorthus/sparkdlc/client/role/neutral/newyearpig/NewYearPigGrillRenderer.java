package dev.caecorthus.sparkdlc.client.role.neutral.newyearpig;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.neutral.newyearpig.NewYearPigGrillEntity;
import net.minecraft.block.SkullBlock;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.SkullBlockEntityRenderer;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.SkullEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * The Pig trait silhouette rotates as one piece. Neither the fire nor the spit places blocks in the map.
 * 猪词条的猪身和玩家头一起翻转。炉火与烤架都不会在地图中放置方块。
 */
public final class NewYearPigGrillRenderer extends EntityRenderer<NewYearPigGrillEntity> {
    private static final Identifier GRILL_TEXTURE = SparkDLC.id("textures/entity/new_year_pig_grill.png");
    private static final Identifier PIG_TEXTURE = Identifier.ofVanilla("textures/entity/pig/pig.png");
    private static final float PIXEL = 1.0F / 16.0F;
    private static final int TURN_TICKS = 6 * 20;
    private final NewYearPigGrillModel model = new NewYearPigGrillModel();
    private final ModelPart pig;
    private final ModelPart headPivot;
    private final SkullEntityModel playerHead;

    public NewYearPigGrillRenderer(EntityRendererFactory.Context context) {
        super(context);
        pig = context.getPart(EntityModelLayers.PIG);
        headPivot = pig.getChild("head");
        headPivot.visible = false;
        playerHead = new SkullEntityModel(context.getPart(EntityModelLayers.PLAYER_HEAD));
    }

    @Override
    public void render(NewYearPigGrillEntity grill, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertices, int light) {
        int firelight = light | LightmapTextureManager.MAX_BLOCK_LIGHT_COORDINATE;
        float angle = MathHelper.TAU * (grill.age % TURN_TICKS + tickDelta) / TURN_TICKS;
        matrices.push();
        matrices.translate(0, 1, 0);
        matrices.scale(-1, -1, 1);
        model.render(matrices, vertices.getBuffer(RenderLayer.getEntityCutout(GRILL_TEXTURE)),
                grill.age, angle, firelight);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotation(angle));
        // Keep the belly on the spit. Use the same head pivot as the living Pig trait, not the end of the rod.
        // 猪腹对齐烤签。头部沿用生前猪词条的锚点，而不是烤签端点。
        matrices.scale(13 * PIXEL, 13 * PIXEL, 13 * PIXEL);
        matrices.translate(0, -14 * PIXEL, 3 * PIXEL);
        pig.render(matrices, vertices.getBuffer(RenderLayer.getEntityCutout(PIG_TEXTURE)), firelight,
                OverlayTexture.DEFAULT_UV);
        headPivot.rotate(matrices);
        RenderLayer skin = SkullBlockEntityRenderer.getRenderLayer(SkullBlock.Type.PLAYER, grill.headProfile());
        playerHead.render(matrices, vertices.getBuffer(skin), firelight, OverlayTexture.DEFAULT_UV);
        matrices.pop();
        super.render(grill, yaw, tickDelta, matrices, vertices, light);
    }

    @Override
    public Identifier getTexture(NewYearPigGrillEntity grill) {
        return GRILL_TEXTURE;
    }
}
