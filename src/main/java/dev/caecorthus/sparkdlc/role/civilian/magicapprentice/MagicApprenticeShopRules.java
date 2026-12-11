package dev.caecorthus.sparkdlc.role.civilian.magicapprentice;

import dev.caecorthus.sparkdlc.item.apprenticewand.ApprenticeWands;
import dev.caecorthus.sparkdlc.item.apprenticewand.WandSpell;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Stable contract: the Magic Apprentice's spell shop. Wathe builds the list on both sides and buys by index with no
 * version handshake, so the shape depends on the role alone: five entries, one per sold spell in {@link WandSpell}
 * order (Frostball, Poison, Knockback gust, Fire field, Ice field; the Fireball is never sold), with no stock limit.
 * Each entry unlocks its spell on a wand and sells no item; whether it can be bought right now (a wand to teach, the
 * spell not yet on it) is decided at purchase time and never changes the list.
 * 稳定契约：魔法学徒的法术商店。Wathe 在两端各自构建列表并按下标购买，没有版本握手，因此列表形状只取决于职业：五个条目，
 * 按 {@link WandSpell} 顺序每个出售的法术一条（冰球术、毒术、击退气流、火焰域、冰雪域；火球术从不出售），不限库存。
 * 每个条目在一根法杖上解锁对应法术、不出售物品；此刻能否购买（有法杖可学、法杖上尚未学会）在购买时判定，绝不影响列表形状。
 */
public final class MagicApprenticeShopRules {
    /** Refusal: no Apprentice Wand to teach (nothing is charged). / 拒绝：没有可学习的见习法杖（不扣钱）。 */
    public static final String NO_WAND_KEY = "message.sparkdlc.magic_apprentice.shop.no_wand";
    /** Refusal: the wand already knows the spell (nothing is charged). / 拒绝：法杖已经学会该法术（不扣钱）。 */
    public static final String ALREADY_LEARNED_KEY = "message.sparkdlc.magic_apprentice.shop.already_learned";
    /** Action-bar line after a purchase, with the spell name. / 购买后的动作栏提示，带法术名。 */
    public static final String LEARNED_KEY = "message.sparkdlc.magic_apprentice.shop.learned";

    private static final List<EntrySpec> ENTRIES = List.of(
            spec(WandSpell.FROSTBALL, Items.SNOWBALL),
            spec(WandSpell.POISON, Items.SPIDER_EYE),
            spec(WandSpell.KNOCKBACK, Items.FEATHER),
            spec(WandSpell.FIRE_FIELD, Items.FIRE_CHARGE),
            spec(WandSpell.ICE_FIELD, Items.POWDER_SNOW_BUCKET));

    private MagicApprenticeShopRules() {
    }

    private static EntrySpec spec(WandSpell spell, Item icon) {
        return new EntrySpec(spell, "sparkdlc_magic_apprentice_" + spell.key(), MagicApprenticeRules.price(spell),
                icon, "shop.sparkdlc.magic_apprentice." + spell.key());
    }

    /** Entries in shop order. / 按商店顺序排列的条目。 */
    public static List<EntrySpec> entries() {
        return ENTRIES;
    }

    /** The entry with this shop id, or null when it is not one of ours. / 该商店 id 对应的条目；不是本商店的条目时为 null。 */
    public static @Nullable EntrySpec entry(@Nullable String entryId) {
        for (EntrySpec spec : ENTRIES) {
            if (spec.id().equals(entryId)) {
                return spec;
            }
        }
        return null;
    }

    /**
     * The wand a purchase teaches: the main-hand wand if there is one, otherwise the first wand in inventory order;
     * null when the buyer holds no wand. Reads items only, never the holder's role.
     * 一次购买所教的法杖：主手有法杖时为主手法杖，否则为物品栏顺序中的第一根；买家没有法杖时为 null。只读取物品，从不读取持有者职业。
     */
    public static @Nullable ItemStack targetWand(PlayerEntity player) {
        ItemStack mainHand = player.getMainHandStack();
        if (ApprenticeWands.isWand(mainHand)) {
            return mainHand;
        }
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (ApprenticeWands.isWand(stack)) {
                return stack;
            }
        }
        return null;
    }

    /**
     * Pure purchase rule: null when the spell may be learned, otherwise the refusal's translation key.
     * 纯购买规则：可学习时返回 null，否则返回拒绝提示的翻译键。
     */
    public static @Nullable String denial(boolean hasWand, boolean alreadyLearned) {
        if (!hasWand) {
            return NO_WAND_KEY;
        }
        return alreadyLearned ? ALREADY_LEARNED_KEY : null;
    }

    /**
     * One entry: the spell it unlocks, its shop id, coin price, icon and display name key (description = key +
     * {@code .description}). / 单个条目：解锁的法术、商店 id、金币价格、图标与显示名键（描述为该键加 {@code .description}）。
     */
    public record EntrySpec(WandSpell spell, String id, int price, Item icon, String nameKey) {
    }
}
