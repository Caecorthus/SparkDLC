package dev.caecorthus.sparkdlc.gamemode.teamfight.loadout;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * One armor set an administrator offers to the Operators (owner 2026-12-05): a name and at most one item id per
 * {@link ArmorPiece}. The items are plain registry items, given as fresh default stacks; what may stand in a place
 * is decided by {@code TeamFightLoadouts.fits}.
 * 管理员提供给干员的一套护甲（所有者 2026-12-05）：一个名称，以及每个 {@link ArmorPiece} 至多一个物品 id。物品是普通的注册表物品，
 * 以全新的默认物品堆发放；某个位置可以放什么由 {@code TeamFightLoadouts.fits} 决定。
 */
public record ArmorSet(String name, List<Optional<Identifier>> pieces) {

    /** The most sets an administrator may keep. / 管理员最多可以保留的套数。 */
    public static final int MAX_SETS = 16;

    private static final ArmorPiece[] PIECES = ArmorPiece.values();
    private static final String NAME_KEY = "Name";

    public static final PacketCodec<ByteBuf, ArmorSet> PACKET_CODEC = PacketCodec.tuple(
            PacketCodecs.string(Loadout.MAX_NAME_LENGTH), ArmorSet::name,
            PacketCodecs.optional(Identifier.PACKET_CODEC).collect(PacketCodecs.toList(PIECES.length)),
            ArmorSet::pieces,
            ArmorSet::new);

    public static final PacketCodec<ByteBuf, List<ArmorSet>> LIST_CODEC =
            PACKET_CODEC.collect(PacketCodecs.toList(MAX_SETS));

    public ArmorSet {
        name = name.strip();
        name = name.length() > Loadout.MAX_NAME_LENGTH ? name.substring(0, Loadout.MAX_NAME_LENGTH) : name;
        // Always one entry per place, whatever arrived. / 无论收到什么，每个位置恒有一个条目。
        List<Optional<Identifier>> fixed = new ArrayList<>(PIECES.length);
        for (int i = 0; i < PIECES.length; i++) {
            fixed.add(i < pieces.size() && pieces.get(i) != null ? pieces.get(i) : Optional.empty());
        }
        pieces = Collections.unmodifiableList(fixed);
    }

    /** A set with nothing in it. / 一套空护甲。 */
    public static ArmorSet named(String name) {
        return new ArmorSet(name, List.of());
    }

    public Optional<Identifier> piece(ArmorPiece piece) {
        return pieces.get(piece.ordinal());
    }

    /** This set with {@code piece} set to {@code item}, or emptied by null. / 把 {@code piece} 设为 {@code item}，null 则清空。 */
    public ArmorSet with(ArmorPiece piece, @Nullable Identifier item) {
        List<Optional<Identifier>> next = new ArrayList<>(pieces);
        next.set(piece.ordinal(), Optional.ofNullable(item));
        return new ArmorSet(name, next);
    }

    public ArmorSet withName(String name) {
        return new ArmorSet(name, pieces);
    }

    public boolean isEmpty() {
        return pieces.stream().allMatch(Optional::isEmpty);
    }

    public NbtCompound toNbt() {
        NbtCompound tag = new NbtCompound();
        tag.putString(NAME_KEY, name);
        for (ArmorPiece piece : PIECES) {
            piece(piece).ifPresent(id -> tag.putString(nbtKey(piece), id.toString()));
        }
        return tag;
    }

    public static ArmorSet fromNbt(NbtCompound tag) {
        List<Optional<Identifier>> pieces = new ArrayList<>(PIECES.length);
        for (ArmorPiece piece : PIECES) {
            String key = nbtKey(piece);
            pieces.add(tag.contains(key) ? Optional.ofNullable(Identifier.tryParse(tag.getString(key)))
                    : Optional.empty());
        }
        return new ArmorSet(tag.getString(NAME_KEY), pieces);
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
