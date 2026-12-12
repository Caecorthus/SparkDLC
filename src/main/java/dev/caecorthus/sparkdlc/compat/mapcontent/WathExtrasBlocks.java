/*
 * Independent implementations of the five WathExtras decoration blocks the attached maps use.
 * WathExtras is marked All Rights Reserved by its author: nothing of its code, textures or
 * models is copied here. These implementations are written from the observed map data alone
 * (stored state families) plus ordinary decoration behavior — own simple models and generated
 * textures, vanilla wool/metal materials.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * The five independent WathExtras decorations: the two striped carpets and the yellow moquette
 * are plain wool-material cubes without any state (exactly what the attachments store), the
 * service bell rings with a horizontal facing, and the riveted hull small panel is a thin
 * six-direction multipart plate. 五个独立实现的 WathExtras 装饰：两款条纹地毯与黄色短绒是无状态的
 * 羊毛质立方体（与附件存储完全一致），服务铃带水平朝向按响，铆接船体小面板是六向 multipart 的薄板。
 */
public final class WathExtrasBlocks {
    private WathExtrasBlocks() {
    }

    /** Stateless wool-material cube for the striped carpets and the yellow moquette. / 条纹地毯与黄色短绒的无状态羊毛立方体。 */
    public static final class DecorCube extends Block {
        public DecorCube(Settings settings) {
            super(settings);
        }
    }

    /**
     * Service bell: horizontal facing, a small dome shape, and a bell ring on use — the one
     * observable interaction of a counter bell. 服务铃：水平 facing、小型圆顶碰撞箱，使用即响铃——
     * 柜台铃唯一可观察的交互。
     */
    public static final class ServiceBell extends Block {
        private static final VoxelShape SHAPE = Block.createCuboidShape(4.0, 0.0, 4.0, 12.0, 7.0, 12.0);

        public ServiceBell(Settings settings) {
            super(settings);
            setDefaultState(getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.NORTH));
        }

        @Override
        public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
            return SHAPE;
        }

        @Override
        protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            builder.add(Properties.HORIZONTAL_FACING);
        }

        @Override
        public @Nullable BlockState getPlacementState(ItemPlacementContext ctx) {
            return getDefaultState().with(Properties.HORIZONTAL_FACING, ctx.getHorizontalPlayerFacing().getOpposite());
        }

        @Override
        protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
            if (!world.isClient) {
                world.playSound(null, pos, SoundEvents.BLOCK_BELL_USE, SoundCategory.BLOCKS, 2.0F, 1.0F);
            }
            return ActionResult.SUCCESS;
        }
    }

    /**
     * Riveted hull small panel: a 2-pixel plate that attaches to the clicked face, stacking
     * several plates into one block space — the six boolean properties the attachments store.
     * 铆接船体小面板：2 像素薄板附着在点击面上，同一格可叠多片——即附件存储的六个布尔属性。
     */
    public static final class RivetedHullSmallPanel extends Block {
        private static final VoxelShape DOWN_SHAPE = Block.createCuboidShape(0.0, 14.0, 0.0, 16.0, 16.0, 16.0);
        private static final VoxelShape UP_SHAPE = Block.createCuboidShape(0.0, 0.0, 0.0, 16.0, 2.0, 16.0);
        private static final VoxelShape NORTH_SHAPE = Block.createCuboidShape(0.0, 0.0, 14.0, 16.0, 16.0, 16.0);
        private static final VoxelShape SOUTH_SHAPE = Block.createCuboidShape(0.0, 0.0, 0.0, 16.0, 16.0, 2.0);
        private static final VoxelShape WEST_SHAPE = Block.createCuboidShape(14.0, 0.0, 0.0, 16.0, 16.0, 16.0);
        private static final VoxelShape EAST_SHAPE = Block.createCuboidShape(0.0, 0.0, 0.0, 2.0, 16.0, 16.0);

        public RivetedHullSmallPanel(Settings settings) {
            super(settings);
            BlockState state = getDefaultState();
            for (BooleanProperty face : FACES) {
                state = state.with(face, false);
            }
            setDefaultState(state);
        }

        static final BooleanProperty[] FACES = {
                Properties.DOWN, Properties.UP, Properties.NORTH, Properties.SOUTH, Properties.WEST, Properties.EAST
        };

        static BooleanProperty faceProperty(Direction direction) {
            return switch (direction) {
                case DOWN -> Properties.DOWN;
                case UP -> Properties.UP;
                case NORTH -> Properties.NORTH;
                case SOUTH -> Properties.SOUTH;
                case WEST -> Properties.WEST;
                case EAST -> Properties.EAST;
            };
        }

        @Override
        protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            builder.add(Properties.DOWN, Properties.UP, Properties.NORTH, Properties.SOUTH, Properties.WEST, Properties.EAST);
        }

        @Override
        public @Nullable BlockState getPlacementState(ItemPlacementContext ctx) {
            BlockState existing = ctx.getWorld().getBlockState(ctx.getBlockPos());
            Direction face = ctx.getSide();
            if (existing.getBlock() instanceof RivetedHullSmallPanel) {
                return existing.with(faceProperty(face), true);
            }
            return getDefaultState().with(faceProperty(face), true);
        }

        @Override
        protected boolean canReplace(BlockState state, ItemPlacementContext context) {
            if (context.getStack().isOf(asItem()) && !state.get(faceProperty(context.getSide()))) {
                return true;
            }
            return super.canReplace(state, context);
        }

        @Override
        public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
            VoxelShape shape = VoxelShapes.empty();
            if (state.get(Properties.DOWN)) shape = VoxelShapes.union(shape, DOWN_SHAPE);
            if (state.get(Properties.UP)) shape = VoxelShapes.union(shape, UP_SHAPE);
            if (state.get(Properties.NORTH)) shape = VoxelShapes.union(shape, NORTH_SHAPE);
            if (state.get(Properties.SOUTH)) shape = VoxelShapes.union(shape, SOUTH_SHAPE);
            if (state.get(Properties.WEST)) shape = VoxelShapes.union(shape, WEST_SHAPE);
            if (state.get(Properties.EAST)) shape = VoxelShapes.union(shape, EAST_SHAPE);
            return shape.isEmpty() ? UP_SHAPE : shape;
        }
    }
}
