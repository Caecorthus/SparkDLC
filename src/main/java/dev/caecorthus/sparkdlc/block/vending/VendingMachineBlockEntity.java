package dev.caecorthus.sparkdlc.block.vending;

import dev.caecorthus.sparkdlc.SparkDlcBlockEntities;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The goods of a vending machine, kept by its lower half. The offers are saved with the chunk, so a map keeps its
 * machines stocked after a restart and in the copy the lobby map reset makes (it copies block entity data). They are
 * also sent to clients with the chunk and on every change, because the machine's window shows them. Buying never
 * changes them: a machine sells without limit.
 * <p>
 * 售货机的商品，保存在它的下半部分。商品随区块保存，因此地图在重启后、以及在大厅地图重置复制出的副本里（它会复制方块实体
 * 数据）都保持原有货品。商品也随区块并在每次修改时发送给客户端，因为售货机的窗口会展示它们。购买从不改变它们：售货机不限量出售。
 */
public class VendingMachineBlockEntity extends BlockEntity {
    private static final String OFFERS_KEY = "offers";

    private List<VendingOffer> offers = List.of();

    public VendingMachineBlockEntity(BlockPos pos, BlockState state) {
        super(SparkDlcBlockEntities.vendingMachine(), pos, state);
    }

    /** Every slot up to the last filled one, gaps included. / 直到最后一个有货货位的全部货位，含中间的空位。 */
    public List<VendingOffer> offers() {
        return offers;
    }

    public VendingOffer offer(int slot) {
        return slot >= 0 && slot < offers.size() ? offers.get(slot) : VendingOffer.EMPTY;
    }

    /** Server: replaces every slot and sends the new goods to watching clients. / 服务端：替换全部货位并把新货品发给周围客户端。 */
    void setOffers(List<VendingOffer> offers) {
        this.offers = VendingOffer.normalize(offers);
        markDirty();
        if (world != null && !world.isClient) {
            BlockState state = getCachedState();
            world.updateListeners(pos, state, state, Block.NOTIFY_LISTENERS);
        }
    }

    @Override
    protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        super.readNbt(nbt, registries);
        List<VendingOffer> read = new ArrayList<>();
        NbtList list = nbt.getList(OFFERS_KEY, NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            NbtCompound entry = list.getCompound(i);
            int slot = VendingOffer.slotOf(entry);
            if (slot >= 0 && slot < VendingOffer.MAX_OFFERS) {
                while (read.size() <= slot) {
                    read.add(VendingOffer.EMPTY);
                }
                read.set(slot, VendingOffer.fromNbt(entry, registries));
            }
        }
        offers = VendingOffer.normalize(read);
    }

    @Override
    protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        super.writeNbt(nbt, registries);
        NbtList list = new NbtList();
        for (int slot = 0; slot < offers.size(); slot++) {
            VendingOffer offer = offers.get(slot);
            if (!offer.isEmpty()) {
                list.add(offer.toNbt(slot, registries));
            }
        }
        nbt.put(OFFERS_KEY, list);
    }

    @Override
    @Nullable
    public Packet<ClientPlayPacketListener> toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }

    @Override
    public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registries) {
        return createNbt(registries);
    }
}
