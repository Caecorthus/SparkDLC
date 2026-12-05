package dev.caecorthus.sparkdlc.gamemode.teamfight.loadout;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;

/**
 * One gun of a loadout: the TACZ gun id and the attachment picked for each slot (a slot without an entry is empty).
 * A wish, not a fact: the server checks it against the catalog before it is stored and again when the gun is built.
 * 配装中的一把枪：TACZ 枪械 id 以及各槽位选中的配件（没有条目的槽位为空）。它只是愿望而非事实：服务端在保存前按目录校验一次，
 * 造枪时再校验一次。
 */
public record GunChoice(Identifier gunId, Map<GunSlot, Identifier> attachments) {

    private static final String GUN_KEY = "Gun";
    private static final String ATTACHMENTS_KEY = "Attachments";

    public static final PacketCodec<ByteBuf, GunChoice> PACKET_CODEC = PacketCodec.tuple(
            Identifier.PACKET_CODEC, GunChoice::gunId,
            PacketCodecs.<ByteBuf, GunSlot, Identifier, Map<GunSlot, Identifier>>map(
                    size -> new EnumMap<>(GunSlot.class), GunSlot.PACKET_CODEC, Identifier.PACKET_CODEC,
                    GunSlot.values().length),
            GunChoice::attachments,
            GunChoice::new);

    public GunChoice {
        EnumMap<GunSlot, Identifier> copy = new EnumMap<>(GunSlot.class);
        copy.putAll(attachments);
        attachments = java.util.Collections.unmodifiableMap(copy);
    }

    /** The gun with nothing attached. / 不带任何配件的这把枪。 */
    public static GunChoice bare(Identifier gunId) {
        return new GunChoice(gunId, Map.of());
    }

    /** This gun with {@code slot} set to {@code attachment}, or emptied by null. / 把 {@code slot} 设为 {@code attachment}，null 则清空。 */
    public GunChoice with(GunSlot slot, @Nullable Identifier attachment) {
        EnumMap<GunSlot, Identifier> next = new EnumMap<>(GunSlot.class);
        next.putAll(attachments);
        if (attachment == null) {
            next.remove(slot);
        } else {
            next.put(slot, attachment);
        }
        return new GunChoice(gunId, next);
    }

    /** The attachments keyed by TACZ's slot names. / 以 TACZ 槽位名为键的配件表。 */
    public Map<String, Identifier> attachmentsByName() {
        Map<String, Identifier> named = new java.util.LinkedHashMap<>();
        attachments.forEach((slot, id) -> named.put(slot.name(), id));
        return named;
    }

    public NbtCompound toNbt() {
        NbtCompound tag = new NbtCompound();
        tag.putString(GUN_KEY, gunId.toString());
        NbtCompound slots = new NbtCompound();
        attachments.forEach((slot, id) -> slots.putString(slot.name(), id.toString()));
        tag.put(ATTACHMENTS_KEY, slots);
        return tag;
    }

    /** Null for a tag that names no gun. / 标签没有写明枪械时返回 null。 */
    public static @Nullable GunChoice fromNbt(NbtCompound tag) {
        Identifier gun = Identifier.tryParse(tag.getString(GUN_KEY));
        if (gun == null || !tag.contains(GUN_KEY, NbtElement.STRING_TYPE)) {
            return null;
        }
        EnumMap<GunSlot, Identifier> attachments = new EnumMap<>(GunSlot.class);
        NbtCompound slots = tag.getCompound(ATTACHMENTS_KEY);
        for (String key : slots.getKeys()) {
            GunSlot slot = GunSlot.byName(key);
            Identifier id = Identifier.tryParse(slots.getString(key));
            if (slot != null && id != null) {
                attachments.put(slot, id);
            }
        }
        return new GunChoice(gun, attachments);
    }
}
