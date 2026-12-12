/*
 * Behavioral port of StarRailExpress's org.agmas.noellesroles.content.block.scene.WaterPumpBlock
 * and WaterPumpBlockEntity, licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The original dispenses its own bottled-water
 * role item; with that item absent here the pump yields a vanilla water bottle after five cranks —
 * the click/cooldown mechanics themselves are unchanged.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.potion.Potions;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.ItemActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.WorldView;
import org.jetbrains.annotations.Nullable;

/**
 * Water pump: a two-block-tall tap storing only {@code half}. Cranking it five times yields a
 * water bottle (pitch rising with each crank, bottle-fill sound), then the pump rests for thirty
 * seconds — the entity's {@code Clicks}/{@code CooldownTicks} keys persist exactly as the
 * attachments store them.
 * <p>
 * 压水井：两格高的压水装置，只存 half。连压五次出一瓶水（音高逐次上升、装瓶音效），随后休息三十秒——
 * 实体的 Clicks/CooldownTicks 键与附件存储精确一致。
 */
public class MapWaterPumpBlock extends Block implements BlockEntityProvider {
    public MapWaterPumpBlock(Settings settings) {
        super(settings.nonOpaque());
        setDefaultState(getDefaultState().with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(Properties.DOUBLE_BLOCK_HALF);
    }

    @Override
    public @Nullable BlockState getPlacementState(ItemPlacementContext ctx) {
        return ctx.getWorld().getBlockState(ctx.getBlockPos().up()).canReplace(ctx)
                ? getDefaultState().with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER)
                : null;
    }

    @Override
    public void onPlaced(World world, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack itemStack) {
        world.setBlockState(pos.up(), state.with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), Block.NOTIFY_ALL);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        pump(state, world, pos, player);
        return world.isClient ? ActionResult.SUCCESS : ActionResult.CONSUME;
    }

    @Override
    protected ItemActionResult onUseWithItem(ItemStack stack, BlockState state, World world, BlockPos pos,
            PlayerEntity player, Hand hand, BlockHitResult hit) {
        boolean consumed = pump(state, world, pos, player);
        return consumed ? ItemActionResult.SUCCESS : ItemActionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    private boolean pump(BlockState state, World world, BlockPos pos, PlayerEntity player) {
        if (world.isClient) {
            return true;
        }
        BlockPos lower = state.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? pos : pos.down();
        if (!(world.getBlockEntity(lower) instanceof MapWaterPumpBlockEntity pump) || pump.isCoolingDown()) {
            return false;
        }
        int clicks = pump.click();
        world.playSound(null, lower, SoundEvents.ITEM_BOTTLE_FILL, SoundCategory.BLOCKS, 0.45F, 0.7F + clicks * 0.08F);
        if (clicks >= 5) {
            ItemStack water = new ItemStack(Items.POTION);
            water.set(DataComponentTypes.POTION_CONTENTS, new PotionContentsComponent(Potions.WATER));
            if (!player.getInventory().insertStack(water)) {
                player.dropItem(water, false);
            }
            pump.startCooldown();
            if (player instanceof net.minecraft.server.network.ServerPlayerEntity serverPlayer)
                dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskService.waterDrawn(serverPlayer);
        }
        return true;
    }

    @Override
    public boolean canPlaceAt(BlockState state, WorldView world, BlockPos pos) {
        if (state.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER) {
            return true;
        }
        BlockState lower = world.getBlockState(pos.down());
        return lower.isOf(this) && lower.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER;
    }

    @Override
    protected BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
            WorldAccess world, BlockPos pos, BlockPos neighborPos) {
        DoubleBlockHalf half = state.get(Properties.DOUBLE_BLOCK_HALF);
        if ((direction == Direction.UP && half == DoubleBlockHalf.LOWER
                || direction == Direction.DOWN && half == DoubleBlockHalf.UPPER)
                && (!neighborState.isOf(this) || neighborState.get(Properties.DOUBLE_BLOCK_HALF) == half)) {
            return Blocks.AIR.getDefaultState();
        }
        return super.getStateForNeighborUpdate(state, direction, neighborState, world, pos, neighborPos);
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return state.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
                ? new MapWaterPumpBlockEntity(pos, state) : null;
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(World world, BlockState state,
            BlockEntityType<T> type) {
        if (world.isClient || state.get(Properties.DOUBLE_BLOCK_HALF) != DoubleBlockHalf.LOWER
                || type != MapContentBlocks.waterPumpEntityType()) {
            return null;
        }
        return (w, p, s, entity) -> MapWaterPumpBlockEntity.serverTick((MapWaterPumpBlockEntity) entity);
    }
}
