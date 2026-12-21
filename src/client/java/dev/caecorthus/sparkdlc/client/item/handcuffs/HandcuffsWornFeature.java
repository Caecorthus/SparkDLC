package dev.caecorthus.sparkdlc.client.item.handcuffs;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.render.WraithSteveProjection;
import dev.caecorthus.sparkdlc.client.role.neutral.stowaway.StowawayCamouflageTextures;
import dev.caecorthus.sparkdlc.item.handcuffs.Handcuffs;
import net.fabricmc.fabric.api.client.model.loading.v1.FabricBakedModelManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.random.Random;

import java.util.List;

/**
 * The cuffs a cuffed player wears: the baked model {@code sparkdlc:item/handcuffs_worn} hung from the body bone at the
 * place {@link CuffedPoseRules} puts the wrists, so it stays on them while the body leans (sneaking), with the
 * wearer's light and hurt tint. Registered on every player renderer (default and slim), so a Morphling skin swap keeps
 * it; a Childish wearer gets the baby body transform around it ({@code ChildishPlayerRendering}).
 *
 * <p>The model's frame (contract with the modeller): one model unit is one player-model pixel; the point (8, 8, 8) is
 * the midpoint between the wrists; X runs from one wrist to the other (ring centres at x = 4 and 12), Y along the
 * forearms towards the elbows, +Z away from the wearer's back.</p>
 *
 * <p>Not drawn on an invisible or spectating wearer, under the Wraith's anonymised view, or on a camouflaged Stowaway
 * (a full-size layer on the flattened body would give the camouflage away). The views that drop every feature layer
 * drop this one too: the Blind's line art and silhouette, Wathe's psycho costume, and the bodies drawn in place of
 * the player (Pig, Tomato, Sack Ghost forms).</p>
 *
 * 被铐玩家戴着的手铐：烘焙模型 {@code sparkdlc:item/handcuffs_worn}，挂在身体骨骼上、位于 {@link CuffedPoseRules} 放置手腕的位置，
 * 因此身体前倾（潜行）时仍套在手腕上，并使用佩戴者的光照与受伤染色。注册在每个玩家渲染器上（默认与纤细），化形者切换皮肤后仍在；
 * 幼稚的佩戴者会在其外层套上幼体身体变换（{@code ChildishPlayerRendering}）。
 *
 * <p>模型坐标系（与建模者的约定）：一个模型单位即玩家模型的一个像素；点 (8, 8, 8) 是两只手腕的中点；X 轴从一只手腕指向另一只
 * （两个环的中心在 x = 4 与 12），Y 轴沿前臂指向手肘，+Z 背离佩戴者的后背。</p>
 *
 * <p>隐身或旁观的佩戴者、冤魂匿名视角下、以及伪装中的偷渡者不绘制（压扁的身体上出现一个原尺寸的图层会暴露伪装）。去掉所有附加层
 * 的视图同样去掉它：盲人的线稿与轮廓、Wathe 的疯魔装扮，以及代替玩家绘制的身体（猪、番茄、布袋鬼形态）。</p>
 */
public final class HandcuffsWornFeature
        extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {
    public static final Identifier MODEL_ID = SparkDLC.id("item/handcuffs_worn");
    private static final float PIXEL = 1.0F / 16.0F;
    private static final long QUAD_RANDOM_SEED = 42L;
    // Reseeded before every getQuads call; entity rendering runs on the render thread only.
    // 每次调用 getQuads 前都会重新设种子；实体渲染只在渲染线程执行。
    private static final Random QUAD_RANDOM = Random.create();
    private static final Direction[] DIRECTIONS = Direction.values();

    public HandcuffsWornFeature(
            FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> context) {
        super(context);
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumerProvider buffers, int light, AbstractClientPlayerEntity player,
                       float limbAngle, float limbDistance, float tickDelta, float animationProgress, float headYaw,
                       float headPitch) {
        if (!shows(player)) {
            return;
        }
        BakedModel model = ((FabricBakedModelManager) MinecraftClient.getInstance().getBakedModelManager())
                .getModel(MODEL_ID);
        matrices.push();
        getContextModel().body.rotate(matrices);
        matrices.translate(0.0F, CuffedPoseRules.CUFFS_Y * PIXEL, CuffedPoseRules.CUFFS_Z * PIXEL);
        // The model's Y onto the forearms, pointing up them; then half a turn about Z, because the player model's Y
        // points down. A baked model spans 0..1 for 16 units, so (8, 8, 8) is its (0.5, 0.5, 0.5).
        // 把模型的 Y 轴对到前臂上并指向手肘；再绕 Z 轴转半圈，因为玩家模型的 Y 轴向下。烘焙模型以 0..1 表示 16 个单位，
        // 因此 (8, 8, 8) 即 (0.5, 0.5, 0.5)。
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(CuffedPoseRules.CUFFS_TILT));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(180.0F));
        matrices.translate(-0.5F, -0.5F, -0.5F);
        VertexConsumer consumer = buffers.getBuffer(
                RenderLayer.getEntityCutoutNoCull(PlayerScreenHandler.BLOCK_ATLAS_TEXTURE));
        int overlay = LivingEntityRenderer.getOverlay(player, 0.0F);
        for (Direction direction : DIRECTIONS) {
            QUAD_RANDOM.setSeed(QUAD_RANDOM_SEED);
            draw(model.getQuads(null, direction, QUAD_RANDOM), matrices, consumer, light, overlay);
        }
        QUAD_RANDOM.setSeed(QUAD_RANDOM_SEED);
        draw(model.getQuads(null, null, QUAD_RANDOM), matrices, consumer, light, overlay);
        matrices.pop();
    }

    private static boolean shows(AbstractClientPlayerEntity player) {
        return Handcuffs.isCuffed(player) && !player.isInvisible() && !player.isSpectator()
                && !WraithSteveProjection.shouldAnonymizePlayer(player)
                && !StowawayCamouflageTextures.disguised(player);
    }

    private static void draw(List<BakedQuad> quads, MatrixStack matrices, VertexConsumer consumer, int light,
                             int overlay) {
        for (BakedQuad quad : quads) {
            consumer.quad(matrices.peek(), quad, 1.0F, 1.0F, 1.0F, 1.0F, light, overlay);
        }
    }
}
