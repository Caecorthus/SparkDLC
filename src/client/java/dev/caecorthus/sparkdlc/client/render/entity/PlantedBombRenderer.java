package dev.caecorthus.sparkdlc.client.render.entity;

import dev.caecorthus.sparkdlc.entity.PlantedBombEntity;
import net.minecraft.block.Blocks;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.TntMinecartEntityRenderer;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/**
 * Draws the planted bomb of the demolition mode as a vanilla block of TNT scaled to {@value #SCALE}, the width of
 * the entity's box: standing on the ground at the entity's position and centred on x / z, with the slow white flash
 * of a primed TNT ({@code TntMinecartEntityRenderer.renderFlashingBlock}, as vanilla {@code TntEntityRenderer} draws
 * it). The flash follows the entity's client age, {@value #FLASH_TICKS} ticks on and {@value #FLASH_TICKS} off; it
 * is presentation only and says nothing about the fuse, which is the round clock.
 * 把爆破模式中已安放的炸弹画成缩放到 {@value #SCALE}（即实体碰撞箱宽度）的原版 TNT 方块：立在实体位置的地面上，x / z 居中，并带有
 * 点燃 TNT 那样缓慢的白色闪烁（{@code TntMinecartEntityRenderer.renderFlashingBlock}，与原版 {@code TntEntityRenderer} 的画法相同）。
 * 闪烁取决于实体的客户端存活刻数，亮 {@value #FLASH_TICKS} 刻、灭 {@value #FLASH_TICKS} 刻；它只是表现，与引信无关，引信是对局时钟。
 */
public final class PlantedBombRenderer extends EntityRenderer<PlantedBombEntity> {
    private static final float SCALE = 0.6F;
    private static final int FLASH_TICKS = 5;

    private final BlockRenderManager blockRenderManager;

    public PlantedBombRenderer(EntityRendererFactory.Context context) {
        super(context);
        // Vanilla's primed TNT casts 0.5 for a full block. / 原版点燃的 TNT 为整格方块投下 0.5 的阴影。
        this.shadowRadius = 0.5F * SCALE;
        this.blockRenderManager = context.getBlockRenderManager();
    }

    @Override
    public void render(PlantedBombEntity bomb, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        matrices.push();
        matrices.scale(SCALE, SCALE, SCALE);
        // A block model spans 0..1: centre it on x / z, keep its bottom on the entity origin.
        // 方块模型占据 0..1：在 x / z 上居中，底面保持在实体原点。
        matrices.translate(-0.5F, 0.0F, -0.5F);
        TntMinecartEntityRenderer.renderFlashingBlock(this.blockRenderManager, Blocks.TNT.getDefaultState(), matrices,
                vertexConsumers, light, bomb.age / FLASH_TICKS % 2 == 0);
        matrices.pop();
        super.render(bomb, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public Identifier getTexture(PlantedBombEntity entity) {
        return SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;
    }
}
