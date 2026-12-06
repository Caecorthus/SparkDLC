package dev.caecorthus.sparkdlc.gamemode.teamfight.loadout;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One armor set as the editor saves it (owner 2026-12-05: administrators upload the pieces from their own
 * inventory). The editor never sends an item: for every {@link ArmorPiece}, in order, it says where the server
 * finds the piece, which is {@link #KEEP} (the piece the stored set called {@code source} has there),
 * {@link #EMPTY}, {@link #WORN_HEADSET} (what the administrator wears in the headset slot) or a slot of the
 * administrator's own inventory (0-35 the main inventory, 36-39 feet to head, 40 the off hand).
 * {@code TeamFightLoadouts.editSets} resolves it.
 * 编辑界面保存的一套护甲（所有者 2026-12-05：管理员从自己的背包上传部件）。编辑界面从不发送物品：它按顺序为每个 {@link ArmorPiece}
 * 说明服务端到哪里取该部件，即 {@link #KEEP}（名为 {@code source} 的已保存护甲套在该位置的部件）、{@link #EMPTY}、
 * {@link #WORN_HEADSET}（管理员耳机槽中佩戴的物品），或管理员自己背包的一个栏位（0-35 为主背包，36-39 为脚到头，40 为副手）。
 * 由 {@code TeamFightLoadouts.editSets} 解析。
 *
 * @param name   the set's name after the edit / 编辑后的名称
 * @param source the stored set {@link #KEEP} refers to, "" for a new set / {@link #KEEP} 所指的已保存护甲套，新建的套为 ""
 * @param slots  one entry per {@link ArmorPiece} / 每个 {@link ArmorPiece} 一个条目
 */
public record ArmorSetEdit(String name, String source, List<Integer> slots) {
    /** The piece stays what the stored set {@code source} has. / 沿用已保存护甲套 {@code source} 的部件。 */
    public static final int KEEP = -1;
    /** The place is empty. / 该位置留空。 */
    public static final int EMPTY = -2;
    /** The item in the administrator's headset slot. / 管理员耳机槽中的物品。 */
    public static final int WORN_HEADSET = -3;

    private static final int PIECES = ArmorPiece.values().length;

    public static final PacketCodec<ByteBuf, ArmorSetEdit> PACKET_CODEC = PacketCodec.tuple(
            PacketCodecs.string(Loadout.MAX_NAME_LENGTH), ArmorSetEdit::name,
            PacketCodecs.string(Loadout.MAX_NAME_LENGTH), ArmorSetEdit::source,
            PacketCodecs.VAR_INT.collect(PacketCodecs.toList(PIECES)), ArmorSetEdit::slots,
            ArmorSetEdit::new);

    public static final PacketCodec<ByteBuf, List<ArmorSetEdit>> LIST_CODEC =
            PACKET_CODEC.collect(PacketCodecs.toList(ArmorSet.MAX_SETS));

    public ArmorSetEdit {
        name = name.strip();
        // Always one entry per place; a missing one keeps the stored piece. / 每个位置恒有一个条目；缺失的条目沿用已保存的部件。
        List<Integer> fixed = new ArrayList<>(PIECES);
        for (int i = 0; i < PIECES; i++) {
            fixed.add(i < slots.size() && slots.get(i) != null ? slots.get(i) : KEEP);
        }
        slots = Collections.unmodifiableList(fixed);
    }

    /** An unchanged stored set. / 一套未改动的已保存护甲。 */
    public static ArmorSetEdit keep(String name) {
        return new ArmorSetEdit(name, name, List.of());
    }

    public int slot(ArmorPiece piece) {
        return slots.get(piece.ordinal());
    }

    /** This edit with {@code piece} taken from {@code slot}. / 把 {@code piece} 改为取自 {@code slot}。 */
    public ArmorSetEdit with(ArmorPiece piece, int slot) {
        List<Integer> next = new ArrayList<>(slots);
        next.set(piece.ordinal(), slot);
        return new ArmorSetEdit(name, source, next);
    }

    public ArmorSetEdit withName(String name) {
        return new ArmorSetEdit(name, source, slots);
    }
}
