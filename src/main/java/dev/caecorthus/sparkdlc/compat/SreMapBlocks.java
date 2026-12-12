package dev.caecorthus.sparkdlc.compat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockSetType;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.LightBlock;
import net.minecraft.block.TintedGlassBlock;
import net.minecraft.block.TorchBlock;
import net.minecraft.block.WallTorchBlock;
import net.minecraft.block.Waterloggable;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import org.jetbrains.annotations.Nullable;

/**
 * Compatibility blocks for the SRE IDs stored in imported maps. Their states and private
 * block-entity data survive; custom display rendering and door animations remain unsupported.
 * When SRE is installed, its own registration takes precedence.
 */
public final class SreMapBlocks {
    private static final BooleanProperty ACTIVE = BooleanProperty.of("active");
    private static final List<Block> CUTOUT = new ArrayList<>();
    private static Block glass;
    private static boolean registered;

    private SreMapBlocks() { }

    /** Appended after existing content registrations, before vanilla freezes the static registries. */
    public static synchronized void register() {
        if (registered || FabricLoader.getInstance().isModLoaded("starrailexpress")) return;
        registered = true;
        registerDisplay("block_display_block");
        registerDisplay("text_display_block");
        dev.caecorthus.sparkdlc.compat.mapcontent.task.MapQuestBlock.register();
        registerDoor("plane_wood_door");
        registerDoor("up_glass_door");
        registerDoor("up_wood_door");
        if (!present("scp_reinforced_glass")) {
            glass = registerBlock("scp_reinforced_glass", new TintedGlassBlock(AbstractBlock.Settings.copy(Blocks.TINTED_GLASS)));
        }
        if (!present("train_lantern")) CUTOUT.add(registerBlock("train_lantern", new MapLantern(
                AbstractBlock.Settings.copy(Blocks.LANTERN).luminance(state -> lit(state) ? 15 : 0))));
        if (!present("train_light")) registerBlock("train_light", new MapLight(
                AbstractBlock.Settings.copy(Blocks.LIGHT).luminance(state -> lit(state) ? state.get(Properties.LEVEL_15) : 0)));
        if (!present("train_sea_lantern")) registerBlock("train_sea_lantern", new MapSeaLantern(
                AbstractBlock.Settings.copy(Blocks.SEA_LANTERN).luminance(state -> lit(state) ? 15 : 0)));
        if (!present("train_torch")) CUTOUT.add(registerBlock("train_torch", new MapTorch(
                AbstractBlock.Settings.copy(Blocks.TORCH).luminance(state -> lit(state) ? 14 : 0))));
        if (!present("wall_train_torch")) CUTOUT.add(registerBlock("wall_train_torch", new MapWallTorch(
                AbstractBlock.Settings.copy(Blocks.WALL_TORCH).luminance(state -> lit(state) ? 14 : 0))));
    }

    public static Block[] cutoutBlocks() { return CUTOUT.toArray(Block[]::new); }
    public static @Nullable Block glassBlock() { return glass; }

    private static boolean present(String path) { return Registries.BLOCK.containsId(id(path)); }
    private static Identifier id(String path) { return Identifier.of("starrailexpress", path); }
    private static boolean lit(BlockState state) { return state.get(ACTIVE) && state.get(Properties.LIT); }

    private static Block registerBlock(String path, Block block) {
        Registry.register(Registries.BLOCK, id(path), block);
        if (!Registries.ITEM.containsId(id(path))) Registry.register(Registries.ITEM, id(path), new BlockItem(block, new Item.Settings()));
        return block;
    }

    private static void registerDisplay(String path) {
        if (present(path)) return;
        PayloadBlock block = new PayloadBlock(AbstractBlock.Settings.copy(Blocks.GLASS).noCollision().dropsNothing());
        registerBlock(path, block);
        block.type = registerType(path, block);
        CUTOUT.add(block);
    }

    private static void registerDoor(String path) {
        if (present(path)) return;
        MapDoor block = new MapDoor(AbstractBlock.Settings.copy(Blocks.OAK_DOOR));
        registerBlock(path, block);
        block.type = registerType(path, block);
        CUTOUT.add(block);
    }

    private static BlockEntityType<PayloadEntity> registerType(String path, Block block) {
        AtomicReference<BlockEntityType<PayloadEntity>> type = new AtomicReference<>();
        BlockEntityType<PayloadEntity> registeredType = Registry.register(Registries.BLOCK_ENTITY_TYPE, id(path),
                BlockEntityType.Builder.create((pos, state) -> new PayloadEntity(type.get(), pos, state), block).build(null));
        type.set(registeredType);
        return registeredType;
    }

    private static final class PayloadBlock extends Block implements BlockEntityProvider {
        @Nullable BlockEntityType<PayloadEntity> type;
        PayloadBlock(Settings settings) { super(settings); }
        @Override public BlockEntity createBlockEntity(BlockPos pos, BlockState state) { return type.instantiate(pos, state); }
    }

    private static final class MapDoor extends DoorBlock implements BlockEntityProvider {
        @Nullable BlockEntityType<PayloadEntity> type;
        MapDoor(Settings settings) { super(BlockSetType.OAK, settings); }
        @Override public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
            return state.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? type.instantiate(pos, state) : null;
        }
    }

    private static final class MapLight extends LightBlock {
        MapLight(Settings settings) {
            super(settings);
            setDefaultState(getDefaultState().with(ACTIVE, true).with(Properties.LIT, true).with(Properties.POWERED, false));
        }
        @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            super.appendProperties(builder); builder.add(ACTIVE, Properties.LIT, Properties.POWERED);
        }
    }

    private static final class MapSeaLantern extends Block {
        MapSeaLantern(Settings settings) { super(settings); setDefaultState(getDefaultState().with(ACTIVE, true).with(Properties.LIT, true)); }
        @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) { builder.add(ACTIVE, Properties.LIT); }
    }

    private static final class MapLantern extends LanternBlock {
        MapLantern(Settings settings) { super(settings); setDefaultState(getDefaultState().with(ACTIVE, true).with(Properties.LIT, true)); }
        @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            super.appendProperties(builder); builder.add(ACTIVE, Properties.LIT);
        }
    }

    private static final class MapTorch extends TorchBlock implements Waterloggable {
        MapTorch(Settings settings) {
            super(ParticleTypes.FLAME, settings);
            setDefaultState(getDefaultState().with(ACTIVE, true).with(Properties.LIT, true).with(Properties.WATERLOGGED, false));
        }
        @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            super.appendProperties(builder); builder.add(ACTIVE, Properties.LIT, Properties.WATERLOGGED);
        }
        @Override protected FluidState getFluidState(BlockState state) { return water(state); }
        @Override public BlockState getPlacementState(ItemPlacementContext context) { return getDefaultState().with(Properties.WATERLOGGED, inWater(context)); }
        @Override public void randomDisplayTick(BlockState state, World world, BlockPos pos, Random random) {
            if (lit(state)) super.randomDisplayTick(state, world, pos, random);
        }
        @Override protected BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighbor,
                WorldAccess world, BlockPos pos, BlockPos neighborPos) {
            scheduleWater(state, world, pos);
            return super.getStateForNeighborUpdate(state, direction, neighbor, world, pos, neighborPos);
        }
    }

    private static final class MapWallTorch extends WallTorchBlock implements Waterloggable {
        // Vanilla delegates this to its shared standing-torch item; this fallback owns its block item.
        @Override public String getTranslationKey() { return "block.starrailexpress.wall_train_torch"; }
        MapWallTorch(Settings settings) {
            super(ParticleTypes.FLAME, settings);
            setDefaultState(getDefaultState().with(ACTIVE, true).with(Properties.LIT, true).with(Properties.WATERLOGGED, false));
        }
        @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            super.appendProperties(builder); builder.add(ACTIVE, Properties.LIT, Properties.WATERLOGGED);
        }
        @Override protected FluidState getFluidState(BlockState state) { return water(state); }
        @Override public @Nullable BlockState getPlacementState(ItemPlacementContext context) {
            BlockState state = super.getPlacementState(context);
            return state == null ? null : state.with(Properties.WATERLOGGED, inWater(context));
        }
        @Override public void randomDisplayTick(BlockState state, World world, BlockPos pos, Random random) {
            if (lit(state)) super.randomDisplayTick(state, world, pos, random);
        }
        @Override protected BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighbor,
                WorldAccess world, BlockPos pos, BlockPos neighborPos) {
            scheduleWater(state, world, pos);
            return super.getStateForNeighborUpdate(state, direction, neighbor, world, pos, neighborPos);
        }
    }

    private static FluidState water(BlockState state) {
        return state.get(Properties.WATERLOGGED) ? Fluids.WATER.getStill(false) : Fluids.EMPTY.getDefaultState();
    }
    private static boolean inWater(ItemPlacementContext context) { return context.getWorld().getFluidState(context.getBlockPos()).getFluid() == Fluids.WATER; }
    private static void scheduleWater(BlockState state, WorldAccess world, BlockPos pos) {
        if (state.get(Properties.WATERLOGGED)) world.scheduleFluidTick(pos, Fluids.WATER, Fluids.WATER.getTickRate(world));
    }

    /** Opaque data carrier: a private field is copied on ingress and on egress, never interpreted as game logic. */
    private static final class PayloadEntity extends BlockEntity {
        private NbtCompound payload = new NbtCompound();
        PayloadEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }
        @Override protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            super.readNbt(nbt, registries);
            payload = nbt.copy();
            for (String reserved : List.of("id", "x", "y", "z")) payload.remove(reserved);
        }
        @Override protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            super.writeNbt(nbt, registries);
            for (String key : payload.getKeys()) nbt.put(key, payload.get(key).copy());
        }
        @Override public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registries) { return createNbt(registries); }
        @Override public BlockEntityUpdateS2CPacket toUpdatePacket() { return BlockEntityUpdateS2CPacket.create(this); }
    }
}
