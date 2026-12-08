package dev.caecorthus.sparkdlc.item.apprenticewand;

/**
 * The six spells of the Apprentice Wand, in the order the spell switch cycles them. The ordinal is the bit index in
 * {@link ApprenticeWandState#unlockedMask()} and the value of {@link ApprenticeWandState#selected()}, so it is a
 * saved-data contract: append, never reorder. Costs and ranges are the owner's numbers (2026-12-08).
 * 见习法杖的六个法术，按切换顺序排列。序号是 {@link ApprenticeWandState#unlockedMask()} 的位下标，也是
 * {@link ApprenticeWandState#selected()} 的值，属于存档契约：只能追加，不能重排。消耗与射程为所有者给定的数值（2026-12-08）。
 */
public enum WandSpell {
    /** Starts unlocked; kills the first player on a 20-block ray. / 开局自带；20 格射线命中的第一个玩家死亡。 */
    FIREBALL("fireball", 5, 20.0D),
    /** 40-block ray: Slowness II and Mining Fatigue V for 5 s, no damage. / 40 格射线：5 秒缓慢 II 与挖掘疲劳 V，无伤害。 */
    FROSTBALL("frostball", 5, 40.0D),
    /** 20-block ray through walls: 12 s of Wathe poison. / 20 格穿墙射线：12 秒 Wathe 中毒。 */
    POISON("poison", 50, 20.0D),
    /** 15-block cone: every player in it is pushed 4 blocks away. / 15 格扇形：范围内玩家被击退 4 格。 */
    KNOCKBACK("knockback", 50, 15.0D),
    /** Burning zone 12 blocks away for 5 s; 5 s of burning in it kills. / 12 格内生成 5 秒燃烧区域；在其中燃烧满 5 秒即死亡。 */
    FIRE_FIELD("fire_field", 75, 12.0D),
    /** Snow zone 12 blocks away for 5 s; entering it gives Slowness III for 5 s. / 12 格内生成 5 秒冰雪区域；踏入获得 5 秒缓慢 III。 */
    ICE_FIELD("ice_field", 65, 12.0D);

    private static final WandSpell[] VALUES = values();

    private final String key;
    private final int manaCost;
    private final double range;

    WandSpell(String key, int manaCost, double range) {
        this.key = key;
        this.manaCost = manaCost;
        this.range = range;
    }

    /** Lower-case name used in lang keys, shop entry ids and replay NBT. / 用于语言键、商店条目 id 与回放 NBT 的小写名。 */
    public String key() {
        return key;
    }

    public int manaCost() {
        return manaCost;
    }

    public double range() {
        return range;
    }

    public int bit() {
        return 1 << ordinal();
    }

    /** Spell for a stored ordinal; out-of-range values fall back to the Fireball. / 按存储序号取法术，越界回落到火球术。 */
    public static WandSpell byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : FIREBALL;
    }

    public static WandSpell[] all() {
        return VALUES.clone();
    }

    /** Number of spells, without copying the array. / 法术数量，不复制数组。 */
    public static int count() {
        return VALUES.length;
    }
}
