/*
 * Derived from StarRailExpress THRedHouseRoles and ModRolesInitialEventRegister at commit
 * 398b503c46e278a11b310343c47264121cebacea (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.maidsakuya;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.ActiveSkillGate;
import dev.caecorthus.sparkdlc.role.TimeStopSkill;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Maid Sakuya rules (owner 2026-12-08), a crossover role adapted from StarRailExpress's 十六夜咲夜: a civilian police
 * variant drawn only through the shared Vigilante slots, with a starter revolver, coins, a shop selling the Throwing
 * Knife and 十四夜, and the time stop 符卡：幻世「The World」 on the shared ability key (G). Every number of the role and the
 * pure decisions of its services live here, so they can be tested without a round or the time stop core. Safe on both
 * sides. The two items are items of no role ({@code item.throwingknife}, {@code item.shisiye}); only their shop rows
 * belong to the role.
 * 女仆长咲夜规则（所有者 2026-12-08），改编自 StarRailExpress 十六夜咲夜的联动职业：只经共享义警警位抽取的平民警察变体，开局带
 * 左轮，有金币，商店出售飞刀与十四夜，共享技能键（G）上是时停「符卡：幻世「The World」」。职业的全部数值及其服务的纯判定都在
 * 这里，因此无需对局或时停核心即可测试。两端可用。两件物品不属于任何职业（{@code item.throwingknife}、{@code item.shisiye}），
 * 属于职业的只是它们的商店条目。
 */
public final class MaidSakuyaRules {
    public static final Identifier ROLE_ID = SparkDLC.id("maid_sakuya");
    /**
     * StarRailExpress's own silver grey-blue (164, 173, 193) = #A4ADC1. A crossover role keeps its StarRailExpress
     * identity colour (owner 2026-12-08), so the 2026-12-07 ΔE00 ≥ 10 rule does not apply to it (ΔE00 6.2 from the
     * NoellesRoles Demon Hunter, 8.2 from the Blind).
     * StarRailExpress 原版银灰蓝 (164, 173, 193) = #A4ADC1。联动职业保留其残月身份色（所有者 2026-12-08），因此不适用
     * 2026-12-07 的 ΔE00 ≥ 10 规则（与 NoellesRoles 猎魔人相差 ΔE00 6.2，与盲人 8.2）。
     */
    public static final int ROLE_COLOR = 0xA4ADC1;

    /** Only random police draws require 18 players (owner 2026-12-24). / 只有随机抽取警位时才要求满 18 人（所有者 2026-12-24）。 */
    public static final int MIN_PLAYERS = 18;

    // ---- Economy / 经济 ----
    /** Round-start balance (owner 2026-12-24); overwrites, never adds. / 开局余额（所有者 2026-12-24）；覆盖写入，不累加。 */
    public static final int INITIAL_MONEY = 50;
    /** Coins per completed task. / 每完成一个任务获得的金币。 */
    public static final int TASK_REWARD = 50;
    /** Passive coins every {@link #PASSIVE_INCOME_INTERVAL_TICKS}, no cap. / 每隔一段时间的被动金币，不设上限。 */
    public static final int PASSIVE_INCOME = 5;
    /** 10 s, aligned with Wathe's passive-money ticker. / 10 秒，与 Wathe 被动金币计时对齐。 */
    public static final int PASSIVE_INCOME_INTERVAL_TICKS = 200;
    /** {@code RolePassiveIncome}'s "no balance cap". / {@code RolePassiveIncome} 的“无余额上限”。 */
    public static final int PASSIVE_INCOME_NO_CAP = -1;

    // ---- Shop (owner 2026-12-08: "飞刀 价格下调为150 十四夜价格下调为250") / 商店（所有者 2026-12-08） ----
    /** Bare shop-entry id of the Throwing Knife row. / 飞刀条目的商店 id（不带命名空间）。 */
    public static final String THROWING_KNIFE_ENTRY_ID = "sparkdlc_maid_sakuya_throwing_knife";
    /** StarRailExpress sold it for 325. / StarRailExpress 售价 325。 */
    public static final int THROWING_KNIFE_PRICE = 150;
    /** Bare shop-entry id of the 十四夜 row. / 十四夜条目的商店 id（不带命名空间）。 */
    public static final String SHISIYE_ENTRY_ID = "sparkdlc_maid_sakuya_shisiye";
    /** StarRailExpress sold it for 440. / StarRailExpress 售价 440。 */
    public static final int SHISIYE_PRICE = 250;

    // ---- Time stop (符卡：幻世「The World」) / 时停 ----
    /** Forced-cooldown store id of the time stop. / 时停的强制冷却存储 id。 */
    public static final Identifier TIME_STOP_SKILL_ID = SparkDLC.id("maid_sakuya_time_stop");
    /** 5 s (StarRailExpress {@code 20 * 5}). / 5 秒（StarRailExpress {@code 20 * 5}）。 */
    public static final int TIME_STOP_TICKS = 5 * 20;
    /**
     * 240 s after a time stop that started (StarRailExpress {@code cooldownSeconds(240)}). There is no opening
     * cooldown: StarRailExpress's skill sets no {@code initialCooldownTicks}; the opening safe time drops the request.
     * 一次成功开始的时停之后 240 秒（StarRailExpress {@code cooldownSeconds(240)}）。没有开局冷却：StarRailExpress 的技能没有设置
     * {@code initialCooldownTicks}；开局安全时间会丢弃请求。
     */
    public static final int TIME_STOP_COOLDOWN_TICKS = 240 * 20;
    /** Title announced to everyone; formatted gold and bold. / 向所有人播报的标题；金色加粗。 */
    public static final String TIME_STOP_TITLE_KEY = "title.sparkdlc.maid_sakuya.timestopper";
    static final TimeStopSkill TIME_STOP = new TimeStopSkill(MaidSakuyaRules::isMaidSakuya, TIME_STOP_TICKS,
            TIME_STOP_COOLDOWN_TICKS, TIME_STOP_TITLE_KEY,
            "message.sparkdlc.maid_sakuya.time_stop.cooldown", "message.sparkdlc.maid_sakuya.time_stop.busy");

    private MaidSakuyaRules() {
    }

    public static boolean isMaidSakuyaId(@Nullable Identifier roleId) {
        return ROLE_ID.equals(roleId);
    }

    public static boolean isMaidSakuya(@Nullable Role role) {
        return role != null && isMaidSakuyaId(role.identifier());
    }

    /**
     * The mover rule (owner: every Maid Sakuya moves in any time stop, her own or another's). Reads the raw role only;
     * whether a mover who killed lost her freedom is the core's state ({@code TimeStops.revokeMovement}).
     * 可行动规则（所有者：每名女仆长咲夜在任何时停中都能行动，无论是不是她发起的）。只读真实职业；击杀过的可行动者是否失去行动能力
     * 由核心状态决定（{@code TimeStops.revokeMovement}）。
     */
    public static boolean movesDuringTimeStop(@Nullable Role role) {
        return isMaidSakuya(role);
    }

    /** Outcome of a time-stop request. / 时停请求的结果。 */
    public enum TimeStopVerdict {
        /** Ask the core to start the time stop; the cooldown starts only if it did. / 请核心开始时停；只有确实开始才进入冷却。 */
        TRY_START,
        /** Refused silently; costs nothing. / 静默拒绝，不消耗任何东西。 */
        REFUSE,
        /** Still cooling down; the player is told how long. / 仍在冷却，提示剩余时间。 */
        COOLING_DOWN,
        /** Refused by Grand Witch Fear; the player is told why. / 被大魔女恐惧拒绝，并提示原因。 */
        FEARED
    }

    /**
     * Time-stop gate, checked in order (the Discoverer's Night Vision set): the real Maid Sakuya in an ACTIVE round,
     * playing, alive and not a spectator, not swallowed by a Taotie, not stunned by the Control Expert, not role-skill
     * blocked; then the cooldown, with its hint; Fear last, so its message only appears when the skill would otherwise
     * fire. Safe time, the Taotie daze and the Seeker, Riftwalker and Knight duel sessions drop the payload before it
     * gets here. A time stop that already runs is the core's answer ({@code TimeStops.start} returns false).
     * 时停门槛，按顺序检查（与探索者夜视相同）：处于 ACTIVE 回合的真实女仆长咲夜，在局存活且不是旁观者，未被饕餮吞下，未被控场专家
     * 眩晕，未被职业技能封锁；然后是冷却，带提示；恐惧最后检查，使其提示只在本可生效时出现。安全时间、饕餮眩晕以及搜寻者、隙行者与
     * 骑士决斗会话会在此之前丢弃数据包。已有时停在进行由核心作答（{@code TimeStops.start} 返回 false）。
     */
    public static TimeStopVerdict timeStopVerdict(boolean maidSakuya, boolean roundActive, boolean playingAndAlive,
                                                  boolean swallowed, boolean stunned, boolean roleSkillBlocked,
                                                  boolean ready, boolean feared) {
        ActiveSkillGate gate = ActiveSkillGate.of(maidSakuya, roundActive, playingAndAlive, swallowed, stunned,
                roleSkillBlocked, ready, feared);
        return switch (TimeStopSkill.verdict(gate)) {
            case REFUSE -> TimeStopVerdict.REFUSE;
            case COOLING_DOWN -> TimeStopVerdict.COOLING_DOWN;
            case FEARED -> TimeStopVerdict.FEARED;
            case TRY_START -> TimeStopVerdict.TRY_START;
        };
    }

    /**
     * The ready tick after a start attempt at {@code now}: the full cooldown when the time stop started, else unchanged
     * (a refused start, e.g. a time stop already running, costs nothing). Never earlier than a forced ready tick.
     * 在 {@code now} 尝试开始之后的就绪刻：时停确实开始时为完整冷却，否则不变（被拒绝的开始，例如已有时停在进行，不消耗任何东西）。
     * 绝不早于强制冷却设定的就绪刻。
     */
    public static long readyTickAfterStart(boolean started, long now, long currentReadyTick) {
        return TIME_STOP.readyTickAfterStart(started, now, currentReadyTick);
    }

    /**
     * The kill penalty ("当你在时停时击杀他人后，你也会进入时停状态", confirmed by the owner 2026-12-08): the player who
     * answers for a death ({@code DeathCause.attacker}) loses her freedom for the rest of the running time stop when she
     * is a Maid Sakuya and the victim is someone else. Whether a time stop runs is asked of the core only after this
     * holds, so no other role's kill ever reaches it.
     * 击杀惩罚（“当你在时停时击杀他人后，你也会进入时停状态”，所有者 2026-12-08 确认）：为一次死亡负责的玩家
     * （{@code DeathCause.attacker}）是女仆长咲夜、且死者是别人时，她在当前时停剩余时间里失去行动能力。只有此条件成立后才向核心询问
     * 是否正在时停，因此其他职业的击杀永远不会触及核心。
     */
    public static boolean killCanCostMovement(boolean attackerIsVictim, @Nullable Role attackerRole) {
        return !attackerIsVictim && isMaidSakuya(attackerRole);
    }
}
