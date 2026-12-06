package dev.caecorthus.sparkdlc.gamemode.teamfight.loadout;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One armor set an administrator offers to the Operators (owner 2026-12-05): a name and at most one item per
 * {@link ArmorPiece}. A piece is the very stack the administrator uploaded from their own inventory, with its
 * components (enchantments, a custom name, wear), and an Operator is given a copy of it; what may stand in a place
 * is decided by {@code TeamFightLoadouts.fits}. The stacks never come from a client: the editor names inventory
 * slots ({@link ArmorSetEdit}) and the server copies what it finds there.
 * 管理员提供给干员的一套护甲（所有者 2026-12-05）：一个名称，以及每个 {@link ArmorPiece} 至多一件物品。部件就是管理员从自己背包上传的
 * 那个物品堆，连同其组件（附魔、自定义名称、磨损），干员得到的是它的副本；某个位置可以放什么由 {@code TeamFightLoadouts.fits} 决定。
 * 物品堆从不来自客户端：编辑界面只指明背包栏位（{@link ArmorSetEdit}），由服务端复制该栏位里的物品。
 */
public record ArmorSet(String name, List<ItemStack> pieces) {

    /** The most sets an administrator may keep. / 管理员最多可以保留的套数。 */
    public static final int MAX_SETS = 16;

    private static final ArmorPiece[] PIECES = ArmorPiece.values();
    private static final String NAME_KEY = "Name";

    public static final PacketCodec<RegistryByteBuf, ArmorSet> PACKET_CODEC = PacketCodec.tuple(
            PacketCodecs.string(Loadout.MAX_NAME_LENGTH), ArmorSet::name,
            ItemStack.OPTIONAL_PACKET_CODEC.collect(PacketCodecs.toList(PIECES.length)), ArmorSet::pieces,
            ArmorSet::new);

    public static final PacketCodec<RegistryByteBuf, List<ArmorSet>> LIST_CODEC =
            PACKET_CODEC.collect(PacketCodecs.toList(MAX_SETS));

    public ArmorSet {
        name = name.strip();
        name = name.length() > Loadout.MAX_NAME_LENGTH ? name.substring(0, Loadout.MAX_NAME_LENGTH) : name;
        // Always one single-item entry per place, whatever arrived. / 无论收到什么，每个位置恒有一个数量为一的条目。
        List<ItemStack> fixed = new ArrayList<>(PIECES.length);
        for (int i = 0; i < PIECES.length; i++) {
            ItemStack stack = i < pieces.size() ? pieces.get(i) : null;
            fixed.add(stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
        }
        pieces = Collections.unmodifiableList(fixed);
    }

    /** A set with nothing in it. / 一套空护甲。 */
    public static ArmorSet named(String name) {
        return new ArmorSet(name, List.of());
    }

    /**
     * A copy of the stack in {@code piece}, {@link ItemStack#EMPTY} for an empty place; the caller may hand it out.
     * {@code piece} 位置物品堆的副本，空位置为 {@link ItemStack#EMPTY}；调用方可以直接发放它。
     */
    public ItemStack piece(ArmorPiece piece) {
        return pieces.get(piece.ordinal()).copy();
    }

    /** This set with {@code piece} set to a copy of {@code stack}, or emptied by an empty stack. / 把 {@code piece} 设为 {@code stack} 的副本，空物品堆则清空。 */
    public ArmorSet with(ArmorPiece piece, ItemStack stack) {
        List<ItemStack> next = new ArrayList<>(pieces);
        next.set(piece.ordinal(), stack);
        return new ArmorSet(name, next);
    }

    /**
     * This set with {@code piece} set to a fresh default stack of {@code item}, or emptied by null or an unknown id.
     * 把 {@code piece} 设为 {@code item} 全新的默认物品堆；null 或未知 id 则清空。
     */
    public ArmorSet with(ArmorPiece piece, @Nullable Identifier item) {
        return with(piece, defaultStack(item));
    }

    public ArmorSet withName(String name) {
        return new ArmorSet(name, pieces);
    }

    public boolean isEmpty() {
        return pieces.stream().allMatch(ItemStack::isEmpty);
    }

    // ItemStack has identity equality, so the record's own equals would call two equal sets different.
    // ItemStack 按引用判等，记录自带的 equals 会把内容相同的两套护甲判为不同。
    @Override
    public boolean equals(Object other) {
        if (!(other instanceof ArmorSet set) || !name.equals(set.name)) {
            return false;
        }
        for (int i = 0; i < PIECES.length; i++) {
            if (!ItemStack.areEqual(pieces.get(i), set.pieces.get(i))) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int hashCode() {
        int hash = name.hashCode();
        for (ItemStack stack : pieces) {
            hash = 31 * hash + ItemStack.hashCode(stack);
        }
        return hash;
    }

    public NbtCompound toNbt(RegistryWrapper.WrapperLookup registries) {
        NbtCompound tag = new NbtCompound();
        tag.putString(NAME_KEY, name);
        for (ArmorPiece piece : PIECES) {
            ItemStack stack = pieces.get(piece.ordinal());
            if (!stack.isEmpty()) {
                tag.put(nbtKey(piece), stack.encode(registries));
            }
        }
        return tag;
    }

    /**
     * Reads a set. A piece saved as a bare item id, which is how sets were stored before pieces were uploaded stacks,
     * reads as that item's default stack; a stack that no longer decodes reads as an empty place.
     * 读取一套护甲。以纯物品 id 保存的部件（部件改为上传的物品堆之前的存法）读作该物品的默认物品堆；无法再解码的物品堆读作空位置。
     */
    public static ArmorSet fromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registries) {
        List<ItemStack> pieces = new ArrayList<>(PIECES.length);
        for (ArmorPiece piece : PIECES) {
            String key = nbtKey(piece);
            if (tag.contains(key, NbtElement.STRING_TYPE)) {
                pieces.add(defaultStack(Identifier.tryParse(tag.getString(key))));
            } else if (tag.contains(key, NbtElement.COMPOUND_TYPE)) {
                pieces.add(ItemStack.fromNbt(registries, tag.getCompound(key)).orElse(ItemStack.EMPTY));
            } else {
                pieces.add(ItemStack.EMPTY);
            }
        }
        return new ArmorSet(tag.getString(NAME_KEY), pieces);
    }

    private static ItemStack defaultStack(@Nullable Identifier item) {
        return item != null && Registries.ITEM.containsId(item)
                ? Registries.ITEM.get(item).getDefaultStack() : ItemStack.EMPTY;
    }

    private static String nbtKey(ArmorPiece piece) {
        return switch (piece) {
            case HEAD -> "Head";
            case CHEST -> "Chest";
            case LEGS -> "Legs";
            case FEET -> "Feet";
            case HEADSET -> "Headset";
        };
    }
}
