/*
 * Derived from StarRailExpress ModRoles (noellesroles:dio) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.dio;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Dio rules (迪奥, owner 2026-12-09), a crossover role adapted from StarRailExpress's DIO: a special killer who takes
 * one killer slot and is only ever dealt together with a Jotaro ({@code role.DioJotaroPairingService}). Every number
 * of the role and the pure decisions of its services live here, so they can be tested without a round. Safe on both
 * sides.
 * 迪奥规则（所有者 2026-12-09），改编自 StarRailExpress DIO 的联动职业：只占一个杀手位、且只会与承太郎一同发放的特殊杀手
 * （{@code role.DioJotaroPairingService}）。职业的全部数值及其服务的纯判定都在这里，因此无需对局即可测试。两端可用。
 */
public final class DioRules {
    public static final Identifier ROLE_ID = SparkDLC.id("dio");
    /**
     * StarRailExpress's own gold (255, 215, 0) = #FFD700. A crossover role keeps its StarRailExpress identity colour
     * (owner 2026-12-08), so the 2026-12-07 ΔE00 ≥ 10 rule does not apply to it.
     * StarRailExpress 原版金色 (255, 215, 0) = #FFD700。联动职业保留其残月身份色（所有者 2026-12-08），因此不适用
     * 2026-12-07 的 ΔE00 ≥ 10 规则。
     */
    public static final int ROLE_COLOR = 0xFFD700;

    private DioRules() {
    }

    public static boolean isDioId(@Nullable Identifier roleId) {
        return ROLE_ID.equals(roleId);
    }

    /** The exact role, never a disguise. / 只认真实职业，不认伪装。 */
    public static boolean isDio(@Nullable Role role) {
        return role != null && isDioId(role.identifier());
    }
}
