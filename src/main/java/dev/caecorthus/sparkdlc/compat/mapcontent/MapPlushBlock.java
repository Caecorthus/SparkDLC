/*
 * Behavioral port of StarRailExpress's org.agmas.noellesroles.content.block.SREPlushBlock,
 * licensed GPL-3.0 by its authors; original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC on top of ratatouille's PlushBlock base
 * (the same base SRE itself extends), keeping the historical state family (horizontal facing +
 * waterlogged) and the squash interaction contract of the attachments.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import dev.doctor4t.ratatouille.block.PlushBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * One shared plush for every named plush id: horizontal {@code facing} plus {@code waterlogged},
 * a {@link MapPlushBlockEntity} persisting {@code squash} (and the optional custom-player
 * {@code profile} compound the attachments store). Right-clicking squishes it by one and plays
 * the squish sound at a pitch the note block underneath can steer, stepping on it after a fall
 * squishes the same way, attacking it squishes hardest — exactly the SRE interaction contract,
 * with a vanilla sound standing in for the unlicensed custom voice files.
 * <p>
 * 所有具名玩偶共用的玩偶方块：水平 facing 加 waterlogged，方块实体持久化 squash（以及附件存储的可选
 * 自定义玩家 profile 复合）。右键压缩 1 格并播放挤压音（音高受下方音符盒操纵），坠落踩上同样压缩，攻击压缩
 * 最狠——精确沿袭 SRE 交互契约，以原版音效替代未授权的自定义语音文件。
 */
public class MapPlushBlock extends PlushBlock {
    private static final VoxelShape SHAPE = Block.createCuboidShape(3.0, 0.0, 3.0, 13.0, 15.0, 13.0);

    public MapPlushBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(Properties.WATERLOGGED, false));
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (!world.isClient) {
            triggerPlush(world, pos);
        }
        return ActionResult.SUCCESS;
    }

    public void triggerPlush(World world, BlockPos pos) {
        Vec3d mid = Vec3d.ofCenter(pos);
        float pitch = 0.8F + world.random.nextFloat() * 0.4F;
        BlockState below = world.getBlockState(pos.down());
        if (below.contains(Properties.NOTE)) {
            pitch = (float) Math.pow(2.0, (below.get(Properties.NOTE) - 12) / 12.0);
        }
        world.playSound(null, mid.x, mid.y, mid.z, SoundEvents.ENTITY_SLIME_SQUISH_SMALL,
                SoundCategory.BLOCKS, 1.0F, pitch);
        if (world.getBlockEntity(pos) instanceof MapPlushBlockEntity plush) {
            plush.squish(1);
        }
    }

    @Override
    public void onSteppedOn(World world, BlockPos pos, BlockState state, Entity entity) {
        super.onSteppedOn(world, pos, state, entity);
        if (!world.isClient && entity instanceof PlayerEntity player && player.fallDistance > 0.1F) {
            triggerPlush(world, pos);
        }
    }

    @Override
    public void onBlockBreakStart(BlockState state, World world, BlockPos pos, PlayerEntity player) {
        if (!world.isClient && world.getBlockEntity(pos) instanceof MapPlushBlockEntity plush) {
            plush.squish(24);
        }
    }

    @Override
    protected void spawnBreakParticles(World world, PlayerEntity player, BlockPos pos, BlockState state) {
        if (world.getBlockEntity(pos) instanceof MapPlushBlockEntity plush) {
            plush.squish(4);
        }
        super.spawnBreakParticles(world, player, pos, state);
    }

    /** The own-model entity renderer animates the synchronized squash around the plush's base. */
    @Override
    public net.minecraft.block.BlockRenderType getRenderType(BlockState state) {
        return net.minecraft.block.BlockRenderType.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    public boolean hasSidedTransparency(BlockState state) {
        return true;
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(World world, BlockState state,
            BlockEntityType<T> type) {
        return validateTicker(type, MapContentBlocks.plushEntityType(), MapPlushBlockEntity::tick);
    }

    @Override
    public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new MapPlushBlockEntity(pos, state);
    }
}
