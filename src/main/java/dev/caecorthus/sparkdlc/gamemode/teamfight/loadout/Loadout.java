package dev.caecorthus.sparkdlc.gamemode.teamfight.loadout;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;

import java.util.Optional;

/**
 * What a player wants to start a team fight round with (owner 2026-12-05): one primary gun, one secondary gun (a
 * pistol), any of the {@link GearItem}s as a bit mask, and the name of one of the administrator's armor sets ("" for
 * none). A wish: {@code TeamFightLoadouts.sanitize} decides what of it is granted.
 * 玩家希望带入团队战对局的初始装备（所有者 2026-12-05）：一把主武器、一把副武器（手枪）、以位掩码表示的任意 {@link GearItem}，
 * 以及管理员某一套护甲的名称（"" 表示不选）。它只是愿望：由 {@code TeamFightLoadouts.sanitize} 决定其中哪些被准许。
 */
public record Loadout(Optional<GunChoice> primary, Optional<GunChoice> secondary, int gear, int staticRopes,
                      String armorSet) {

    /** The longest armor-set name. / 护甲套名称的最大长度。 */
    public static final int MAX_NAME_LENGTH = 24;

    /** No guns chosen yet, a knife, no armor set. / 尚未选枪，带一把刀，不选护甲套。 */
    public static final Loadout EMPTY = new Loadout(Optional.empty(), Optional.empty(), GearItem.KNIFE.bit(), "");

    private static final String PRIMARY_KEY = "Primary";
    private static final String SECONDARY_KEY = "Secondary";
    private static final String GEAR_KEY = "Gear";
    private static final String STATIC_ROPES_KEY = "StaticRopes";
    private static final String ARMOR_SET_KEY = "ArmorSet";

    public static final PacketCodec<ByteBuf, Loadout> PACKET_CODEC = PacketCodec.tuple(
            PacketCodecs.optional(GunChoice.PACKET_CODEC), Loadout::primary,
            PacketCodecs.optional(GunChoice.PACKET_CODEC), Loadout::secondary,
            PacketCodecs.VAR_INT, Loadout::gear,
            PacketCodecs.VAR_INT, Loadout::staticRopes,
            PacketCodecs.string(MAX_NAME_LENGTH), Loadout::armorSet,
            Loadout::new);

    /**
     * {@code staticRopes} follows the gear mask: 0 without the static rope's bit, else 1 to its
     * {@link GearItem#maxCount}, whatever arrived.
     * {@code staticRopes} 跟随道具掩码：没有静力绳的位时为 0，否则为 1 到其 {@link GearItem#maxCount}，无论收到什么。
     */
    public Loadout {
        gear &= GearItem.ALL_MASK;
        staticRopes = (gear & GearItem.STATIC_ROPE.bit()) == 0 ? 0
                : Math.max(1, Math.min(GearItem.STATIC_ROPE.maxCount(), staticRopes));
        armorSet = armorSet.length() > MAX_NAME_LENGTH ? armorSet.substring(0, MAX_NAME_LENGTH) : armorSet;
    }

    /** One of every gear item of the mask. / 掩码中的每种道具各一个。 */
    public Loadout(Optional<GunChoice> primary, Optional<GunChoice> secondary, int gear, String armorSet) {
        this(primary, secondary, gear, 1, armorSet);
    }

    public boolean has(GearItem item) {
        return (gear & item.bit()) != 0;
    }

    /** How many of {@code item} the loadout carries. / 配装携带 {@code item} 的数量。 */
    public int count(GearItem item) {
        return !has(item) ? 0 : item == GearItem.STATIC_ROPE ? staticRopes : 1;
    }

    public Loadout withGear(GearItem item, boolean carried) {
        return withCount(item, carried ? Math.max(1, count(item)) : 0);
    }

    /** Carries {@code count} of {@code item}, clamped to 0..{@link GearItem#maxCount}. / 携带 {@code count} 个 {@code item}，限制在 0..{@link GearItem#maxCount}。 */
    public Loadout withCount(GearItem item, int count) {
        int clamped = Math.max(0, Math.min(item.maxCount(), count));
        return new Loadout(primary, secondary, clamped > 0 ? gear | item.bit() : gear & ~item.bit(),
                item == GearItem.STATIC_ROPE ? clamped : staticRopes, armorSet);
    }

    public Loadout withPrimary(Optional<GunChoice> gun) {
        return new Loadout(gun, secondary, gear, staticRopes, armorSet);
    }

    public Loadout withSecondary(Optional<GunChoice> gun) {
        return new Loadout(primary, gun, gear, staticRopes, armorSet);
    }

    public Loadout withArmorSet(String name) {
        return new Loadout(primary, secondary, gear, staticRopes, name);
    }

    public NbtCompound toNbt() {
        NbtCompound tag = new NbtCompound();
        primary.ifPresent(gun -> tag.put(PRIMARY_KEY, gun.toNbt()));
        secondary.ifPresent(gun -> tag.put(SECONDARY_KEY, gun.toNbt()));
        tag.putInt(GEAR_KEY, gear);
        tag.putInt(STATIC_ROPES_KEY, staticRopes);
        tag.putString(ARMOR_SET_KEY, armorSet);
        return tag;
    }

    /** An absent key reads as {@link #EMPTY}'s value. / 缺失的键按 {@link #EMPTY} 的取值读取。 */
    public static Loadout fromNbt(NbtCompound tag) {
        return new Loadout(
                tag.contains(PRIMARY_KEY, NbtElement.COMPOUND_TYPE)
                        ? Optional.ofNullable(GunChoice.fromNbt(tag.getCompound(PRIMARY_KEY))) : Optional.empty(),
                tag.contains(SECONDARY_KEY, NbtElement.COMPOUND_TYPE)
                        ? Optional.ofNullable(GunChoice.fromNbt(tag.getCompound(SECONDARY_KEY))) : Optional.empty(),
                tag.contains(GEAR_KEY, NbtElement.NUMBER_TYPE) ? tag.getInt(GEAR_KEY) : EMPTY.gear(),
                tag.contains(STATIC_ROPES_KEY, NbtElement.NUMBER_TYPE) ? tag.getInt(STATIC_ROPES_KEY) : 1,
                tag.getString(ARMOR_SET_KEY));
    }
}
