/*
 * Derived from StarRailExpress BounsRoles, RevivalSelectionHandler and RoleShopHandler at commit
 * eaabe9d (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.catkiller;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Cat Killer (猫娘杀手) rules (owner 2026-12-09), a crossover killer adapted from StarRailExpress's {@code cat_killer}:
 * never dealt, only raised by a Cat Necromancer ({@code role.killer.catnecromancer}); it starts the psycho mode at once,
 * dies when the psycho mode ends, can never kill a Cat Necromancer, and its shop sells the lockpick only. Every number
 * of the role lives here; safe on both sides.
 * 猫娘杀手规则（所有者 2026-12-09），改编自 StarRailExpress 的 {@code cat_killer} 的联动杀手：从不发放，只能由猫娘召唤师
 * （{@code role.killer.catnecromancer}）复活；立即进入狂暴，狂暴结束即死亡，永远杀不死猫娘召唤师，商店只卖开锁器。职业的
 * 全部数值都在这里；两端可用。
 */
public final class CatKillerRules {
    public static final Identifier ROLE_ID = SparkDLC.id("cat_killer");
    /**
     * StarRailExpress's own deep pink (255, 80, 140) = #FF508C; a crossover role keeps its StarRailExpress colour
     * (owner 2026-12-08), so the ΔE00 ≥ 10 rule does not apply.
     * StarRailExpress 原版深粉色 (255, 80, 140) = #FF508C；联动职业保留残月身份色（所有者 2026-12-08），不适用 ΔE00 ≥ 10 规则。
     */
    public static final int ROLE_COLOR = 0xFF508C;
    /** Balance set on revival (StarRailExpress {@code setBalance(200)}). / 复活时设置的余额。 */
    public static final int REVIVE_BALANCE = 200;
    /** Psycho length = Wathe's psycho timer × 1.1 (StarRailExpress). / 狂暴时长 = Wathe 狂暴时长 × 1.1。 */
    public static final double PSYCHO_TIME_SCALE = 1.1D;
    /** Bare shop-entry id of its lockpick row. / 其开锁器条目的商店 id（不带命名空间）。 */
    public static final String LOCKPICK_ENTRY_ID = "sparkdlc_cat_killer_lockpick";
    /**
     * StarRailExpress: Wathe's lockpick price × 1.25, rounded, before the 【联动-残月】 killers' 30% off.
     * StarRailExpress：Wathe 开锁器价格 × 1.25，四舍五入，未计【联动-残月】杀手的 7 折。
     */
    public static final double LOCKPICK_PRICE_SCALE = 1.25D;
    /**
     * StarRailExpress's psycho skin {@code textures/entity/custom_psycho/cat_killer.png}, copied to the same path
     * under {@code sparkdlc}. / StarRailExpress 的狂暴皮肤，复制到 {@code sparkdlc} 下同一路径。
     */
    public static final Identifier PSYCHO_SKIN = SparkDLC.id("textures/entity/custom_psycho/cat_killer.png");

    private CatKillerRules() {
    }

    public static boolean isCatKillerId(@Nullable Identifier roleId) {
        return ROLE_ID.equals(roleId);
    }

    public static boolean isCatKiller(@Nullable Role role) {
        return role != null && isCatKillerId(role.identifier());
    }

    /** Psycho ticks for a raised Cat Killer. / 被复活的猫娘杀手的狂暴刻数。 */
    public static int psychoTicks(int watheTimer) {
        return (int) Math.round(watheTimer * PSYCHO_TIME_SCALE);
    }

    /**
     * Whether a Cat Killer whose psycho mode ended dies now: still a Cat Killer, in an ACTIVE round, a living participant
     * and no psycho running (one ended by its own death or a round reset is not killed again).
     * 狂暴结束的猫娘杀手此刻是否死亡：仍是猫娘杀手、处于 ACTIVE 回合、在局存活且没有狂暴在进行（因其自身死亡或回合重置而结束的
     * 不会再被杀一次）。
     */
    public static boolean expires(boolean catKiller, boolean roundActive, boolean livingParticipant, int psychoTicks) {
        return catKiller && roundActive && livingParticipant && psychoTicks <= 0;
    }

    /** Lockpick price from Wathe's base price. / 由 Wathe 基础价格得到的开锁器价格。 */
    public static int lockpickPrice(int watheLockpickPrice) {
        return (int) Math.round(watheLockpickPrice * LOCKPICK_PRICE_SCALE);
    }
}
