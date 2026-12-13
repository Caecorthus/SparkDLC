package dev.caecorthus.sparkdlc.compat.mapcontent;

import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.block.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/** Map fixtures adapted from Wathe-Extended and wathe-extra-items-1.21.1 (see THIRD_PARTY_NOTICES). */
class LinkedAudioBlock extends Block {
    private static final VoxelShape NS = createCuboidShape(3, 0, 2, 13, 4, 14);
    private static final VoxelShape EW = createCuboidShape(2, 0, 3, 14, 4, 13);

    LinkedAudioBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.NORTH));
    }

    @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(Properties.HORIZONTAL_FACING);
    }

    @Override public BlockState getPlacementState(ItemPlacementContext context) {
        return getDefaultState().with(Properties.HORIZONTAL_FACING, context.getHorizontalPlayerFacing());
    }

    @Override protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return state.get(Properties.HORIZONTAL_FACING).getAxis() == Direction.Axis.X ? EW : NS;
    }

    static final class Radio extends LinkedAudioBlock {
        private static final BooleanProperty ON = BooleanProperty.of("on");
        private static final VoxelShape BASE = createCuboidShape(1, 0, 3, 15, 8, 13);

        Radio(Settings settings) {
            super(settings);
            setDefaultState(getDefaultState().with(ON, false));
        }

        @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            super.appendProperties(builder);
            builder.add(ON);
        }

        @Override public BlockState getPlacementState(ItemPlacementContext context) {
            return getDefaultState().with(Properties.HORIZONTAL_FACING, context.getHorizontalPlayerFacing().getOpposite());
        }

        @Override protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
            return BASE;
        }

        @Override protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
            if (!world.isClient && !player.isCreative() && !player.isSpectator() && GameFunctions.isPlayerPlayingAndAlive(player)) {
                world.setBlockState(pos, state.cycle(ON), Block.NOTIFY_ALL);
                player.sendMessage(Text.translatable("block.watheextraitems.radio").append(": ")
                        .append(Text.translatable(state.get(ON) ? "options.off" : "options.on")), true);
            }
            return ActionResult.SUCCESS;
        }
    }
}
