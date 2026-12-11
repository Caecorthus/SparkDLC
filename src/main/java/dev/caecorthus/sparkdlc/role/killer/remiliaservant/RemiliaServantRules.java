/*
 * Derived from StarRailExpress THRedHouseRoles, THRemiliaServantRole, RemiliaBloodServantRoleData and TouhouHandlers at
 * commit eaabe9d (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.remiliaservant;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Remilia's Servant (大小姐的仆从, StarRailExpress {@code th_redhouse:remilia_blood_servant}) rules (owner 2026-12-09):
 * never dealt, only made from a player Remilia killed ({@code role.killer.remilia}). StarRailExpress's "neutral for the
 * killers" does not exist in SparkDLC, so it is a killer (owner: "中立偏狼统一成为杀手"). It lives 180 s, can never kill
 * Remilia, tells no killer from the passengers except Remilia, is slowed and cannot use weapons or items in water or
 * rain, is slowed in bright light, and its shop sells what StarRailExpress's does: the knife, the revolver, the grenade
 * and the blackout. Every number of the role lives here; safe on both sides.
 * 大小姐的仆从（StarRailExpress {@code th_redhouse:remilia_blood_servant}）规则（所有者 2026-12-09）：从不发放，只能由被蕾米莉亚
 * 杀死的玩家转换而成（{@code role.killer.remilia}）。SparkDLC 没有残月的“中立偏狼”，因此它就是杀手（所有者：“中立偏狼统一成为
 * 杀手”）。它存活 180 秒，永远杀不死蕾米莉亚，除蕾米莉亚外分不清杀手与乘客，在水或雨中行动缓慢且无法使用武器与道具，在亮光下
 * 行动缓慢，商店与残月相同：刀、左轮、手雷与关灯。职业的全部数值都在这里；两端可用。
 */
public final class RemiliaServantRules {
    public static final Identifier ROLE_ID = SparkDLC.id("remilia_blood_servant");
    /**
     * StarRailExpress's own colour, Remilia's (113, 98, 121) = #716279; a crossover role keeps its StarRailExpress
     * colour (owner 2026-12-08). / StarRailExpress 原版颜色，与蕾米莉亚相同；联动职业保留残月身份色（所有者 2026-12-08）。
     */
    public static final int ROLE_COLOR = 0x716279;
    /** A servant lives 180 s (owner text, StarRailExpress {@code MAX_ALIVE}). / 仆从存活 180 秒。 */
    public static final int LIFETIME_TICKS = 180 * 20;
    /** Water, rain and light are checked every 40 ticks (StarRailExpress). / 每 40 刻检查一次水、雨与光照。 */
    public static final int ENVIRONMENT_CHECK_INTERVAL_TICKS = 40;
    /** Each check that finds water, rain or bright light gives 60 ticks of its effects. / 每次检查命中后给予 60 刻的效果。 */
    public static final int ENVIRONMENT_EFFECT_TICKS = 60;
    /** Slowness II (amplifier 1), StarRailExpress. / 缓慢 II（等级参数 1），StarRailExpress。 */
    public static final int SLOWNESS_AMPLIFIER = 1;
    /** Bright: block light above 6 at the eyes. / 亮：眼睛处方块光照高于 6。 */
    public static final int BLOCK_LIGHT_ABOVE = 6;
    /** Bright: sky light above 13 at the eyes while it is day. / 亮：白天时眼睛处天空光照高于 13。 */
    public static final int SKY_LIGHT_ABOVE = 13;
    /** Day ends at 13000 of the day clock (StarRailExpress {@code getDayTime() < 13000}). / 白天到日钟 13000 为止。 */
    public static final long DAY_END_TIME = 13000L;
    /** Balance set when the servant rises (StarRailExpress {@code setBalance(0)}). / 仆从站起时设置的余额。 */
    public static final int RISE_BALANCE = 0;

    /**
     * Wathe's own ids of the rows its shop keeps ({@code KillerShopBuilder}), the four StarRailExpress's
     * {@code THRemiliaServantRole.getShopEntries} sells (owner 2026-12-11: "仆从的商店不全。与残月核对"; the 2026-12-09
     * text "仅能购买刀和关灯" had left out the revolver and the grenade). The rows stay Wathe's own entries under Wathe's
     * ids, prices, stock and cooldowns, not StarRailExpress's prices: the blackout's cooldown is shared between killers
     * by that id. SparkDLC moved the lights-off to the tablet's sabotage page and takes the {@code blackout} row out of
     * every final shop list ({@code sabotage.SabotageShopFilter}), so the shop a servant sees sells the knife, the
     * revolver and the grenade, and it turns the lights off as every killer does, with the tablet it is given when it
     * rises.
     * 其商店保留的条目在 Wathe 中自己的 id（{@code KillerShopBuilder}），即残月 {@code THRemiliaServantRole.getShopEntries} 出售的
     * 四样（所有者 2026-12-11：“仆从的商店不全。与残月核对”；2026-12-09 的“仅能购买刀和关灯”漏了左轮与手雷）。条目保持为 Wathe
     * 自己的条目、id、价格、库存与冷却，不用残月的价格：关灯的冷却正是按该 id 在杀手之间共享的。SparkDLC 已把关灯移到平板的破坏页，
     * 并把 {@code blackout} 条目从所有最终商店列表中移除（{@code sabotage.SabotageShopFilter}），因此仆从看到的商店卖刀、左轮与
     * 手雷；它与每名杀手一样用平板关灯，平板在它站起时发放。
     */
    public static final String KNIFE_ENTRY_ID = "knife";
    public static final String REVOLVER_ENTRY_ID = "revolver";
    public static final String GRENADE_ENTRY_ID = "grenade";
    public static final String BLACKOUT_ENTRY_ID = "blackout";
    private static final Set<String> SHOP_ENTRY_IDS =
            Set.of(KNIFE_ENTRY_ID, REVOLVER_ENTRY_ID, GRENADE_ENTRY_ID, BLACKOUT_ENTRY_ID);

    private RemiliaServantRules() {
    }

    /** Whether its shop keeps the Wathe row with this id. / 其商店是否保留该 id 的 Wathe 条目。 */
    public static boolean sells(@Nullable String watheEntryId) {
        return watheEntryId != null && SHOP_ENTRY_IDS.contains(watheEntryId);
    }

    /**
     * Whether a servant dies of its lifetime now: still a servant, in an ACTIVE round, a living participant, with a
     * running timer that has reached {@code now}.
     * 仆从此刻是否因寿命耗尽而死：仍是仆从、处于 ACTIVE 回合、在局存活，且计时已经开始并到达 {@code now}。
     */
    public static boolean expires(boolean servant, boolean roundActive, boolean livingParticipant, long expireTick,
                                  long now) {
        return servant && roundActive && livingParticipant && expireTick > 0L && now >= expireTick;
    }

    /** The tick a servant that rises (or is made) at {@code now} dies. / 在 {@code now} 站起（或被设为仆从）的仆从死亡的时刻。 */
    public static long expireTick(long now) {
        return now + LIFETIME_TICKS;
    }

    /** Water, rain and light are looked at on these world ticks. / 在这些世界刻检查水、雨与光照。 */
    public static boolean isEnvironmentCheckTick(long worldTime) {
        return worldTime % ENVIRONMENT_CHECK_INTERVAL_TICKS == 0L;
    }

    /** What one environment check finds. / 一次环境检查的结果。 */
    public enum Fear {
        NONE,
        /** Bright light: slowed. / 亮光：减速。 */
        LIGHT,
        /** Water or rain: slowed, and no weapon or item can be used. / 水或雨：减速，且无法使用武器与道具。 */
        WATER
    }

    /**
     * Water or rain comes first and light is then not looked at (StarRailExpress {@code envCheck}).
     * 先看水或雨，命中后不再看光照（StarRailExpress {@code envCheck}）。
     */
    public static Fear fear(boolean inWaterOrRain, boolean brightLight) {
        if (inWaterOrRain) {
            return Fear.WATER;
        }
        return brightLight ? Fear.LIGHT : Fear.NONE;
    }

    public static boolean isServantId(@Nullable Identifier roleId) {
        return ROLE_ID.equals(roleId);
    }

    public static boolean isServant(@Nullable Role role) {
        return role != null && isServantId(role.identifier());
    }

    /**
     * Bright light for a servant: lamp light, or daylight under the sky; never during a blackout (StarRailExpress
     * {@code envCheck}). {@code dayTime} is the world's time of day (0..23999).
     * 对仆从而言的亮光：灯光，或露天的日光；关灯期间一律不算（StarRailExpress {@code envCheck}）。{@code dayTime} 是世界的日内
     * 时间（0..23999）。
     */
    public static boolean brightLight(int blockLight, int skyLight, long dayTime, boolean blackout) {
        if (blackout) {
            return false;
        }
        return blockLight > BLOCK_LIGHT_ABOVE || (skyLight > SKY_LIGHT_ABOVE && dayTime < DAY_END_TIME);
    }
}
