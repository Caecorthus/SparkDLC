package dev.caecorthus.sparkdlc.role.neutral.newyearpig;

import dev.caecorthus.sparkdlc.role.civilian.attendant.DoorLogService;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartyAnimalRules;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.nav.NavBlocks;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.nav.TrainNavGrid;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.nav.TrainPathfinder;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.nav.WorldNavBlocks;
import dev.doctor4t.wathe.block.SmallDoorBlock;
import dev.doctor4t.wathe.block_entity.SmallDoorBlockEntity;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import net.minecraft.block.BlockState;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Steers before playerTick; vanilla resolves real wall, floor and stair collisions. / 在玩家刻之前转向，由原版处理墙壁、地面和楼梯碰撞。 */
final class NewYearPigPath {
    private static final int SEARCH_CELLS = 1024;
    private static final int STUCK_TICKS = 20;
    private static final int HOLD_DOOR_TICKS = 2 * 20;
    private static final double PLAYER_BASE_SPEED = 0.1D;
    private static final double ARRIVAL_BLOCKS = 0.06D;
    private @Nullable BlockPos goal;
    private TrainNavGrid grid;
    private List<Long> route = List.of();
    private int index;
    private int stepTicks;
    private boolean retried;

    void stop(ServerPlayerEntity pig) {
        goal = null;
        route = List.of();
        if (pig.isSprinting()) {
            pig.setSprinting(false);
        }
        pig.setVelocity(0.0D, pig.getVelocity().y, 0.0D);
    }

    boolean move(ServerPlayerEntity pig, BlockPos target, boolean flee) {
        if (!target.equals(goal)) {
            goal = target.toImmutable();
            retried = false;
            plan(pig, target);
        } else if (++stepTicks > STUCK_TICKS) {
            if (retried) {
                return false;
            }
            retried = true;
            plan(pig, target);
        }
        while (index < route.size()) {
            long cell = route.get(index);
            double dx = TrainNavGrid.x(cell) + 0.5D - pig.getX();
            double dz = TrainNavGrid.z(cell) + 0.5D - pig.getZ();
            double dy = grid.floor(cell) - pig.getY();
            double distance = Math.hypot(dx, dz);
            if (distance > ARRIVAL_BLOCKS || Math.abs(dy) > ARRIVAL_BLOCKS) {
                openDoor(pig, pig.getBlockPos());
                openDoor(pig, BlockPos.fromLong(cell));
                steer(pig, dx, dy, dz, distance, flee);
                return true;
            }
            index++;
            stepTicks = 0;
        }
        // A bounded search can finish at a closer cell. Continue from there, never loop on the same one.
        // 有界搜索可能只走到更近的格子。从该处继续寻路，不能在同一格反复重试。
        stop(pig);
        return pig.getBlockPos().equals(target) || index > 1;
    }

    private void plan(ServerPlayerEntity pig, BlockPos target) {
        ServerWorld world = pig.getServerWorld();
        Box area = MapVariablesWorldComponent.KEY.get(world).getPlayArea();
        grid = new TrainNavGrid(new Climbables(world, new WorldNavBlocks(world)),
                MathHelper.floor(area.minX), MathHelper.floor(area.minY), MathHelper.floor(area.minZ),
                MathHelper.floor(area.maxX), MathHelper.floor(area.maxY), MathHelper.floor(area.maxZ),
                new TrainNavGrid.Body(pig.getWidth() / 2.0D, pig.getHeight(), pig.getStepHeight()));
        long start = grid.snap(pig.getX(), pig.getY(), pig.getZ());
        long end = grid.snap(target.getX() + 0.5D, target.getY(), target.getZ() + 0.5D);
        route = TrainPathfinder.path(grid, start, end, SEARCH_CELLS);
        index = 0;
        stepTicks = 0;
    }

    private void steer(ServerPlayerEntity pig, double dx, double dy, double dz, double distance, boolean flee) {
        if (pig.isSprinting() != flee) {
            pig.setSprinting(flee);
        }
        if (distance > ARRIVAL_BLOCKS) {
            float yaw = (float) (Math.atan2(-dx, dz) * MathHelper.DEGREES_PER_RADIAN);
            pig.setYaw(yaw);
            pig.setHeadYaw(yaw);
            pig.setPitch(0.0F);
        }
        double speed = PartyAnimalRules.WALK_BLOCKS_PER_TICK * pig.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED)
                / PLAYER_BASE_SPEED;
        double scale = distance > speed ? speed / distance : 1.0D;
        double vertical = pig.getVelocity().y;
        // Hold height until both feet are over the lip of the ladder, even just above the top rung.
        // 离开梯子时，越过顶端横档后也要保持高度，直到双脚都踏上平台。
        if (onLadder(route.get(index)) || index > 0 && onLadder(route.get(index - 1))) {
            double climb = PartyAnimalRules.CLIMB_BLOCKS_PER_TICK;
            vertical = Math.abs(dy) <= climb + ARRIVAL_BLOCKS ? dy : Math.copySign(climb, dy);
        }
        pig.setVelocity(dx * scale, vertical, dz * scale);
    }

    private boolean onLadder(long cell) {
        return grid.isLadder(cell) || grid.isLadder(TrainNavGrid.x(cell), TrainNavGrid.y(cell) - 1, TrainNavGrid.z(cell));
    }

    private static void openDoor(ServerPlayerEntity pig, BlockPos pos) {
        ServerWorld world = pig.getServerWorld();
        BlockState state = world.getBlockState(pos);
        // Bypass the Conductor's use lock only here; its world-wide hold still runs and can shut the door behind us.
        // 只有年猪开门时绕过列车长的交互锁；全图控制仍照常生效，在年猪身后重新关门。
        if (!WorldNavBlocks.isDoor(state)) {
            return;
        }
        if (state.getBlock() instanceof DoorBlock door && !state.get(DoorBlock.OPEN)) {
            door.setOpen(pig, world, state, pos, true);
        } else if (state.getBlock() instanceof SmallDoorBlock) {
            // Train doors are SmallDoorBlocks too. Never spend a key or alter the lock or jam.
            // 列车门也属于 SmallDoorBlock。不耗钥匙，不改变门锁和卡门状态。
            BlockPos lower = state.get(SmallDoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos : pos.down();
            if (world.getBlockEntity(lower) instanceof SmallDoorBlockEntity door && !door.isBlasted()) {
                if (!door.isOpen()) {
                    SmallDoorBlock.toggleDoor(world.getBlockState(lower), world, door, lower);
                    if (door.isOpen()) {
                        DoorLogService.recordForced(world, lower);
                    }
                }
                if (door.isOpen() && door.getCloseCountdown() < HOLD_DOOR_TICKS) {
                    door.setCloseCountdown(HOLD_DOOR_TICKS);
                }
            }
        }
    }

    /** Only this NPC also plans on vines and other vanilla climbables. / 仅年猪还会沿藤蔓等原版可攀爬方块规划路线。 */
    private record Climbables(ServerWorld world, WorldNavBlocks blocks) implements NavBlocks {
        @Override
        public double[][] boxes(int x, int y, int z) {
            return blocks.boxes(x, y, z);
        }

        @Override
        public int flags(int x, int y, int z) {
            int flags = blocks.flags(x, y, z);
            if ((flags & FLAG_LADDER) == 0 && isLoaded(x, z)
                    && world.getBlockState(new BlockPos(x, y, z)).isIn(BlockTags.CLIMBABLE)) {
                flags |= FLAG_LADDER;
            }
            return flags;
        }

        @Override
        public boolean isLoaded(int x, int z) {
            return blocks.isLoaded(x, z);
        }
    }
}
