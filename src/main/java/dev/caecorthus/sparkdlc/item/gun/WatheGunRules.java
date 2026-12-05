package dev.caecorthus.sparkdlc.item.gun;

/**
 * The numbers of Wathe's two guns, the revolver ({@code wathe:revolver}) and the derringer ({@code wathe:derringer}),
 * on the body-health pool. Pure. Their ranges, cooldowns and the Niko / Heavy Artillery numbers stay where they were
 * (Wathe, {@code VigilanteVeteranTraitService}).
 * Wathe 两把枪——左轮（{@code wathe:revolver}）与德林加（{@code wathe:derringer}）——在部位血量池上的数值。纯数据。射程、冷却
 * 以及 Niko / 重炮手的数值仍在原处（Wathe、{@code VigilanteVeteranTraitService}）。
 */
public final class WatheGunRules {
    /**
     * One revolver shot: 8.5 vanilla points (85 body points) on the part it strikes, through the armour over it
     * (owner's damage sheet, 2026-11-30). Every round of a Niko burst is one such shot.
     * 左轮的一枪：对其击中的部位造成 8.5 点原版伤害（85 点部位伤害），经过该部位上的护甲（所有者伤害表，2026-11-30）。
     * Niko 连射的每一发都是这样的一枪。
     */
    public static final float REVOLVER_SHOT_DAMAGE = 8.5F;
    /**
     * One derringer shot: 8.5 vanilla points (85 body points) on the part it strikes, through the armour over it
     * (owner's damage sheet, 2026-11-30).
     * 德林加的一枪：对其击中的部位造成 8.5 点原版伤害（85 点部位伤害），经过该部位上的护甲（所有者伤害表，2026-11-30）。
     */
    public static final float DERRINGER_SHOT_DAMAGE = 8.5F;

    private WatheGunRules() {
    }

    /** The damage of one shot of the gun, by whether it is the derringer. / 按是否为德林加给出一枪的伤害。 */
    public static float shotDamage(boolean derringer) {
        return derringer ? DERRINGER_SHOT_DAMAGE : REVOLVER_SHOT_DAMAGE;
    }
}
