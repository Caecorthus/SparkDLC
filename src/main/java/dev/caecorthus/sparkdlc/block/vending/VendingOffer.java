package dev.caecorthus.sparkdlc.block.vending;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One slot of a vending machine: the stack a buyer receives (count and data components included), the currency and
 * the price. An empty stack is an empty slot. A machine has as many slots as its editor fills (owner 2026-12-01:
 * "货位不限"), shown in pages of {@link #PAGE_SIZE}; the first page is what its window shows. {@link #MAX_OFFERS} only
 * keeps a mistaken or hostile list from growing without end. {@link #sanitized()} is applied to everything that
 * arrives from a client or a saved world, so a machine never holds a negative price or an over-sized stack.
 * <p>
 * 售货机的一个货位：买家拿到的物品堆（含数量与数据组件）、货币和价格。空物品堆即空货位。编辑界面填多少货位，售货机就有多少
 * （所有者 2026-12-01：“货位不限”），按每页 {@link #PAGE_SIZE} 个分页显示；第一页就是橱窗里展示的那些。{@link #MAX_OFFERS}
 * 只用来防止出错或恶意的列表无限增长。来自客户端或存档的一切都会经过 {@link #sanitized()}，因此售货机里不会有负价格或超出上限的
 * 物品堆。
 */
public record VendingOffer(ItemStack stack, VendingCurrency currency, int price) {
    /** One page: three columns by five shelves, as drawn in the window. / 一页：三列五层，与橱窗里画的一致。 */
    public static final int COLUMNS = 3;
    public static final int ROWS = 5;
    public static final int PAGE_SIZE = COLUMNS * ROWS;
    /** Safety bound on the slots of one machine (60 pages). / 单台售货机货位数的安全上限（60 页）。 */
    public static final int MAX_OFFERS = PAGE_SIZE * 60;
    /**
     * Largest price of a slot: seven digits (owner 2026-12-01: 9999 was too low). Every currency's balance is an
     * {@code int} and prices travel as VarInts and are saved as NBT ints, so this is far inside what each stage
     * carries; it is bounded so that a price still fits the editor's field and a cell label of the two screens.
     * 单个货位的最高价格：七位数（所有者 2026-12-01：9999 太低）。每种货币的余额都是 {@code int}，价格在网络上是 VarInt、
     * 在存档里是 NBT int，这个上限远在各环节的承载范围之内；设上限是为了让价格仍能放进编辑界面的输入框和两个界面的货位标签。
     */
    public static final int MAX_PRICE = 9_999_999;

    public static final VendingOffer EMPTY = new VendingOffer(ItemStack.EMPTY, VendingCurrency.COIN, 0);

    /** The saved list of a whole stock, in a machine's or a merchant's data. / 整份货品的存档列表，位于售货机或商人的数据中。 */
    static final String OFFERS_KEY = "offers";
    private static final String SLOT_KEY = "slot";
    private static final String ITEM_KEY = "item";
    private static final String CURRENCY_KEY = "currency";
    private static final String PRICE_KEY = "price";

    public static final PacketCodec<RegistryByteBuf, VendingOffer> PACKET_CODEC = PacketCodec.tuple(
            ItemStack.OPTIONAL_PACKET_CODEC, VendingOffer::stack,
            VendingCurrency.PACKET_CODEC, VendingOffer::currency,
            PacketCodecs.VAR_INT, VendingOffer::price,
            VendingOffer::new
    ).xmap(VendingOffer::sanitized, offer -> offer);

    /** A whole machine on the wire (server to client); longer lists are refused. / 整台售货机的网络形式（服务端到客户端）；更长的列表被拒绝。 */
    public static final PacketCodec<RegistryByteBuf, List<VendingOffer>> LIST_PACKET_CODEC =
            PACKET_CODEC.collect(PacketCodecs.toList(MAX_OFFERS)).xmap(VendingOffer::normalize, list -> list);

    /**
     * At most one page on the wire. The editor saves page by page, because a client's custom payload is limited to
     * 32 KiB and a whole machine of item stacks could exceed it.
     * 网络上至多一页。编辑界面逐页保存，因为客户端自定义数据包限制在 32 KiB，整台售货机的物品堆可能超出。
     */
    public static final PacketCodec<RegistryByteBuf, List<VendingOffer>> PAGE_PACKET_CODEC =
            PACKET_CODEC.collect(PacketCodecs.toList(PAGE_SIZE)).xmap(page -> List.copyOf(page), page -> page);

    public boolean isEmpty() {
        return stack.isEmpty();
    }

    /** Clamped copy: price 0..{@link #MAX_PRICE}, count 1..max stack size. / 夹紧后的副本：价格 0..{@link #MAX_PRICE}，数量 1..最大堆叠数。 */
    public VendingOffer sanitized() {
        if (stack.isEmpty()) {
            return EMPTY;
        }
        ItemStack copy = stack.copy();
        copy.setCount(MathHelper.clamp(copy.getCount(), 1, copy.getMaxCount()));
        return new VendingOffer(copy, currency, MathHelper.clamp(price, 0, MAX_PRICE));
    }

    /** Same goods, currency and price: what a buyer saw is what the machine still sells. / 商品、货币与价格都相同：买家看到的就是售货机仍在卖的。 */
    public boolean sameAs(VendingOffer other) {
        return currency == other.currency && price == other.price && ItemStack.areEqual(stack, other.stack);
    }

    /**
     * Sanitized entries, empty slots in between kept (a map maker may leave gaps), trailing empty slots dropped, at
     * most {@link #MAX_OFFERS}.
     * 夹紧后的条目：保留中间的空货位（地图作者可能有意留空），去掉末尾的空货位，至多 {@link #MAX_OFFERS} 个。
     */
    public static List<VendingOffer> normalize(List<VendingOffer> offers) {
        List<VendingOffer> result = new ArrayList<>(Math.min(offers.size(), MAX_OFFERS));
        for (int i = 0; i < offers.size() && i < MAX_OFFERS; i++) {
            VendingOffer offer = offers.get(i);
            result.add(offer != null ? offer.sanitized() : EMPTY);
        }
        while (!result.isEmpty() && result.get(result.size() - 1).isEmpty()) {
            result.remove(result.size() - 1);
        }
        return Collections.unmodifiableList(result);
    }

    /** Number of pages {@code size} slots fill, at least one. / {@code size} 个货位占用的页数，至少一页。 */
    public static int pageCount(int size) {
        return Math.max(1, (size + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    /** The saved stock of {@code nbt}, slot for slot; entries outside the slots are ignored. / {@code nbt} 中保存的货品，逐个货位读取；货位范围之外的条目被忽略。 */
    public static List<VendingOffer> readList(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        List<VendingOffer> read = new ArrayList<>();
        NbtList list = nbt.getList(OFFERS_KEY, NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            NbtCompound entry = list.getCompound(i);
            int slot = entry.getInt(SLOT_KEY);
            if (slot >= 0 && slot < MAX_OFFERS) {
                while (read.size() <= slot) {
                    read.add(EMPTY);
                }
                read.set(slot, fromNbt(entry, registries));
            }
        }
        return normalize(read);
    }

    /** Saves the filled slots of {@code offers} into {@code nbt}. / 把 {@code offers} 中有货的货位存入 {@code nbt}。 */
    public static void writeList(NbtCompound nbt, List<VendingOffer> offers, RegistryWrapper.WrapperLookup registries) {
        NbtList list = new NbtList();
        for (int slot = 0; slot < offers.size(); slot++) {
            VendingOffer offer = offers.get(slot);
            if (!offer.isEmpty()) {
                list.add(offer.toNbt(slot, registries));
            }
        }
        nbt.put(OFFERS_KEY, list);
    }

    private NbtCompound toNbt(int slot, RegistryWrapper.WrapperLookup registries) {
        NbtCompound nbt = new NbtCompound();
        nbt.putInt(SLOT_KEY, slot);
        nbt.put(ITEM_KEY, stack.encode(registries));
        nbt.putString(CURRENCY_KEY, currency.id());
        nbt.putInt(PRICE_KEY, price);
        return nbt;
    }

    /** An unknown currency reads as coins, so a slot never vanishes. / 未知货币按金币读取，货位不会消失。 */
    private static VendingOffer fromNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        ItemStack stack = ItemStack.fromNbtOrEmpty(registries, nbt.getCompound(ITEM_KEY));
        VendingCurrency currency = VendingCurrency.byId(nbt.getString(CURRENCY_KEY));
        return new VendingOffer(stack, currency == null ? VendingCurrency.COIN : currency, nbt.getInt(PRICE_KEY))
                .sanitized();
    }
}
