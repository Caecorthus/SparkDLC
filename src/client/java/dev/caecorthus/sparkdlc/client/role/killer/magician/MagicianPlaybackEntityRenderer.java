package dev.caecorthus.sparkdlc.client.role.killer.magician;

import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackEntity;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.UseAction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.jetbrains.annotations.Nullable;

/**
 * 魔术师皮套的玩家外观渲染器。
 *
 * <p>皮套实体本身是 LivingEntity，不会自动走 PlayerEntityRenderer 的玩家外观逻辑，
 * 因此这里显式补齐 Steve/Alex 模型、手持物特性层和玩家手臂姿势。</p>
 *
 * <p>A lying puppet (2026-12-09): a puppet in {@link EntityPose#SLEEPING} is a body another feature holds (the Sack
 * Ghost's body while its realm is open, {@code MagicianPlaybackManager#spawnHeldPuppet}); a playback never sleeps, so
 * nothing below changes how a replayed puppet is drawn. It is drawn as a vanilla sleeper is: the puppet's position is
 * the pillow point (where the head rests), the body reaches back from it, and its centre line is at the puppet's
 * height, so a body on the floor wants a position about 0.12 above it. When the entity names a sleeping direction
 * ({@code getSleepingDirection()}), vanilla's own sleeping transform does all of it. When it names none, vanilla would
 * turn the body by the raw body yaw and leave the feet on the position; {@link #lyingWithoutDirection} then makes the
 * body yaw the direction from the feet to the head instead (see {@link #render} and {@link #setupTransforms}). A lying
 * puppet has no name tag of any kind ({@code MagicianPuppetNameTags#asCopiedPlayer}).
 * 躺卧的皮套（2026-12-09）：处于 {@link EntityPose#SLEEPING} 的皮套是其他功能持有的身体（布袋鬼里世界开启期间的本体，
 * {@code MagicianPlaybackManager#spawnHeldPuppet}）；播放中的皮套从不睡觉，因此下面的改动不影响回放皮套的绘制。它按原版睡眠者绘制：
 * 皮套位置是枕头点（头所在处），身体从那里向后延伸，身体中线位于皮套高度，因此躺在地面上的身体位置应高出地面约 0.12。实体给出
 * 睡眠朝向（{@code getSleepingDirection()}）时，原版自身的睡姿变换完成全部工作。没有朝向时，原版会按原始身体偏航旋转身体并把脚留在
 * 位置上；此时 {@link #lyingWithoutDirection} 改为把身体偏航当作脚指向头的方向（见 {@link #render} 与 {@link #setupTransforms}）。
 * 躺卧的皮套没有任何名牌（{@code MagicianPuppetNameTags#asCopiedPlayer}）。</p>
 */
public final class MagicianPlaybackEntityRenderer extends LivingEntityRenderer<MagicianPlaybackEntity, PlayerEntityModel<MagicianPlaybackEntity>> {
    // 自改版 NoellesRoles 的皮套略小于原版玩家模型；只缩放视觉，不改变服务端碰撞箱。
    private static final float PLAYBACK_VISUAL_SCALE = 0.96F;
    private static final float PLAYBACK_GROUND_OFFSET = -0.045F;
    // A lying puppet: seen as far as a standing one, culled with room for the whole body (it reaches 1.8 back).
    // 躺卧的皮套：可见距离与站立时相同，剔除时为整个身体留出余量（身体向后延伸 1.8）。
    private static final double LYING_RENDER_RANGE = 64.0D;
    private static final double LYING_CULL_MARGIN = 2.0D;
    private final PlayerEntityModel<MagicianPlaybackEntity> classicModel;
    private final PlayerEntityModel<MagicianPlaybackEntity> slimModel;
    private @Nullable MagicianPlaybackEntity renderingEntity;
    private @Nullable MagicianPuppetAppearance renderingAppearance;

    public MagicianPlaybackEntityRenderer(EntityRendererFactory.Context context) {
        super(context, new PlayerEntityModel<>(context.getPart(EntityModelLayers.PLAYER), false), 0.5F);
        this.classicModel = this.getModel();
        this.slimModel = new PlayerEntityModel<>(context.getPart(EntityModelLayers.PLAYER_SLIM), true);
        // LivingEntityRenderer 不会自动添加玩家的手持物层，必须显式挂载，否则同步装备不可见。
        this.addFeature(new HeldItemFeatureRenderer<>(this, context.getHeldItemRenderer()));
        this.addFeature(new MagicianPlaybackCapeFeatureRenderer());
    }

    @Override
    public void render(MagicianPlaybackEntity entity, float entityYaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        // Resolved once per frame and shared by getTexture and the cape layer (owner decision D6).
        // 每帧解析一次，供 getTexture 与披风层共用（所有者决定 D6）。
        MagicianPuppetAppearance appearance = MagicianPuppetAppearance.resolve(entity);
        this.model = appearance.model() == SkinTextures.Model.SLIM ? slimModel : classicModel;
        setModelPose(entity);
        matrices.push();
        if (entity.isInPose(EntityPose.SLEEPING)) {
            // A lying puppet keeps the height of a vanilla sleeper (no standing ground offset). Without a sleeping
            // direction the model origin (the feet) moves back from the pillow point along the body yaw, by what
            // vanilla moves it along the bed; with one, vanilla does that itself inside super.render.
            // 躺卧的皮套保持原版睡眠者的高度（不使用站立时的贴地偏移）。没有睡眠朝向时，模型原点（脚）沿身体偏航从枕头点向后移动，
            // 距离与原版沿床移动的相同；有朝向时由原版在 super.render 内自行完成。
            if (lyingWithoutDirection(entity)) {
                float headward = MathHelper.lerpAngleDegrees(tickDelta, entity.prevBodyYaw, entity.bodyYaw)
                        * MathHelper.RADIANS_PER_DEGREE;
                float length = (entity.getEyeHeight(EntityPose.STANDING) - 0.1F) * PLAYBACK_VISUAL_SCALE;
                matrices.translate(MathHelper.sin(headward) * length, 0.0F, -MathHelper.cos(headward) * length);
            }
        } else {
            // The offset shrinks with the puppet's scale (the Childish trait, T-0013), so a small puppet's head top
            // matches the copied player's. / 偏移随皮套体型缩放（幼稚特质，T-0013），使小体型皮套头顶与被复制玩家一致。
            matrices.translate(0.0F, PLAYBACK_GROUND_OFFSET * entity.getScale(), 0.0F);
        }
        matrices.scale(PLAYBACK_VISUAL_SCALE, PLAYBACK_VISUAL_SCALE, PLAYBACK_VISUAL_SCALE);
        this.renderingEntity = entity;
        this.renderingAppearance = appearance;
        // A seated replay frame is drawn as a seated player is: hasVehicle() reads true for this draw only, so vanilla's
        // riding inputs and animation packs (Fresh Animations' is_riding) pose it seated (entity render protocol).
        // 坐姿回放帧按坐着的玩家绘制：仅在本次绘制中 hasVehicle() 为真，原版骑乘输入与动画包（Fresh Animations 的
        // is_riding）因此摆出坐姿（实体渲染协议）。
        entity.setDrawnSeated(entity.isReplaySitting());
        try {
            super.render(entity, entityYaw, tickDelta, matrices, vertexConsumers, light);
        } finally {
            entity.setDrawnSeated(false);
            this.renderingEntity = null;
            this.renderingAppearance = null;
            matrices.pop();
        }
    }

    /**
     * Vanilla's sleeping transform turns the body by {@code getYaw(bedDirection)}, which is 90 degrees minus the yaw
     * the bed faces, and without a bed by the raw body yaw, which lays the body in a mirrored, meaningless direction.
     * A lying puppet without a sleeping direction gets the bed formula applied to its body yaw, so the head points
     * where the yaw points, exactly as a sleeper in a bed facing that way; every other puppet is passed through.
     * 原版睡姿变换按 {@code getYaw(床朝向)}（即 90 度减去床朝向的偏航）旋转身体，没有床时按原始身体偏航旋转，身体会朝向一个镜像的、
     * 没有意义的方向。没有睡眠朝向的躺卧皮套改为把床的公式用在身体偏航上，头指向偏航所指的方向，与躺在朝该方向的床上完全一致；
     * 其他皮套原样通过。
     */
    @Override
    protected void setupTransforms(MagicianPlaybackEntity entity, MatrixStack matrices, float animationProgress,
                                   float bodyYaw, float tickDelta, float scale) {
        super.setupTransforms(entity, matrices, animationProgress,
                lyingWithoutDirection(entity) ? 90.0F - bodyYaw : bodyYaw, tickDelta, scale);
    }

    /**
     * A lying puppet is culled by what is drawn, not by the sleeper's box: vanilla gives every sleeper a 0.2 cube at
     * the head, which would hide the body beyond 12.8 blocks (the render distance is 64 times the box's average side)
     * and as soon as the head leaves the view. It is drawn as far as a standing puppet (64 blocks times the entity
     * distance setting), while the position's surroundings out to the feet are in view. Other puppets: vanilla.
     * 躺卧的皮套按实际绘制的范围剔除，而不是按睡眠者的碰撞箱：原版给所有睡眠者一个位于头部的 0.2 立方体，身体会在 12.8 格外
     * （渲染距离为碰撞箱平均边长的 64 倍）以及头一离开视野时就消失。它与站立皮套的可见距离相同（64 格乘以实体渲染距离设置），
     * 只要位置周围直到脚的范围在视野内就绘制。其他皮套：原版逻辑。
     */
    @Override
    public boolean shouldRender(MagicianPlaybackEntity entity, Frustum frustum, double x, double y, double z) {
        if (!entity.isInPose(EntityPose.SLEEPING)) {
            return super.shouldRender(entity, frustum, x, y, z);
        }
        double range = LYING_RENDER_RANGE * Entity.getRenderDistanceMultiplier();
        return entity.squaredDistanceTo(x, y, z) < range * range
                && frustum.isVisible(entity.getVisibilityBoundingBox().expand(LYING_CULL_MARGIN));
    }

    /** A puppet in the sleeping pose whose entity names no sleeping direction. / 处于睡姿且实体未给出睡眠朝向的皮套。 */
    private static boolean lyingWithoutDirection(MagicianPlaybackEntity entity) {
        return entity.isInPose(EntityPose.SLEEPING) && entity.getSleepingDirection() == null;
    }

    @Override
    public Identifier getTexture(MagicianPlaybackEntity entity) {
        return appearance(entity).texture();
    }

    @Override
    protected boolean hasLabel(MagicianPlaybackEntity entity) {
        return false;
    }

    /** 把录制帧中的使用状态转换为原版玩家模型使用的左右手姿势。 */
    private void setModelPose(MagicianPlaybackEntity entity) {
        PlayerEntityModel<MagicianPlaybackEntity> model = getModel();
        model.setVisible(true);
        model.sneaking = entity.isInSneakingPose();

        BipedEntityModel.ArmPose mainPose = armPose(entity, Hand.MAIN_HAND);
        BipedEntityModel.ArmPose offPose = armPose(entity, Hand.OFF_HAND);
        if (mainPose.isTwoHanded()) {
            offPose = entity.getOffHandStack().isEmpty()
                    ? BipedEntityModel.ArmPose.EMPTY
                    : BipedEntityModel.ArmPose.ITEM;
        }
        if (entity.getMainArm() == Arm.RIGHT) {
            model.rightArmPose = mainPose;
            model.leftArmPose = offPose;
        } else {
            model.rightArmPose = offPose;
            model.leftArmPose = mainPose;
        }
    }

    private static BipedEntityModel.ArmPose armPose(MagicianPlaybackEntity entity, Hand hand) {
        ItemStack stack = entity.getStackInHand(hand);
        if (stack.isEmpty()) return BipedEntityModel.ArmPose.EMPTY;

        if (entity.isReplayUsingItem() && entity.getReplayActiveHand() == hand) {
            UseAction action = stack.getUseAction();
            return switch (action) {
                case BLOCK -> BipedEntityModel.ArmPose.BLOCK;
                case BOW -> BipedEntityModel.ArmPose.BOW_AND_ARROW;
                case SPEAR -> BipedEntityModel.ArmPose.THROW_SPEAR;
                case CROSSBOW -> BipedEntityModel.ArmPose.CROSSBOW_CHARGE;
                case SPYGLASS -> BipedEntityModel.ArmPose.SPYGLASS;
                case TOOT_HORN -> BipedEntityModel.ArmPose.TOOT_HORN;
                case BRUSH -> BipedEntityModel.ArmPose.BRUSH;
                default -> BipedEntityModel.ArmPose.ITEM;
            };
        }
        if (!entity.handSwinging && stack.isOf(Items.CROSSBOW) && CrossbowItem.isCharged(stack)) {
            return BipedEntityModel.ArmPose.CROSSBOW_HOLD;
        }
        return BipedEntityModel.ArmPose.ITEM;
    }

    /**
     * The look resolved for the entity being rendered, or a fresh one outside {@link #render}.
     * 正在渲染的实体已解析的外观；在 {@link #render} 之外则重新解析。
     */
    private MagicianPuppetAppearance appearance(MagicianPlaybackEntity entity) {
        MagicianPuppetAppearance current = this.renderingAppearance;
        return current != null && this.renderingEntity == entity ? current : MagicianPuppetAppearance.resolve(entity);
    }

    /** 目标玩家有披风时复用其纹理。 */
    private final class MagicianPlaybackCapeFeatureRenderer extends FeatureRenderer<MagicianPlaybackEntity, PlayerEntityModel<MagicianPlaybackEntity>> {
        private MagicianPlaybackCapeFeatureRenderer() { super(MagicianPlaybackEntityRenderer.this); }

        @Override
        public void render(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
                           MagicianPlaybackEntity entity, float limbAngle, float limbDistance, float tickDelta,
                           float animationProgress, float headYaw, float headPitch) {
            Identifier cape = appearance(entity).cape();
            if (cape == null || entity.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) return;
            matrices.push();
            matrices.translate(0.0F, 0.0F, 0.125F);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(entity.isInSneakingPose() ? 31.0F : 12.0F));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F));
            getContextModel().renderCape(matrices, vertexConsumers.getBuffer(RenderLayer.getEntitySolid(cape)), light, OverlayTexture.DEFAULT_UV);
            matrices.pop();
        }
    }
}
