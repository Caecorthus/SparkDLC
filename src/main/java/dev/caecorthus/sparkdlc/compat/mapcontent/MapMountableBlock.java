/*
 * Behavioral port of StarRailExpress's io.wifi.starrailexpress.content.block.MountableBlock and
 * HorizontalFacingMountableBlock, licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC, using the mapcontent seat entity and
 * without the original's gameplay-extension event hooks (no role framework here).
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Base of the mountable map props (the light toilet today): a right-click within arm's reach
 * spawns the invisible seat entity and mounts the player, unless they sneak, hold another
 * mountable block, or the seat is taken. The facing-rotated sit position mirrors the original's
 * north-referenced offsets. 可乘坐地图道具的基类（当前是亮马桶）：伸手可及处右键生成隐形座位实体
 * 并骑乘，除非玩家潜行、手持另一可乘坐方块或座位被占。按朝向旋转的乘坐位置镜像原作以北为基准的偏移。
 */
public abstract class MapMountableBlock extends Block {
    public MapMountableBlock(Settings settings) {
        super(settings);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        double radius = 1;
        if (!player.isSneaking()
                && (player.getPos().subtract(Vec3d.ofCenter(pos)).length() <= 1.4f
                        || player.getPos().add(0, 1d, 0).subtract(Vec3d.ofCenter(pos)).length() <= 1.4f)
                && !(player.getMainHandStack().getItem() instanceof BlockItem blockItem
                        && blockItem.getBlock() instanceof MapMountableBlock)
                && world.getEntitiesByClass(MapSeatEntity.class,
                        Box.of(Vec3d.ofCenter(pos), radius, radius, radius), Entity -> Entity.isAlive()).isEmpty()) {
            if (world.isClient) {
                return ActionResult.SUCCESS;
            }
            if (player.getVehicle() != null) {
                return ActionResult.FAIL;
            }
            MapSeatEntity seatEntity = MapSeatEntity.TYPE.create(world);
            if (seatEntity == null) {
                return ActionResult.PASS;
            }
            Vec3d sitPos = this.getSitPos(world, state, pos);
            Vec3d seat = Vec3d.ofBottomCenter(pos).add(sitPos);
            seatEntity.refreshPositionAndAngles(seat.x, seat.y, seat.z, 0, 0);
            seatEntity.setSeatPos(pos);
            world.spawnEntity(seatEntity);
            player.startRiding(seatEntity);
            return ActionResult.SUCCESS;
        }
        return ActionResult.PASS;
    }

    public Vec3d getSitPos(World world, BlockState state, BlockPos pos) {
        Vec3d sitPos = this.getNorthFacingSitPos(world, state, pos);
        if (!state.contains(Properties.HORIZONTAL_FACING)) {
            return sitPos;
        }
        return switch (state.get(Properties.HORIZONTAL_FACING)) {
            case EAST -> new Vec3d(sitPos.z, sitPos.y, 1 - sitPos.x);
            case SOUTH -> new Vec3d(1 - sitPos.x, sitPos.y, 1 - sitPos.z);
            case WEST -> new Vec3d(1 - sitPos.z, sitPos.y, sitPos.x);
            default -> sitPos;
        };
    }

    public abstract Vec3d getNorthFacingSitPos(World world, BlockState state, BlockPos pos);

    @Override
    public @Nullable BlockState getPlacementState(ItemPlacementContext ctx) {
        return getDefaultState().with(Properties.HORIZONTAL_FACING, ctx.getHorizontalPlayerFacing().getOpposite());
    }
}
