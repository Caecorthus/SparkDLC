/*
 * Behavioral port of StarRailExpress's io.wifi.starrailexpress.content.block.SecurityMonitorBlock
 * (old trainmurdermystery content lineage), licensed GPL-3.0 by its authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The spectator camera view of the original
 * was bound to its monitoring-terminal item and role framework, which the DLC deliberately does
 * not carry; what remains live here is the persisted camera binding table and a cycling readout
 * of every bound camera with its live facing, plus creative bind/unbind through the camera tip.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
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

import java.util.List;

/**
 * The old-TMM security monitor console: horizontal {@code facing} and a persisted list of bound
 * camera positions ({@code CameraPositions} with {@code Size} plus {@code Pos_<i>} int triples).
 * Using it steps through the bound cameras and reports each one's position and live facing;
 * sneak-using clears the binding table in creative. Binding a camera is done by sneak-using the
 * camera itself in creative, which links it to the nearest monitor within sixteen blocks.
 * <p>
 * 旧 TMM 监控台：水平 facing 与持久化的摄像头绑定表（CameraPositions，Size 加 Pos_<i> int 三元组）。
 * 右键逐个轮播已绑定摄像头并报告其位置与实时朝向；创造模式潜行右键清空绑定表。绑定摄像头的方式是
 * 在创造模式潜行右键摄像头本身，它会接入十六格内最近的监控台。
 */
public class MapSecurityMonitorBlock extends Block implements BlockEntityProvider {
    private static final VoxelShape SHAPE = Block.createCuboidShape(0.0, 0.0, 0.0, 16.0, 12.0, 16.0);
    private static final int BIND_RANGE = 16;

    public MapSecurityMonitorBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.NORTH));
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        return getDefaultState().with(Properties.HORIZONTAL_FACING, ctx.getHorizontalPlayerFacing().getOpposite());
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(Properties.HORIZONTAL_FACING);
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new MapSecurityMonitorBlockEntity(pos, state);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (world.isClient) {
            return ActionResult.SUCCESS;
        }
        if (!(world.getBlockEntity(pos) instanceof MapSecurityMonitorBlockEntity monitor)) {
            return ActionResult.PASS;
        }
        if (!(player instanceof net.minecraft.server.network.ServerPlayerEntity serverPlayer)) {
            return ActionResult.SUCCESS;
        }
        if (player.isSneaking() && player.isCreative() && !MapSecurityMonitorViewing.isViewing(serverPlayer)) {
            monitor.clearCameraPositions();
            player.sendMessage(Text.translatable("block.trainmurdermystery.security_monitor.cleared")
                    .formatted(Formatting.GRAY), true);
            return ActionResult.SUCCESS;
        }
        // While watching, the console itself does nothing more — right-clicks anywhere cycle and
        // the sneak-hold exit runs on the server tick. 观看中控制台本身不再响应——任意处右键循环切换，
        // 按住潜行的退出在服务端 tick 上运行。
        if (MapSecurityMonitorViewing.isViewing(serverPlayer)) {
            return ActionResult.SUCCESS;
        }
        List<BlockPos> cameras = monitor.getCameraPositions();
        if (cameras.isEmpty()) {
            player.sendMessage(Text.translatable("block.trainmurdermystery.security_monitor.empty")
                    .formatted(Formatting.YELLOW), true);
            return ActionResult.SUCCESS;
        }
        MapSecurityMonitorViewing.enter(serverPlayer, pos, monitor);
        return ActionResult.SUCCESS;
    }

    /**
     * Binds {@code cameraPos} to the nearest monitor within {@value #BIND_RANGE} blocks of it.
     * Returns the monitor position when one accepted the camera. 将摄像头绑定到其十六格内最近的监控台；
     * 有监控台接受时返回其位置。
     */
    public static @Nullable BlockPos bindCamera(World world, BlockPos cameraPos) {
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.iterate(cameraPos.add(-BIND_RANGE, -BIND_RANGE, -BIND_RANGE),
                cameraPos.add(BIND_RANGE, BIND_RANGE, BIND_RANGE))) {
            if (world.getBlockEntity(pos) instanceof MapSecurityMonitorBlockEntity monitor) {
                double distance = pos.getSquaredDistance(cameraPos);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = pos.toImmutable();
                }
            }
        }
        if (best != null && world.getBlockEntity(best) instanceof MapSecurityMonitorBlockEntity monitor) {
            monitor.addCameraPosition(cameraPos);
            return best;
        }
        return null;
    }
}
