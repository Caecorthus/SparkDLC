package dev.caecorthus.sparkdlc.client.compat.mapcontent;

import dev.caecorthus.sparkdlc.compat.mapcontent.MapPlushBlockEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;

/** Own-model plush renderer: the synchronized squish deforms around the base, without moving its block. */
public final class MapPlushRenderer implements BlockEntityRenderer<MapPlushBlockEntity> {
    private final BlockRenderManager blocks;

    public MapPlushRenderer(BlockEntityRendererFactory.Context context) {
        blocks = context.getRenderManager();
    }

    @Override
    public void render(MapPlushBlockEntity plush, float tickDelta, MatrixStack matrices,
            VertexConsumerProvider consumers, int light, int overlay) {
        double squash = Double.isFinite(plush.squash) ? Math.max(0, plush.squash) : 0;
        double eased = squash * Math.pow(1.0 / 3.0, Math.max(0, Math.min(1, tickDelta)));
        float height = (float) (1.0 - Math.min(0.65, eased / (2.0 + eased) * 0.7));
        float width = (float) Math.sqrt(1.0 / height);
        var state = plush.getCachedState();
        matrices.push();
        try {
            matrices.translate(0.5, 0, 0.5);
            matrices.scale(width, height, width);
            matrices.translate(-0.5, 0, -0.5);
            blocks.getModelRenderer().render(matrices.peek(), consumers.getBuffer(RenderLayer.getCutout()),
                    state, blocks.getModel(state), 1, 1, 1, light, overlay);
        } finally {
            matrices.pop();
        }
    }
}
