/*
 * Derived from StarRailExpress ModRoles (noellesroles:jojo) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.jotaro;

import dev.caecorthus.sparkdlc.SparkDLC;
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
}
