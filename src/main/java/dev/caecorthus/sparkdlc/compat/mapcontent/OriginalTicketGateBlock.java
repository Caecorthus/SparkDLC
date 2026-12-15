/*
 * Port of StarRailExpress's io.wifi.starrailexpress.content.block.TicketGateBlock and
 * TicketGateBlockEntity, licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. Ticket validation belongs to the scene
 * commerce of a live round (its passes are the paper tickets the port sells); the block keeps
 * the exact original door state family, pairing rules and the entity's auto-close ticker.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockSetType;
import net.minecraft.block.BlockState;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Ticket gate: a copper door carrying the legacy {@code trainmurdermystery:ticket_gate} entity
 * on its lower half. Bare hands never swing it — the interaction is consumed unanswered, so no
 * player can bypass the fare by hand, exactly the restriction the scene commerce enforces in a
 * round. The entity ticks the original two-second auto-close: once the door stands open for 40
 * ticks it swings shut again on its own, whether or not a round is live.
 * <p>
 * 检票门：铜门，下半格携带旧 trainmurdermystery:ticket_gate 实体。徒手永远扳不动——交互被静默消耗，
 * 任何玩家都无法徒手绕过票检，这正是局内场景交易层执行的同一限制。实体驱动原版两秒自动关闭：门
 * 一旦敞开 40 tick 便自行合拢，无论局是否在运行。
 */
public class OriginalTicketGateBlock extends DoorBlock implements BlockEntityProvider {
    /** Ticks an opened gate holds before closing itself — the original two seconds. / 开闸保持的 tick 数——原版两秒。 */
    public static final int AUTO_CLOSE_TICKS = 40;

    public OriginalTicketGateBlock(Settings settings) {
        super(BlockSetType.COPPER, settings);
    }

    /**
     * The gate never answers a hand: in a round the scene commerce consumes every use before
     * this fires, and outside one there is simply nothing a bare hand may do here. 闸机绝不
     * 响应徒手：局内场景交易层在此之前已消耗每次使用，局外徒手本来就没有任何可做的。
     */
    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        return ActionResult.CONSUME;
    }

    @Override
    public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return state.get(HALF) == DoubleBlockHalf.LOWER ? new Entity(pos, state) : null;
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(World world, BlockState state,
            BlockEntityType<T> type) {
        if (world.isClient || state.get(HALF) != DoubleBlockHalf.LOWER
                || type != OriginalSceneBlocks.entityType(OriginalSceneBlocks.TMM, OriginalSceneBlocks.TICKET_GATE)) {
            return null;
        }
        return (w, p, s, entity) -> Entity.serverTick(w, p, s);
    }

    /**
     * The gate payload under the legacy {@code trainmurdermystery:ticket_gate} type:
     * {@code TicketId}/{@code TicketName} verbatim, plus the original auto-close ticker.
     * <p>
     * 旧 trainmurdermystery:ticket_gate 类型下的闸机载荷：TicketId/TicketName 逐字，外加原版
     * 自动关闭 tick。
     */
    public static class Entity extends BlockEntity {
        private String ticketId = "";
        private String ticketName = "";
        private int openTicks;

        public Entity(BlockPos pos, BlockState state) {
            super(OriginalSceneBlocks.entityType(OriginalSceneBlocks.TMM, OriginalSceneBlocks.TICKET_GATE), pos, state);
        }

        public String ticketId() {
            return ticketId;
        }

        public String ticketName() {
            return ticketName;
        }

        /** Restarts the auto-close countdown of an open gate. / 重新开始已开闸门的自动关闭倒计时。 */
        public void restartAutoClose() {
            openTicks = 0;
        }

        /**
         * The original auto-close ticker, verbatim: once the lower half stands open for forty
         * ticks it swings shut again, upper half in tow. 原版自动关闭 tick，逐字：下半格一旦敞开
         * 40 tick，便连同上半格重新合拢。
         */
        static void serverTick(World world, BlockPos pos, BlockState state) {
            if (state.get(HALF) != DoubleBlockHalf.LOWER) {
                return;
            }
            Entity entity = world.getBlockEntity(pos) instanceof Entity gate ? gate : null;
            if (entity == null) {
                return;
            }
            if (!state.get(DoorBlock.OPEN)) {
                entity.openTicks = 0;
                return;
            }
            entity.openTicks++;
            if (entity.openTicks < AUTO_CLOSE_TICKS) {
                return;
            }
            entity.openTicks = 0;
            world.setBlockState(pos, state.with(DoorBlock.OPEN, false), Block.NOTIFY_ALL);
            BlockState upper = world.getBlockState(pos.up());
            if (upper.isOf(state.getBlock()) && upper.get(HALF) == DoubleBlockHalf.UPPER) {
                world.setBlockState(pos.up(), upper.with(DoorBlock.OPEN, false), Block.NOTIFY_ALL);
            }
        }

        @Override
        protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
            super.writeNbt(nbt, registryLookup);
            nbt.putString("TicketId", ticketId);
            nbt.putString("TicketName", ticketName);
        }

        @Override
        protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
            super.readNbt(nbt, registryLookup);
            ticketId = nbt.getString("TicketId");
            ticketName = nbt.getString("TicketName");
        }

        @Override
        public @Nullable BlockEntityUpdateS2CPacket toUpdatePacket() {
            return BlockEntityUpdateS2CPacket.create(this);
        }

        @Override
        public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registryLookup) {
            return createNbt(registryLookup);
        }
    }
}
