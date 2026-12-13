/*
 * Behavioral port of StarRailExpress's io.wifi.starrailexpress.content.block.ZiplineBlock (old
 * trainmurdermystery content lineage), licensed GPL-3.0 by its authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The riding machine of the original — rider
 * entity, stamina cost, role checks — has no framework here: gliding is the scene layer's own
 * guided rides (SceneZiplines). What stays fully live is the anchor itself: the facing/side-arm
 * state family, placement-time auto-wiring with bidirectional rescanning, and the persisted
 * connection graph the client renderer draws its sagging ropes from.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;

/**
 * The zipline anchor post: horizontal {@code facing} plus the four side-arm flags the multipart
 * model reads, with a {@link MapZiplineBlockEntity} persisting the connection graph. Placing a
 * post scans the four horizontal lines up to 25 blocks for partners and re-links the neighbors it
 * splits; connections a manual scan would never produce are kept once linked. Breaking a post
 * unlinks it at both ends. The interaction is consumed silently on a connected anchor — rides are
 * the scene layer's guided glides, started from its own use path.
 * <p>
 * 滑索锚柱：水平 facing 加 multipart 模型读取的四向侧臂标记，方块实体持久化连接图。放置时沿四个水平
 * 方向扫描 25 格内的伙伴并改接被插断的邻柱；手动扫描永远不会产生的连接一经挂上即保留。拆柱双端断开。
 * 连通的锚点静默消耗交互——乘坐是场景层自己的受导滑行，由它自己的使用路径发起。
 */
public class MapZiplineBlock extends Block implements BlockEntityProvider {
    /** Straight-line scan distance of the placement auto-wiring. / 放置自动连线的直线扫描距离。 */
    private static final int MAX_ZIPLINE_RANGE = 25;
    /** The original's manual binding-tool ceiling, documented for the renderer's range check. / 原作手动连线的距离上限，供渲染器距离检查对齐。 */
    public static final int MAX_LINK_DISTANCE = 64;
    /** Rope anchor height inside the post, the original's ROPE_HEIGHT. / 绳索在柱内的锚高，原作的 ROPE_HEIGHT。 */
    private static final double ROPE_HEIGHT = 0.40;

    private static final VoxelShape CENTER_SHAPE = Block.createCuboidShape(6.5, 5.5, 6.5, 9.5, 8.5, 9.5);
    private static final VoxelShape NORTH_SHAPE = Block.createCuboidShape(6.5, 5.5, 0.0, 9.5, 8.5, 8.0);
    private static final VoxelShape EAST_SHAPE = Block.createCuboidShape(8.0, 5.5, 6.5, 16.0, 8.5, 9.5);
    private static final VoxelShape SOUTH_SHAPE = Block.createCuboidShape(6.5, 5.5, 8.0, 9.5, 8.5, 16.0);
    private static final VoxelShape WEST_SHAPE = Block.createCuboidShape(0.0, 5.5, 6.5, 8.0, 8.5, 9.5);

    private static boolean registered;
    private static BlockEntityType<MapZiplineBlockEntity> entityType;

    public MapZiplineBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState()
                .with(Properties.HORIZONTAL_FACING, Direction.NORTH)
                .with(Properties.NORTH, false)
                .with(Properties.EAST, false)
                .with(Properties.SOUTH, false)
                .with(Properties.WEST, false));
    }

    // -----------------------------------------------------------------------------------------------------------
    // Registration — exact historical ids, original mod always wins. Frozen wiring: the map-content
    // module calls register() beside its own content registration.
    // 注册——精确历史 ID，原模组始终优先。冻结接线：地图内容模块在自身内容注册旁调用 register()。
    // -----------------------------------------------------------------------------------------------------------

    /**
     * Registers the block, its item and the block entity type once, each under its exact
     * historical id; an id the original mod itself provides is left untouched, and in that case
     * the entity type accessor simply resolves whatever owns the id.
     * 一次性注册方块、物品与方块实体类型，全部在精确历史 ID 下；原模组自己提供的 ID 保持不动，
     * 此时实体类型访问器解析该 ID 的实际属主。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        Identifier blockId = Identifier.of("trainmurdermystery", "zipline");
        if (!Registries.BLOCK.containsId(blockId)) {
            MapZiplineBlock block = new MapZiplineBlock(AbstractBlock.Settings.copy(Blocks.OAK_PLANKS)
                    .nonOpaque().strength(2.0F, 6.0F));
            Registry.register(Registries.BLOCK, blockId, block);
            if (!Registries.ITEM.containsId(blockId)) {
                Registry.register(Registries.ITEM, blockId, new BlockItem(block, new Item.Settings()));
            }
        }
        Block block = Registries.BLOCK.getOrEmpty(blockId).orElse(null);
        if (block != null && !Registries.BLOCK_ENTITY_TYPE.containsId(blockId)) {
            // A lambda, not a constructor reference: the factory interface is type-private, and
            // only an in-place lambda is exempt from the accessibility check. / 用 lambda 而非构造器
            // 引用：工厂接口是类型私有的，只有就地 lambda 不受可访问性检查限制。
            entityType = Registry.register(Registries.BLOCK_ENTITY_TYPE, blockId,
                    BlockEntityType.Builder.create((pos, state) -> new MapZiplineBlockEntity(pos, state),
                            block).build(null));
        } else if (block != null && entityType == null) {
            // The id already existed before this module ran: whoever owns it owns the type too.
            // 该 ID 在本模块运行前已存在：属主是谁，类型就是谁的。
            @SuppressWarnings("unchecked")
            BlockEntityType<MapZiplineBlockEntity> foreign =
                    (BlockEntityType<MapZiplineBlockEntity>) Registries.BLOCK_ENTITY_TYPE.get(blockId);
            entityType = foreign;
        }
    }

    /** The zipline block entity type once registration ran. / 注册完成后的滑索方块实体类型。 */
    public static BlockEntityType<MapZiplineBlockEntity> entityType() {
        register();
        return entityType;
    }

    /** Whether this module's own implementation owns the id. / 该 ID 是否由本模块的实现属主。 */
    public static boolean ownsImplementation() {
        return Registries.BLOCK.getOrEmpty(Identifier.of("trainmurdermystery", "zipline"))
                .orElse(null) instanceof MapZiplineBlock;
    }

    // -----------------------------------------------------------------------------------------------------------
    // State family. / 状态族。
    // -----------------------------------------------------------------------------------------------------------

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(Properties.HORIZONTAL_FACING, Properties.NORTH, Properties.EAST, Properties.SOUTH,
                Properties.WEST);
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        BlockState state = getDefaultState().with(Properties.HORIZONTAL_FACING,
                ctx.getHorizontalPlayerFacing().getOpposite());
        return applyNearbyVisualConnections(ctx.getWorld(), ctx.getBlockPos(), state);
    }

    @Override
    public BlockState rotate(BlockState state, BlockRotation rotation) {
        return state.with(Properties.HORIZONTAL_FACING, rotation.rotate(state.get(Properties.HORIZONTAL_FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, BlockMirror mirror) {
        return state.rotate(mirror.getRotation(state.get(Properties.HORIZONTAL_FACING)));
    }

    // -----------------------------------------------------------------------------------------------------------
    // Wiring — the connection graph. / 连线——连接图。
    // -----------------------------------------------------------------------------------------------------------

    /**
     * Auto-wiring runs on player placement only: bulk-write paths (/setblock, layer copies) also
     * pass through onPlaced, and scanning there would wire a copied post onto the play area's
     * posts — copied connections live in the copied entity's relative offsets instead.
     * 自动连线只在玩家放置时进行：批量写方块的路径（/setblock、整区复制）同样会经过 onPlaced，在那里扫描
     * 会把复制区的柱子连到游戏区的柱子上——复制出的连接由复制实体的相对偏移负责。
     */
    @Override
    public void onPlaced(World world, BlockPos pos, BlockState state, @Nullable LivingEntity placer,
            net.minecraft.item.ItemStack itemStack) {
        super.onPlaced(world, pos, state, placer, itemStack);
        if (!world.isClient) {
            rescanRoute(world, pos);
            rescanNearbyRoutes(world, pos);
        }
    }

    @Override
    protected void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState newState,
            boolean moved) {
        if (!state.isOf(newState.getBlock())) {
            if (world.getBlockEntity(pos) instanceof MapZiplineBlockEntity zipline) {
                for (BlockPos connected : zipline.getConnectedPositions()) {
                    if (world.getBlockEntity(connected) instanceof MapZiplineBlockEntity other) {
                        other.removeConnection(pos);
                        updateVisualConnections(world, connected, other.getConnectedPositions());
                    }
                }
            }
        }
        super.onStateReplaced(state, world, pos, newState, moved);
    }

    /**
     * Rescans this post's auto wiring. Manually stretched diagonal or cross-height connections
     * are never reclaimed. 重新扫描本柱的自动连线。手动拉出的斜线/跨层连接不会被回收。
     */
    private static void rescanRoute(World world, BlockPos pos) {
        if (!(world.getBlockEntity(pos) instanceof MapZiplineBlockEntity zipline)) {
            return;
        }
        Set<BlockPos> scanned = scanConnections(world, pos);
        for (BlockPos old : zipline.getConnectedPositions()) {
            if (isAutoScannable(pos, old) && !scanned.contains(old)) {
                unlink(world, pos, old);
            }
        }
        for (BlockPos connected : scanned) {
            link(world, pos, connected);
        }
    }

    /** Inserting a post between two old ones re-links them onto the new post. / 在两根柱子中间插入新柱子时，让两侧旧柱子改连到新柱子上。 */
    private static void rescanNearbyRoutes(World world, BlockPos pos) {
        for (Direction direction : Direction.Type.HORIZONTAL) {
            for (int i = 1; i <= MAX_ZIPLINE_RANGE; i++) {
                BlockPos checkPos = pos.offset(direction, i);
                if (world.getBlockState(checkPos).getBlock() instanceof MapZiplineBlock) {
                    rescanRoute(world, checkPos);
                    break;
                }
            }
        }
    }

    /** Same-level, exactly-on-one-horizontal-axis connections are the ones the auto scan creates and reclaims. / 同层且正好落在某个水平方向上的连接，才是自动扫描能生成/回收的。 */
    private static boolean isAutoScannable(BlockPos from, BlockPos to) {
        if (from.getY() != to.getY()) {
            return false;
        }
        return (from.getX() == to.getX()) != (from.getZ() == to.getZ());
    }

    private static Set<BlockPos> scanConnections(World world, BlockPos pos) {
        Set<BlockPos> connections = new HashSet<>();
        for (Direction direction : Direction.Type.HORIZONTAL) {
            for (int i = 1; i <= MAX_ZIPLINE_RANGE; i++) {
                BlockPos checkPos = pos.offset(direction, i);
                if (world.getBlockState(checkPos).getBlock() instanceof MapZiplineBlock) {
                    connections.add(checkPos);
                    break;
                }
            }
        }
        return connections;
    }

    /** Links two posts both ways; false when either end is not a zipline post. / 双向连接两根柱子；任一端不是滑索柱时返回 false。 */
    public static boolean link(World world, BlockPos from, BlockPos to) {
        if (from.equals(to)) {
            return false;
        }
        if (!(world.getBlockEntity(from) instanceof MapZiplineBlockEntity fromZipline)
                || !(world.getBlockEntity(to) instanceof MapZiplineBlockEntity toZipline)) {
            return false;
        }
        fromZipline.addConnection(to);
        toZipline.addConnection(from);
        updateVisualConnections(world, from, fromZipline.getConnectedPositions());
        updateVisualConnections(world, to, toZipline.getConnectedPositions());
        return true;
    }

    /** Unlinks two posts both ways. / 双向断开两根柱子。 */
    public static void unlink(World world, BlockPos from, BlockPos to) {
        if (world.getBlockEntity(from) instanceof MapZiplineBlockEntity fromZipline) {
            fromZipline.removeConnection(to);
            updateVisualConnections(world, from, fromZipline.getConnectedPositions());
        }
        if (world.getBlockEntity(to) instanceof MapZiplineBlockEntity toZipline) {
            toZipline.removeConnection(from);
            updateVisualConnections(world, to, toZipline.getConnectedPositions());
        }
    }

    private static void updateVisualConnections(World world, BlockPos pos, Set<BlockPos> connections) {
        BlockState state = world.getBlockState(pos);
        if (!(state.getBlock() instanceof MapZiplineBlock)) {
            return;
        }
        BlockState updated = applyVisualConnections(state, pos, connections);
        if (updated != state) {
            world.setBlockState(pos, updated, Block.NOTIFY_LISTENERS | Block.REDRAW_ON_MAIN_THREAD);
        }
    }

    private static BlockState applyNearbyVisualConnections(BlockView world, BlockPos pos, BlockState state) {
        return state
                .with(Properties.NORTH, world.getBlockState(pos.north()).getBlock() instanceof MapZiplineBlock)
                .with(Properties.EAST, world.getBlockState(pos.east()).getBlock() instanceof MapZiplineBlock)
                .with(Properties.SOUTH, world.getBlockState(pos.south()).getBlock() instanceof MapZiplineBlock)
                .with(Properties.WEST, world.getBlockState(pos.west()).getBlock() instanceof MapZiplineBlock);
    }

    private static BlockState applyVisualConnections(BlockState state, BlockPos pos, Set<BlockPos> connections) {
        boolean north = false;
        boolean east = false;
        boolean south = false;
        boolean west = false;
        for (BlockPos connected : connections) {
            int dx = connected.getX() - pos.getX();
            int dz = connected.getZ() - pos.getZ();
            if (dx == 0 && dz == 0) {
                continue;
            }
            // A diagonally stretched wire leaves through the side of its larger horizontal
            // component. 斜拉的连接取水平分量更大的那一侧出杆。
            if (Math.abs(dx) >= Math.abs(dz)) {
                if (dx > 0) {
                    east = true;
                } else {
                    west = true;
                }
            } else {
                if (dz > 0) {
                    south = true;
                } else {
                    north = true;
                }
            }
        }
        return state.with(Properties.NORTH, north).with(Properties.EAST, east)
                .with(Properties.SOUTH, south).with(Properties.WEST, west);
    }

    // -----------------------------------------------------------------------------------------------------------
    // Shape and interaction. / 形状与交互。
    // -----------------------------------------------------------------------------------------------------------

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        VoxelShape shape = CENTER_SHAPE;
        if (state.get(Properties.NORTH)) {
            shape = VoxelShapes.union(shape, NORTH_SHAPE);
        }
        if (state.get(Properties.EAST)) {
            shape = VoxelShapes.union(shape, EAST_SHAPE);
        }
        if (state.get(Properties.SOUTH)) {
            shape = VoxelShapes.union(shape, SOUTH_SHAPE);
        }
        if (state.get(Properties.WEST)) {
            shape = VoxelShapes.union(shape, WEST_SHAPE);
        }
        return shape;
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
            BlockHitResult hit) {
        // Rides are the scene layer's guided glides, started from its own path; a connected
        // anchor still consumes the interaction like the original, so nothing accidental happens
        // at a live wire. 乘坐是场景层自己的受导滑行，由它自己的路径发起；连通的锚点仍像原作一样消耗交互，
        // 不会在活索道上发生意外操作。
        if (world.getBlockEntity(pos) instanceof MapZiplineBlockEntity zipline
                && zipline.hasAnyConnection()) {
            return ActionResult.success(world.isClient);
        }
        return ActionResult.PASS;
    }

    /**
     * The sagging wire: a quadratic bezier dipping 0.18 per block of span between the two rope
     * anchors. 下垂的索道：两绳锚之间按跨度每格下垂 0.18 的二次贝塞尔曲线。
     */
    public static Vec3d ropePoint(BlockPos start, BlockPos end, float progress) {
        Vec3d from = Vec3d.ofCenter(start).add(0, ROPE_HEIGHT, 0);
        Vec3d to = Vec3d.ofCenter(end).add(0, ROPE_HEIGHT, 0);
        double distance = from.distanceTo(to);
        Vec3d mid = from.add(to).multiply(0.5).add(0, -0.18 * distance, 0);
        double oneMinusT = 1.0 - progress;
        return from.multiply(oneMinusT * oneMinusT)
                .add(mid.multiply(2.0 * oneMinusT * progress))
                .add(to.multiply(progress * progress));
    }

    /** The block model is the multipart post; the wires themselves are the renderer's. / 方块模型是 multipart 柱体；索道本身归渲染器。 */
    @Override
    public BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.MODEL;
    }

    @Override
    public boolean hasSidedTransparency(BlockState state) {
        return true;
    }

    @Override
    public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new MapZiplineBlockEntity(pos, state);
    }
}
