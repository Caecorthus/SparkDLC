/*
 * Derived from StarRailExpress THRedHouseRoles, GhostRoleData, CustomWinnerClass, RoleShopHandler and InstinctManager
 * at commit eaabe9d (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.furandoru;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The Devil's Sister (恶魔之妹, StarRailExpress {@code th_redhouse:furandoru}) rules (owner 2026-12-09), a crossover
 * neutral that wins alone: as the only living player, or alive when the round clock runs out. She starts with her own
 * crowbar (the Destruction Crowbar, 10 s cooldown, an item of no role). When only she and one other side (neutrals not
 * counted) are left, the clock is cut to 90 s and she glows for 60 s. While at least six minutes are left on the clock the killers' instinct does not show her.
 * She cannot hurt Remilia or the Maid Sakuya. StarRailExpress's Patchouli is not ported, so every Patchouli clause is
 * dropped (owner). Every number of the role lives here; safe on both sides.
 * 恶魔之妹（StarRailExpress {@code th_redhouse:furandoru}）规则（所有者 2026-12-09），独自获胜的联动中立：成为唯一存活的玩家，
 * 或存活到倒计时结束。开局自带她自己的撬棍（破坏撬棍，冷却 10 秒，不属于任何职业的物品）。场上只剩她与另一个阵营（不含中立）时，倒计时缩短为 90 秒，她发光
 * 60 秒。倒计时还剩至少六分钟时，杀手的直觉看不到她。她伤害不了蕾米莉亚与女仆长咲夜。残月的帕秋莉没有联动，因此所有关于帕秋莉
 * 的条款都删去（所有者）。职业的全部数值都在这里；两端可用。
 */
public final class FurandoruRules {
    public static final Identifier ROLE_ID = SparkDLC.id("furandoru");
    /**
     * StarRailExpress's own colour (177, 153, 130) = #B19982; a crossover role keeps its StarRailExpress colour (owner
     * 2026-12-08), so the ΔE00 ≥ 10 rule does not apply.
     * StarRailExpress 原版颜色 (177, 153, 130) = #B19982；联动职业保留残月身份色（所有者 2026-12-08），不适用 ΔE00 ≥ 10 规则。
     */
    public static final int ROLE_COLOR = 0xB19982;
    /** Drawn only from 12 players up, like the Rival Blades (lead's call). / 12 人起才抽取，与对立双刃相同（负责人的决定）。 */
    public static final int MIN_PLAYERS = 12;
    /** Her crowbar's cooldown: 10 s (owner text). / 她的撬棍的冷却：10 秒（所有者原文）。 */
    public static final int CROWBAR_COOLDOWN_TICKS = 10 * 20;
    /** Passive 2: the round clock is cut to 90 s when it shows more (owner text). / 被动 2：倒计时多于 90 秒时缩短为 90 秒。 */
    public static final int LAST_STAND_CLOCK_TICKS = 90 * 20;
    /** Passive 2: she glows for 60 s (owner text). / 被动 2：她发光 60 秒。 */
    public static final int LAST_STAND_GLOW_TICKS = 60 * 20;
    /**
     * Passive 3: while the round clock shows at least six minutes, the killers' instinct does not show her
     * (StarRailExpress {@code furandoruSafeTime = 6 * 60}, "6 分钟外安全").
     * 被动 3：倒计时还剩至少六分钟时，杀手的直觉看不到她（StarRailExpress {@code furandoruSafeTime = 6 * 60}，“6 分钟外安全”）。
     */
    public static final int INSTINCT_SAFE_CLOCK_TICKS = 6 * 60 * 20;
    /** Her own instinct shows every player in this green (StarRailExpress (2, 224, 2)). / 她自己的直觉把所有玩家显示为这种绿色。 */
    public static final int INSTINCT_COLOR = 0x02E002;
    /** Extra coins for each of her kills (StarRailExpress {@code setKillExtraCoinAwards(25)}). / 每次击杀的额外金币。 */
    public static final int KILL_BONUS_COINS = 25;
    /**
     * Coins for each completed (fake) task, the Pathogen's and Koko's number: with her kills, her only income. She
     * starts with none and has no passive income (StarRailExpress gives her neither; a Wathe neutral gets neither).
     * 每完成一个（假）任务的金币，与病原体、可可相同：加上击杀，这是她仅有的收入。开局没有金币，也没有被动收入（StarRailExpress
     * 两者都不给她；Wathe 中立两者都没有）。
     */
    public static final int TASK_COINS = 50;
    /** Shop prices, StarRailExpress. / 商店价格，沿用 StarRailExpress。 */
    public static final int KNIFE_PRICE = 130;
    /**
     * StarRailExpress's fake revolver row. Not sold: neither Spark-era Wathe, NoellesRoles nor this mod has such an
     * item (2026-12-09); the price waits here for the item.
     * StarRailExpress 的假左轮一行。暂不出售：Spark 版 Wathe、NoellesRoles 与本模组都没有这件物品（2026-12-09）；价格留在这里等物品。
     */
    public static final int FAKE_REVOLVER_PRICE = 50;
    /** Wathe's own body bag price ({@code KillerShopBuilder}). / Wathe 自己的裹尸袋价格（{@code KillerShopBuilder}）。 */
    public static final int BODY_BAG_PRICE = 100;
    public static final int DERRINGER_PRICE = 400;
    public static final int WIND_CHARGE_PRICE = 50;
    /**
     * Her blackout row's cooldown, Wathe's five minutes ({@code KillerShopBuilder}); its price is Wathe's too,
     * {@code GameConstants.getBlackoutPrice}. / 她的停电一行的冷却，Wathe 的五分钟；价格同样取 Wathe 的。
     */
    public static final int BLACKOUT_ROW_COOLDOWN_TICKS = 5 * 60 * 20;
    /**
     * Her shop rows, in order. Own ids: Wathe's {@code knife} / {@code body_bag} / {@code derringer} rows carry
     * Wathe's stock and price rules, and every row whose id is exactly {@code blackout} is taken out of every shop
     * (the lights sabotage moved to the killer tablet, {@code SabotageShopFilter}).
     * 她的商店各行，按顺序。使用自己的 id：Wathe 的 {@code knife} / {@code body_bag} / {@code derringer} 行带有 Wathe 的库存与
     * 价格规则，而 id 恰为 {@code blackout} 的行会被从所有商店移除（灯光破坏已移到杀手平板，{@code SabotageShopFilter}）。
     */
    public static final String KNIFE_ENTRY_ID = "sparkdlc_furandoru_knife";
    public static final String BODY_BAG_ENTRY_ID = "sparkdlc_furandoru_body_bag";
    public static final String DERRINGER_ENTRY_ID = "sparkdlc_furandoru_derringer";
    public static final String BLACKOUT_ENTRY_ID = "sparkdlc_furandoru_blackout";
    public static final String WIND_CHARGE_ENTRY_ID = "sparkdlc_furandoru_wind_charge";
    /** Her keyed instinct outranks the generic rules, like the Lone Walker's. / 她需按键的直觉优先于通用规则，与孤行者相同。 */
    public static final int INSTINCT_PRIORITY = 90;
    /** The broadcast line of passive 2. / 被动 2 的广播。 */
    public static final String LAST_STAND_MESSAGE_KEY = "message.sparkdlc.furandoru.last_stand";
    /** Replay: the global line "the Devil's Sister cut the clock"; stable replay contract. / 回放：全局记录“恶魔之妹拨快了时针”。 */
    public static final Identifier LAST_STAND_EVENT = SparkDLC.id("furandoru_last_stand");

    private FurandoruRules() {
    }

    public static boolean isFurandoruId(@Nullable Identifier roleId) {
        return ROLE_ID.equals(roleId);
    }

    public static boolean isFurandoru(@Nullable Role role) {
        return role != null && isFurandoruId(role.identifier());
    }

    /**
     * Passive 2's trigger: she lives, and the other living players, neutrals not counted, belong to exactly one side
     * (StarRailExpress {@code startFuranLastStand}: civilians gone or killers gone, not both; here every non-neutral
     * faction is a side, so the witches and Jiahao's side count too). {@code livingSides} is the number of distinct
     * sides among them ({@link #side}).
     * 被动 2 的触发条件：她活着，其余存活玩家（不含中立）恰好同属一个阵营（StarRailExpress {@code startFuranLastStand}：平民没了
     * 或杀手没了，但不是都没了；这里每个非中立阵营都算一方，因此魔女与嘉豪阵营也算）。{@code livingSides} 是其中不同阵营的数量
     * （{@link #side}）。
     */
    public static boolean lastStand(int livingSides) {
        return livingSides == 1;
    }

    /**
     * The side a living player counts as for passive 2, or null for a neutral: the civilians, the killers, or a third
     * faction under its own id (the witches, Jiahao's side). {@code effectiveFaction} is the player's effective
     * faction and {@code thirdFaction} whether that id is a third faction; a faction that is none of these (a custom
     * faction dealt in one of Wathe's buckets, such as the Murderous Witch's) falls back to {@code bucket}, the id of
     * the Wathe bucket its role sits in.
     * 被动 2 中一名存活玩家所属的一方，中立返回 null：平民、杀手，或以自身 id 计的第三阵营（魔女、嘉豪阵营）。{@code effectiveFaction}
     * 是该玩家的生效阵营，{@code thirdFaction} 表示该 id 是否为第三阵营；都不是时（发在 Wathe 某个桶里的自定义阵营，例如杀意魔女的
     * 阵营）退回 {@code bucket}，即其职业所在 Wathe 桶的 id。
     */
    public static @Nullable Identifier side(@Nullable Identifier effectiveFaction, boolean thirdFaction,
                                            @Nullable Identifier bucket) {
        if (FactionIds.CIVILIAN.equals(effectiveFaction) || FactionIds.KILLER.equals(effectiveFaction)) {
            return effectiveFaction;
        }
        if (effectiveFaction != null && thirdFaction) {
            return effectiveFaction;
        }
        if (FactionIds.NEUTRAL.equals(effectiveFaction) || FactionIds.NONE.equals(effectiveFaction) || effectiveFaction == null) {
            return null;
        }
        return FactionIds.CIVILIAN.equals(bucket) || FactionIds.KILLER.equals(bucket) ? bucket : null;
    }

    /** The new clock of passive 2: cut to 90 s when it shows more, never raised. / 被动 2 之后的倒计时：多于 90 秒时缩短，绝不调高。 */
    public static int lastStandClock(int clockTicksLeft) {
        return Math.min(clockTicksLeft, LAST_STAND_CLOCK_TICKS);
    }

    /** What her win rule answers. / 她的胜利规则的回答。 */
    public enum WinVerdict {
        /** No living sister: the rule says nothing. / 没有存活的恶魔之妹：规则不作答。 */
        SILENT,
        /** A sister lives and has not won: every other win is blocked. / 有恶魔之妹存活且尚未获胜：阻断其他一切胜利。 */
        BLOCK,
        /** Every living sister wins. / 所有存活的恶魔之妹获胜。 */
        WIN
    }

    /**
     * Her win (owner text): the only living player, or alive when the round clock runs out. Several living sisters
     * all win when the clock runs out; "the only living player" needs exactly one, so two sisters left alone block
     * each other until one dies or the clock runs out. {@code livingOthers} counts the living players who are not
     * sisters and count for the settlement.
     * 她的胜利（所有者原文）：成为唯一存活的玩家，或存活到倒计时结束。倒计时结束时所有存活的恶魔之妹一起获胜；“唯一存活的玩家”
     * 必须恰好一人，因此只剩两名恶魔之妹时互相阻断，直到其中一人死亡或倒计时结束。{@code livingOthers} 是计入结算、不是恶魔之妹的
     * 存活玩家数。
     */
    public static WinVerdict winVerdict(int livingSisters, int livingOthers, boolean clockRanOut) {
        if (livingSisters <= 0) {
            return WinVerdict.SILENT;
        }
        if (clockRanOut || (livingSisters == 1 && livingOthers <= 0)) {
            return WinVerdict.WIN;
        }
        return WinVerdict.BLOCK;
    }

    /**
     * Last Stand's Final Moment comes first, whatever else is true (owner 2026-12-09: "背水一战的最终时刻无论如何都是最高
     * 优先级"): while one runs and one of its Loose Ends lives, she answers nothing to a win check and the Final Moment's
     * own rules decide.
     * 背水一战的终局时刻无论如何都优先（所有者 2026-12-09：“背水一战的最终时刻无论如何都是最高优先级”）：终局时刻进行中且其亡命徒
     * 仍有人存活时，她对胜利判定不作任何答复，由终局时刻自己的规则裁定。
     */
    public static boolean finalMomentDecides(boolean finalMomentActive, boolean livingFinalMomentLooseEnd) {
        return finalMomentActive && livingFinalMomentLooseEnd;
    }

    /**
     * Whether the round clock has run out for her win: Wathe's {@code TIME}, and also a Final Moment whose clock is at
     * zero. The Final Moment never ends as a time win: at zero its Loose Ends drop dead and {@code TIME} is rewritten
     * (to {@code KILLERS} when no civilian is left) before any listener is asked, so without this she would answer
     * {@code BLOCK} every tick with the clock stuck at zero.
     * 对她的胜利而言倒计时是否已经结束：Wathe 的 {@code TIME}，以及倒计时归零的终局时刻。终局时刻从不以时间胜利结束：归零时其亡命徒
     * 当场暴毙，{@code TIME} 在任何监听器被询问之前就被改写（没有平民存活时改为 {@code KILLERS}），没有这一条她就会在倒计时停在零时
     * 每刻都答 {@code BLOCK}。
     */
    public static boolean clockRanOut(boolean timeStatus, boolean finalMomentActive, boolean clockAtZero) {
        return timeStatus || (finalMomentActive && clockAtZero);
    }

    /**
     * Her passive 2 waits while the Final Moment decides (owner: the Final Moment comes first): it would cut the Final
     * Moment's own three-minute clock to 90 s. The same condition as {@link #finalMomentDecides}: the moment's flag
     * stays set until the round ends, so "over" is "none of its Loose Ends lives", and then passive 2 can still happen.
     * 终局时刻裁定期间她的被动 2 等待（所有者：终局时刻优先）：否则会把终局时刻自己的三分钟倒计时缩短到 90 秒。条件与
     * {@link #finalMomentDecides} 相同：终局时刻的标记一直保留到回合结束，因此“结束”指其亡命徒已无人存活，此后被动 2 仍可触发。
     */
    public static boolean lastStandMayStart(boolean finalMomentActive, boolean livingFinalMomentLooseEnd) {
        return !finalMomentDecides(finalMomentActive, livingFinalMomentLooseEnd);
    }

    /**
     * Whether her instinct key also lights the dark, as a killer's does (StarRailExpress
     * {@code setCanUseInstinctAndNightVision}): a living sister holding the key. Client presentation; grants no killer
     * rights. / 她的直觉键是否像杀手那样同时照亮黑暗（StarRailExpress {@code setCanUseInstinctAndNightVision}）：按住直觉键的
     * 存活恶魔之妹。客户端表现；不授予杀手权限。
     */
    public static boolean usesKillerStyleInstinctLight(@Nullable Role role, boolean instinctHeld,
                                                       boolean playingAndAlive) {
        return instinctHeld && playingAndAlive && isFurandoru(role);
    }

    /** Passive 3: true while the killers' instinct must not show her. / 被动 3：杀手直觉不得显示她时为 true。 */
    public static boolean hiddenFromKillerInstinct(long clockTicksLeft) {
        return clockTicksLeft >= INSTINCT_SAFE_CLOCK_TICKS;
    }
}
