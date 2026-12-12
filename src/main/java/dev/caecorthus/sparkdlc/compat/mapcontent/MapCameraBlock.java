/*
 * Behavioral port of StarRailExpress's io.wifi.starrailexpress.content.block.CameraBlock (old
 * trainmurdermystery content lineage), licensed GPL-3.0 by its authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The role-gated module installers of the
 * original have no framework here; the persisted module flags and the broken countdown are kept
 * fully live, and creative players read the camera status on use like the original tip.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * The old-TMM security camera: horizontal {@code facing}, one small post shape, and a ticking
 * block entity persisting its broken timer plus the three module flags. Right-clicking in
 * creative reports the position and the remaining broken seconds, like the original.
 * <p>
 * 旧 TMM 安防摄像头：水平 facing、小型立柱碰撞箱，带 tick 的方块实体持久化失灵计时与三个模块标记。
 * 创造模式右键会报告位置与剩余失灵秒数，与原作一致。
 */
public class MapCameraBlock extends Block implements BlockEntityProvider {
    private static final VoxelShape SHAPE = Block.createCuboidShape(5.0, 0.0, 5.0, 11.0, 10.0, 11.0);

    public MapCameraBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.NORTH));
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        return getDefaultState().with(Properties.HORIZONTAL_FACING, ctx.getHorizontalPlayerFacing());
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(Properties.HORIZONTAL_FACING);
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new MapCameraBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(World world, BlockState state,
            BlockEntityType<T> type) {
        return type == MapContentBlocks.cameraEntityType() ? (w, p, s, entity) -> MapCameraBlockEntity.tick(w, p, s,
                (MapCameraBlockEntity) entity) : null;
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (player.isCreative()) {
            if (!world.isClient) {
                sendTip(player, world, pos);
            }
            return ActionResult.SUCCESS;
        }
        return ActionResult.PASS;
    }

    private static void sendTip(PlayerEntity player, World world, BlockPos pos) {
        if (world.getBlockEntity(pos) instanceof MapCameraBlockEntity camera) {
            player.sendMessage(Text.translatable("block.trainmurdermystery.camera.click_tip",
                    pos.getX() + " " + pos.getY() + " " + pos.getZ(), camera.brokenTime() / 20)
                    .formatted(Formatting.YELLOW), true);
        }
    }
}
