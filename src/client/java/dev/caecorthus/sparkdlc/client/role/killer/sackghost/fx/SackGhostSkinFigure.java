/*
 * Derived from StarRailExpress SackGhostEffigyRenderer (Skin, Echo, snapshot, buildModel, splitPart, split, renderSkin)
 * at commit 0b90bbf (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost.fx;

import net.minecraft.client.model.Dilation;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelPartNames;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * A player's skin drawn as a frozen figure, without the player: the Echo's afterimage, and the Effigy's skin once it
 * splits open. The pose is a {@link Pose} snapshot (skin, body yaw, head, walk phase), never a living entity, so a
 * figure stays where it was left when its owner walks on, logs out or changes skin. The model is the vanilla player
 * model built here from its model data, with head, hat, body and jacket each given a left and a right half that
 * {@code split} pulls apart; it is posed by hand and belongs to no entity (entity render protocol: never from the
 * model loader, so no pack model or animation replaces it).
 * 把玩家皮肤画成一个定格的人形，不依赖玩家实体：回响的残影，以及草人裂开后的皮囊。姿态是一份 {@link Pose} 快照（皮肤、身体朝向、头部、
 * 行走相位），而不是活动的实体，因此主人走开、下线或换皮肤后人形仍留在原处。模型是在此由模型数据构建的原版玩家模型，头、帽、身体与
 * 外套各有左右两半，由 {@code split} 拉开；手动摆姿且不属于任何实体（实体渲染协议：绝不取自模型加载器，因此不会被资源包模型或动画
 * 替换）。
 */
final class SackGhostSkinFigure {
    private static final String HALF = "sack_half";
    private static final UUID NOBODY = new UUID(0L, 0L);

    private static PlayerEntityModel<LivingEntity> wide;
    private static PlayerEntityModel<LivingEntity> slim;

    /** A skin texture and its arm width. / 皮肤贴图及其手臂宽度。 */
    record Skin(Identifier texture, boolean slim) {
        static Skin of(SkinTextures textures) {
            return new Skin(textures.texture(), textures.model() == SkinTextures.Model.SLIM);
        }
    }

    /**
     * A frozen pose: {@code headYaw} is relative to the body, {@code walk} / {@code speed} are the limb animator's
     * phase and amplitude. {@code swingSign} is -1 for StarRailExpress's mirrored stride (the afterimage) and 1 for
     * the stride the vanilla model shows at the same phase (the effigy, whose unsplit skin is the vanilla renderer's).
     * 定格的姿态：{@code headYaw} 相对于身体，{@code walk} / {@code speed} 为肢体动画的相位与幅度。{@code swingSign} 为 -1 时是
     * StarRailExpress 的镜像步态（残影），为 1 时是原版模型在同一相位的步态（草人，其未裂开的皮肤由原版渲染器绘制）。
     */
    record Pose(Skin skin, float yaw, float headYaw, float pitch, float walk, float speed, float swingSign) {
    }

    private SackGhostSkinFigure() {
    }

    /**
     * The skin a player shows on this client right now (read at {@code getSkinTextures}, so a disguise that changes
     * the skin there is what the figure shows), or the default skin for nobody.
     * 玩家此刻在本客户端显示的皮肤（在 {@code getSkinTextures} 处读取，因此在那里换皮肤的伪装也会体现在人形上）；没有玩家时为默认皮肤。
     */
    static Skin skin(@Nullable PlayerEntity player) {
        if (player instanceof AbstractClientPlayerEntity clientPlayer) {
            return Skin.of(clientPlayer.getSkinTextures());
        }
        return Skin.of(DefaultSkinHelper.getSkinTextures(player == null ? NOBODY : player.getUuid()));
    }

    /** The pose of {@code owner} at this moment; a standing default figure when unknown. / {@code owner} 此刻的姿态；未知时为站立的默认人形。 */
    static Pose snapshot(@Nullable PlayerEntity owner) {
        if (owner == null) {
            return new Pose(skin(null), 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -1.0F);
        }
        return new Pose(skin(owner), owner.bodyYaw, owner.headYaw - owner.bodyYaw, owner.getPitch(),
                owner.limbAnimator.getPos(), owner.limbAnimator.getSpeed(), -1.0F);
    }

    /**
     * Draws the figure with its feet at the origin of a world-aligned frame. {@code split} 0 is the whole skin; up to
     * 1 the head and trunk part down the middle, the head tips aside and the arms are thrown up and out.
     * 在世界对齐坐标系中以原点为脚绘制人形。{@code split} 为 0 时是完整皮肤；增大到 1 时头与躯干从中间裂开，头歪向一侧，双臂向上向外
     * 甩开。
     */
    static void render(Pose pose, MatrixStack matrices, VertexConsumerProvider consumers, int light, float alpha,
                       float split) {
        PlayerEntityModel<LivingEntity> model = model(pose.skin().slim());
        model.setVisible(true);
        model.child = false;
        model.riding = false;
        model.sneaking = false;
        model.handSwingProgress = 0.0F;
        model.leftArmPose = BipedEntityModel.ArmPose.EMPTY;
        model.rightArmPose = BipedEntityModel.ArmPose.EMPTY;
        ModelPart[] parts = {model.head, model.hat, model.body, model.jacket, model.leftArm, model.rightArm,
                model.leftSleeve, model.rightSleeve, model.leftLeg, model.rightLeg, model.leftPants, model.rightPants};
        for (ModelPart part : parts) {
            part.resetTransform();
        }
        float swing = MathHelper.cos(pose.walk() * 0.6662F) * pose.speed() * -pose.swingSign();
        model.head.yaw = pose.headYaw() * MathHelper.RADIANS_PER_DEGREE;
        model.head.pitch = pose.pitch() * MathHelper.RADIANS_PER_DEGREE;
        model.head.roll = -split * 0.4F;
        model.head.pivotX -= split * 2.5F;
        model.head.pivotY -= split * 2.0F;
        model.body.roll = split * 0.18F;
        model.body.pivotX += split * 1.5F;
        model.body.xScale = 1.0F - split * 0.25F;
        model.leftArm.pitch = -swing - split * 1.7F;
        model.rightArm.pitch = swing - split * 1.7F;
        model.leftArm.roll = -split * 0.65F;
        model.rightArm.roll = split * 0.65F;
        model.leftArm.pivotX += split * 2.0F;
        model.rightArm.pivotX -= split * 2.0F;
        model.leftLeg.pitch = swing * 1.4F;
        model.rightLeg.pitch = -swing * 1.4F;
        model.hat.copyTransform(model.head);
        model.jacket.copyTransform(model.body);
        model.leftSleeve.copyTransform(model.leftArm);
        model.rightSleeve.copyTransform(model.rightArm);
        model.leftPants.copyTransform(model.leftLeg);
        model.rightPants.copyTransform(model.rightLeg);
        split(model.head, split);
        split(model.hat, split);
        split(model.body, split);
        split(model.jacket, split);
        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F - pose.yaw()));
        // The vanilla player renderer's frame. / 原版玩家渲染器的坐标系。
        matrices.scale(-0.9375F, -0.9375F, 0.9375F);
        matrices.translate(0.0F, -1.501F, 0.0F);
        model.render(matrices, consumers.getBuffer(RenderLayer.getEntityTranslucent(pose.skin().texture())), light,
                OverlayTexture.DEFAULT_UV, (MathHelper.clamp((int) (alpha * 255.0F), 0, 255) << 24) | 0xFFFFFF);
        matrices.pop();
    }

    private static PlayerEntityModel<LivingEntity> model(boolean narrow) {
        if (narrow) {
            if (slim == null) {
                slim = buildModel(true);
            }
            return slim;
        }
        if (wide == null) {
            wide = buildModel(false);
        }
        return wide;
    }

    private static PlayerEntityModel<LivingEntity> buildModel(boolean narrow) {
        ModelData mesh = PlayerEntityModel.getTexturedModelData(Dilation.NONE, narrow);
        ModelPartData root = mesh.getRoot();
        splitPart(root.getChild(EntityModelPartNames.HEAD), 0, 0, -8.0F, -4.0F, 8.0F, 8.0F, 0.0F);
        splitPart(root.getChild(EntityModelPartNames.HAT), 32, 0, -8.0F, -4.0F, 8.0F, 8.0F, 0.5F);
        splitPart(root.getChild(EntityModelPartNames.BODY), 16, 16, 0.0F, -2.0F, 12.0F, 4.0F, 0.0F);
        splitPart(root.getChild(EntityModelPartNames.JACKET), 16, 32, 0.0F, -2.0F, 12.0F, 4.0F, 0.25F);
        return new PlayerEntityModel<>(TexturedModelData.of(mesh, 64, 64).createModel(), narrow);
    }

    private static void splitPart(ModelPartData parent, int u, int v, float y, float z, float height, float depth,
                                  float extra) {
        for (int i = 0; i < 2; i++) {
            parent.addChild(HALF + i, ModelPartBuilder.create().uv(u + i * 4, v)
                    .cuboid(-4.0F + i * 4.0F, y, z, 4.0F, height, depth, new Dilation(extra)), ModelTransform.NONE);
        }
    }

    /**
     * Shows a part whole, or as its two halves pulled apart. {@code hidden} skips the part's own box and still draws
     * its children, which is exactly the swap needed; these models are built here and never handed to a model mod.
     * 把部件显示为整体，或显示为拉开的两半。{@code hidden} 跳过部件自身的方块但仍绘制子部件，正是这里需要的切换；这些模型在此构建，
     * 从不交给模型类模组。
     */
    private static void split(ModelPart part, float amount) {
        part.hidden = amount > SackGhostFxRules.EFFIGY_SPLIT_VISIBLE;
        for (int i = 0; i < 2; i++) {
            ModelPart half = part.getChild(HALF + i);
            half.visible = part.hidden;
            half.pivotX = (i == 0 ? -1.0F : 1.0F) * amount * 2.4F;
            half.roll = (i == 0 ? -1.0F : 1.0F) * amount * 0.12F;
        }
    }
}
