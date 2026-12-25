package dev.caecorthus.sparkdlc.item.apprenticewand;

/**
 * Numbers of the Apprentice Wand (owner 2026-12-08, adapted from StarRailExpress's Magic Apprentice). Pure constants,
 * read on both sides.
 * 见习法杖的数值（所有者 2026-12-08，改编自 StarRailExpress 的魔法学徒）。纯常量，两端读取。
 */
public final class ApprenticeWandRules {
    /** Hold 0.3 s before a release casts. / 蓄力 0.3 秒后松开才会施法。 */
    public static final int CHARGE_TICKS = 6;
    /** Only the starter wand's Fireball waits 60 s. / 开局法杖只有火球术需等待 60 秒。 */
    public static final int FIREBALL_OPENING_TICKS = 60 * 20;
    /** Cooldown after a successful cast: 12 s. / 成功施法后的冷却：12 秒。 */
    public static final int COOLDOWN_TICKS = 12 * 20;
    public static final int MAX_MANA = 100;
    /** +15 mana every 30 s while a living participant holds the wand. / 存活参与者持有时每 30 秒回复 15 点魔力。 */
    public static final int REGEN_AMOUNT = 15;
    public static final int REGEN_INTERVAL_TICKS = 30 * 20;

    /** Frostball: Slowness II (amplifier 1) and Mining Fatigue V (amplifier 4) for 5 s. / 冰球术：5 秒缓慢 II 与挖掘疲劳 V。 */
    public static final int FROST_TICKS = 5 * 20;
    public static final int FROST_SLOWNESS_AMPLIFIER = 1;
    public static final int FROST_FATIGUE_AMPLIFIER = 4;
    /** Poison: 12 s of Wathe poison. / 毒术：12 秒 Wathe 中毒。 */
    public static final int POISON_TICKS = 12 * 20;
    /** Knockback gust: cone half-angle cosine and push distance in blocks. / 击退气流：扇形半角余弦与击退格数。 */
    public static final double GUST_CONE_COS = 0.72D;
    public static final double GUST_PUSH_BLOCKS = 4.0D;
    /** Both fields last 5 s and have a 2-block radius, 3 blocks high. / 两种领域持续 5 秒，半径 2 格，高 3 格。 */
    public static final int FIELD_TICKS = 5 * 20;
    public static final double FIELD_RADIUS = 2.0D;
    public static final double FIELD_HEIGHT = 3.0D;
    /** Fire field: 5 s of burning inside kills. / 火焰域：在其中燃烧满 5 秒即死亡。 */
    public static final int FIRE_FIELD_KILL_TICKS = 5 * 20;
    /** Ice field: Slowness III (amplifier 2) for 5 s on entering. / 冰雪域：踏入获得 5 秒缓慢 III。 */
    public static final int ICE_FIELD_SLOW_TICKS = 5 * 20;
    public static final int ICE_FIELD_SLOWNESS_AMPLIFIER = 2;

    private ApprenticeWandRules() {
    }
}
