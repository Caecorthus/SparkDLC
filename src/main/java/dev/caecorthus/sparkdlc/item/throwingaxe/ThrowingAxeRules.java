package dev.caecorthus.sparkdlc.item.throwingaxe;

/**
 * The numbers of NoellesRoles' throwing axe ({@code noellesroles:throwing_axe}) on the body-health pool.
 * NoellesRoles 飞斧（{@code noellesroles:throwing_axe}）在部位血量池上的数值。
 */
public final class ThrowingAxeRules {
    /**
     * Vanilla damage points the axe deals to each player it passes through, on the body part its flight enters,
     * through the armour over it, where the body-health pool covers the player (owner's damage sheet, 2026-11-30:
     * {@code throwing_axe} hit 10, ×10 body points).
     * 部位血量池覆盖玩家时，飞斧对其穿过的每名玩家、经其上护甲对飞行轨迹进入的部位造成的原版伤害点数（所有者伤害表，
     * 2026-11-30：{@code throwing_axe} 命中 10，部位伤害为其 10 倍）。
     */
    public static final float DAMAGE = 10.0F;

    private ThrowingAxeRules() {
    }
}
