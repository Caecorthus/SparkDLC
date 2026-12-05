package dev.caecorthus.sparkdlc.health;

/**
 * The four worn pieces that protect body parts, each with the parts it covers and the coefficients that turn the
 * base values of its {@link BodyArmor} into the numbers the armour formula takes
 * ({@link BodyDamageRules#passThrough}). Pure data, no Minecraft state; {@link BodyDamageService} maps each to the
 * vanilla equipment slot of the same name. A part is protected by its own slot's piece only: one piece stands for a
 * whole vanilla set on the parts it covers, which is what the coefficients are for. Boots covered nothing until the
 * pool got its two feet (owner 2026-12-01); they now cover the feet.
 * 能保护部位的四件穿戴物，各自带有所覆盖的部位，以及把其 {@link BodyArmor} 基础值换算成护甲公式所用数值的系数
 * （{@link BodyDamageRules#passThrough}）。纯数据，不涉及 Minecraft 状态；{@link BodyDamageService} 把它们映射到同名的原版
 * 装备槽。一个部位只受自己槽位那一件保护：一件穿戴物对它覆盖的部位相当于一整套原版护甲，系数正是为此而设。血量池加入双脚
 * （所有者 2026-12-01）之前靴子不覆盖任何部位；现在靴子覆盖双脚。
 */
public enum BodyArmorSlot {
    HEAD(BodyDamageRules.HEAD_ARMOR_SCALE, BodyDamageRules.HEAD_ARMOR_OFFSET, BodyDamageRules.HEAD_TOUGHNESS_SCALE,
            BodyPart.HEAD),
    CHEST(BodyDamageRules.CHEST_ARMOR_SCALE, 0.0F, BodyDamageRules.CHEST_TOUGHNESS_SCALE,
            BodyPart.CHEST, BodyPart.ABDOMEN, BodyPart.LEFT_ARM, BodyPart.RIGHT_ARM),
    LEGS(BodyDamageRules.LEGS_ARMOR_SCALE, 0.0F, BodyDamageRules.LEGS_TOUGHNESS_SCALE,
            BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG),
    FEET(BodyDamageRules.FEET_ARMOR_SCALE, 0.0F, BodyDamageRules.FEET_TOUGHNESS_SCALE,
            BodyPart.LEFT_FOOT, BodyPart.RIGHT_FOOT);

    private final float armorScale;
    private final float armorOffset;
    private final float toughnessScale;
    private final BodyPart[] parts;

    BodyArmorSlot(float armorScale, float armorOffset, float toughnessScale, BodyPart... parts) {
        this.armorScale = armorScale;
        this.armorOffset = armorOffset;
        this.toughnessScale = toughnessScale;
        this.parts = parts;
    }

    /** The parts this slot's piece covers, in declaration order (a copy). / 该槽位穿戴物覆盖的部位，按声明顺序（副本）。 */
    public BodyPart[] parts() {
        return parts.clone();
    }

    /**
     * The armour the formula takes for a piece of {@code baseArmor} with {@code durabilityRatio} of its durability
     * left: scaled by the ratio first, then by the slot, the slot's offset added last.
     * 基础护甲为 {@code baseArmor}、剩余耐久比例为 {@code durabilityRatio} 的穿戴物代入公式的护甲值：先按比例缩放，再乘槽位系数，
     * 最后加上槽位的偏移量。
     */
    public float armor(float baseArmor, float durabilityRatio) {
        return baseArmor * durabilityRatio * armorScale + armorOffset;
    }

    /** The toughness the formula takes, scaled like {@link #armor}. / 代入公式的韧性，缩放方式同 {@link #armor}。 */
    public float toughness(float baseToughness, float durabilityRatio) {
        return baseToughness * durabilityRatio * toughnessScale;
    }

    /** The slot whose piece covers {@code part}. / 其穿戴物覆盖 {@code part} 的槽位。 */
    public static BodyArmorSlot of(BodyPart part) {
        return switch (part) {
            case HEAD -> HEAD;
            case CHEST, ABDOMEN, LEFT_ARM, RIGHT_ARM -> CHEST;
            case LEFT_LEG, RIGHT_LEG -> LEGS;
            case LEFT_FOOT, RIGHT_FOOT -> FEET;
        };
    }
}
