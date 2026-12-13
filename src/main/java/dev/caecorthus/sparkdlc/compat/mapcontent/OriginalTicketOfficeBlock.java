/*
 * Port of StarRailExpress's io.wifi.starrailexpress.content.block.TicketOfficeBlock and
 * TicketOfficeBlockEntity, licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. Selling belongs to the scene commerce of a
 * live round (the original's editor and shop screens are operator tooling outside this port's
 * scope); the block keeps the original model contract and the entity payload verbatim.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * Ticket office: a plain machine block whose entity is the whole shop —
 * {@code Price}/{@code Currency} of one pass, {@code Uses} of credit stamped onto it,
 * {@code MaxPurchases} per player and the {@code TicketId}/{@code TicketName} pair the matching
 * gates demand — exactly the archived keys.
 * <p>
 * 售票处：普通机器方块，其实体就是整个商店——一张票的 Price/Currency、压印其上的 Uses 额度、
 * 每位玩家的 MaxPurchases 上限与配套闸机要求的 TicketId/TicketName 对——与归档键完全一致。
 */
public class OriginalTicketOfficeBlock extends Block implements BlockEntityProvider {
    /**
     * Payment and prizes stay with the scene service on the server; the block only claims the click on
     * both sides, so a usable held item is not used as well. / 付款与奖品仍由服务端场景服务处理；方块只在
     * 两端认领这次点击，免得手上的可用物品被一并使用。
     */
    @Override
    protected net.minecraft.util.ActionResult onUse(BlockState state, net.minecraft.world.World world, BlockPos pos,
            net.minecraft.entity.player.PlayerEntity player, net.minecraft.util.hit.BlockHitResult hit) {
        return net.minecraft.util.ActionResult.SUCCESS;
    }

    public OriginalTicketOfficeBlock(Settings settings) {
        super(settings);
    }

    @Override
    public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    /**
     * The office payload under the legacy {@code trainmurdermystery:ticket_office} type. The
     * per-player purchase counters of the original are runtime-only state (never persisted, the
     * round resets them) and live in the scene commerce instance, exactly like the original's
     * own game-end wipe. 旧 trainmurdermystery:ticket_office 类型下的售票处载荷。原作的按人
     * 购买计数是纯运行时状态（从不持久化，局末清空），由场景交易实例持有，与原作自己的局末清空一致。
     */
    public static class Entity extends BlockEntity {
        private int price = 1;
        private String ticketName = "";
        private String currency = "money";
        private int uses = 1;
        private int maxPurchases = -1;
        private String ticketId = java.util.UUID.randomUUID().toString();

        public Entity(BlockPos pos, BlockState state) {
            super(OriginalSceneBlocks.entityType(OriginalSceneBlocks.TMM, OriginalSceneBlocks.TICKET_OFFICE), pos, state);
        }

        public int price() {
            return price;
        }

        public String ticketName() {
            return ticketName;
        }

        public String currency() {
            return currency;
        }

        public int uses() {
            return uses;
        }

        public int maxPurchases() {
            return maxPurchases;
        }

        public String ticketId() {
            return ticketId;
        }

        @Override
        protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
            super.writeNbt(nbt, registryLookup);
            nbt.putInt("Price", price);
            nbt.putString("TicketName", ticketName);
            nbt.putString("Currency", currency);
            nbt.putInt("Uses", uses);
            nbt.putInt("MaxPurchases", maxPurchases);
            nbt.putString("TicketId", ticketId);
        }

        @Override
        protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
            super.readNbt(nbt, registryLookup);
            price = Math.max(0, nbt.getInt("Price"));
            ticketName = nbt.getString("TicketName");
            currency = nbt.getString("Currency");
            uses = nbt.contains("Uses") ? nbt.getInt("Uses") : 1;
            maxPurchases = nbt.contains("MaxPurchases") ? nbt.getInt("MaxPurchases") : -1;
            String id = nbt.getString("TicketId");
            if (!id.isBlank()) {
                ticketId = id;
            }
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
