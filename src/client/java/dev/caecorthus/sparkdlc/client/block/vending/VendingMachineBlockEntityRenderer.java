package dev.caecorthus.sparkdlc.client.block.vending;

import dev.caecorthus.sparkdlc.block.vending.VendingMachineBlock;
import dev.caecorthus.sparkdlc.block.vending.VendingMachineBlockEntity;
import dev.caecorthus.sparkdlc.block.vending.VendingOffer;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.world.World;

import java.util.List;

/**
 * Draws the first page of a vending machine's goods behind its glass (the window holds one page; the rest are only
 * in the shop), one small item standing on each shelf, from the lower half's block entity. The positions are a contract with the block model (model pixels, the model facing north with its front at
 * low z, y from the bottom of the lower block): shelf tops at y = 25.4 (row 0, top) down to 7 (row 4, bottom), item
 * centres at x = 12.33 / 9 / 5.67 for columns 0 / 1 / 2 (column 0 is the viewer's left when the front faces north) and
 * z = 5.5. Other facings turn the layout about the block centre exactly as the blockstate turns the model.
 * <p>
 * 在售货机玻璃后绘制第一页货品（橱窗只容得下一页，其余只在商店里），每层货架上立一个小物品，数据取自下半部分的方块实体。位置与方块模型约定一致（模型像素；模型朝北、正面在
 * z 较小一侧；y 从下半方块底部算起）：货架顶面 y = 25.4（第 0 行，最上）到 7（第 4 行，最下）；第 0 / 1 / 2 列物品中心 x =
 * 12.33 / 9 / 5.67（正面朝北时第 0 列在观看者左边），z = 5.5。其他朝向绕方块中心旋转，与方块状态旋转模型的方式完全相同。
 */
public final class VendingMachineBlockEntityRenderer implements BlockEntityRenderer<VendingMachineBlockEntity> {
    private static final float[] SHELF_TOP = {25.4F, 20.8F, 16.2F, 11.6F, 7.0F};
    private static final float[] COLUMN_X = {12.33F, 9.0F, 5.67F};
    private static final float ITEM_Z = 5.5F;
    private static final float ITEM_HEIGHT = 3.5F;
    /** The FIXED transform draws an item or a block 8 px tall; scale that down to the shelf height. / FIXED 变换下物品或方块高 8 像素，再缩到货架高度。 */
    private static final float ITEM_SCALE = ITEM_HEIGHT / 8.0F;
    /** Items above this height (model pixels) take the light of the upper half. / 高于此高度（模型像素）的物品取上半部分的光照。 */
    private static final float UPPER_HALF = 16.0F;
    private static final int RENDER_DISTANCE = 32;

    private final ItemRenderer itemRenderer;

    public VendingMachineBlockEntityRenderer(BlockEntityRendererFactory.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(VendingMachineBlockEntity machine, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light, int overlay) {
        World world = machine.getWorld();
        BlockState state = machine.getCachedState();
        if (world == null || !state.contains(VendingMachineBlock.FACING)) {
            return;
        }
        List<VendingOffer> offers = machine.offers();
        Direction facing = state.get(VendingMachineBlock.FACING);
        BlockPos pos = machine.getPos();
        // The glass faces the viewer, so the light in front of each half is what the goods should show.
        // 玻璃朝向观看者，因此每一半正前方的光照才是货品应显示的亮度。
        int lowerLight = brighter(light, WorldRenderer.getLightmapCoordinates(world, pos.offset(facing)));
        int upperLight = brighter(WorldRenderer.getLightmapCoordinates(world, pos.up()),
                WorldRenderer.getLightmapCoordinates(world, pos.up().offset(facing)));

        matrices.push();
        matrices.translate(0.5F, 0.0F, 0.5F);
        // A blockstate "y" turns a model clockwise seen from above, i.e. by -y degrees about +Y (ModelRotation).
        // 方块状态的 "y" 从上往下看顺时针旋转模型，即绕 +Y 轴旋转 -y 度（同 ModelRotation）。
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-modelYRotation(facing)));
        matrices.translate(-0.5F, 0.0F, -0.5F);
        int seed = (int) pos.asLong();
        for (int slot = 0; slot < offers.size() && slot < VendingOffer.PAGE_SIZE; slot++) {
            VendingOffer offer = offers.get(slot);
            if (offer.isEmpty()) {
                continue;
            }
            int row = slot / VendingOffer.COLUMNS;
            int column = slot % VendingOffer.COLUMNS;
            float centreY = SHELF_TOP[row] + ITEM_HEIGHT / 2.0F;
            matrices.push();
            matrices.translate(COLUMN_X[column] / 16.0F, centreY / 16.0F, ITEM_Z / 16.0F);
            matrices.scale(ITEM_SCALE, ITEM_SCALE, ITEM_SCALE);
            // FIXED with no turn shows the item's face towards -z, as an item frame facing north does.
            // 不加旋转的 FIXED 让物品正面朝向 -z，与朝北的物品展示框相同。
            itemRenderer.renderItem(offer.stack(), ModelTransformationMode.FIXED,
                    SHELF_TOP[row] >= UPPER_HALF ? upperLight : lowerLight, OverlayTexture.DEFAULT_UV,
                    matrices, vertexConsumers, world, seed + slot);
            matrices.pop();
        }
        matrices.pop();
    }

    /** The blockstate's y rotation for each facing of a model whose front faces north. / 正面朝北的模型在各朝向下方块状态的 y 旋转。 */
    static int modelYRotation(Direction facing) {
        return switch (facing) {
            case EAST -> 90;
            case SOUTH -> 180;
            case WEST -> 270;
            default -> 0;
        };
    }

    private static int brighter(int a, int b) {
        return LightmapTextureManager.pack(
                Math.max(LightmapTextureManager.getBlockLightCoordinates(a), LightmapTextureManager.getBlockLightCoordinates(b)),
                Math.max(LightmapTextureManager.getSkyLightCoordinates(a), LightmapTextureManager.getSkyLightCoordinates(b)));
    }

    /**
     * The upper shelves stand in the block above, which may be in view while the lower block is not; drawing outside
     * the lower block's box keeps them from vanishing. Cheap, since the render distance is short.
     * 上层货架位于上方方块里，它可能在视野内而下方方块不在；允许在下方方块的范围外绘制，可避免它们消失。渲染距离较短，代价很小。
     */
    @Override
    public boolean rendersOutsideBoundingBox(VendingMachineBlockEntity machine) {
        return true;
    }

    @Override
    public int getRenderDistance() {
        return RENDER_DISTANCE;
    }
}
