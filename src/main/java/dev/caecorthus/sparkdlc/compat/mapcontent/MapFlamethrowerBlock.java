/*
 * Behavioral port of StarRailExpress's org.agmas.noellesroles.content.block.scene.FlamethrowerBlock
 * and FlamethrowerBlockEntity, licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The original's sabotage-event overdrive has no
 * counterpart framework here; the periodic burst cycle and the redstone-level control are fully live,
 * and burning kills go through Wathe's killPlayer with the flamethrower death reason.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Flamethrower trap: horizontal {@code facing} plus {@code powered}. With redstone power the
 * level itself controls the flame; without it the nozzle fires in a 100-tick cycle, 30 ticks on.
 * Players inside the five-block flame cone burn and die of {@code sparkdlc:flamethrower_burned}
 * (the original's custom death reason id, kept under the sparkdlc namespace because Wathe's
 * death reason table is closed).
 * <p>
 * 喷火机关：水平 facing 加 powered。有红石信号时电平直接控制喷火；无信号时按 100 tick 周期喷射 30 tick。
 * 处于五格火焰锥内的玩家被点燃并死于 sparkdlc:flamethrower_burned（原作自定义死因 ID，因 Wathe 死因表封闭
 * 而置于 sparkdlc 命名空间下）。
 */
public class MapFlamethrowerBlock extends Block implements BlockEntityProvider {
    /** Burst cycle and burn window of the original. / 原作的喷射周期与燃烧窗口。 */
    public static final int CYCLE = 100;
    public static final int BURST = 30;
    public static final int RANGE = 5;

    public MapFlamethrowerBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState()
                .with(Properties.HORIZONTAL_FACING, Direction.NORTH)
                .with(Properties.POWERED, false));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(Properties.HORIZONTAL_FACING, Properties.POWERED);
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        return getDefaultState().with(Properties.HORIZONTAL_FACING, ctx.getHorizontalPlayerFacing());
    }

    @Override
    protected void neighborUpdate(BlockState state, World world, BlockPos pos, Block sourceBlock, BlockPos sourcePos,
            boolean notify) {
        if (!world.isClient) {
            boolean powered = world.isReceivingRedstonePower(pos);
            if (powered != state.get(Properties.POWERED)) {
                world.setBlockState(pos, state.with(Properties.POWERED, powered), Block.NOTIFY_ALL);
            }
        }
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return MapContentBlocks.emptyPayloadEntity(MapContentBlocks.FLAMETHROWER, pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(World world, BlockState state,
            BlockEntityType<T> type) {
        if (world.isClient || type != MapContentBlocks.entityType(MapContentBlocks.FLAMETHROWER)) {
            return null;
        }
        return (w, p, s, entity) -> serverTick((ServerWorld) w, p, s);
    }

    private static void serverTick(ServerWorld world, BlockPos pos, BlockState state) {
        Direction dir = state.get(Properties.HORIZONTAL_FACING);
        boolean powered = state.get(Properties.POWERED);
        long phase = world.getTime() % CYCLE;
        boolean firing = powered ? world.isReceivingRedstonePower(pos) : phase < BURST;

        if (world.getTime() % 2 == 0) {
            world.spawnParticles(ParticleTypes.SMALL_FLAME,
                    pos.getX() + 0.5 + dir.getOffsetX() * 0.5, pos.getY() + 0.5, pos.getZ() + 0.5 + dir.getOffsetZ() * 0.5,
                    1, 0.05, 0.05, 0.05, 0.0);
        }
        if (!firing) {
            return;
        }

        double mid = (RANGE + 1) * 0.5;
        double beamX = pos.getX() + 0.5 + dir.getOffsetX() * mid;
        double beamZ = pos.getZ() + 0.5 + dir.getOffsetZ() * mid;
        double beamY = pos.getY() + 0.5;
        double spreadX = Math.abs(dir.getOffsetX()) * mid * 0.5 + 0.35;
        double spreadZ = Math.abs(dir.getOffsetZ()) * mid * 0.5 + 0.35;
        world.spawnParticles(ParticleTypes.FLAME, beamX, beamY, beamZ, RANGE * 3, spreadX, 0.25, spreadZ, 0.02);
        world.spawnParticles(ParticleTypes.LAVA, beamX, beamY, beamZ, RANGE, spreadX, 0.25, spreadZ, 0.0);
        if (world.getTime() % 8 == 0) {
            world.playSound(null, pos, SoundEvents.BLOCK_FIRE_AMBIENT, SoundCategory.BLOCKS, 1.0F, 0.8F);
        }

        Box flame = flameBox(pos, dir);
        List<ServerPlayerEntity> victims = world.getEntitiesByClass(ServerPlayerEntity.class, flame,
                p -> p.isAlive() && !p.isCreative() && !p.isSpectator());
        for (ServerPlayerEntity victim : victims) {
            victim.setFireTicks(80);
            MapHazardStrike.strike(victim, true, null, MapContentBlocks.DEATH_FLAMETHROWER, true);
        }
    }

    private static Box flameBox(BlockPos pos, Direction dir) {
        return new Box(pos).stretch(dir.getOffsetX() * RANGE, 0, dir.getOffsetZ() * RANGE)
                .union(new Box(pos.offset(dir, RANGE)));
    }
}
