/*
 * Shared base of the fog and poison zone marker blocks, ported from StarRailExpress's
 * org.agmas.noellesroles FogZoneBlock/PoisonZoneBlock, licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;

/**
 * One {@code render_disappear} boolean, a full-block outline without collision, invisible
 * while the flag is on — the exact contract both zone markers share. The payload entity of
 * either zone is empty: every key the archive stores (besides id/x/y/z) is a runtime artifact
 * the original itself never persists.
 * <p>
 * 一个 render_disappear 布尔值、整格轮廓无碰撞、标记为真时隐形——两种区域标记共用的精确契约。
 * 两种区域的载荷实体均为空：归档存储的键（除 id/x/y/z 外）都是原作自身从不持久化的运行时产物。
 */
abstract class OriginalZoneBlock extends Block implements BlockEntityProvider {
    public static final BooleanProperty RENDER_DISAPPEAR = BooleanProperty.of("render_disappear");

    OriginalZoneBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(RENDER_DISAPPEAR, false));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(RENDER_DISAPPEAR);
    }

    @Override
    public BlockRenderType getRenderType(BlockState state) {
        return state.get(RENDER_DISAPPEAR) ? BlockRenderType.INVISIBLE : BlockRenderType.MODEL;
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return VoxelShapes.fullCube();
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return VoxelShapes.empty();
    }

    /** Empty payload carrier of one zone block, typed under its own historical id. / 区域方块的空载荷载体，以其历史 ID 定型。 */
    static class EmptyEntity extends BlockEntity {
        EmptyEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
            super(type, pos, state);
        }
    }
}
