/*
 * Derived from StarRailExpress BarbarianRoleData (useSmokeBreath) and YouluSmokeBallEntity (the Barbarian's branch)
 * at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.barbarian;

import dev.caecorthus.sparkdlc.role.ActiveSkillGate;

/**
 * Pure rules of Smoke Breath (烟雾吐息): the request's gate, the ball's lifetime bookkeeping and who it blinds. The
 * numbers are in {@link BarbarianRules}. Safe on both sides.
 * 烟雾吐息的纯规则：请求的门槛、烟雾球的寿命记账，以及它让谁失明。数值在 {@link BarbarianRules} 中。两端可用。
 */
public final class BarbarianSmokeRules {
    private BarbarianSmokeRules() {
    }

    /** What the server does with one Smoke Breath request. / 服务端对一次烟雾吐息请求的处理。 */
    public enum Verdict {
        /** Dropped without a word. / 静默丢弃。 */
        REFUSE,
        /** Told the seconds left. / 提示剩余秒数。 */
        COOLING_DOWN,
        /** Told that Fear blocks skills. / 提示恐惧禁用技能。 */
        FEARED,
        /** Told the price. / 提示价格。 */
        NO_COINS,
        /** Breathes: the ball, then the coins and the cooldown. / 吐息：先生成烟雾球，再扣金币并进入冷却。 */
        USE
    }

    /**
     * Pure gate for {@code sparkdlc:use_barbarian_smoke_breath}, in the Maid Sakuya's order with the Planner's coin
     * step: role, round, liveness and control (swallowed, stunned, trait-blocked) refuse silently; then the cooldown,
     * Fear and the coins, each with its own line. A refused request never charges and never starts the cooldown.
     * {@code sparkdlc:use_barbarian_smoke_breath} 的纯判定，顺序同女仆长咲夜，并加上规划大师的金币步骤：职业、回合、存活与受控
     * （被吞、眩晕、词条禁用）静默拒绝；其后依次是冷却、恐惧与金币，各有提示。被拒绝的请求从不扣钱、也不开始冷却。
     */
    public static Verdict verdict(boolean barbarian, boolean roundActive, boolean aliveParticipant, boolean swallowed,
                                  boolean stunned, boolean roleSkillBlocked, boolean ready, boolean feared,
                                  boolean hasCoins) {
        ActiveSkillGate gate = ActiveSkillGate.of(barbarian, roundActive, aliveParticipant, swallowed,
                stunned, roleSkillBlocked, ready, feared);
        return verdict(gate, hasCoins);
    }

    static Verdict verdict(ActiveSkillGate gate, boolean hasCoins) {
        if (!gate.eligible()) {
            return Verdict.REFUSE;
        }
        if (!gate.ready()) {
            return Verdict.COOLING_DOWN;
        }
        if (gate.feared()) {
            return Verdict.FEARED;
        }
        return hasCoins ? Verdict.USE : Verdict.NO_COINS;
    }

    /**
     * Whether the ball is gone on the tick that makes it {@code livedTicks} old (StarRailExpress counts the lifetime
     * down and discards at zero).
     * 烟雾球在其年龄变为 {@code livedTicks} 的那一刻是否消失（StarRailExpress 倒数寿命并在归零时移除）。
     */
    public static boolean expired(int livedTicks, int maxLifetimeTicks) {
        return livedTicks >= maxLifetimeTicks;
    }

    /**
     * Whether Blindness is renewed on the tick that makes the ball {@code livedTicks} old: the first tick, then every
     * {@link BarbarianRules#SMOKE_EFFECT_INTERVAL_TICKS} (StarRailExpress {@code tickCount % 10 == 1}).
     * 烟雾球年龄变为 {@code livedTicks} 的那一刻是否刷新失明：第一刻，此后每 {@link BarbarianRules#SMOKE_EFFECT_INTERVAL_TICKS} 刻。
     */
    public static boolean renewsEffect(int livedTicks) {
        return livedTicks % BarbarianRules.SMOKE_EFFECT_INTERVAL_TICKS == 1;
    }

    /** Inside means the eyes are within the radius of the centre. / 眼睛距中心不超过半径即在烟雾中。 */
    public static boolean inside(double eyeDistanceSquared, double radius) {
        return eyeDistanceSquared <= radius * radius;
    }

    /**
     * Who the smoke blinds: a living role holder (no spectator, creative player or active Wraith) with their eyes
     * inside, not in Last Escape, and not across Vendetta isolation from the caster. The caster is blinded like anyone
     * else and no faction is spared (StarRailExpress blinds everyone inside). {@code casterKnown} false: the caster
     * left the server, so only an active Vendetta target is still isolated.
     * 烟雾让谁失明：眼睛在烟雾内的存活职业持有者（非旁观、非创造、非激活冤魂），不处于绝处逢生，且与施放者之间没有复仇者隔离。
     * 施放者与其他人一样会失明，任何阵营都不豁免（StarRailExpress 让烟雾内所有人失明）。{@code casterKnown} 为 false：施放者已
     * 离开服务器，此时只有处于复仇状态的目标仍被隔离。
     */
    public static boolean blinds(boolean roleHolder, boolean eyesInside, boolean lastEscape, boolean isCaster,
                                 boolean casterKnown, boolean casterVendetta, boolean targetVendetta,
                                 boolean exactVendettaPair) {
        if (!roleHolder || !eyesInside || lastEscape) {
            return false;
        }
        if (isCaster) {
            return true;
        }
        if (!casterKnown) {
            return !targetVendetta;
        }
        return !(casterVendetta || targetVendetta) || exactVendettaPair;
    }
}
