package dev.caecorthus.sparkdlc.role.civilian.magicapprentice;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.item.apprenticewand.WandSpell;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Magic Apprentice rules (owner 2026-12-08), a crossover role adapted from StarRailExpress's Magic Apprentice: a
 * civilian police variant drawn only through the shared Vigilante slots. Its whole spell kit is the Apprentice Wand,
 * whose state lives on the item ({@code item.apprenticewand}); what belongs to the role is here: the starter wand,
 * coins and the spell shop. Pure constants and role checks, safe on both sides.
 * 魔法学徒规则（所有者 2026-12-08），改编自 StarRailExpress 魔法学徒的联动职业：只经共享义警警位抽取的平民警察变体。
 * 它的全部法术都在见习法杖上，状态存于物品（{@code item.apprenticewand}）；属于职业的部分在这里：开局法杖、金币与法术商店。
 * 纯常量与职业判定，两端可用。
 */
public final class MagicApprenticeRules {
    public static final Identifier ROLE_ID = SparkDLC.id("magic_apprentice");
    /**
     * StarRailExpress's own blue (62, 143, 210) = #3E8FD2. A crossover role keeps its StarRailExpress identity colour
     * (owner 2026-12-08), even though it is ΔE00 2.6 from the Vigilante; it was #305DA2 before that ruling.
     * StarRailExpress 原版蓝色 (62, 143, 210) = #3E8FD2。联动职业保留其残月身份色（所有者 2026-12-08），即使与义警只相差
     * ΔE00 2.6；该决定之前曾是 #305DA2。
     */
    public static final int ROLE_COLOR = 0x3E8FD2;

    // ---- Economy (the USEC model) / 经济（沿用 USEC 模式） ----
    /** Round-start balance; overwrites, never adds. / 开局余额；覆盖写入，不累加。 */
    public static final int INITIAL_MONEY = 0;
    /** Coins per completed task. / 每完成一个任务获得的金币。 */
    public static final int TASK_REWARD = 50;
    /** Passive coins every {@link #PASSIVE_INCOME_INTERVAL_TICKS}, no cap. / 每隔一段时间的被动金币，不设上限。 */
    public static final int PASSIVE_INCOME = 5;
    /** 10 s, aligned with Wathe's passive-money ticker. / 10 秒，与 Wathe 被动金币计时对齐。 */
    public static final int PASSIVE_INCOME_INTERVAL_TICKS = 200;
    /** {@code RolePassiveIncome}'s "no balance cap". / {@code RolePassiveIncome} 的“无余额上限”。 */
    public static final int PASSIVE_INCOME_NO_CAP = -1;

    // ---- Spell shop (StarRailExpress prices, in coins) / 法术商店（StarRailExpress 价格，金币） ----
    public static final int FROSTBALL_PRICE = 50;
    public static final int POISON_PRICE = 150;
    public static final int KNOCKBACK_PRICE = 150;
    public static final int FIRE_FIELD_PRICE = 250;
    public static final int ICE_FIELD_PRICE = 150;

    private MagicApprenticeRules() {
    }

    public static boolean isMagicApprenticeId(@Nullable Identifier roleId) {
        return ROLE_ID.equals(roleId);
    }

    public static boolean isMagicApprentice(@Nullable Role role) {
        return role != null && isMagicApprenticeId(role.identifier());
    }

    /**
     * Coin price of unlocking {@code spell} in the shop; the Fireball is never sold (every wand starts with it).
     * 在商店解锁 {@code spell} 的金币价格；火球术从不出售（每根法杖自带）。
     */
    public static int price(WandSpell spell) {
        return switch (spell) {
            case FIREBALL -> throw new IllegalArgumentException("The Fireball is never sold");
            case FROSTBALL -> FROSTBALL_PRICE;
            case POISON -> POISON_PRICE;
            case KNOCKBACK -> KNOCKBACK_PRICE;
            case FIRE_FIELD -> FIRE_FIELD_PRICE;
            case ICE_FIELD -> ICE_FIELD_PRICE;
        };
    }
}
