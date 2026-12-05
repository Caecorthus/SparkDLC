package dev.caecorthus.sparkdlc.gamemode.teamfight.loadout;

import net.minecraft.entity.EquipmentSlot;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * The five places of an {@link ArmorSet}: the four vanilla armor slots and the headset slot ({@code headset}), which
 * is no equipment slot and gives no armor. The order is the wire and save order, so append only.
 * {@link ArmorSet} 的五个位置：四个原版护甲槽与耳机槽（{@code headset}）；耳机槽不是装备槽，也不提供护甲。顺序即线路与存档顺序，
 * 只能在末尾追加。
 */
public enum ArmorPiece {
    HEAD(EquipmentSlot.HEAD),
    CHEST(EquipmentSlot.CHEST),
    LEGS(EquipmentSlot.LEGS),
    FEET(EquipmentSlot.FEET),
    HEADSET(null);

    private final @Nullable EquipmentSlot slot;

    ArmorPiece(@Nullable EquipmentSlot slot) {
        this.slot = slot;
    }

    /** The vanilla slot, null for the headset. / 对应的原版槽位，耳机为 null。 */
    public @Nullable EquipmentSlot slot() {
        return slot;
    }

    /** Lower-case name, for lang keys and NBT. / 小写名称，用于语言键与 NBT。 */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
