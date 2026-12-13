/*
 * Behavioral port of StarRailExpress's org.agmas.noellesroles.content.block.scene.FakeRenderBlock
 * on top of BreakingBridgeBlock, licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. In the attachments this is the block behind
 * the noellesroles:breaking_bridge block entities: a disguised floor that cracks open under feet
 * (or on a redstone edge, propagating along connected fake blocks within sixteen blocks) and
 * restores itself; the lit gate controls whether the disguise is solid at all.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.ItemActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;

/**
 * Fake block: a slab-family disguise block ({@code type} plus {@code waterlogged} from the slab
 * parent) extended by {@code broken}, {@code lit} and {@code powered} — exactly the stored state
 * family. Unlit it is a ghost without collision; lit it borrows the outline and collision of the
 * block state its entity was disguised with (a creative player assigns it by right-clicking with
 * any block item, or clears it with an empty hand). Stepping onto it starts the breaking
 * countdown; broken it stays passable for the restoring time and then comes back.
 * <p>
 * 假方块：台阶族伪装方块（父类提供 type 与 waterlogged）外加 broken、lit 与 powered——精确的存储状态族。
 * 未点亮时它是无碰撞的幻影；点亮时借用其实体被伪装方块状态的轮廓与碰撞（创造玩家手持任意方块物品右键
 * 设定伪装，空手右键清除）。踩上即开始断裂倒计时；断裂后保持可穿过直至恢复时间结束再复原。
 */
public class MapFakeBlock extends SlabBlock implements BlockEntityProvider {
    public static final BooleanProperty BROKEN = BooleanProperty.of("broken");
    public static final BooleanProperty LIT = Properties.LIT;
    public static final BooleanProperty POWERED = BooleanProperty.of("powered");

    private static final ThreadLocal<Boolean> propagation = ThreadLocal.withInitial(() -> false);

    public MapFakeBlock(Settings settings) {
        super(settings);
        BlockState initial = getDefaultState().with(BROKEN, false).with(POWERED, false);
        setDefaultState(initial.contains(LIT) ? initial.with(LIT, false) : initial);
    }

    // A bridge is visible until broken; only the separate fake block is gated by power.
    static final class Bridge extends MapFakeBlock {
        Bridge(Settings settings) { super(settings); }
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        super.appendProperties(builder);
        builder.add(BROKEN, POWERED);
        if (!(this instanceof Bridge)) builder.add(LIT);
    }

    @Override
    public @Nullable BlockState getPlacementState(ItemPlacementContext ctx) {
        BlockState state = super.getPlacementState(ctx);
        if (state == null) {
            return null;
        }
        return state.contains(LIT) ? state.with(LIT, ctx.getWorld().isReceivingRedstonePower(ctx.getBlockPos())).with(POWERED, false)
                : state.with(POWERED, false);
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return shape(state, world, pos, context, false);
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return shape(state, world, pos, context, true);
    }

    private VoxelShape shape(BlockState state, BlockView world, BlockPos pos, ShapeContext context, boolean collision) {
        if (context instanceof net.minecraft.block.EntityShapeContext entityContext
                && entityContext.getEntity() instanceof PlayerEntity player && player.isCreative()) {
            return VoxelShapes.fullCube();
        }
        if (state.get(BROKEN) || (state.contains(LIT) && !state.get(LIT))) {
            return VoxelShapes.empty();
        }
        if (world.getBlockEntity(pos) instanceof MapFakeBlockEntity fake && fake.displayState() != null
                && !(fake.displayState().getBlock() instanceof MapFakeBlock)) {
            BlockState disguise = fake.displayState();
            VoxelShape disguised = collision
                    ? disguise.getCollisionShape(world, pos, context)
                    : disguise.getOutlineShape(world, pos, context);
            if (!disguised.isEmpty()) {
                return disguised;
            }
        }
        return collision ? super.getCollisionShape(state, world, pos, context) : super.getOutlineShape(state, world, pos, context);
    }

    /**
     * The disguise is drawn by the block entity renderer (client own-model bake of the stored
     * state), so the base block itself never renders a static model. 伪装由方块实体渲染器绘制
     * （客户端按存储状态自烘焙模型），因此基础方块本身绝不渲染静态模型。
     */
    @Override
    public net.minecraft.block.BlockRenderType getRenderType(BlockState state) {
        return net.minecraft.block.BlockRenderType.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public void onSteppedOn(World world, BlockPos pos, BlockState state, Entity entity) {
        if (!world.isClient && !state.get(BROKEN) && entity instanceof PlayerEntity player
                && !player.isCreative() && !player.isSpectator() && dev.doctor4t.wathe.game.GameFunctions.isPlayerPlayingAndAlive(player)
                && world instanceof ServerWorld serverWorld
                && !serverWorld.getBlockTickScheduler().isQueued(pos, this)) {
            startBreaking(serverWorld, pos);
        }
        super.onSteppedOn(world, pos, state, entity);
    }

    private void startBreaking(ServerWorld world, BlockPos pos) {
        if (world.getBlockEntity(pos) instanceof MapFakeBlockEntity fake && fake.nowTime() < 0) {
            fake.startBreaking(world, pos);
        }
    }

    @Override
    protected void neighborUpdate(BlockState state, World world, BlockPos pos, Block sourceBlock, BlockPos sourcePos,
            boolean notify) {
        if (world.isClient || propagation.get()) {
            return;
        }
        boolean hasSignal = world.isReceivingRedstonePower(pos);
        boolean powered = state.get(POWERED);
        // The lit gate follows the level at all times, not only on edges.
        // lit 门始终跟随电平，而不只在边沿。
        if (state.contains(LIT) && state.get(LIT) != hasSignal) {
            world.setBlockState(pos, state.with(LIT, hasSignal), Block.NOTIFY_LISTENERS);
        }
        if (hasSignal && !powered) {
            propagation.set(true);
            try {
                int maxDist = 16;
                Queue<BlockPos> posQueue = new ArrayDeque<>();
                Queue<Integer> distQueue = new ArrayDeque<>();
                Set<BlockPos> visited = new HashSet<>();
                posQueue.add(pos);
                distQueue.add(0);
                visited.add(pos);
                while (!posQueue.isEmpty()) {
                    BlockPos current = posQueue.poll();
                    int dist = distQueue.poll();
                    BlockState currentState = world.getBlockState(current);
                    if (currentState.getBlock() instanceof MapFakeBlock) {
                        world.setBlockState(current, currentState.with(POWERED, true), Block.NOTIFY_LISTENERS);
                        if (world instanceof ServerWorld serverWorld) {
                            startBreaking(serverWorld, current);
                        }
                    }
                    if (dist >= maxDist) {
                        continue;
                    }
                    for (Direction direction : Direction.values()) {
                        BlockPos neighbor = current.offset(direction);
                        if (visited.contains(neighbor)) {
                            continue;
                        }
                        if (world.getBlockState(neighbor).getBlock() instanceof MapFakeBlock) {
                            visited.add(neighbor);
                            posQueue.add(neighbor);
                            distQueue.add(dist + 1);
                        }
                    }
                }
            } finally {
                propagation.set(false);
            }
        } else if (!hasSignal && powered) {
            world.setBlockState(pos, world.getBlockState(pos).with(POWERED, false), Block.NOTIFY_LISTENERS);
        }
    }

    @Override
    protected void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        world.setBlockState(pos, state.with(BROKEN, false), Block.NOTIFY_ALL);
        if (world.getBlockEntity(pos) instanceof MapFakeBlockEntity fake) {
            fake.recovered(world, pos);
        }
    }

    public void scheduleRecovery(ServerWorld world, BlockPos pos, int ticks) {
        world.scheduleBlockTick(pos, this, ticks);
    }

    @Override
    protected ItemActionResult onUseWithItem(ItemStack stack, BlockState state, World world, BlockPos pos,
            PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (!player.isCreative() || stack.isEmpty()) {
            return super.onUseWithItem(stack, state, world, pos, player, hand, hit);
        }
        if (stack.isOf(asItem())) {
            return ItemActionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!(stack.getItem() instanceof net.minecraft.item.BlockItem blockItem)) {
            return ItemActionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!(world.getBlockEntity(pos) instanceof MapFakeBlockEntity fake)) {
            return ItemActionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (world.isClient) {
            return ItemActionResult.SUCCESS;
        }
        BlockState disguise = blockItem.getBlock().getDefaultState();
        fake.setDisplayState(disguise);
        player.sendMessage(Text.translatable("block.noellesroles.breaking_bridge.set_to", disguise.getBlock().getName()), true);
        return ItemActionResult.SUCCESS;
    }

    @Override
    protected net.minecraft.util.ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
            BlockHitResult hit) {
        // Creative empty hand clears the disguise. / 创造空手清除伪装。
        if (player.isCreative() && player.getMainHandStack().isEmpty() && !world.isClient
                && world.getBlockEntity(pos) instanceof MapFakeBlockEntity fake && fake.displayState() != null) {
            fake.setDisplayState(null);
            player.sendMessage(Text.translatable("block.noellesroles.breaking_bridge.cleared"), true);
            return net.minecraft.util.ActionResult.SUCCESS;
        }
        return super.onUse(state, world, pos, player, hit);
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new MapFakeBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(World world, BlockState state,
            BlockEntityType<T> type) {
        if (type != MapContentBlocks.fakeBlockEntityType()) {
            return null;
        }
        return (w, p, s, entity) -> ((MapFakeBlockEntity) entity).tick(w, p, s);
    }

    @Override
    protected void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.isOf(newState.getBlock())) {
            if (world.getBlockEntity(pos) instanceof MapFakeBlockEntity) {
                world.removeBlockEntity(pos);
            }
            super.onStateReplaced(state, world, pos, newState, moved);
        }
    }
}
