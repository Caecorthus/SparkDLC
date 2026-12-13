/*
 * Port of StarRailExpress's org.agmas.noellesroles.content.block.scene.DustBlock,
 * licensed GPL-3.0 by its authors; original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. During a round the scene cleanup owns the
 * strokes (brush-less, exactly as the wiring owner specified) and writes the original dust
 * property; the block itself keeps the original brush interaction for every other context.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.util.Hand;
import net.minecraft.util.ItemActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * Scene dust: the {@code dust} integer 0..3 of the archive, a carpet-thin layer of three
 * pixels. A brush stroke drops it by one level with the brushing sound and particles, exactly
 * the original interaction; the round-time cleanup port writes the same property through its
 * own accounting, so both paths end at {@code dust=0} — a clean spot.
 * <p>
 * 场景尘土：归档的 dust 整数 0..3，3 像素厚的薄层。毛刷每刷一次降一级并伴刷扫音效与粒子，精确的
 * 原版交互；局内清扫移植经自己的记账写入同一属性，两条路径都终止于 dust=0——干净的点位。
 */
public class OriginalDustBlock extends Block {
    public static final IntProperty DUST = IntProperty.of("dust", 0, 3);

    private static final VoxelShape SHAPE = Block.createCuboidShape(0.0, 0.0, 0.0, 16.0, 3.0, 16.0);

    public OriginalDustBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(DUST, 3));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(DUST);
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    protected ItemActionResult onUseWithItem(ItemStack stack, BlockState state, World world, BlockPos pos,
            PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (!stack.isOf(Items.BRUSH)) {
            return ItemActionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (world.isClient) {
            return ItemActionResult.SUCCESS;
        }
        if (world instanceof ServerWorld serverWorld) {
            serverWorld.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, state),
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 10, 0.3, 0.3, 0.3, 0.05);
            serverWorld.playSound(null, pos, SoundEvents.ITEM_BRUSH_BRUSHING_GENERIC, SoundCategory.BLOCKS, 1.0F, 1.0F);
        }
        int dust = state.get(DUST);
        if (dust > 0) {
            world.setBlockState(pos, state.with(DUST, dust - 1), Block.NOTIFY_ALL);
        }
        return ItemActionResult.SUCCESS;
    }
}
