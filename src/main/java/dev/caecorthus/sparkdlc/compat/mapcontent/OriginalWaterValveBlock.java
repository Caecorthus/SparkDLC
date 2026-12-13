/*
 * Port of StarRailExpress's org.agmas.noellesroles.content.block.scene.WaterValveBlock (on top
 * of io.wifi.starrailexpress.content.block.PanelBlock) and WaterValveBlockEntity, licensed
 * GPL-3.0 by their authors; original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The leak lifecycle — opening on sabotage,
 * closing after the repair minigame, announcing the last repair — is owned by the scene devices
 * of a live round, which write the original active/closed properties; the block keeps the exact
 * original multiface state family.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.MultifaceGrowthBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.WorldView;
import org.jetbrains.annotations.Nullable;

/**
 * Water valve: the panel family's six face booleans ({@code north/east/south/west/up/down})
 * plus {@code active} and {@code closed}, exactly the stored state family — the archived
 * states carry no waterlogged key because the original's panel base never adds it. An active
 * (leaking) valve glows at light level 8 like the original; the cutout render layer is what
 * the original registers for the transparent panel texture. The entity carries only the
 * optional {@code PartnerX/Y/Z} triple of the original.
 * <p>
 * 水阀：镶板族的六个朝向布尔（north/east/south/west/up/down）加 active 与 closed，精确的存储
 * 状态族——归档状态不含 waterlogged，因为原作的镶板基类从不添加它。激活（泄漏）的水阀与原版一致发出
 * 8 级光；镂空渲染层是原作为透明镶板贴图注册的层。实体仅携带原作的 PartnerX/Y/Z 可选三元组。
 */
public class OriginalWaterValveBlock extends MultifaceGrowthBlock implements BlockEntityProvider {
    public static final BooleanProperty ACTIVE = BooleanProperty.of("active");
    public static final BooleanProperty CLOSED = BooleanProperty.of("closed");

    public OriginalWaterValveBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(ACTIVE, false).with(CLOSED, false));
    }

    @Override
    protected MapCodec<? extends MultifaceGrowthBlock> getCodec() {
        return null;
    }

    @Override
    public net.minecraft.block.LichenGrower getGrower() {
        return null;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        super.appendProperties(builder);
        builder.add(ACTIVE, CLOSED);
    }

    // -----------------------------------------------------------------------------------------------------------
    // The panel contract of the original: never dies with its neighbors, and can always stay.
    // 原版镶板契约：绝不随邻居死亡，始终可以存活。
    // -----------------------------------------------------------------------------------------------------------

    @Override
    protected boolean canPlaceAt(BlockState state, WorldView world, BlockPos pos) {
        return true;
    }

    @Override
    protected BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
            WorldAccess world, BlockPos pos, BlockPos neighborPos) {
        return state;
    }

    @Override
    public boolean canGrowWithDirection(BlockView world, BlockState state, BlockPos pos, Direction direction) {
        return true;
    }

    @Override
    protected boolean canReplace(BlockState state, ItemPlacementContext context) {
        return context.getStack().isOf(asItem())
                && java.util.Arrays.stream(Direction.values()).anyMatch(direction -> !hasDirection(state, direction))
                && !context.shouldCancelInteraction();
    }

    @Override
    public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    /**
     * The valve payload under {@code noellesroles:water_valve}: nothing but the optional
     * partner position ({@code PartnerX/Y/Z}) the original writes for paired valves.
     * <p>
     * noellesroles:water_valve 下的水阀载荷：仅原作为配对水阀写入的可选配对位置（PartnerX/Y/Z）。
     */
    public static class Entity extends BlockEntity {
        private @Nullable BlockPos partnerPos;

        public Entity(BlockPos pos, BlockState state) {
            super(OriginalSceneBlocks.entityType(OriginalSceneBlocks.NR, OriginalSceneBlocks.WATER_VALVE), pos, state);
        }

        public @Nullable BlockPos partnerPos() {
            return partnerPos;
        }

        @Override
        protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
            super.writeNbt(nbt, registryLookup);
            if (partnerPos != null) {
                nbt.putInt("PartnerX", partnerPos.getX());
                nbt.putInt("PartnerY", partnerPos.getY());
                nbt.putInt("PartnerZ", partnerPos.getZ());
            }
        }

        @Override
        protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
            super.readNbt(nbt, registryLookup);
            partnerPos = nbt.contains("PartnerX")
                    ? new BlockPos(nbt.getInt("PartnerX"), nbt.getInt("PartnerY"), nbt.getInt("PartnerZ"))
                    : null;
        }
    }
}
