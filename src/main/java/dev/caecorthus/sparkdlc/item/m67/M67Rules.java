package dev.caecorthus.sparkdlc.item.m67;

import dev.caecorthus.sparkdlc.item.grenade.GrenadeBlastRules;

public final class M67Rules {
    public static final int OPENING_TICKS = 1800;
    public static final int CHARGE_TICKS = 20;
    public static final int EQUIP_COOLDOWN_TICKS = 20;
    public static final int CANCEL_COOLDOWN_TICKS = 40;
    public static final int THROW_COOLDOWN_TICKS = 200;
    public static final int BOMBER_COOLDOWN_TICKS = 200;
    public static final int FUSE_TICKS = 70;
    public static final double BLAST_RADIUS = 5.0;
    /**
     * Vanilla damage points one ray of the blast deals to the body part it strikes, where the body-health pool
     * covers the victim ({@code GrenadeBlastRules.BODY_RAY_COUNT} rays, ×10 body points).
     * 部位血量池覆盖受害者时，爆炸的一条射线对其击中部位造成的原版伤害点数（共 {@code GrenadeBlastRules.BODY_RAY_COUNT} 条
     * 射线，部位伤害为其 10 倍）。
     */
    public static final float BLAST_RAY_DAMAGE = 2.0F;
    public static final double WARNING_RADIUS = 7.0;

    private M67Rules() {
    }

    // Distance-only warning; cover and final damage are server decisions.
    // 仅按距离提示；掩体和最终伤害由服务端判定。
    public static int warningColor(double dx, double dy, double dz) {
        if (GrenadeBlastRules.containsSphere(dx, dy, dz, BLAST_RADIUS)) {
            return 0xFF0000;
        }
        return GrenadeBlastRules.containsSphere(dx, dy, dz, WARNING_RADIUS) ? 0xFFFF00 : -1;
    }
}
