/*
 * Derived from StarRailExpress SackGhostEffigyRenderer (render distance, the split distance) at commit 0b90bbf
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost;

import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffigyEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;

import java.util.UUID;

/**
 * Draws the Effigy art's decoy as its owner: the player model (wide or slim) with the owner's skin, taken from the
 * tab list by the tracked owner UUID, or the default skin of that UUID when the owner is not listed. No name tag. The
 * models come from the baked player layers, as the Magician puppet's do (entity render protocol).
 * 把替身草人诡物的诱饵画成其主人的样子：玩家模型（宽臂或细臂）加主人的皮肤，按同步的主人 UUID 从玩家列表取得；主人不在列表中时
 * 使用该 UUID 的默认皮肤。没有名牌。模型取自烘焙好的玩家模型层，与魔术师皮套相同（实体渲染协议）。
 * <p>Not drawn beyond 48 blocks ({@link SackGhostFormRules#EFFIGY_RANGE}), as in StarRailExpress. The skin itself stays
 * whole here; what happens when someone comes near is the fx stream's, through the one hook {@link #renderLunge}.
 * 与 StarRailExpress 相同，超过 48 格（{@link SackGhostFormRules#EFFIGY_RANGE}）不绘制。皮肤本身在这里保持完整；有人靠近时的表现由
 * 特效部分通过唯一的钩子 {@link #renderLunge} 负责。
 */
public class SackGhostEffigyEntityRenderer
        extends LivingEntityRenderer<SackGhostEffigyEntity, PlayerEntityModel<SackGhostEffigyEntity>> {
    private final PlayerEntityModel<SackGhostEffigyEntity> classicModel;
    private final PlayerEntityModel<SackGhostEffigyEntity> slimModel;

    public SackGhostEffigyEntityRenderer(EntityRendererFactory.Context context) {
        super(context, new PlayerEntityModel<>(context.getPart(EntityModelLayers.PLAYER), false), 0.5F);
        this.classicModel = this.getModel();
        this.slimModel = new PlayerEntityModel<>(context.getPart(EntityModelLayers.PLAYER_SLIM), true);
    }

    @Override
    public void render(SackGhostEffigyEntity entity, float entityYaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        // ---- fx stream: the split-open skin and the lunging ghost (one line; true = nothing plain to draw). ----
        // ---- 特效部分：裂开的皮囊与扑出的厉鬼（仅此一行；返回 true 表示无需再绘制普通皮肤）。----
        if (dev.caecorthus.sparkdlc.client.role.killer.sackghost.fx.SackGhostEffigyLunge.render(entity, tickDelta, matrices, vertexConsumers, light)) return;
        this.model = skin(entity).model() == SkinTextures.Model.SLIM ? slimModel : classicModel;
        this.model.setVisible(true);
        super.render(entity, entityYaw, tickDelta, matrices, vertexConsumers, light);
        float split = SackGhostFormRules.effigySplit(nearestOtherPlayerDistance(entity));
        if (split > 0.0F) {
            renderLunge(entity, split, tickDelta, matrices, vertexConsumers, light);
        }
    }

    /**
     * FX STREAM HOOK, empty on purpose. Called right after the effigy's skin was drawn, whenever a living,
     * non-spectator player other than the owner is nearer than 3.2 blocks; {@code split} rises from 0 at 3.2 blocks to
     * 1 at 1.4 blocks ({@link SackGhostFormRules#effigySplit}). {@code matrices} is the frame the dispatcher hands to
     * this renderer: origin at the effigy's feet, world units, not rotated (the body yaw is
     * {@code MathHelper.lerpAngleDegrees(tickDelta, entity.prevBodyYaw, entity.bodyYaw)}).
     * <p>StarRailExpress drew its ghost model here from {@code split > 0.05}: rotate Y by {@code -bodyYaw}, translate
     * {@code (0, 0.1, 0.55 * split)}, then the ghost at yaw 0, pitch -15, scale {@code 0.85 + 0.15 * split}, alpha
     * {@code split}, scream {@code 0.8 * split}, reach {@code split}; it also tore the skin open (head and torso
     * halves pushed apart, arms thrown forward). The skin is NOT split here: a split skin needs its own model built
     * from {@code PlayerEntityModel}'s {@code TexturedModelData} (entity render protocol), which belongs with the
     * ghost model.
     * 特效部分的钩子，故意留空。草人皮肤绘制完后立即调用，条件是除主人外有存活的非旁观玩家近于 3.2 格；{@code split} 从 3.2 格处的 0
     * 升至 1.4 格处的 1（{@link SackGhostFormRules#effigySplit}）。{@code matrices} 是分发器交给本渲染器的坐标系：原点在草人脚下、
     * 世界单位、未旋转（身体偏航为 {@code MathHelper.lerpAngleDegrees(tickDelta, entity.prevBodyYaw, entity.bodyYaw)}）。
     * StarRailExpress 在 {@code split > 0.05} 时于此绘制厉鬼模型：绕 Y 旋转 {@code -bodyYaw}，平移 {@code (0, 0.1, 0.55 * split)}，
     * 再以偏航 0、俯仰 -15、缩放 {@code 0.85 + 0.15 * split}、透明度 {@code split}、尖啸 {@code 0.8 * split}、前伸 {@code split}
     * 绘制厉鬼；它还会把皮囊撕开（头与躯干左右错开，双臂前扑）。这里不撕开皮肤：撕开的皮肤需要用 {@code PlayerEntityModel} 的
     * {@code TexturedModelData} 另建模型（实体渲染协议），应与厉鬼模型放在一起。
     */
    protected void renderLunge(SackGhostEffigyEntity entity, float split, float tickDelta, MatrixStack matrices,
                               VertexConsumerProvider vertexConsumers, int light) {
    }

    @Override
    public boolean shouldRender(SackGhostEffigyEntity entity, Frustum frustum, double x, double y, double z) {
        return SackGhostFormRules.effigyInRange(entity.squaredDistanceTo(x, y, z))
                && super.shouldRender(entity, frustum, x, y, z);
    }

    @Override
    public Identifier getTexture(SackGhostEffigyEntity entity) {
        return skin(entity).texture();
    }

    @Override
    protected boolean hasLabel(SackGhostEffigyEntity entity) {
        return false;
    }

    @Override
    protected void scale(SackGhostEffigyEntity entity, MatrixStack matrices, float amount) {
        // The vanilla player renderer's scale. / 原版玩家渲染器的缩放。
        matrices.scale(0.9375F, 0.9375F, 0.9375F);
    }

    /**
     * Distance to the nearest living, non-spectator player other than the owner, or NaN when there is none. The client
     * does not know whom the server's effigy hunts: this only drives the look, never a choice of victim.
     * 到除主人外最近的存活非旁观玩家的距离；没有这样的玩家时为 NaN。客户端不知道服务端的草人在追谁：这里只驱动外观，绝不参与选敌。
     */
    private static float nearestOtherPlayerDistance(SackGhostEffigyEntity entity) {
        UUID owner = entity.ownerUuid();
        double nearest = Double.NaN;
        for (PlayerEntity player : entity.getWorld().getPlayers()) {
            if (player.getUuid().equals(owner) || !player.isAlive() || player.isSpectator()) {
                continue;
            }
            double distance = entity.squaredDistanceTo(player);
            if (!(distance >= nearest)) {
                nearest = distance;
            }
        }
        return (float) Math.sqrt(nearest);
    }

    private static SkinTextures skin(SackGhostEffigyEntity entity) {
        UUID owner = entity.ownerUuid();
        if (owner == null) {
            return DefaultSkinHelper.getSkinTextures(entity.getUuid());
        }
        var network = MinecraftClient.getInstance().getNetworkHandler();
        PlayerListEntry entry = network == null ? null : network.getPlayerListEntry(owner);
        return entry != null ? entry.getSkinTextures() : DefaultSkinHelper.getSkinTextures(owner);
    }
}
