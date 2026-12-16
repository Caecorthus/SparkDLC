package dev.caecorthus.sparkdlc.client.role.civilian.seeker.render;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.role.civilian.seeker.scan.SeekerScanner;
import dev.caecorthus.sparkdlc.role.civilian.seeker.scan.SeekerScannerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;

/**
 * Client only: draws a recon scanner or a detection device with its underside on the block face it sits on, its lamp
 * lit while a scan is going on. A thrown device is drawn upright until it lands.
 * 仅客户端：绘制侦查器或探测装置，底面贴在所依附的方块面上，探测进行时灯亮起。投出的装置在落定之前保持直立。
 */
public final class SeekerScannerEntityRenderer extends EntityRenderer<SeekerScannerEntity> {
    private final ItemStack recon = new ItemStack(SparkDlcItems.reconScanner());
    private final ItemStack detector = new ItemStack(SparkDlcItems.detectionDevice());

    public SeekerScannerEntityRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override
    public void render(SeekerScannerEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        SeekerScanner scanner = entity.scanner();
        Direction facing = entity.facing();
        float half = scanner.size() / 2.0F;
        matrices.push();
        // The box centre, then the model's +Y along the face normal, then down to the face.
        // 先到箱体中心，再让模型的 +Y 沿表面法线，最后下移到表面。
        matrices.translate(0.0F, half, 0.0F);
        matrices.multiply(facing.getRotationQuaternion());
        matrices.translate(0.0F, -half, 0.0F);
        SeekerModels.renderScanner(scanner == SeekerScanner.RECON ? recon : detector, matrices, vertexConsumers, light,
                scanner, entity.isScanning());
        matrices.pop();
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public Identifier getTexture(SeekerScannerEntity entity) {
        return PlayerScreenHandler.BLOCK_ATLAS_TEXTURE;
    }
}
