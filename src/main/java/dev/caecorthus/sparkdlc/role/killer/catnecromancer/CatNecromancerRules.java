/*
 * Derived from StarRailExpress BounsRoles, RevivalSelectionHandler and RoleShopHandler at commit
 * eaabe9d (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.catnecromancer;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Cat Necromancer (猫娘召唤师) rules (owner 2026-12-09), a crossover killer adapted from StarRailExpress's
 * {@code cat_necromancer}: right-clicking a player corpse raises its owner as a Cat Killer
 * ({@code role.killer.catkiller}), who starts the psycho mode at once and dies when it ends. Its shop sells the
 * lockpick only. Every number of the role lives here; safe on both sides.
 * 猫娘召唤师规则（所有者 2026-12-09），改编自 StarRailExpress 的 {@code cat_necromancer} 的联动杀手：右键玩家尸体，把尸体主人
 * 复活为猫娘杀手（{@code role.killer.catkiller}），猫娘杀手立即进入狂暴，狂暴结束即死亡。商店只卖开锁器。职业的全部数值都在
 * 这里；两端可用。
 */
public final class CatNecromancerRules {
    public static final Identifier ROLE_ID = SparkDLC.id("cat_necromancer");
    /**
     * StarRailExpress's own pink (255, 174, 201) = #FFAEC9; a crossover role keeps its StarRailExpress colour
     * (owner 2026-12-08), so the ΔE00 ≥ 10 rule does not apply.
     * StarRailExpress 原版粉色 (255, 174, 201) = #FFAEC9；联动职业保留残月身份色（所有者 2026-12-08），不适用 ΔE00 ≥ 10 规则。
     */
    public static final int ROLE_COLOR = 0xFFAEC9;
    /** Drawn only from 12 players up (StarRailExpress {@code setDefaultEnableNeededPlayerCount(12)}). / 12 人起才抽取。 */
    public static final int MIN_PLAYERS = 12;
    /** 120 s after a revival that happened (StarRailExpress {@code 120 * 20}). / 一次成功复活后 120 秒。 */
    public static final int REVIVE_COOLDOWN_TICKS = 120 * 20;
    /** Bare shop-entry id of its lockpick row. / 其开锁器条目的商店 id（不带命名空间）。 */
    public static final String LOCKPICK_ENTRY_ID = "sparkdlc_cat_necromancer_lockpick";
    /** StarRailExpress: Wathe's lockpick price + 20. / StarRailExpress：Wathe 开锁器价格 + 20。 */
    public static final int LOCKPICK_PRICE_BONUS = 20;

    private CatNecromancerRules() {
    }

    public static boolean isCatNecromancerId(@Nullable Identifier roleId) {
        return ROLE_ID.equals(roleId);
    }

    public static boolean isCatNecromancer(@Nullable Role role) {
        return role != null && isCatNecromancerId(role.identifier());
    }
}
