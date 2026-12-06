package dev.caecorthus.sparkdlc.gamemode.teamfight.loadout;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightRules;
import dev.doctor4t.wathe.index.WatheItems;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.util.Locale;
import java.util.function.Supplier;

/**
 * The melee weapons and tools an Operator may add to a loadout besides the two guns (owner 2026-12-05). Each is
 * the item itself, with its own rules and cooldowns. A loadout keeps them as a bit mask of ordinals, saved and
 * sent, so append only.
 * 干员在两把枪之外可以加入配装的近战武器与工具（所有者 2026-12-05）。每一项都是物品本身，沿用其自身的规则与冷却。配装以序号位掩码
 * 保存并发送它们，因此只能在末尾追加。
 */
public enum GearItem {
    KNIFE(() -> WatheItems.KNIFE),
    BAT(() -> WatheItems.BAT),
    TACTICAL_TOMAHAWK(SparkDlcItems::tacticalTomahawk),
    M67(SparkDlcItems::m67, TeamFightRules.MAX_M67),
    LOCKPICK(() -> WatheItems.LOCKPICK),
    CROWBAR(() -> WatheItems.CROWBAR),
    STATIC_ROPE(SparkDlcItems::staticRopeDeployer, TeamFightRules.MAX_STATIC_ROPES),
    POWER_ASCENDER(SparkDlcItems::powerAscender);

    private static final GearItem[] VALUES = values();
    /** Every bit a loadout may carry. / 配装可以携带的全部位。 */
    public static final int ALL_MASK = (1 << VALUES.length) - 1;
    /**
     * The bits of the melee weapons, of which a loadout carries at most one (owner 2026-12-05).
     * 近战武器的位；一份配装至多携带其中一件（所有者 2026-12-05）。
     */
    public static final int MELEE_MASK = KNIFE.bit() | BAT.bit() | TACTICAL_TOMAHAWK.bit();

    private final Supplier<Item> item;
    private final int maxCount;

    GearItem(Supplier<Item> item) {
        this(item, 1);
    }

    GearItem(Supplier<Item> item, int maxCount) {
        this.item = item;
        this.maxCount = maxCount;
    }

    /**
     * How many of it a loadout may carry: one, except the two consumables, the M67 (up to
     * {@link TeamFightRules#MAX_M67}) and the static rope (up to {@link TeamFightRules#MAX_STATIC_ROPES}). Choosing
     * a consumable starts at this number.
     * 一份配装可以携带几个：一个；两种消耗品除外，即 M67（至多 {@link TeamFightRules#MAX_M67} 个）与静力绳（至多
     * {@link TeamFightRules#MAX_STATIC_ROPES} 条）。选中消耗品时数量从这个值开始。
     */
    public int maxCount() {
        return maxCount;
    }

    /** Whether a loadout keeps a number of it. / 配装是否为它保存数量。 */
    public boolean counted() {
        return maxCount > 1;
    }

    /** One of the melee weapons, which exclude each other. / 是否为相互排斥的近战武器之一。 */
    public boolean melee() {
        return (bit() & MELEE_MASK) != 0;
    }

    public Item item() {
        return item.get();
    }

    public ItemStack stack() {
        return new ItemStack(item());
    }

    public int bit() {
        return 1 << ordinal();
    }

    /** Lower-case name, for lang keys. / 小写名称，用于语言键。 */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
