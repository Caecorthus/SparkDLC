/*
 * Derived from StarRailExpress RivalBladesRole (the four skills' HUD visibility) and UnifiedSkillHud (their ready /
 * cooldown rows) at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashHudRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Phase;
import dev.caecorthus.sparkdlc.util.TickTime;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure rules of the duellist's skill rows in the bottom-right corner, one per skill StarRailExpress shows on its skill
 * HUD, with the same visibility: in a duel the dodge (tier I up) and the heavy strike (tier IV up); after the win
 * 「角争」, and the faction choice while it is pending. Each row is "ready: press KEY" or "cooldown Ns" (seconds rounded
 * up), in the mod's corner-row style (Fiend Dash, Barbarian, Tomato Head) rather than StarRailExpress's panel, drawn in
 * the skill zone of the bottom-right HUD portal. Reads only the local player's own synced ready ticks; the server alone
 * decides a press.
 * 决斗者右下角技能行的纯规则：StarRailExpress 技能 HUD 上显示的每个技能各一行，可见条件与之相同：决斗中为闪避（阶位 I 起）与
 * 破阵重击（阶位 IV 起）；胜出后为「角争」，待选择阵营时另有阵营抉择。每行为“就绪：按 键”或“冷却中：N秒”（秒数向上取整），
 * 采用本模组的角落行样式（魔人疾驰、野人、特码头），而非 StarRailExpress 的面板，绘制在右下角 HUD 接口的技能区。只读本地玩家
 * 自己同步的就绪刻；按键是否生效只由服务端决定。
 */
public final class RivalBladesSkillRows {
    public static final String DODGE_READY_KEY = "hud.sparkdlc.rival_blades.dodge.ready";
    public static final String DODGE_COOLDOWN_KEY = "hud.sparkdlc.rival_blades.dodge.cooldown";
    public static final String HEAVY_READY_KEY = "hud.sparkdlc.rival_blades.heavy.ready";
    public static final String HEAVY_COOLDOWN_KEY = "hud.sparkdlc.rival_blades.heavy.cooldown";
    public static final String JIAO_ZHENG_READY_KEY = "hud.sparkdlc.rival_blades.jiao_zheng.ready";
    public static final String JIAO_ZHENG_COOLDOWN_KEY = "hud.sparkdlc.rival_blades.jiao_zheng.cooldown";
    public static final String FACTION_READY_KEY = "hud.sparkdlc.rival_blades.choose_faction.ready";
    /** Same muted grey as the other corner cooldown rows. / 与其他角落冷却行相同的灰色。 */
    public static final int COOLDOWN_COLOR = FiendDashHudRules.COOLDOWN_COLOR;

    /** Which key a ready row names. / 就绪行写明的按键。 */
    public enum Key {
        /** The ability key (G). / 技能键（G）。 */
        ABILITY,
        /** Role Skill 2. / 职业技能 2。 */
        SECONDARY
    }

    /**
     * One row: its translation key, the key it names when ready ({@code null} while cooling down), its seconds
     * (negative = none) and colour. / 一行：翻译键、就绪时写明的按键（冷却中为 {@code null}）、秒数（负数表示无）与颜色。
     */
    public record Row(String key, Key keyHint, int seconds, int color) {
    }

    private RivalBladesSkillRows() {
    }

    /**
     * The rows bottom up (index 0 sits in the corner), so StarRailExpress's top-to-bottom order dodge, heavy strike,
     * 「角争」, faction choice reads the same on screen. {@code readyColor} is the side's colour.
     * 自下而上的各行（下标 0 位于角落），使屏幕上自上而下的顺序与 StarRailExpress 一致：闪避、破阵重击、「角争」、阵营抉择。
     * {@code readyColor} 为所在一方的颜色。
     */
    public static List<Row> rows(Phase phase, int tier, int dodgeCooldown, int heavyCooldown, int jiaoZhengCooldown,
                                 int readyColor) {
        List<Row> topDown = new ArrayList<>(2);
        if (phase == Phase.DUELING) {
            if (tier >= RivalBladesRules.DODGE_MIN_TIER) {
                topDown.add(row(DODGE_READY_KEY, DODGE_COOLDOWN_KEY, Key.ABILITY, dodgeCooldown, readyColor));
            }
            if (tier >= RivalBladesRules.HEAVY_MIN_TIER) {
                topDown.add(row(HEAVY_READY_KEY, HEAVY_COOLDOWN_KEY, Key.SECONDARY, heavyCooldown, readyColor));
            }
        } else {
            topDown.add(row(JIAO_ZHENG_READY_KEY, JIAO_ZHENG_COOLDOWN_KEY, Key.ABILITY, jiaoZhengCooldown,
                    readyColor));
            if (phase == Phase.WON_PENDING) {
                topDown.add(new Row(FACTION_READY_KEY, Key.SECONDARY, -1, readyColor));
            }
        }
        return topDown.reversed();
    }

    private static Row row(String readyKey, String cooldownKey, Key key, int cooldownTicks, int readyColor) {
        if (cooldownTicks > 0) {
            return new Row(cooldownKey, null, TickTime.ceilSeconds(cooldownTicks), COOLDOWN_COLOR);
        }
        return new Row(readyKey, key, -1, readyColor);
    }

    /** Left x of a right-aligned row. / 右对齐行的左侧 x。 */
    public static int rowX(int scaledWidth, int textWidth) {
        return FiendDashHudRules.rowX(scaledWidth, textWidth);
    }

    /**
     * The lowest bottom (px above the bottom edge) of the rows: above the hotbar column when the widest row would reach
     * it, else no limit (0). / 各行底部的最低位置（距底边像素）：最宽的一行会伸入快捷栏列时位于其上方，否则不限（0）。
     */
    public static int ceilingBottom(int scaledWidth, int widestWidth) {
        return FiendDashHudRules.overlapsHotbar(scaledWidth, rowX(scaledWidth, widestWidth))
                ? FiendDashHudRules.LIFTED_BOTTOM_OFFSET : 0;
    }
}
