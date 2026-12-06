package dev.caecorthus.sparkdlc.gamemode.teamfight.loadout;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * What a player wants to start a team fight round with (owner 2026-12-05): one primary gun, one secondary gun (a
 * pistol), any of the {@link GearItem}s as a bit mask, and the name of one of the administrator's armor sets ("" for
 * none). A wish: {@code TeamFightLoadouts.sanitize} decides what of it is granted.
 * 玩家希望带入团队战对局的初始装备（所有者 2026-12-05）：一把主武器、一把副武器（手枪）、以位掩码表示的任意 {@link GearItem}，
 * 以及管理员某一套护甲的名称（"" 表示不选）。它只是愿望：由 {@code TeamFightLoadouts.sanitize} 决定其中哪些被准许。
 */
public record Loadout(Optional<GunChoice> primary, Optional<GunChoice> secondary, int gear, int staticRopes,
                      int grenades, String armorSet) {

    /** The longest armor-set name. / 护甲套名称的最大长度。 */
    public static final int MAX_NAME_LENGTH = 24;

    /** No guns chosen yet, a knife, no armor set. / 尚未选枪，带一把刀，不选护甲套。 */
    public static final Loadout EMPTY = new Loadout(Optional.empty(), Optional.empty(), GearItem.KNIFE.bit(), "");

    private static final String PRIMARY_KEY = "Primary";
    private static final String SECONDARY_KEY = "Secondary";
    private static final String GEAR_KEY = "Gear";
    private static final String STATIC_ROPES_KEY = "StaticRopes";
    private static final String GRENADES_KEY = "Grenades";
    private static final String ARMOR_SET_KEY = "ArmorSet";

    public static final PacketCodec<ByteBuf, Loadout> PACKET_CODEC = PacketCodec.tuple(
            PacketCodecs.optional(GunChoice.PACKET_CODEC), Loadout::primary,
            PacketCodecs.optional(GunChoice.PACKET_CODEC), Loadout::secondary,
            PacketCodecs.VAR_INT, Loadout::gear,
            PacketCodecs.VAR_INT, Loadout::staticRopes,
            PacketCodecs.VAR_INT, Loadout::grenades,
            PacketCodecs.string(MAX_NAME_LENGTH), Loadout::armorSet,
            Loadout::new);

    /**
     * Whatever arrived, the record holds a loadout the rules allow: at most one melee weapon (of several the first
     * in {@link GearItem} order is kept), and {@code staticRopes} and {@code grenades} following the gear mask, 0
     * without the item's bit, else 1 to its {@link GearItem#maxCount}.
     * 无论收到什么，记录保存的都是规则允许的配装：至多一件近战武器（有多件时保留 {@link GearItem} 顺序中的第一件）；{@code staticRopes}
     * 与 {@code grenades} 跟随道具掩码，没有该道具的位时为 0，否则为 1 到其 {@link GearItem#maxCount}。
     */
    public Loadout {
        gear &= GearItem.ALL_MASK;
        int melee = gear & GearItem.MELEE_MASK;
        gear = (gear & ~GearItem.MELEE_MASK) | Integer.lowestOneBit(melee);
        staticRopes = bounded(gear, GearItem.STATIC_ROPE, staticRopes);
        grenades = bounded(gear, GearItem.M67, grenades);
        armorSet = armorSet.length() > MAX_NAME_LENGTH ? armorSet.substring(0, MAX_NAME_LENGTH) : armorSet;
    }

    /**
     * Every consumable of the mask at its full number, which is what choosing one starts at.
     * 掩码中的每种消耗品都取满额数量，即选中时的起始数量。
     */
    public Loadout(Optional<GunChoice> primary, Optional<GunChoice> secondary, int gear, String armorSet) {
        this(primary, secondary, gear, GearItem.STATIC_ROPE.maxCount(), GearItem.M67.maxCount(), armorSet);
    }

    private static int bounded(int gear, GearItem item, int count) {
        return (gear & item.bit()) == 0 ? 0 : Math.max(1, Math.min(item.maxCount(), count));
    }

    public boolean has(GearItem item) {
        return (gear & item.bit()) != 0;
    }

    /** How many of {@code item} the loadout carries. / 配装携带 {@code item} 的数量。 */
    public int count(GearItem item) {
        return !has(item) ? 0 : item == GearItem.STATIC_ROPE ? staticRopes : item == GearItem.M67 ? grenades : 1;
    }

    /** The melee weapon carried, or null. / 携带的近战武器，没有则为 null。 */
    public @Nullable GearItem melee() {
        for (GearItem item : GearItem.values()) {
            if (item.melee() && has(item)) {
                return item;
            }
        }
        return null;
    }

    /**
     * Carries {@code item} or not. An item that was not carried starts at its {@link GearItem#maxCount} (owner
     * 2026-12-05: a chosen grenade or rope defaults to four); a melee weapon replaces the one carried.
     * 携带或不携带 {@code item}。原本未携带的道具从其 {@link GearItem#maxCount} 开始（所有者 2026-12-05：选中的手雷或绳索默认为四个）；
     * 近战武器会替换掉已携带的那件。
     */
    public Loadout withGear(GearItem item, boolean carried) {
        return withCount(item, !carried ? 0 : has(item) ? count(item) : item.maxCount());
    }

    /**
     * Carries {@code count} of {@code item}, clamped to 0..{@link GearItem#maxCount}; a melee weapon replaces the one
     * carried.
     * 携带 {@code count} 个 {@code item}，限制在 0..{@link GearItem#maxCount}；近战武器会替换掉已携带的那件。
     */
    public Loadout withCount(GearItem item, int count) {
        int clamped = Math.max(0, Math.min(item.maxCount(), count));
        int mask = clamped == 0 ? gear & ~item.bit()
                : (item.melee() ? gear & ~GearItem.MELEE_MASK : gear) | item.bit();
        return new Loadout(primary, secondary, mask,
                item == GearItem.STATIC_ROPE ? clamped : staticRopes,
                item == GearItem.M67 ? clamped : grenades, armorSet);
    }

    public Loadout withPrimary(Optional<GunChoice> gun) {
        return new Loadout(gun, secondary, gear, staticRopes, grenades, armorSet);
    }

    public Loadout withSecondary(Optional<GunChoice> gun) {
        return new Loadout(primary, gun, gear, staticRopes, grenades, armorSet);
    }

    public Loadout withArmorSet(String name) {
        return new Loadout(primary, secondary, gear, staticRopes, grenades, name);
    }

    public NbtCompound toNbt() {
        NbtCompound tag = new NbtCompound();
        primary.ifPresent(gun -> tag.put(PRIMARY_KEY, gun.toNbt()));
        secondary.ifPresent(gun -> tag.put(SECONDARY_KEY, gun.toNbt()));
        tag.putInt(GEAR_KEY, gear);
        tag.putInt(STATIC_ROPES_KEY, staticRopes);
        tag.putInt(GRENADES_KEY, grenades);
        tag.putString(ARMOR_SET_KEY, armorSet);
        return tag;
    }

    /**
     * An absent key reads as {@link #EMPTY}'s value; a loadout saved before consumables had a number keeps one static
     * rope and gets the full number of grenades.
     * 缺失的键按 {@link #EMPTY} 的取值读取；在消耗品有数量之前保存的配装保留一条静力绳，手雷取满额数量。
     */
    public static Loadout fromNbt(NbtCompound tag) {
        return new Loadout(
                tag.contains(PRIMARY_KEY, NbtElement.COMPOUND_TYPE)
                        ? Optional.ofNullable(GunChoice.fromNbt(tag.getCompound(PRIMARY_KEY))) : Optional.empty(),
                tag.contains(SECONDARY_KEY, NbtElement.COMPOUND_TYPE)
                        ? Optional.ofNullable(GunChoice.fromNbt(tag.getCompound(SECONDARY_KEY))) : Optional.empty(),
                tag.contains(GEAR_KEY, NbtElement.NUMBER_TYPE) ? tag.getInt(GEAR_KEY) : EMPTY.gear(),
                tag.contains(STATIC_ROPES_KEY, NbtElement.NUMBER_TYPE) ? tag.getInt(STATIC_ROPES_KEY) : 1,
                tag.contains(GRENADES_KEY, NbtElement.NUMBER_TYPE) ? tag.getInt(GRENADES_KEY)
                        : GearItem.M67.maxCount(),
                tag.getString(ARMOR_SET_KEY));
    }
}
