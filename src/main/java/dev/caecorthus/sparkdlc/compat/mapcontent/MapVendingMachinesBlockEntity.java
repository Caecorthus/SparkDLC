/*
 * Behavioral port of StarRailExpress's VendingMachinesBlockEntity, GPL-3.0 by its authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Fabric/Yarn port with the exact historical shop NBT: a "shop" list of compounds carrying
 * price/currency/weight/item per entry. The original's file-binding addon layer is not ported
 * (it belongs to their operator tooling); stored entries survive verbatim either way.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The machine's stock: one {@code shop} list of offers, each a compound with {@code price},
 * {@code currency} (serialized name), {@code weight} and the {@code item} stack — written and
 * read exactly as the attachments store them, unknown currencies included.
 * <p>
 * 售货机的库存：shop 商品列表，每条是含 price、currency（序列化名）、weight 与 item 物品堆的复合——
 * 读写与附件存储完全一致，未知货币也原样保留。
 */
public class MapVendingMachinesBlockEntity extends BlockEntity {
    /** One stock entry of the historical shop list, parsed for display and purchase. / 历史商店列表的一条库存，为展示与购买而解析。 */
    public record Offer(ItemStack stack, int price, String currency, int weight) {
    }

    private final List<Offer> items = new ArrayList<>();
    /**
     * The shop entries exactly as read, unknown item ids and private keys included. Nothing in
     * this adaptation ever edits the stock (there is no editor), so write-back replays these
     * verbatim compounds; entries a mapmaker creates at runtime (none today) would serialize
     * from the parsed view instead. 按读取原样保留的 shop 条目，未知物品 ID 与私有键都在内。
     * 本适配层从不编辑库存（没有编辑器），写回时逐字重放这些复合；运行时新创建的条目
     * （目前没有）才会从解析视图序列化。
     */
    private final List<NbtCompound> rawEntries = new ArrayList<>();
    private int offerCursor;

    public MapVendingMachinesBlockEntity(BlockPos pos, BlockState state) {
        super(MapContentBlocks.vendingMachinesEntityType(), pos, state);
    }

    public List<Offer> offers() {
        return new ArrayList<>(items);
    }

    /** Steps the browsing cursor and answers the index to show. / 步进浏览游标并返回应展示的序号。 */
    public int nextOfferIndex(int size) {
        int index = Math.floorMod(offerCursor, Math.max(1, size));
        offerCursor = (index + 1) % Math.max(1, size);
        return index;
    }

    /** The index plain browsing currently rests on. / 普通浏览当前停留的序号。 */
    public int currentOfferIndex(int size) {
        return Math.floorMod(offerCursor - 1 + size, Math.max(1, size));
    }

    @Override
    protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        super.writeNbt(nbt, registryLookup);
        NbtList list = new NbtList();
        // Entries present at read time round-trip byte-faithful (deep copies, never mutated at
        // runtime); entries that appeared only at runtime serialize from the parsed view.
        // 读取时已有的条目按字节忠实往返（深拷贝，运行时从不修改）；运行时才出现的条目从解析视图序列化。
        for (int i = 0; i < rawEntries.size(); i++) {
            list.add(rawEntries.get(i).copy());
        }
        for (int i = rawEntries.size(); i < items.size(); i++) {
            Offer offer = items.get(i);
            NbtCompound entry = new NbtCompound();
            entry.putInt("price", offer.price());
            entry.putString("currency", offer.currency());
            entry.putInt("weight", offer.weight());
            if (!offer.stack().isEmpty()) {
                entry.put("item", offer.stack().encode(registryLookup));
            }
            list.add(entry);
        }
        nbt.put("shop", list);
    }

    @Override
    protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        super.readNbt(nbt, registryLookup);
        items.clear();
        rawEntries.clear();
        if (nbt.contains("shop", NbtElement.LIST_TYPE)) {
            NbtList list = nbt.getList("shop", NbtElement.COMPOUND_TYPE);
            for (NbtElement element : list) {
                if (!(element instanceof NbtCompound entry)) {
                    continue;
                }
                // Deep-copied before any parsing touches it, so write-back loses nothing —
                // a stack that fails to parse (unknown item id, absent registry entry) still
                // returns to disk exactly as it arrived. 在解析触碰之前深拷贝，写回不丢任何内容——
                // 解析失败的物品堆（未知物品 ID、注册表中缺失）仍按到来时的原样回到磁盘。
                rawEntries.add(entry.copy());
                int price = entry.getInt("price");
                String currency = entry.getString("currency");
                int weight = entry.getInt("weight");
                ItemStack stack = entry.contains("item")
                        ? ItemStack.fromNbtOrEmpty(registryLookup, entry.getCompound("item"))
                        : ItemStack.EMPTY;
                items.add(new Offer(stack, price, currency, weight));
            }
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
