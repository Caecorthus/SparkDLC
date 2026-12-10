package dev.caecorthus.sparkdlc.role.civilian.junker;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * 拾荒者 Ragpicker — civilian who sees dropped items through walls and loots corpses.
 * <p>Ported from NoellesRoles' Parox build, where the role is {@code noellesroles:junker}, a civilian
 * ({@code isInnocent = true, canUseKiller = false}, real sanity, passenger stamina). This mod's copy keeps its own
 * id so the two can coexist.
 * 拾荒者——能隔着墙看见掉落物、并能从尸体上搜刮物品的平民。
 * <p>移植自 NoellesRoles 的 Parox 版本（原 id 为 {@code noellesroles:junker}），在原版里是平民
 * （{@code isInnocent = true, canUseKiller = false}、真实理智、乘客级体力）。本模组这份用自己的 id，两者可共存。
 */
public final class JunkerRules {

    public static final Identifier ROLE_ID = SparkDLC.id("ragpicker");

    /** Identity colour from the source build: (145, 135, 110). 沿用原实现的身份色 (145, 135, 110)。 */
    public static final int COLOR = 0x91876E;

    /** Round-start cooldown for this role's skill, in ticks (45 s, owner 2026-11-02).
     * 该身份技能的回合初始冷却（45 秒，所有者 2026-11-02）。 */
    public static final int INITIAL_COOLDOWN_TICKS = 45 * 20;

    /** How long the player must keep the corpse in sight, in ticks (5 s). 需要持续注视尸体的时长（5 秒）。 */
    public static final int SEARCH_TICKS_REQUIRED = 5 * 20;

    /** Maximum distance between the player and the corpse. 玩家与尸体的最大距离。 */
    public static final double SEARCH_RANGE = 3.0D;

    /** Cooldown after a successful loot, in ticks (70 s, owner 2026-12-09; was 60 s). 成功搜刮后的冷却（70 秒，所有者 2026-12-09；原为 60 秒）。 */
    public static final int SEARCH_COOLDOWN_TICKS = 70 * 20;

    /**
     * How many looted stacks that block a search may be carried at once (owner 2026-12-09; was 1): the search is
     * refused only while this many are still unspent.
     * 可同时携带的、会挡搜刮的战利品组数（所有者 2026-12-09；原为 1）：只有仍带着这么多未用完的战利品时才拒绝搜刮。
     */
    public static final int MAX_CARRIED_LOOT = 2;

    /**
     * Coins for trading one looted stack in (sneak + right-click at air, the former destroy; owner 2026-12-09). The
     * whole stack goes for this one price, whatever its count.
     * 把一组战利品换成金币的收入（潜行对空气右键，即原先的销毁；所有者 2026-12-09）。不论数量，整组只换这一份钱。
     */
    public static final int LOOT_TRADE_IN_COINS = 50;

    /** Shop row "search cooldown −30 s": id, price and the ticks it takes off. / 商店条目“搜刮冷却 −30 秒”：id、价格与减少的刻数。 */
    public static final String COOLDOWN_CUT_ENTRY_ID = "sparkdlc:ragpicker_cooldown_cut";
    public static final int COOLDOWN_CUT_PRICE = 50;
    public static final int COOLDOWN_CUT_TICKS = 30 * 20;

    /** Shop row of the 解剖袋 Dissection Bag. / 商店条目：解剖袋。 */
    public static final String DISSECTION_BAG_ENTRY_ID = "sparkdlc:dissection_bag";
    public static final int DISSECTION_BAG_PRICE = 200;

    /** Dropped items glow within this many blocks, through walls. 掉落物在这个半径内透墙高亮。 */
    public static final double LOOT_VISION_RANGE = 8.0D;

    private JunkerRules() {
    }

    /**
     * The ready tick after buying the cooldown cut, or null when nothing is left to cut (the purchase is then refused
     * for free). Never earlier than now.
     * 购买冷却缩减后的就绪刻；已无冷却可减时返回 null（此时免费拒绝购买）。绝不早于当前时间。
     */
    public static @Nullable Long readyTickAfterCut(long readyTick, long now) {
        return readyTick <= now ? null : Math.max(now, readyTick - COOLDOWN_CUT_TICKS);
    }

    /** The real (raw) role is the 拾荒者; never a disguise overlay. / 真实（原始）职业是拾荒者；绝不看伪装覆盖层。 */
    public static boolean isRagpicker(@Nullable Role role) {
        return role != null && ROLE_ID.equals(role.identifier());
    }
}
