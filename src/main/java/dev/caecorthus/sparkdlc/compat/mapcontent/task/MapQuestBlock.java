package dev.caecorthus.sparkdlc.compat.mapcontent.task;

import net.minecraft.util.shape.VoxelShape;
import net.minecraft.block.*;
import net.minecraft.block.entity.*;
import net.minecraft.fluid.*;
import net.minecraft.item.*;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.Properties;
import net.minecraft.util.*;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import org.jetbrains.annotations.Nullable;

/** Exact historical quest identity, with opaque fields retained alongside playable supported kinds. */
public class MapQuestBlock extends Block implements BlockEntityProvider, Waterloggable {
    public static BlockEntityType<QuestEntity> TYPE;
    public MapQuestBlock(Settings settings) { super(settings); setDefaultState(getDefaultState().with(Properties.WATERLOGGED, false)); }
    public static void register() {
        var id = Identifier.of("starrailexpress", "minigame_quest_block");
        if (Registries.BLOCK.containsId(id)) return;
        var block = Registry.register(Registries.BLOCK, id, new MapQuestBlock(AbstractBlock.Settings.copy(Blocks.COMMAND_BLOCK).nonOpaque().noCollision().dropsNothing()));
        Registry.register(Registries.ITEM, id, new BlockItem(block, new Item.Settings()));
        var panelId = Identifier.of("starrailexpress", "minigame_quest_panel");
        Block panel = Registries.BLOCK.getOrEmpty(panelId).orElseGet(() -> Registry.register(Registries.BLOCK,
                panelId, new Panel(AbstractBlock.Settings.copy(block))));
        if (!Registries.ITEM.containsId(panelId)) Registry.register(Registries.ITEM, panelId, new BlockItem(panel, new Item.Settings()));
        TYPE = Registry.register(Registries.BLOCK_ENTITY_TYPE, Identifier.of("starrailexpress", "minigame_quest"),
                BlockEntityType.Builder.create(QuestEntity::new, block, panel).build(null));
    }
    @Override public BlockRenderType getRenderType(BlockState state) { return BlockRenderType.INVISIBLE; }

    private static final class Panel extends MapQuestBlock {
        Panel(Settings settings) {
            super(settings);
            setDefaultState(getDefaultState().with(Properties.FACING, Direction.NORTH));
        }
        @Override protected void appendProperties(StateManager.Builder<Block,BlockState> builder) {
            super.appendProperties(builder);
            builder.add(Properties.FACING);
        }
        @Override public BlockState getPlacementState(ItemPlacementContext context) {
            return super.getPlacementState(context).with(Properties.FACING, context.getSide());
        }
        @Override protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
            return switch (state.get(Properties.FACING)) {
                case NORTH -> createCuboidShape(0, 0, 15.9, 16, 16, 16);
                case SOUTH -> createCuboidShape(0, 0, 0, 16, 16, 0.1);
                case WEST -> createCuboidShape(15.9, 0, 0, 16, 16, 16);
                case EAST -> createCuboidShape(0, 0, 0, 0.1, 16, 16);
                case UP -> createCuboidShape(0, 0, 0, 16, 0.1, 16);
                case DOWN -> createCuboidShape(0, 15.9, 0, 16, 16, 16);
            };
        }
    }
    @Override protected void appendProperties(StateManager.Builder<Block,BlockState> builder) { builder.add(Properties.WATERLOGGED); }
    @Override public BlockState getPlacementState(ItemPlacementContext context) { return getDefaultState().with(Properties.WATERLOGGED, context.getWorld().getFluidState(context.getBlockPos()).isOf(Fluids.WATER)); }
    @Override protected FluidState getFluidState(BlockState state) { return state.get(Properties.WATERLOGGED) ? Fluids.WATER.getStill(false) : Fluids.EMPTY.getDefaultState(); }
    @Override protected BlockState getStateForNeighborUpdate(BlockState state, Direction dir, BlockState neighbor, WorldAccess world, BlockPos pos, BlockPos neighborPos) {
        if (state.get(Properties.WATERLOGGED)) world.scheduleFluidTick(pos, Fluids.WATER, Fluids.WATER.getTickRate(world));
        return super.getStateForNeighborUpdate(state, dir, neighbor, world, pos, neighborPos);
    }
    @Override protected ActionResult onUse(BlockState state, World world, BlockPos pos, net.minecraft.entity.player.PlayerEntity player, BlockHitResult hit) {
        if (!world.isClient && player instanceof ServerPlayerEntity server) MapMinigameService.open(server, pos);
        return ActionResult.SUCCESS;
    }
    @Override public BlockEntity createBlockEntity(BlockPos pos, BlockState state) { return new QuestEntity(pos,state); }
    public static final class QuestEntity extends BlockEntity {
        private NbtCompound original = new NbtCompound();
        public QuestEntity(BlockPos pos, BlockState state) { super(TYPE,pos,state); }
        public String minigame() { return original.contains("MinigameId") ? original.getString("MinigameId") : "math"; }
        public boolean sabotage() { return original.getBoolean("IsSabotageTrigger"); }
        public NbtCompound settings() { return original.copy(); }
        public void configure(String type, boolean marker) {
            if (!dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration.MINIGAMES.contains(type)) throw new IllegalArgumentException("Unsupported minigame");
            original.putString("MinigameId",type); original.putBoolean("IsTaskMarker",marker); markDirty();
            if (world != null) world.updateListeners(pos,getCachedState(),getCachedState(),2);
        }
        @Override protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            super.readNbt(nbt,registries); original=nbt.copy();
            for (String key:java.util.List.of("id","x","y","z")) original.remove(key);
        }
        @Override protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            super.writeNbt(nbt,registries); for (String key:original.getKeys()) nbt.put(key,original.get(key).copy());
        }
        @Override public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registries) { return createNbt(registries); }
        @Override public @Nullable BlockEntityUpdateS2CPacket toUpdatePacket() { return BlockEntityUpdateS2CPacket.create(this); }
    }
}
