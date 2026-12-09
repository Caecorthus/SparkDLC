/*
 * Derived from StarRailExpress THRedHouseRoles, THRemiliaRole and TouhouHandlers at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.remilia;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Remilia (蕾米莉亚, StarRailExpress's 吸血鬼大小姐 {@code th_redhouse:remilia}) rules (owner 2026-12-09), a crossover
 * killer: right-clicking a corpse changes its death cause; a player she kills comes back as her servant
 * ({@code role.killer.remiliaservant}) while the 120 s conversion cooldown is not running; a Devil's Sister
 * ({@code role.neutral.furandoru}) within 5 blocks is outlined for her in that role's colour. StarRailExpress's
 * Patchouli is not ported, so her part of the passive is dropped. Every number of the role lives here; safe on both
 * sides.
 * 蕾米莉亚（残月的吸血鬼大小姐 {@code th_redhouse:remilia}）规则（所有者 2026-12-09），联动杀手：右键尸体可更改其死因；转换冷却
 * （120 秒）未在进行时，被她杀死的玩家会作为她的仆从（{@code role.killer.remiliaservant}）回来；身旁 5 格内的恶魔之妹
 * （{@code role.neutral.furandoru}）会以该身份的颜色为她高亮。残月的帕秋莉没有联动，因此被动中关于她的部分删去。职业的全部数值都
 * 在这里；两端可用。
 */
public final class RemiliaRules {
    public static final Identifier ROLE_ID = SparkDLC.id("remilia");
    /**
     * StarRailExpress's own colour (113, 98, 121) = #716279; a crossover role keeps its StarRailExpress colour (owner
     * 2026-12-08), so the ΔE00 ≥ 10 rule does not apply.
     * StarRailExpress 原版颜色 (113, 98, 121) = #716279；联动职业保留残月身份色（所有者 2026-12-08），不适用 ΔE00 ≥ 10 规则。
     */
    public static final int ROLE_COLOR = 0x716279;
    /** Drawn only from 12 players up, like the Cat Necromancer (lead's call). / 12 人起才抽取，与猫娘召唤师相同（负责人的决定）。 */
    public static final int MIN_PLAYERS = 12;
    /** 120 s after a kill that made a servant (owner text, StarRailExpress {@code 20 * 120}). / 一次产生仆从的击杀后 120 秒。 */
    public static final int CONVERT_COOLDOWN_TICKS = 120 * 20;
    /**
     * The killed player stands up as a servant 30 s after the kill (StarRailExpress {@code triggerDeath(30 * 20)}).
     * 被杀的玩家在击杀 30 秒后作为仆从站起来（StarRailExpress {@code triggerDeath(30 * 20)}）。
     */
    public static final int SERVANT_RISE_DELAY_TICKS = 30 * 20;
    /** She sees a Devil's Sister outlined within this many blocks (owner text). / 她能看到这么多格内的恶魔之妹高亮。 */
    public static final double SISTER_SIGHT_RANGE = 5.0D;
    /**
     * Forced-cooldown store id of the conversion ({@code cooldown.provider.RoleForcedCooldowns}); not saved, not on the
     * wire. / 转换的强制冷却存储 id（{@code cooldown.provider.RoleForcedCooldowns}）；不保存，也不上线路。
     */
    public static final Identifier CONVERT_SKILL_ID = SparkDLC.id("remilia_convert");
    /**
     * Replay: the global line "Remilia made a servant" and the cause of the dead's role change; stable replay
     * contract. / 回放：全局记录“蕾米莉亚转换了一名仆从”，以及死者身份变化的原因；稳定回放契约。
     */
    public static final Identifier CONVERTED_EVENT = SparkDLC.id("remilia_converted");
    /** Replay: the global line "Remilia changed a corpse's death cause". / 回放：全局记录“蕾米莉亚更改了一具尸体的死因”。 */
    public static final Identifier DEATH_CAUSE_CHANGED_EVENT = SparkDLC.id("remilia_death_cause_changed");
    /**
     * StarRailExpress's psycho skin {@code textures/entity/custom_psycho/remilia.png}, copied to the same path under
     * {@code sparkdlc}. / StarRailExpress 的狂暴皮肤，复制到 {@code sparkdlc} 下同一路径。
     */
    public static final Identifier PSYCHO_SKIN = SparkDLC.id("textures/entity/custom_psycho/remilia.png");

    private RemiliaRules() {
    }

    public static boolean isRemiliaId(@Nullable Identifier roleId) {
        return ROLE_ID.equals(roleId);
    }

    public static boolean isRemilia(@Nullable Role role) {
        return role != null && isRemiliaId(role.identifier());
    }
}
