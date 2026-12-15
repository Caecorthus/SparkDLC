/*
 * Port of StarRailExpress's org.agmas.noellesroles.content.block.scene.SceneGateBlock and
 * SceneGateBlockEntity, licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The opening and closing logic — sabotage
 * or redstone driving the gate down every ten ticks — is owned by the scene devices of a live
 * round, which write the original closed property; the block keeps the exact original state
 * family, geometry and rendering contract.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import org.jetbrains.annotations.Nullable;

/**
 * Scene gate: the single {@code closed} property of the archive. Open it is invisible and
 * walk-through; closed it renders as a solid full cube. Nothing on the block itself reacts to
 * redstone — in the original that was the block entity's server ticker, whose port lives in the
 * scene devices — so an old round's residue can never move the template.
 * <p>
 * 场景闸门：归档的唯一 closed 属性。开启时隐形且可穿过；关闭时渲染为实心整格。方块自身不响应红石——
 * 原作中那是方块实体服务端 ticker 的职责，其移植在场景设备中——因此旧局的残留绝不可能改动模板。
 */
public class OriginalSceneGateBlock extends Block implements BlockEntityProvider {
    public static final BooleanProperty CLOSED = BooleanProperty.of("closed");

    public OriginalSceneGateBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(CLOSED, false));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(CLOSED);
    }

    @Override
    public BlockRenderType getRenderType(BlockState state) {
        return state.get(CLOSED) ? BlockRenderType.MODEL : BlockRenderType.INVISIBLE;
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return state.get(CLOSED) ? VoxelShapes.fullCube() : VoxelShapes.empty();
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return state.get(CLOSED) ? VoxelShapes.fullCube() : VoxelShapes.empty();
    }

    @Override
    public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    /** Empty payload under {@code noellesroles:scene_gate}. / noellesroles:scene_gate 下的空载荷。 */
    public static class Entity extends BlockEntity {
        public Entity(BlockPos pos, BlockState state) {
            super(OriginalSceneBlocks.entityType(OriginalSceneBlocks.NR, OriginalSceneBlocks.SCENE_GATE), pos, state);
        }
    }
}
