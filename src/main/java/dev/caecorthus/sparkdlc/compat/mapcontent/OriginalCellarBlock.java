/*
 * Port of StarRailExpress's org.agmas.noellesroles.content.block.scene.CellarBlock,
 * licensed GPL-3.0 by its authors; original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The cellar hatch is passive outside a
 * live round: opening is owned by the scene devices, which write the original open/locked
 * properties. The block itself keeps the exact original state family and trapdoor geometry
 * and the original timing through scheduled ticks.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * Cellar hatch: {@code open} plus {@code locked}, exactly the stored state family. Closed it is
 * a trapdoor-thick floor plate (3 pixels); open it is a hole. A right click opens it unless the
 * cooldown lock is on; twenty ticks later the hatch swings shut and locks for a hundred ticks —
 * the original timing, driven by the block's own scheduled ticks so it behaves the same inside
 * and outside a round.
 * <p>
 * 地窖舱门：open 加 locked，精确的存储状态族。关闭时是活板门厚（3 像素）的地板盖板；打开时是一个洞。
 * 右键开门，冷却锁定时拒绝；20 tick 后舱门自动关闭并锁定 100 tick——原版时序，由方块自身的计划 tick
 * 驱动，因此局内局外行为一致。
 */
public class OriginalCellarBlock extends Block {
    public static final BooleanProperty OPEN = BooleanProperty.of("open");
    public static final BooleanProperty LOCKED = BooleanProperty.of("locked");

    /** Ticks before an open hatch closes itself. / 舱门打开后自动关闭的 tick 数。 */
    public static final int CLOSE_DELAY = 20;
    /** Ticks the hatch stays locked after closing. / 关闭后无法再次打开的冷却 tick 数。 */
    public static final int COOLDOWN = 100;

    private static final VoxelShape TRAPDOOR_SHAPE = Block.createCuboidShape(0.0, 0.0, 0.0, 16.0, 3.0, 16.0);

    public OriginalCellarBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(OPEN, false).with(LOCKED, false));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(OPEN, LOCKED);
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return state.get(OPEN) ? VoxelShapes.empty() : TRAPDOOR_SHAPE;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return state.get(OPEN) ? VoxelShapes.empty() : TRAPDOOR_SHAPE;
    }

    /**
     * Opens the hatch on the original terms, or rejects the click while locked; in both cases
     * the interaction is consumed exactly like the original, which never passes the click to
     * anything underneath. Called by the scene devices during a round; the block itself also
     * answers direct uses the same way. 按原版条件打开舱门，锁定时拒绝；两种情形都与原版一致消耗
     * 交互，绝不把点击传给下方任何东西。局内由场景设备调用；方块自身也以同样方式响应直接使用。
     */
    public boolean tryOpen(World world, BlockPos pos, BlockState state) {
        if (state.get(OPEN)) {
            return true;
        }
        if (state.get(LOCKED)) {
            world.playSound(null, pos, SoundEvents.BLOCK_WOODEN_TRAPDOOR_CLOSE, SoundCategory.BLOCKS, 0.4F, 0.6F);
            return true;
        }
        world.setBlockState(pos, state.with(OPEN, true), Block.NOTIFY_ALL);
        world.playSound(null, pos, SoundEvents.BLOCK_WOODEN_TRAPDOOR_OPEN, SoundCategory.BLOCKS, 0.9F, 0.9F);
        if (world instanceof ServerWorld serverWorld) {
            serverWorld.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, state),
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 12, 0.3, 0.1, 0.3, 0.05);
            serverWorld.scheduleBlockTick(pos, this, CLOSE_DELAY);
        }
        return true;
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos,
            net.minecraft.entity.player.PlayerEntity player, BlockHitResult hit) {
        tryOpen(world, pos, state);
        return ActionResult.SUCCESS;
    }

    @Override
    protected void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        if (state.get(OPEN)) {
            // Auto-close and lock. / 自动关闭并上锁。
            world.setBlockState(pos, state.with(OPEN, false).with(LOCKED, true), Block.NOTIFY_ALL);
            world.playSound(null, pos, SoundEvents.BLOCK_WOODEN_TRAPDOOR_CLOSE, SoundCategory.BLOCKS, 0.9F, 1.0F);
            world.scheduleBlockTick(pos, this, COOLDOWN);
        } else if (state.get(LOCKED)) {
            world.setBlockState(pos, state.with(LOCKED, false), Block.NOTIFY_ALL);
        }
    }
}
