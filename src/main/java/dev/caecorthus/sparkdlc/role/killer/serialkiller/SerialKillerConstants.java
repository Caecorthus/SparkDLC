package dev.caecorthus.sparkdlc.role.killer.serialkiller;

/** 连环杀手强化的可调数值集中处。所有时间均使用 Minecraft tick。 */
public final class SerialKillerConstants {
    private SerialKillerConstants() {}

    /** Base price in coins, before Conscience or shop discounts. / 疯魔的金币原价，未计善良或商店折扣。 */
    public static final int PSYCHO_PRICE = 500;
    /** 两把专用枪的射程。 */
    public static final double PISTOL_RANGE_BLOCKS = 30.0D;
    /** 两把枪各自独立的开火冷却：2 秒。 */
    public static final int PISTOL_COOLDOWN_TICKS = 20 * 2;
    /**
     * Health mode (owner's damage sheet, 2026-11-30, {@code serial_pistol.shot}): one shot of either pistol is 6
     * vanilla points (60 body points) on the part it strikes, through the armour over it.
     * 血量模式（所有者伤害表，2026-11-30，{@code serial_pistol.shot}）：任一把手枪的一枪对其击中的部位造成 6 点原版伤害
     * （60 点部位伤害），经过该部位的护甲。
     */
    public static final float PISTOL_SHOT_DAMAGE = 6.0F;
}
