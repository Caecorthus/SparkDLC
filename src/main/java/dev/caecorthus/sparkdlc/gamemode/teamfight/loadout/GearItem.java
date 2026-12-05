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
    M67(SparkDlcItems::m67),
    LOCKPICK(() -> WatheItems.LOCKPICK),
    CROWBAR(() -> WatheItems.CROWBAR),
    STATIC_ROPE(SparkDlcItems::staticRopeDeployer, TeamFightRules.MAX_STATIC_ROPES),
    POWER_ASCENDER(SparkDlcItems::powerAscender);

    private static final GearItem[] VALUES = values();
    /** Every bit a loadout may carry. / 配装可以携带的全部位。 */
    public static final int ALL_MASK = (1 << VALUES.length) - 1;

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
     * How many of it a loadout may carry: one, except the static rope, a consumable of which a player picks up to
     * {@link TeamFightRules#MAX_STATIC_ROPES}.
     * 一份配装可以携带几个：一个；静力绳是消耗品，玩家可选至多 {@link TeamFightRules#MAX_STATIC_ROPES} 条。
     */
    public int maxCount() {
        return maxCount;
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
