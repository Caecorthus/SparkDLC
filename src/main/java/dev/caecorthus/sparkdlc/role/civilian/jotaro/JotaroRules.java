/*
 * Derived from StarRailExpress ModRoles (noellesroles:jojo) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.jotaro;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.ActiveSkillGate;
import dev.caecorthus.sparkdlc.role.TimeStopSkill;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Jotaro rules (承太郎, owner 2026-12-09), a crossover role adapted from StarRailExpress's Jotaro: a civilian of the
 * police side who is never drawn on his own, only dealt as the partner of a Dio
 * ({@code role.DioJotaroPairingService}). Every number of the role and the pure decisions of its services live here,
 * so they can be tested without a round or the time stop core. Safe on both sides. The Ora Fist and the Ripple are
 * items of no role ({@code item.orafist}, {@code item.ripple}).
 * 承太郎规则（所有者 2026-12-09），改编自 StarRailExpress 承太郎的联动职业：警察一侧的平民，从不单独抽取，只作为迪奥的搭档发放
 * （{@code role.DioJotaroPairingService}）。职业的全部数值及其服务的纯判定都在这里，因此无需对局或时停核心即可测试。两端可用。
 * 欧拉一拳与波纹之力不属于任何职业（{@code item.orafist}、{@code item.ripple}）。
 */
public final class JotaroRules {
    public static final Identifier ROLE_ID = SparkDLC.id("jotaro");
    /**
     * StarRailExpress's own yellow (255, 255, 0) = #FFFF00. A crossover role keeps its StarRailExpress identity colour
     * (owner 2026-12-08), so the 2026-12-07 ΔE00 ≥ 10 rule does not apply to it.
     * StarRailExpress 原版黄色 (255, 255, 0) = #FFFF00。联动职业保留其残月身份色（所有者 2026-12-08），因此不适用
     * 2026-12-07 的 ΔE00 ≥ 10 规则。
     */
    public static final int ROLE_COLOR = 0xFFFF00;

    // ---- Economy (StarRailExpress start, the Maid Sakuya's income) / 经济（残月的起始金额，女仆长咲夜的收入） ----
    /** Round-start balance (StarRailExpress {@code setBalance(100)}); overwrites, never adds. / 开局余额；覆盖写入，不累加。 */
    public static final int INITIAL_MONEY = 100;
    /** Coins per completed task. / 每完成一个任务获得的金币。 */
    public static final int TASK_REWARD = 50;
    /** Passive coins every {@link #PASSIVE_INCOME_INTERVAL_TICKS}, no cap. / 每隔一段时间的被动金币，不设上限。 */
    public static final int PASSIVE_INCOME = 5;
    /** 10 s, aligned with Wathe's passive-money ticker. / 10 秒，与 Wathe 被动金币计时对齐。 */
    public static final int PASSIVE_INCOME_INTERVAL_TICKS = 200;
    /** {@code RolePassiveIncome}'s "no balance cap". / {@code RolePassiveIncome} 的“无余额上限”。 */
    public static final int PASSIVE_INCOME_NO_CAP = -1;

    // ---- Shop (owner 2026-12-09: "商店可花费50金币购买波纹之力。背包里已有时无法购买，购买冷却1分30秒") / 商店 ----
    /** Bare shop-entry id of the Ripple row. / 波纹之力条目的商店 id（不带命名空间）。 */
    public static final String RIPPLE_ENTRY_ID = "sparkdlc_jotaro_ripple";
    public static final int RIPPLE_PRICE = 50;
    /** Only the shop row cools on purchase. / 购买后只有商店条目进入冷却。 */
    public static final int RIPPLE_PURCHASE_COOLDOWN_TICKS = 90 * 20;
    public static final String RIPPLE_ALREADY_OWNED_KEY = "message.sparkdlc.jotaro.ripple.already_owned";
    public static final String RIPPLE_COOLING_KEY = "message.sparkdlc.jotaro.ripple.cooling";

    // ---- Time stop (白金之星 世界) / 时停 ----
    /** Forced-cooldown store id of the time stop. / 时停的强制冷却存储 id。 */
    public static final Identifier TIME_STOP_SKILL_ID = SparkDLC.id("jotaro_time_stop");
    /** 5 s (owner 2026-12-09: "时停5s"; StarRailExpress {@code 100}). / 5 秒（所有者 2026-12-09：“时停5s”）。 */
    public static final int TIME_STOP_TICKS = 5 * 20;
    /**
     * 240 s after a time stop that started (owner 2026-12-09: "冷却240s"). No opening cooldown: StarRailExpress's skill
     * sets none; the opening safe time drops the request.
     * 一次成功开始的时停之后 240 秒（所有者 2026-12-09：“冷却240s”）。没有开局冷却：StarRailExpress 的技能未设置；开局安全时间
     * 会丢弃请求。
     */
    public static final int TIME_STOP_COOLDOWN_TICKS = 240 * 20;
    /** Title announced to everyone; formatted gold and bold. / 向所有人播报的标题；金色加粗。 */
    public static final String TIME_STOP_TITLE_KEY = "title.sparkdlc.jotaro.the_world";
    static final TimeStopSkill TIME_STOP = new TimeStopSkill(JotaroRules::isJotaro, TIME_STOP_TICKS,
            TIME_STOP_COOLDOWN_TICKS, TIME_STOP_TITLE_KEY,
            JotaroTimeStopService.COOLDOWN_KEY, JotaroTimeStopService.BUSY_KEY);

    // ---- Passive (owner 2026-12-09: "被动：枪的冷却增加一倍") / 被动 ----
    public static final int GUN_COOLDOWN_MULTIPLIER = 2;

    private JotaroRules() {
    }

    public static boolean isJotaroId(@Nullable Identifier roleId) {
        return ROLE_ID.equals(roleId);
    }

    /** The exact role, never a disguise. / 只认真实职业，不认伪装。 */
    public static boolean isJotaro(@Nullable Role role) {
        return role != null && isJotaroId(role.identifier());
    }

    /**
     * Mover rule ("像钟表匠一样免疫时停", owner 2026-12-09): a Jotaro moves in every time stop, whoever started it. The
     * owner of a stop moves through the core itself.
     * 可行动规则（“像钟表匠一样免疫时停”，所有者 2026-12-09）：承太郎在任何时停中都能行动，无论由谁发起。发起者的行动由核心自身保证。
     */
    public static boolean movesDuringTimeStop(@Nullable Role role) {
        return isJotaro(role);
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
     * Time-stop gate, the Maid Sakuya's, checked in the same order: the real Jotaro in an ACTIVE round, playing, alive
     * and not a spectator, not swallowed by a Taotie, not stunned, not role-skill blocked; then the cooldown, with its
     * hint; Fear last. A time stop that already runs is the core's answer ({@code TimeStops.start} returns false:
     * "时停不可覆盖其他时停").
     * 时停门槛，与女仆长咲夜相同、按同样顺序检查：处于 ACTIVE 回合的真实承太郎，在局存活且不是旁观者，未被饕餮吞下，未被眩晕，
     * 未被职业技能封锁；然后是冷却，带提示；恐惧最后检查。已有时停在进行由核心作答（{@code TimeStops.start} 返回 false：
     * “时停不可覆盖其他时停”）。
     */
    public static TimeStopVerdict timeStopVerdict(boolean jotaro, boolean roundActive, boolean playingAndAlive,
                                                  boolean swallowed, boolean stunned, boolean roleSkillBlocked,
                                                  boolean ready, boolean feared) {
        ActiveSkillGate gate = ActiveSkillGate.of(jotaro, roundActive, playingAndAlive, swallowed, stunned,
                roleSkillBlocked, ready, feared);
        return switch (TimeStopSkill.verdict(gate)) {
            case REFUSE -> TimeStopVerdict.REFUSE;
            case COOLING_DOWN -> TimeStopVerdict.COOLING_DOWN;
            case FEARED -> TimeStopVerdict.FEARED;
            case TRY_START -> TimeStopVerdict.TRY_START;
        };
    }

    /**
     * The ready tick after a start attempt at {@code now}: the full cooldown when the time stop started, else
     * unchanged (a refused start, e.g. another time stop running, costs nothing). Never earlier than a forced tick.
     * 在 {@code now} 尝试开始之后的就绪刻：时停确实开始时为完整冷却，否则不变（被拒绝的开始，例如已有别的时停在进行，不消耗
     * 任何东西）。绝不早于强制冷却设定的就绪刻。
     */
    public static long readyTickAfterStart(boolean started, long now, long currentReadyTick) {
        return TIME_STOP.readyTickAfterStart(started, now, currentReadyTick);
    }

    /**
     * The kill penalty (owner 2026-12-09: "当你在时停时击杀他人后，你也会进入时停状态"), the Maid Sakuya's condition: the
     * player who answers for a death ({@code DeathCause.attacker}) loses his freedom for the rest of the running time
     * stop when he is a Jotaro and the victim is someone else. The core is asked only after this holds.
     * 击杀惩罚（所有者 2026-12-09：“当你在时停时击杀他人后，你也会进入时停状态”），条件与女仆长咲夜相同：为一次死亡负责的玩家
     * （{@code DeathCause.attacker}）是承太郎、且死者是别人时，他在当前时停剩余时间里失去行动能力。只有此条件成立后才询问核心。
     */
    public static boolean killCanCostMovement(boolean attackerIsVictim, @Nullable Role attackerRole) {
        return !attackerIsVictim && isJotaro(attackerRole);
    }

    /**
     * The passive: a gun cooldown written for a Jotaro while the round is ACTIVE is doubled. The round-start gun lock
     * is written while the round is still STARTING, so it keeps its length. Everything else passes through.
     * 被动：ACTIVE 回合中为承太郎写入的枪械冷却翻倍。开局的枪械锁定在回合仍为 STARTING 时写入，因此保持原时长。其余一律原样通过。
     */
    public static int gunCooldown(boolean jotaro, boolean roundActive, boolean gun, int ticks) {
        return jotaro && roundActive && gun && ticks > 0 ? ticks * GUN_COOLDOWN_MULTIPLIER : ticks;
    }

    /**
     * The death drop (owner 2026-12-09: "死亡后掉落左轮手枪"): a Jotaro whose death was committed (not taken back by a
     * death-saver) leaves one Wathe revolver.
     * 死亡掉落（所有者 2026-12-09：“死亡后掉落左轮手枪”）：死亡已成立（未被保命机制收回）的承太郎留下一把 Wathe 左轮。
     */
    public static boolean dropsRevolver(boolean jotaro, boolean dead, boolean deathIntercepted) {
        return jotaro && dead && !deathIntercepted;
    }

    /**
     * Whether the Ripple row refuses a purchase, and why: one is already carried, or the item still cools down.
     * 波纹之力条目是否拒绝购买及原因：身上已有一个，或物品仍在冷却。
     */
    public static @Nullable String ripplePurchaseRefusal(boolean carriesOne, boolean coolingDown) {
        if (carriesOne) {
            return RIPPLE_ALREADY_OWNED_KEY;
        }
        return coolingDown ? RIPPLE_COOLING_KEY : null;
    }
}
