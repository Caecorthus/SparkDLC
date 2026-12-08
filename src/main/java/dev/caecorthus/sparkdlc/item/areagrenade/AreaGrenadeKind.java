/*
 * Derived from StarRailExpress SlimeGrenadeEntity, IncendiaryGrenadeEntity and ServerGrenadeAreaManager at commit
 * 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.areagrenade;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import net.minecraft.util.Identifier;

/**
 * The two area grenades (2026-12-08): each lands as a ground area of its own radius and life. Pure data, both sides.
 * The {@linkplain #actionId() action id} is what the faction core is asked about for every player the area would touch:
 * the slime's item id, and the incendiary's death reason (its attacks are asked with that reason anyway).
 * 两种区域手雷（2026-12-08）：各自落地成一片有自己半径与持续时间的地面区域。纯数据，两端通用。
 * {@linkplain #actionId() 行为 id} 是区域要作用于每名玩家时向阵营核心询问的内容：粘液弹为其物品 id，燃烧弹为其死因（它的攻击本来
 * 就以该死因询问）。
 */
public enum AreaGrenadeKind {
    /** 粘液弹: Slowness III and no jumping inside. / 粘液弹：区域内缓慢 III 且无法跳跃。 */
    SLIME(SparkDLC.id("slime_grenade"), AreaGrenadeRules.SLIME_RADIUS, AreaGrenadeRules.SLIME_AREA_TICKS),
    /** 燃烧弹: visible fire and a burn that kills in 2 s inside. / 燃烧弹：区域内可见火焰，2 秒烧死。 */
    INCENDIARY(SparkDlcDeathReasons.INCENDIARY_GRENADE, AreaGrenadeRules.FIRE_RADIUS,
            AreaGrenadeRules.FIRE_AREA_TICKS);

    private final Identifier actionId;
    private final double radius;
    private final int areaTicks;

    AreaGrenadeKind(Identifier actionId, double radius, int areaTicks) {
        this.actionId = actionId;
        this.radius = radius;
        this.areaTicks = areaTicks;
    }

    /**
     * Asked of the faction core for each player in the area ({@code SparkFactionApi.allowsPlayerAction}).
     * 对区域内每名玩家向阵营核心询问的行为 id（{@code SparkFactionApi.allowsPlayerAction}）。
     */
    public Identifier actionId() {
        return actionId;
    }

    /** Horizontal radius of the area in blocks. / 区域的水平半径（格）。 */
    public double radius() {
        return radius;
    }

    /** How long the area lasts once it has landed. / 区域落地后持续的刻数。 */
    public int areaTicks() {
        return areaTicks;
    }
}
