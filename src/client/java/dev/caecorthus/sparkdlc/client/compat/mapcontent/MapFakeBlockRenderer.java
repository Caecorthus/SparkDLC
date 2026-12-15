/*
 * Disguised bridge rendering adapted from StarRailExpress, Catmoon Train Team, GPL-3.0-only.
 */

package dev.caecorthus.sparkdlc.client.compat.mapcontent;

import dev.caecorthus.sparkdlc.compat.mapcontent.MapFakeBlock;
import dev.caecorthus.sparkdlc.compat.mapcontent.MapFakeBlockEntity;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.OverlayVertexConsumer;
import net.minecraft.client.render.model.ModelLoader;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;

/**
 * The fake block's visible side: while lit and unbroken it is indistinguishable from the block
 * it impersonates; unlit or broken it vanishes, matching the collision rules server side. A
 * missing or unusable disguise (air, another fake block — the classic self-reference trap) draws
 * the fake block's own static model instead.
 * <p>
 * 假方块的可见面：点亮且未断裂时与被伪装方块无异；未点亮或断裂时消失，与服务端碰撞规则一致。
 * 缺失或不可用的伪装（空气、另一个假方块——经典的自引用陷阱）改绘假方块自身的静态模型。
 */
public final class MapFakeBlockRenderer implements BlockEntityRenderer<MapFakeBlockEntity> {
    private final BlockRenderManager blocks;

    public MapFakeBlockRenderer(BlockEntityRendererFactory.Context context) {
        blocks = context.getRenderManager();
    }

    @Override
    public void render(MapFakeBlockEntity fake, float tickDelta, MatrixStack matrices,
            VertexConsumerProvider consumers, int light, int overlay) {
        BlockState state = fake.getCachedState();
        if (state.contains(MapFakeBlock.LIT) && !state.get(MapFakeBlock.LIT)
                || state.contains(MapFakeBlock.BROKEN) && state.get(MapFakeBlock.BROKEN)) {
            return;
        }
        BlockState shown = fake.displayState();
        if (shown != null && shown.isAir()) return;
        if (shown == null || shown.getBlock() instanceof MapFakeBlock
                || blocks.getModel(shown) == null) {
            shown = state;
        }
        matrices.push();
        try {
            matrices.translate(0.5, 0, 0.5);
            matrices.scale(0.999F, 0.999F, 0.999F);
            matrices.translate(-0.5, 0, -0.5);
            blocks.getModelRenderer().render(matrices.peek(),
                    consumers.getBuffer(net.minecraft.client.render.RenderLayers.getBlockLayer(shown)),
                    shown, blocks.getModel(shown), 1, 1, 1, light, overlay);
            if (fake.nowTime >= 0 && fake.breakingTime > 0 && fake.getWorld() != null) {
                int stage = (int) Math.clamp((fake.nowTime + tickDelta) * 10 / fake.breakingTime, 0F, 9F);
                if (stage > 0) {
                    var layer = ModelLoader.BLOCK_DESTRUCTION_RENDER_LAYERS.get(stage);
                    var cracks = new OverlayVertexConsumer(consumers.getBuffer(layer), matrices.peek(), 1F);
                    blocks.renderDamage(shown, fake.getPos(), fake.getWorld(), matrices, cracks);
                }
            }
        } finally {
            matrices.pop();
        }
    }
}
