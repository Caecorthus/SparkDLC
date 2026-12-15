/*
 * Port of StarRailExpress's scene-task fixtures: org.agmas.noellesroles.content.block.scene.StoveBlock,
 * BushBlock and CropBlock (with CropBlockEntity) and io.wifi.starrailexpress.jiangnan.block.JiangnanFolkTaskBlock
 * (with JiangnanFolkTaskBlockEntity), licensed GPL-3.0 by their authors; original:
 * https://github.com/catmoon-train/StarRailExpress at commit 3dba73fa6eeaa2692561c7646d783269d1ac6f70.
 * Ported into the Fabric/Yarn workspace of SparkDLC. The fixtures keep their ids, block properties, sounds and
 * looks; what a use means for the player's task is decided by MapTaskService instead of the original task
 * component, and the hay mat's bounce counting moved there with it.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskService;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.MapColor;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * The eight fixtures of StarRailExpress's point-bound scene tasks, under their original ids: the stove
 * ({@code noellesroles:scene_stove}), the bush ({@code scene_bush}), the hay mat ({@code scene_crop}) and the five
 * Jiangnan folk fixtures ({@code starrailexpress:jiangnan_tea_stove}, {@code jiangnan_dye_rack},
 * {@code jiangnan_calligraphy_desk}, {@code jiangnan_well_winch}, {@code jiangnan_opera_gong}). An id the original mod
 * provides itself (when installed) is left untouched, as everywhere in this module.
 * <p>
 * 残月依赖点位的场景任务所用的八种任务点，沿用原 id：炉灶、灌木、草垫，以及江南五种民俗任务台。原模组自身提供的
 * id（若安装）原样保留，与本模块其余部分一致。
 */
public final class SceneTaskBlocks {
    private SceneTaskBlocks() {
    }

    public static final String NR = "noellesroles";
    public static final String SRE = "starrailexpress";

    private static boolean registered;
    private static final Set<Block> OWNED = new HashSet<>();
    private static final List<Block> CUTOUT = new ArrayList<>();
    private static BlockEntityType<FolkEntity> folkType;

    /** Registers everything once, before the registries freeze. / 一次性注册全部，须在注册表冻结前。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Ids are checked before a block is built: a constructed block holds an intrusive registry entry, and one
        // left unregistered (because the original mod owns the id) would fail the registry freeze. / 先查 id 再
        // 构造方块：构造出的方块持有侵入式注册表条目，若因原模组占用 id 而未注册，注册表冻结时会失败。
        register(NR, "scene_stove", () -> new Stove(AbstractBlock.Settings.copy(Blocks.FURNACE)
                .luminance(state -> state.get(Stove.LIT) ? 13 : 0)));
        Block bush = register(NR, "scene_bush", () -> new Bush(AbstractBlock.Settings.copy(Blocks.OAK_LEAVES).nonOpaque()));
        if (bush != null) {
            CUTOUT.add(bush);
        }
        // The original stores an (empty) block entity in every hay mat; the type keeps archived chunks loading
        // without warnings. / 原作每个草垫都存一个（空的）方块实体；注册该类型使归档区块加载不报警告。
        if (!Registries.BLOCK_ENTITY_TYPE.containsId(Identifier.of(NR, "scene_crop"))) {
            Block mat = register(NR, "scene_crop", () -> new Mat(AbstractBlock.Settings.copy(Blocks.HAY_BLOCK)));
            if (mat != null) {
                registerType(NR, "scene_crop", MatEntity::new, mat);
            }
        }
        // The folk fixtures draw only through their entity: they are registered only together with their entity
        // type, never beside an entity type the original mod already owns. / 民俗任务台只经其实体绘制：只与其实体
        // 类型一并注册，绝不与原模组已占有的实体类型并存。
        if (Registries.BLOCK_ENTITY_TYPE.containsId(Identifier.of(SRE, "jiangnan_folk_task"))) {
            return;
        }
        List<Block> folk = new ArrayList<>();
        for (FolkKind kind : FolkKind.values()) {
            Block created = register(SRE, "jiangnan_" + kind.id, () -> new Folk(kind, AbstractBlock.Settings.create()
                    .mapColor(kind.mapColor).strength(-1.0F, 3600000.0F).sounds(kind.group).nonOpaque()
                    .luminance(state -> kind == FolkKind.TEA_STOVE ? 7 : 0)));
            if (created != null) {
                folk.add(created);
            }
        }
        if (!folk.isEmpty()) {
            folkType = registerType(SRE, "jiangnan_folk_task", FolkEntity::new, folk.toArray(Block[]::new));
        }
    }

    /** Whether this class registered the block; a same-id block of the original mod never is. / 该方块是否由本类注册；原模组同 id 方块永远不是。 */
    public static boolean owns(Block block) {
        return OWNED.contains(block);
    }

    /** Registers a block this class builds, or returns null when the id is taken. / 注册本类构造的方块；id 已被占用时返回 null。 */
    private static @Nullable Block register(String namespace, String path, java.util.function.Supplier<Block> factory) {
        Identifier id = Identifier.of(namespace, path);
        if (Registries.BLOCK.containsId(id)) {
            return null;
        }
        Block registeredBlock = Registry.register(Registries.BLOCK, id, factory.get());
        if (!Registries.ITEM.containsId(id)) {
            Registry.register(Registries.ITEM, id, new BlockItem(registeredBlock, new Item.Settings()));
        }
        OWNED.add(registeredBlock);
        return registeredBlock;
    }

    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> BlockEntityType<T> registerType(String namespace, String path,
            BlockEntityType.BlockEntityFactory<T> factory, Block... blocks) {
        Identifier id = Identifier.of(namespace, path);
        if (Registries.BLOCK_ENTITY_TYPE.containsId(id)) {
            return null;
        }
        return Registry.register(Registries.BLOCK_ENTITY_TYPE, id, BlockEntityType.Builder.create(factory, blocks).build(null));
    }

    /** Blocks of this class rendering in the mipped cutout layer, like leaves. / 本类需像树叶一样以 mipped 镂空层渲染的方块。 */
    public static Block[] cutoutMippedBlocks() {
        return CUTOUT.toArray(Block[]::new);
    }

    /** The folk fixtures' entity type while this module owns them, else null. / 本模块拥有民俗任务台时其实体类型，否则为 null。 */
    public static @Nullable BlockEntityType<FolkEntity> folkEntityType() {
        return folkType;
    }

    /** Every block id this class answers for. / 本类负责的全部方块 id。 */
    public static List<Identifier> supportedBlockIds() {
        List<Identifier> ids = new ArrayList<>(List.of(Identifier.of(NR, "scene_stove"), Identifier.of(NR, "scene_bush"),
                Identifier.of(NR, "scene_crop")));
        for (FolkKind kind : FolkKind.values()) {
            ids.add(Identifier.of(SRE, "jiangnan_" + kind.id));
        }
        return ids;
    }

    private static void report(PlayerEntity player, String scene, BlockPos pos) {
        if (player instanceof ServerPlayerEntity server) {
            MapTaskService.useScenePoint(server, scene, pos);
        }
    }

    // -------------------------------------------------------------------------------------------------------------
    // The stove / 炉灶
    // -------------------------------------------------------------------------------------------------------------

    /** Right-click lights it, with the flint-and-steel sound and a burst of flames. / 右键点燃，伴随打火石音效与火焰。 */
    public static final class Stove extends Block {
        public static final BooleanProperty LIT = Properties.LIT;

        public Stove(Settings settings) {
            super(settings);
            setDefaultState(getDefaultState().with(LIT, false));
        }

        @Override
        protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            builder.add(LIT);
        }

        @Override
        protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
            if (world.isClient) {
                return ActionResult.SUCCESS;
            }
            if (!state.get(LIT)) {
                world.setBlockState(pos, state.with(LIT, true), Block.NOTIFY_ALL);
            }
            if (world instanceof ServerWorld server) {
                server.spawnParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                        10, 0.2, 0.2, 0.2, 0.01);
                server.playSound(null, pos, SoundEvents.ITEM_FLINTANDSTEEL_USE, SoundCategory.BLOCKS, 1.0F, 1.0F);
            }
            report(player, "light_stove", pos);
            return ActionResult.CONSUME;
        }
    }

    // -------------------------------------------------------------------------------------------------------------
    // The bush / 灌木
    // -------------------------------------------------------------------------------------------------------------

    /**
     * Right-click trims it with the shearing sound. The original wanted shears in hand; here any hand trims, like the
     * brush-less scene dust, since a round hands out no shears. / 右键修剪，伴随剪毛音效。原作要求手持剪刀；此处任意
     * 手都能修剪，与无需毛刷的场景尘土一致，因为对局不会发放剪刀。
     */
    public static final class Bush extends Block {
        public Bush(Settings settings) {
            super(settings);
        }

        @Override
        protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
            if (world.isClient) {
                return ActionResult.SUCCESS;
            }
            if (world instanceof ServerWorld server) {
                server.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, state),
                        pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0.05);
                server.playSound(null, pos, SoundEvents.ENTITY_SHEEP_SHEAR, SoundCategory.BLOCKS, 1.0F, 1.1F);
            }
            report(player, "prune_bush", pos);
            return ActionResult.SUCCESS;
        }
    }

    // -------------------------------------------------------------------------------------------------------------
    // The hay mat / 草垫
    // -------------------------------------------------------------------------------------------------------------

    /** A hay block to jump on; {@link MapTaskService} counts the bounces of whoever holds the task. / 供蹦跶的干草块；由 {@link MapTaskService} 为持有任务者计数。 */
    public static final class Mat extends Block implements BlockEntityProvider {
        public Mat(Settings settings) {
            super(settings);
        }

        @Override
        public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
            BlockEntityType<?> type = Registries.BLOCK_ENTITY_TYPE.get(Identifier.of(NR, "scene_crop"));
            return type != null && type.supports(state) ? new MatEntity(pos, state) : null;
        }
    }

    /** The hay mat's empty entity. / 草垫的空实体。 */
    public static final class MatEntity extends BlockEntity {
        public MatEntity(BlockPos pos, BlockState state) {
            super(Registries.BLOCK_ENTITY_TYPE.get(Identifier.of(NR, "scene_crop")), pos, state);
        }
    }

    // -------------------------------------------------------------------------------------------------------------
    // The Jiangnan folk fixtures / 江南民俗任务台
    // -------------------------------------------------------------------------------------------------------------

    /** The five folk fixtures with their scene task, sound and look. / 五种民俗任务台及其场景任务、音效与外观。 */
    public enum FolkKind {
        TEA_STOVE("tea_stove", "brew_tea", SoundEvents.BLOCK_CAMPFIRE_CRACKLE, 1.0F, MapColor.TERRACOTTA_BROWN, BlockSoundGroup.STONE),
        DYE_RACK("dye_rack", "dye_cloth", SoundEvents.BLOCK_WOOL_PLACE, 1.0F, MapColor.BLUE, BlockSoundGroup.WOOD),
        CALLIGRAPHY_DESK("calligraphy_desk", "write_scroll", SoundEvents.ITEM_BOOK_PAGE_TURN, 1.0F, MapColor.OAK_TAN, BlockSoundGroup.WOOD),
        WELL_WINCH("well_winch", "draw_well_water", SoundEvents.ITEM_BUCKET_FILL, 1.0F, MapColor.STONE_GRAY, BlockSoundGroup.STONE),
        OPERA_GONG("opera_gong", "strike_gong", SoundEvents.BLOCK_ANVIL_LAND, 1.35F, MapColor.GOLD, BlockSoundGroup.ANVIL);

        public final String id;
        public final String scene;
        final SoundEvent sound;
        final float pitch;
        final MapColor mapColor;
        final BlockSoundGroup group;

        FolkKind(String id, String scene, SoundEvent sound, float pitch, MapColor mapColor, BlockSoundGroup group) {
            this.id = id;
            this.scene = scene;
            this.sound = sound;
            this.pitch = pitch;
            this.mapColor = mapColor;
            this.group = group;
        }
    }

    /**
     * A folk fixture: unbreakable, facing its placer, drawn by its entity renderer. Right-click plays its sound and
     * animation for everyone nearby. / 民俗任务台：不可破坏，朝向放置者，由实体渲染器绘制。右键为附近所有人播放其
     * 音效与动画。
     */
    public static final class Folk extends Block implements BlockEntityProvider {
        public static final DirectionProperty FACING = Properties.HORIZONTAL_FACING;
        private static final VoxelShape SHAPE = Block.createCuboidShape(1, 0, 1, 15, 14, 15);
        public final FolkKind kind;

        public Folk(FolkKind kind, Settings settings) {
            super(settings);
            this.kind = kind;
            setDefaultState(getDefaultState().with(FACING, Direction.NORTH));
        }

        @Override
        protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        public BlockState getPlacementState(ItemPlacementContext context) {
            return getDefaultState().with(FACING, context.getHorizontalPlayerFacing().getOpposite());
        }

        @Override
        protected BlockState rotate(BlockState state, BlockRotation rotation) {
            return state.with(FACING, rotation.rotate(state.get(FACING)));
        }

        @Override
        protected BlockState mirror(BlockState state, BlockMirror mirror) {
            return state.rotate(mirror.getRotation(state.get(FACING)));
        }

        @Override
        protected BlockRenderType getRenderType(BlockState state) {
            return BlockRenderType.ENTITYBLOCK_ANIMATED;
        }

        @Override
        protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
            return SHAPE;
        }

        @Override
        protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
            if (world.isClient) {
                return ActionResult.SUCCESS;
            }
            world.addSyncedBlockEvent(pos, this, 1, 1);
            world.playSound(null, pos, kind.sound, SoundCategory.BLOCKS, 0.9F, kind.pitch);
            report(player, kind.scene, pos);
            return ActionResult.SUCCESS;
        }

        @Override
        protected boolean onSyncedBlockEvent(BlockState state, World world, BlockPos pos, int type, int data) {
            BlockEntity entity = world.getBlockEntity(pos);
            return entity != null && entity.onSyncedBlockEvent(type, data);
        }

        @Override
        public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
            return folkType != null && folkType.supports(state) ? new FolkEntity(pos, state) : null;
        }

        @Override
        public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(World world, BlockState state,
                BlockEntityType<T> type) {
            return world.isClient && type == folkType ? (w, p, s, entity) -> ((FolkEntity) entity).clientTick() : null;
        }
    }

    /** Carries the folk fixture's short use animation on the client. / 在客户端承载民俗任务台的短暂使用动画。 */
    public static final class FolkEntity extends BlockEntity {
        private int actionTicks;

        public FolkEntity(BlockPos pos, BlockState state) {
            super(folkType, pos, state);
        }

        void clientTick() {
            if (actionTicks > 0) {
                actionTicks--;
            }
        }

        public int actionTicks() {
            return actionTicks;
        }

        @Override
        public boolean onSyncedBlockEvent(int type, int data) {
            if (type == 1) {
                actionTicks = 40;
                return true;
            }
            return super.onSyncedBlockEvent(type, data);
        }
    }
}
