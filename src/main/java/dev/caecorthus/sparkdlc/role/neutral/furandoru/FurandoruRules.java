/*
 * Derived from StarRailExpress THRedHouseRoles, GhostRoleData, CustomWinnerClass, RoleShopHandler and InstinctManager
 * at commit eaabe9d (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.furandoru;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The Devil's Sister (恶魔之妹, StarRailExpress {@code th_redhouse:furandoru}) rules (owner 2026-12-09), a crossover
 * neutral that wins alone: as the only living player, or alive when the round clock runs out. She starts with her own
 * crowbar (10 s cooldown). When only she and one other side (neutrals not counted) are left, the clock is cut to 90 s
 * and she glows for 60 s. While at least six minutes are left on the clock the killers' instinct does not show her.
 * She cannot hurt Remilia or the Maid Sakuya. StarRailExpress's Patchouli is not ported, so every Patchouli clause is
 * dropped (owner). Every number of the role lives here; safe on both sides.
 * 恶魔之妹（StarRailExpress {@code th_redhouse:furandoru}）规则（所有者 2026-12-09），独自获胜的联动中立：成为唯一存活的玩家，
 * 或存活到倒计时结束。开局自带她自己的撬棍（冷却 10 秒）。场上只剩她与另一个阵营（不含中立）时，倒计时缩短为 90 秒，她发光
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
    /** Shop prices, StarRailExpress. / 商店价格，沿用 StarRailExpress。 */
    public static final int KNIFE_PRICE = 130;
    public static final int FAKE_REVOLVER_PRICE = 50;
    public static final int DERRINGER_PRICE = 400;
    public static final int WIND_CHARGE_PRICE = 50;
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
     * Passive 2's trigger: she lives, and of the other living players' sides (neutrals not counted) at most one is
     * left, with at least one such player alive (StarRailExpress {@code startFuranLastStand}: civilians gone or killers
     * gone, not both).
     * 被动 2 的触发条件：她活着，其余存活玩家的阵营（不含中立）至多只剩一个，且至少还有一名这样的玩家（StarRailExpress
     * {@code startFuranLastStand}：平民没了或杀手没了，但不是都没了）。
     */
    public static boolean lastStand(int livingCivilianSide, int livingKillerSide) {
        return (livingCivilianSide <= 0 || livingKillerSide <= 0) && livingCivilianSide + livingKillerSide > 0;
    }

    /** Passive 3: true while the killers' instinct must not show her. / 被动 3：杀手直觉不得显示她时为 true。 */
    public static boolean hiddenFromKillerInstinct(long clockTicksLeft) {
        return clockTicksLeft >= INSTINCT_SAFE_CLOCK_TICKS;
    }
}
