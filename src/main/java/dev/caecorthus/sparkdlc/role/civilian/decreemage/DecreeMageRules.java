/*
 * Derived from StarRailExpress DecreeMageRole (skill, canCast, cast) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.ActiveSkillGate;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Decree Mage rules (律令法师, owner 2026-12-09), a crossover role adapted from StarRailExpress's {@code decree_mage}:
 * an ordinary task civilian whose shared ability key opens the decree word list; a decree that the server accepts costs
 * 150 coins and forbids one kind of action in a 15-block sphere around the mage for 15 s ({@link Decree}). Each
 * decree once per round per mage. The numbers and the pure cast decision live here; the words in {@link Decree}.
 * Safe on both sides.
 * 律令法师规则（所有者 2026-12-09），改编自 StarRailExpress {@code decree_mage} 的联动职业：普通任务平民，共享技能键打开律令词库；
 * 被服务端接受的律令花费 150 金币，并在以法师为球心的 15 格球体内禁止一类行为 15 秒（{@link Decree}）。每位法师每条律令每局一次。
 * 数值与施放的纯判定在这里，词语在 {@link Decree}。两端可用。
 */
public final class DecreeMageRules {
    public static final Identifier ROLE_ID = SparkDLC.id("decree_mage");
    /**
     * StarRailExpress's own pale gold #EED796. A crossover role keeps its StarRailExpress identity colour (owner
     * 2026-12-08), so the ΔE00 ≥ 10 rule does not apply to it. Also the colour of the {@code sparkdlc:decree_range}
     * effect. / StarRailExpress 原版淡金色 #EED796。联动职业保留其残月身份色（所有者 2026-12-08），不适用 ΔE00 ≥ 10 规则。
     * 也是 {@code sparkdlc:decree_range} 效果的颜色。
     */
    public static final int ROLE_COLOR = 0xEED796;
    /** Forced-cooldown store id and replay skill id. / 强制冷却存储 id 与回放技能 id。 */
    public static final Identifier CAST_SKILL_ID = SparkDLC.id("decree_mage_cast");
    /** 80 s from the role being dealt (the round's start); opening the list costs nothing. / 自发牌（开局）起 80 秒；打开词库不消耗任何东西。 */
    public static final int OPENING_COOLDOWN_TICKS = 80 * 20;
    /** 65 s after each decree the server accepted. / 每次被服务端接受的律令之后 65 秒。 */
    public static final int CAST_COOLDOWN_TICKS = 65 * 20;

    private DecreeMageRules() {
    }

    public static boolean isDecreeMageId(@Nullable Identifier roleId) {
        return ROLE_ID.equals(roleId);
    }

    public static boolean isDecreeMage(@Nullable Role role) {
        return role != null && isDecreeMageId(role.identifier());
    }

    /** What the server does with one cast request. / 服务端对一次施放请求的处理。 */
    public enum Verdict {
        /** Dropped without a word. / 静默丢弃。 */
        REFUSE,
        /** Told the seconds left. / 提示剩余秒数。 */
        COOLING_DOWN,
        /** Told that Fear blocks skills. / 提示恐惧禁用技能。 */
        FEARED,
        /** Told that the word is not in the list. / 提示词语不在词库中。 */
        UNKNOWN_DECREE,
        /** Told that this decree was already issued this round. / 提示这条律令本局已经用过。 */
        ALREADY_USED,
        /** Told that the coins do not reach. / 提示金币不足。 */
        NO_COINS,
        /** Issues the decree: the coins, the used mark, the cooldown and the domain. / 颁布律令：扣金币、记为已用、进入冷却并展开领域。 */
        CAST
    }

    /**
     * Pure gate for {@code sparkdlc:decree_cast}, in the order of the Tomato Head's transform: role, round, liveness
     * and control (swallowed, stunned, role skills blocked, which includes standing in a 禁止释放技能 domain, the
     * mage's own too) refuse silently; then the cooldown, Fear, the word, the once-per-round rule and the coins, each
     * with its own line. A refused request never charges, marks nothing used and never starts the cooldown.
     * {@code sparkdlc:decree_cast} 的纯判定，顺序同特码头的变身：职业、回合、存活与受控（被吞、眩晕、职业技能被封锁，其中包括身处
     * “禁止释放技能”领域，法师自己的也算）均静默拒绝；其后依次是冷却、恐惧、词语、每局一次与金币，各有提示。被拒绝的请求从不扣钱、
     * 不记已用、也不开始冷却。
     */
    public static Verdict verdict(boolean decreeMage, boolean roundActive, boolean aliveParticipant, boolean swallowed,
                                  boolean stunned, boolean roleSkillBlocked, boolean ready, boolean feared,
                                  boolean knownDecree, boolean unused, boolean hasCoins) {
        ActiveSkillGate gate = ActiveSkillGate.of(decreeMage, roundActive, aliveParticipant, swallowed,
                stunned, roleSkillBlocked, ready, feared);
        return verdict(gate, knownDecree, unused, hasCoins);
    }

    static Verdict verdict(ActiveSkillGate gate, boolean knownDecree, boolean unused, boolean hasCoins) {
        if (!gate.eligible()) {
            return Verdict.REFUSE;
        }
        if (!gate.ready()) {
            return Verdict.COOLING_DOWN;
        }
        if (gate.feared()) {
            return Verdict.FEARED;
        }
        if (!knownDecree) {
            return Verdict.UNKNOWN_DECREE;
        }
        if (!unused) {
            return Verdict.ALREADY_USED;
        }
        return hasCoins ? Verdict.CAST : Verdict.NO_COINS;
    }
}
