package dev.caecorthus.sparkdlc.client.role.killer.sackghost;

import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffigyEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

import java.util.UUID;

/**
 * Draws the Effigy art's decoy as its owner: the player model (wide or slim) with the owner's skin, taken from the
 * tab list by the tracked owner UUID, or the default skin of that UUID when the owner is not listed. No name tag. The
 * models come from the baked player layers, as the Magician puppet's do (entity render protocol).
 * 把替身草人诡物的诱饵画成其主人的样子：玩家模型（宽臂或细臂）加主人的皮肤，按同步的主人 UUID 从玩家列表取得；主人不在列表中时
 * 使用该 UUID 的默认皮肤。没有名牌。模型取自烘焙好的玩家模型层，与魔术师皮套相同（实体渲染协议）。
 */
public final class SackGhostEffigyEntityRenderer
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
