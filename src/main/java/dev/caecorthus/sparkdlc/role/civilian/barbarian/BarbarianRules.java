/*
 * Derived from StarRailExpress BarbarianRole, BarbarianRoleData, BarbarianKnifeItem, YouluSmokeBallEntity and ModRoles
 * at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.barbarian;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Barbarian rules (owner 2026-12-09), a crossover role adapted from StarRailExpress's 野人: an ordinary task civilian
 * who cannot pick up guns. An attack by a player of another faction (owner 2026-12-16) while it holds
 * {@link #BERSERK_COINS} coins (not spent) is stopped and starts the berserk form (魔了形态) for
 * {@link #BERSERK_TICKS}: Speed V, the Barbarian Blade, and an instinct that only brightens the world (no outlines).
 * In the form any further attack kills it, and the form ending kills it. Smoke Breath (shared ability key, G) costs
 * {@link #SMOKE_COST} coins and leaves a smoke ball in which everyone is blinded and has no instinct. Every number of
 * the role lives here. Safe on both sides. The Barbarian Blade is an item of no role ({@code item.barbarianknife});
 * only the grant belongs to the role.
 * 野人规则（所有者 2026-12-09），改编自 StarRailExpress 野人的联动职业：不能捡枪的普通任务平民。持有 {@link #BERSERK_COINS}
 * 金币（不消耗）时被其他阵营的玩家攻击（所有者 2026-12-16），这次攻击会被挡下并进入持续 {@link #BERSERK_TICKS} 的魔了形态：
 * 速度 V、野人利刃，以及只提亮世界（不显示轮廓）的本能。形态中再次被攻击会死亡，形态结束也会死亡。烟雾吐息（共享技能键 G）消耗
 * {@link #SMOKE_COST} 金币，留下一团烟雾，其中所有人失明且无法使用本能。职业的全部数值都在这里。两端可用。野人利刃不属于任何职业
 * （{@code item.barbarianknife}），属于职业的只是发放。
 */
public final class BarbarianRules {
    public static final Identifier ROLE_ID = SparkDLC.id("barbarian");
    /**
     * StarRailExpress's own brown (106, 76, 48) = #6A4C30. A crossover role keeps its StarRailExpress identity colour
     * (owner 2026-12-08), so the ΔE00 ≥ 10 rule does not apply to it.
     * StarRailExpress 原版棕色 (106, 76, 48) = #6A4C30。联动职业保留其残月身份色（所有者 2026-12-08），不适用 ΔE00 ≥ 10 规则。
     */
    public static final int ROLE_COLOR = 0x6A4C30;

    // ---- Berserk form / 魔了形态 ----
    /** Coins the Barbarian must hold for an attack to be stopped; never spent. / 挡下攻击所需持有的金币；不消耗。 */
    public static final int BERSERK_COINS = 150;
    /** 30 s (StarRailExpress {@code barbarianBerserkSeconds}). / 30 秒。 */
    public static final int BERSERK_TICKS = 30 * 20;
    /** Speed V. / 速度 V。 */
    public static final int BERSERK_SPEED_AMPLIFIER = 4;
    /** Psycho skin worn in the form (StarRailExpress's texture). / 形态中的外观（StarRailExpress 贴图）。 */
    public static final Identifier PSYCHO_SKIN = SparkDLC.id("textures/entity/custom_psycho/barbarian.png");

    // ---- Barbarian Blade / 野人利刃 ----
    /** 6 s after a blow (StarRailExpress {@code addCooldown(BARBARIAN_KNIFE, 6 * 20)}). / 命中后 6 秒。 */
    public static final int KNIFE_COOLDOWN_TICKS = 6 * 20;
    /** Hold time before a stab counts (StarRailExpress {@code getMaxChargeTime} 8). / 蓄力刻数。 */
    public static final int KNIFE_CHARGE_TICKS = 8;

    // ---- Smoke Breath / 烟雾吐息 ----
    /** Forced-cooldown store id and replay skill id. / 强制冷却存储 id 与回放技能 id。 */
    public static final Identifier SMOKE_SKILL_ID = SparkDLC.id("barbarian_smoke_breath");
    public static final int SMOKE_COST = 100;
    /** 60 s after a breath that happened; no opening cooldown. / 成功吐息后 60 秒；无开局冷却。 */
    public static final int SMOKE_COOLDOWN_TICKS = 60 * 20;
    /** 7 s. / 7 秒。 */
    public static final int SMOKE_TICKS = 7 * 20;
    /** Blocks; a player is inside when their eyes are within this of the centre. / 格；眼睛在此距离内即在烟雾中。 */
    public static final float SMOKE_RADIUS = 6.0F;
    /** The ball's centre sits this far above the caster's feet. / 烟雾中心高于施放者脚底的距离。 */
    public static final double SMOKE_Y_OFFSET = 0.5D;
    /** Blindness is renewed every this many ticks … / 每隔这么多刻刷新一次失明…… */
    public static final int SMOKE_EFFECT_INTERVAL_TICKS = 10;
    /** … for this long, so it never flickers and ends soon after leaving. / ……持续这么久，不闪烁且离开后很快结束。 */
    public static final int SMOKE_EFFECT_TICKS = 30;

    private BarbarianRules() {
    }

    public static boolean isBarbarianId(@Nullable Identifier roleId) {
        return ROLE_ID.equals(roleId);
    }

    public static boolean isBarbarian(@Nullable Role role) {
        return role != null && isBarbarianId(role.identifier());
    }
}
