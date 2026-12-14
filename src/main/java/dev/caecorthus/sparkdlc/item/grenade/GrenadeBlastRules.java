package dev.caecorthus.sparkdlc.item.grenade;

/** Shared, game-independent blast range rules. / 与游戏环境无关的共用爆炸范围规则。 */
public final class GrenadeBlastRules {
    /**
     * Reach of a Wathe grenade's blast, a sphere around the grenade box centre (owner 2026-12-14: 3.5 blocks, cut
     * from the 5 of 2026-12-05; Wathe's own is 3). Every target of that blast uses it: players, drones, Partygoers,
     * reality anchors, Seeker devices, Magician puppets and Black Raven crows; {@code GrenadeBlastMixin} widens
     * Wathe's candidate box to match.
     * Wathe 手雷爆炸的射程，以手雷箱体中心为球心（所有者 2026-12-14：3.5 格，由 2026-12-05 的 5 格下调；Wathe 自身为
     * 3 格）。该爆炸的所有目标都用它：玩家、无人机、派对客、现实稳定锚、搜寻者设备、魔术师皮套与黑鸦的乌鸦；
     * {@code GrenadeBlastMixin} 把 Wathe 的候选箱体同步放大。
     */
    public static final double WATHE_BLAST_RADIUS = 3.5;
    /**
     * Rays one blast casts at the bodies the body-health pool covers ({@code BlastRayGeometry}), for every blast:
     * the Wathe grenade, the M67, the bomb drone and the Potion Gunner's TR shell. Each weapon's damage per ray is
     * next to its own numbers.
     * 一次爆炸向部位血量池覆盖的身体投出的射线数（{@code BlastRayGeometry}），所有爆炸共用：Wathe 手雷、M67、炸弹无人机与
     * 药炮手的 TR 弹。各武器每条射线的伤害写在各自的数值旁。
     */
    public static final int BODY_RAY_COUNT = 1000;
    /**
     * Vanilla damage points one ray of a Wathe grenade deals to the body part it strikes (×10 body points).
     * Wathe 手雷的一条射线对其击中部位造成的原版伤害点数（部位伤害为其 10 倍）。
     */
    public static final float WATHE_RAY_DAMAGE = 3.0F;

    private GrenadeBlastRules() {
    }

    public static boolean containsSphere(double dx, double dy, double dz, double radius) {
        return Double.isFinite(dx) && Double.isFinite(dy) && Double.isFinite(dz)
                && Double.isFinite(radius) && radius >= 0
                && dx * dx + dy * dy + dz * dz <= radius * radius;
    }
}
