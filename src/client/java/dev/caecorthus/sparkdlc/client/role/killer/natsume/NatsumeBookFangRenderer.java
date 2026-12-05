package dev.caecorthus.sparkdlc.client.role.killer.natsume;

import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeBookFangEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.EnchantingTableBlockEntityRenderer;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.model.BookModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * Draws a {@link NatsumeBookFangEntity} as the enchanting-table book standing in the floor like a pair of jaws: the
 * spine lies flat along the entity's facing and the covers open upward to the left and right like a mouth.
 * <p>
 * Animation (see the entity for the tick timeline):
 * <ul>
 *   <li>rise ({@code getRiseProgress} 0 to 1, the {@code RISE_TICKS} before the bite): the book climbs out of the
 *       floor with an ease-out and its covers open from almost shut to wide;</li>
 *   <li>bite ({@code getAnimationProgress} 0 to 0.1, two ticks): the covers snap shut with an ease-in while the book
 *       hops up a little (the hop lasts to 0.25);</li>
 *   <li>linger (to 0.45): the closed book stands;</li>
 *   <li>sink (0.45 to 0.9): it slides back under the floor; past 0.9 it also shrinks to nothing, as vanilla
 *       {@code EvokerFangsEntityRenderer} does, so it vanishes even on a floor that does not hide it.</li>
 * </ul>
 * The model comes from {@code Context#getPart(EntityModelLayers.BOOK)}, the baked layer vanilla's enchanting table and
 * lectern use; {@code getEntityModelLoader()} is forbidden by {@code gradle/verify/entity-render.gradle}.
 * 把 {@link NatsumeBookFangEntity} 画成立在地面上的附魔台之书，形如一副上下颚：书脊沿实体朝向平躺，封面像嘴一样向左右
 * 两侧朝上张开。
 * 动画（刻级时间轴见实体类）：升起（getRiseProgress 0→1，咬合前的 RISE_TICKS 刻）书以缓出曲线从地面升起，封面从几乎合拢张到最大；
 * 咬合（getAnimationProgress 0→0.1，两刻）封面以缓入曲线猛然合上，同时书略微上跳（上跳持续到 0.25）；停留（到 0.45）合上的书
 * 立着；下沉（0.45→0.9）书滑回地面以下，0.9 之后再缩小到消失，与原版 EvokerFangsEntityRenderer 相同，因此即使地面挡不住
 * 它也会消失。
 * 模型取自 Context#getPart(EntityModelLayers.BOOK)，即原版附魔台与讲台所用的烘焙图层；gradle/verify/entity-render.gradle
 * 禁止使用 getEntityModelLoader()。
 */
public class NatsumeBookFangRenderer extends EntityRenderer<NatsumeBookFangEntity> {

    /** Model-to-world scale (the vanilla book's covers are 6 px, so 0.47 blocks). / 模型缩放（原版书封面 6 像素，即 0.47 格）。 */
    private static final float SCALE = 1.25F;
    /** Spine height when fully risen, just above the floor. / 完全升起时书脊高度，刚好高于地面。 */
    private static final float RISEN_Y = 0.05F;
    /** Spine height while hidden: the closed book (0.47 blocks) is wholly under the floor. / 隐藏时书脊高度：合上的书（0.47 格）完全在地面以下。 */
    private static final float SUNK_Y = -0.55F;
    /**
     * {@code BookModel#setPageAngles} turn speed: each cover swings {@code 1.25 * speed} radians from shut, so 0.85 is
     * about 61 degrees each side, a wide mouth whose covers just reach the neighbouring book one block away.
     * BookModel#setPageAngles 的翻页速度：每片封面从合拢处张开 1.25 × speed 弧度，0.85 约为每侧 61 度，嘴张得很大，封面
     * 恰好够到一格外相邻的书。
     */
    private static final float OPEN_SPEED = 0.85F;
    private static final float START_SPEED = 0.15F;
    private static final float SNAP_END = 0.1F;
    private static final float HOP_END = 0.25F;
    private static final float HOP_HEIGHT = 0.1F;
    private static final float SINK_START = 0.45F;
    private static final float SINK_END = 0.9F;

    private final BookModel model;

    public NatsumeBookFangRenderer(EntityRendererFactory.Context context) {
        super(context);
        this.model = new BookModel(context.getPart(EntityModelLayers.BOOK));
    }

    @Override
    public void render(NatsumeBookFangEntity fang, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        float rise = fang.getRiseProgress(tickDelta);
        if (rise <= 0.0F) {
            return;
        }
        float openness;
        float height;
        float scale = SCALE;
        if (!fang.isBiting()) {
            float eased = 1.0F - (1.0F - rise) * (1.0F - rise) * (1.0F - rise);
            height = MathHelper.lerp(eased, SUNK_Y, RISEN_Y);
            openness = MathHelper.lerp(eased, START_SPEED, OPEN_SPEED);
        } else {
            float progress = fang.getAnimationProgress(tickDelta);
            float snap = MathHelper.clamp(progress / SNAP_END, 0.0F, 1.0F);
            openness = OPEN_SPEED * (1.0F - snap * snap);
            float hop = progress < HOP_END ? MathHelper.sin(MathHelper.PI * progress / HOP_END) * HOP_HEIGHT : 0.0F;
            float sink = MathHelper.clamp((progress - SINK_START) / (SINK_END - SINK_START), 0.0F, 1.0F);
            height = MathHelper.lerp(sink * sink, RISEN_Y, SUNK_Y) + hop;
            if (progress > SINK_END) {
                scale *= Math.max(0.0F, (1.0F - progress) / (1.0F - SINK_END));
            }
            if (scale <= 0.0F) {
                return;
            }
        }

        matrices.push();
        matrices.translate(0.0F, height, 0.0F);
        // Local +Z becomes the entity's facing. / 使局部 +Z 指向实体朝向。
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-fang.getYaw()));
        matrices.scale(scale, scale, scale);
        // The book model has its spine along +Y and its shut covers pointing to +X, opening around the spine in the
        // X-Z plane. These two turns (X first, then Z) send model +X to up, +Y (spine) to the facing and +Z to the
        // side, so the spine lies on the floor and the covers open upward like jaws.
        // 书模型的书脊沿 +Y，合上的封面指向 +X，绕书脊在 X-Z 平面内张开。这两次旋转（先绕 X，再绕 Z）把模型 +X 转到上方、
        // +Y（书脊）转到朝向、+Z 转到侧面，于是书脊平躺在地上，封面像上下颚一样向上张开。
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(90.0F));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90.0F));
        // Lectern-like page flips (0.1 / 0.9) so the open book shows a fanned page on each side.
        // 与讲台类似的翻页量（0.1 / 0.9），使张开的书两侧各露出一张翻起的书页。
        this.model.setPageAngles(0.0F, 0.1F, 0.9F, openness);
        VertexConsumer vertexConsumer = EnchantingTableBlockEntityRenderer.BOOK_TEXTURE
                .getVertexConsumer(vertexConsumers, RenderLayer::getEntitySolid);
        this.model.renderBook(matrices, vertexConsumer, light, OverlayTexture.DEFAULT_UV, -1);
        matrices.pop();
        super.render(fang, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public Identifier getTexture(NatsumeBookFangEntity fang) {
        return EnchantingTableBlockEntityRenderer.BOOK_TEXTURE.getAtlasId();
    }
}
