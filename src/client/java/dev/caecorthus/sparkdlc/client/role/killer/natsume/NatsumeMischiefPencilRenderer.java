package dev.caecorthus.sparkdlc.client.role.killer.natsume;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.render.entity.ProjectileModels;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeMischiefPencilEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

/**
 * Client only, presentation only: draws a placed Mischief pencil as its standalone 3D model
 * ({@code models/item/projectile/mischief_pencil.json}, the {@link ProjectileModels} contract: tip -Z, pivot (8, 8, 8)),
 * the eraser end against the face it was placed on and the graphite tip along the synced face normal
 * ({@link NatsumeMischiefPencilEntity#axis()}). The model is 16 units long, scaled to the entity box edge, so the
 * pencil fills its box exactly along the normal.
 * 仅客户端、仅展示：把放置的捣蛋鬼铅笔绘制为独立 3D 模型（{@code models/item/projectile/mischief_pencil.json}，遵循
 * {@link ProjectileModels} 约定：笔尖 -Z、枢轴 (8, 8, 8)），橡皮端贴着被放置的表面，石墨笔尖沿同步的表面法线朝外
 * （{@link NatsumeMischiefPencilEntity#axis()}）。模型长 16 单位，按实体箱体边长缩放，因此铅笔沿法线恰好填满箱体。
 */
public final class NatsumeMischiefPencilRenderer extends EntityRenderer<NatsumeMischiefPencilEntity> {
    public static final Identifier MODEL_ID = SparkDLC.id("item/projectile/mischief_pencil");
    private static boolean modelsRegistered;

    public NatsumeMischiefPencilRenderer(EntityRendererFactory.Context context) {
        super(context);
        shadowRadius = 0.0F;
    }

    /** Adds the standalone model to the model bakery once. / 只向模型烘焙加入一次独立模型。 */
    static synchronized void registerModels() {
        if (modelsRegistered) {
            return;
        }
        modelsRegistered = true;
        ProjectileModels.register(MODEL_ID);
    }

    @Override
    public void render(NatsumeMischiefPencilEntity pencil, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        matrices.push();
        // The box centre, then the tip along the face normal; the model's pivot is its centre.
        // 先到箱体中心，再让笔尖沿表面法线；模型枢轴即其中心。
        matrices.translate(0.0D, NatsumeMischiefPencilEntity.SIZE / 2.0D, 0.0D);
        Vec3d axis = pencil.axis();
        ProjectileModels.faceAlong(matrices, axis.x, axis.y, axis.z);
        float scale = NatsumeMischiefPencilEntity.SIZE;
        matrices.scale(scale, scale, scale);
        ProjectileModels.render(ProjectileModels.model(MODEL_ID), matrices,
                vertexConsumers.getBuffer(RenderLayer.getEntityCutoutNoCull(PlayerScreenHandler.BLOCK_ATLAS_TEXTURE)),
                light);
        matrices.pop();
        super.render(pencil, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public Identifier getTexture(NatsumeMischiefPencilEntity pencil) {
        return PlayerScreenHandler.BLOCK_ATLAS_TEXTURE;
    }
}
