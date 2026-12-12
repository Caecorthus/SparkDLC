/*
 * Original work of SparkDLC: client renderer of the fake block's disguise. Draws the baked
 * model of the stored display state with the vanilla block renderer — no asset of any source
 * mod is used; the disguised look comes entirely from the client-side baked models of blocks
 * the player assigned. Hidden exactly when the historical state family says so (unlit or
 * broken), and self-reference, air and unsalvageable states fall back to the fake block's own
 * model so the renderer can never recurse.
 */

package dev.caecorthus.sparkdlc.client.compat.mapcontent;

import dev.caecorthus.sparkdlc.compat.mapcontent.MapFakeBlock;
import dev.caecorthus.sparkdlc.compat.mapcontent.MapFakeBlockEntity;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.RenderLayer;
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
        if (shown == null || shown.isAir() || shown.getBlock() instanceof MapFakeBlock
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
        } finally {
            matrices.pop();
        }
    }
}
