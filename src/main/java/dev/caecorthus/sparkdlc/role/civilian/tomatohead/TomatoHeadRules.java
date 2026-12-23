/*
 * Derived from StarRailExpress TomatoHeadRoleData and ModRoles at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.tomatohead;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.ActiveSkillGate;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Tomato Head rules (特码头, owner 2026-12-09), a crossover role adapted from StarRailExpress's {@code tomato_head}: an
 * ordinary task civilian whom any player's left click knocks back, who can turn into a tomato for {@link #FORM_TICKS}
 * (shared ability key, {@link #TRANSFORM_COST} coins, {@link #TRANSFORM_COOLDOWN_TICKS} from the cast) and trips
 * whoever steps on it, and who drops a Tomato at its death. Every number and pure decision of the role lives here;
 * the Tomato itself is an item of no role ({@code item.tomato}). Safe on both sides.
 * 特码头规则（所有者 2026-12-09），改编自 StarRailExpress {@code tomato_head} 的联动职业：普通任务平民，任何玩家左键都能把它击退；
 * 可变成一颗西红柿 {@link #FORM_TICKS}（共享技能键，{@link #TRANSFORM_COST} 金币，自施放起冷却
 * {@link #TRANSFORM_COOLDOWN_TICKS}），踩到它的人会摔倒；死亡时掉落一颗西红柿。职业的全部数值与纯判定都在这里；西红柿本身不属于任何
 * 职业（{@code item.tomato}）。两端可用。
 */
public final class TomatoHeadRules {
    public static final Identifier ROLE_ID = SparkDLC.id("tomato_head");
    /**
     * StarRailExpress's own red (220, 48, 48) = #DC3030. A crossover role keeps its StarRailExpress identity colour
     * (owner 2026-12-08), so the ΔE00 ≥ 10 rule does not apply to it.
     * StarRailExpress 原版红色 (220, 48, 48) = #DC3030。联动职业保留其残月身份色（所有者 2026-12-08），不适用 ΔE00 ≥ 10 规则。
     */
    public static final int ROLE_COLOR = 0xDC3030;

    // ---- Punch / 左键击退 ----
    /** StarRailExpress {@code KNOCKBACK}: horizontal strength, away from the attacker. / 水平击退强度，方向背离攻击者。 */
    public static final double PUNCH_KNOCKBACK = 1.15D;
    /** One knockback per attacker in this many ticks. / 每名攻击者在这么多刻内只能击退一次。 */
    public static final int PUNCH_GATE_TICKS = 8;

    // ---- Tomato form / 西红柿形态 ----
    /** Forced-cooldown store id and replay skill id. / 强制冷却存储 id 与回放技能 id。 */
    public static final Identifier TRANSFORM_SKILL_ID = SparkDLC.id("tomato_head_transform");
    public static final int TRANSFORM_COST = 100;
    /** 90 s counted from the cast; no opening cooldown. / 自施放起 90 秒；无开局冷却。 */
    public static final int TRANSFORM_COOLDOWN_TICKS = 90 * 20;
    /** 30 s. / 30 秒。 */
    public static final int FORM_TICKS = 30 * 20;
    public static final float FORM_WIDTH = 0.25F;
    public static final float FORM_HEIGHT = 0.25F;
    public static final float FORM_EYE_HEIGHT = 0.18F;
    /**
     * Id of the form's transient ×0 {@code GENERIC_MOVEMENT_SPEED} modifier, the server's own "无法移动"
     * ({@code TomatoHeadTransformService#hold}); the client reads it to keep the speed out of the FOV.
     * 形态的临时 ×0 {@code GENERIC_MOVEMENT_SPEED} 修饰符 id，即服务端自己的“无法移动”（{@code TomatoHeadTransformService#hold}）；
     * 客户端读取它以免该移速影响视野。
     */
    public static final Identifier FORM_HOLD_MODIFIER_ID = SparkDLC.id("tomato_head_form_hold");
    /** The tomato's box grown by this is what a walker steps on. / 西红柿碰撞箱按此放大后即“踩到”的范围。 */
    public static final double STEP_INFLATE_XZ = 0.15D;
    public static final double STEP_INFLATE_Y = 0.25D;
    /** 3 s on the floor, and 3 s before the same tomato trips the same player again. / 摔倒 3 秒；同一颗西红柿 3 秒内不会再绊倒同一人。 */
    public static final int STEP_TRIP_TICKS = 3 * 20;

    private TomatoHeadRules() {
    }

    public static boolean isTomatoHeadId(@Nullable Identifier roleId) {
        return ROLE_ID.equals(roleId);
    }

    public static boolean isTomatoHead(@Nullable Role role) {
        return role != null && isTomatoHeadId(role.identifier());
    }

    /** What the server does with one transform request. / 服务端对一次变身请求的处理。 */
    public enum Verdict {
        /** Dropped without a word. / 静默丢弃。 */
        REFUSE,
        /** Told the seconds left. / 提示剩余秒数。 */
        COOLING_DOWN,
        /** Told that Fear blocks skills. / 提示恐惧禁用技能。 */
        FEARED,
        /** Told the price. / 提示价格。 */
        NO_COINS,
        /** Transforms: the coins, the cooldown and the form. / 变身：扣金币、进入冷却并开始形态。 */
        USE
    }

    /**
     * Pure gate for {@code sparkdlc:use_tomato_head_transform}, in the Barbarian's Smoke Breath order: role, round,
     * liveness, control (swallowed, stunned, trait-blocked) and a form that already runs refuse silently; then the
     * cooldown, Fear and the coins, each with its own line. A refused request never charges and never starts the
     * cooldown.
     * {@code sparkdlc:use_tomato_head_transform} 的纯判定，顺序同野人的烟雾吐息：职业、回合、存活、受控（被吞、眩晕、词条禁用）以及
     * 已在形态中均静默拒绝；其后依次是冷却、恐惧与金币，各有提示。被拒绝的请求从不扣钱、也不开始冷却。
     */
    public static Verdict verdict(boolean tomatoHead, boolean roundActive, boolean aliveParticipant, boolean swallowed,
                                  boolean stunned, boolean roleSkillBlocked, boolean inForm, boolean ready,
                                  boolean feared, boolean hasCoins) {
        ActiveSkillGate gate = ActiveSkillGate.of(tomatoHead, roundActive, aliveParticipant, swallowed,
                stunned, roleSkillBlocked, ready, feared);
        return verdict(gate, inForm, hasCoins);
    }

    static Verdict verdict(ActiveSkillGate gate, boolean inForm, boolean hasCoins) {
        if (!gate.eligible() || inForm) {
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
     * Whether a left click on a Tomato Head is the knockback: only when nothing else takes the click. A click Wathe
     * lets through as a vanilla attack (a creative attacker, Wathe's knife, any item an {@code AllowPlayerPunching}
     * listener allows) and a click with an item that carries its own melee attack damage (bat, blades, tomahawk ...)
     * stay that weapon's. Reads the attacker's item, never a role.
     * 对特码头的一次左键是否为击退：仅当没有其他东西接管这次点击时。被 Wathe 放行为原版攻击的点击（创造模式攻击者、Wathe 小刀、任何
     * {@code AllowPlayerPunching} 监听器放行的物品）以及手持自带近战攻击伤害物品（球棒、各类刀、战斧……）的点击仍归该武器。只读攻击者的
     * 物品，从不读职业。
     */
    public static boolean punchKnocksBack(boolean victimIsTomatoHead, boolean roundActive, boolean attackerInRound,
                                          boolean victimInRound, boolean sameplayer, boolean wathePunchAllowed,
                                          boolean heldItemAttacks, boolean gateOpen) {
        return victimIsTomatoHead && roundActive && attackerInRound && victimInRound && !sameplayer
                && !wathePunchAllowed && !heldItemAttacks && gateOpen;
    }

    /**
     * Whether a tomato-form player trips {@code walker} this tick: a living participant other than the tomato, not a
     * tomato itself, whose box meets the tomato's grown box, and not tripped by this tomato in the last 3 s.
     * 西红柿形态的玩家本刻是否绊倒行人：除西红柿本人外的存活参与者、自己不是西红柿、碰撞箱与西红柿放大后的箱体相交，且 3 秒内没有被这颗
     * 西红柿绊倒过。
     */
    public static boolean stepTrips(boolean walkerIsTomato, boolean walkerInRound, boolean walkerInForm,
                                    boolean boxesMeet, boolean gateOpen) {
        return !walkerIsTomato && walkerInRound && !walkerInForm && boxesMeet && gateOpen;
    }

    /**
     * Whether a viewer's instinct must not outline a target in tomato form (StarRailExpress: a living killer-team
     * viewer). The instinct gate itself is client code.
     * 观察者的本能是否不得勾勒处于西红柿形态的目标（StarRailExpress：存活的杀手阵营观察者）。本能拦截本身是客户端代码。
     */
    public static boolean hiddenFromInstinct(boolean targetInForm, boolean viewerOnKillerTeam, boolean viewerAlive) {
        return targetInForm && viewerOnKillerTeam && viewerAlive;
    }
}
