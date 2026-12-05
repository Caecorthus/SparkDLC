package dev.caecorthus.sparkdlc.health;

import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;

/**
 * The armour a worn piece gives the body parts its equipment slot covers ({@link BodyArmorSlot}): the vanilla
 * {@code generic.armor} and {@code generic.armor_toughness} the stack's own attribute modifiers give in that slot
 * ({@link #of}). Both numbers are the piece's <em>base</em> values at full durability: the slot's coefficients turn
 * them into what the armour formula takes, and the durability left scales them ({@link BodyDamageRules#passThrough}).
 * Any worn stack counts by the same rule, vanilla armour included; one that gives neither armour nor toughness in its
 * slot protects nothing ({@link #protects}), so a plain head item never gets the head slot's offset. Negative or NaN
 * values are read as 0.
 * 一件穿戴物为其装备槽所覆盖的部位（{@link BodyArmorSlot}）提供的护甲：该物品堆自身的属性修饰符在这个槽位给出的原版
 * {@code generic.armor} 与 {@code generic.armor_toughness}（{@link #of}）。两个数都是该物品满耐久时的<em>基础</em>值：由槽位
 * 系数换算成护甲公式所用的数值，并按剩余耐久缩放（{@link BodyDamageRules#passThrough}）。任何穿戴的物品堆都按同一规则计算，
 * 包括原版护甲；在其槽位既不给护甲也不给韧性的物品堆不提供任何防护（{@link #protects}），因此普通的头部物品不会得到头部槽的
 * 偏移量。负数或 NaN 按 0 读取。
 */
public record BodyArmor(float armor, float toughness) {
    public static final BodyArmor NONE = new BodyArmor(0.0F, 0.0F);

    public BodyArmor {
        armor = armor > 0.0F ? armor : 0.0F;
        toughness = toughness > 0.0F ? toughness : 0.0F;
    }

    /** Whether this piece protects at all: some armour or some toughness. / 这件穿戴物是否提供任何防护：有护甲或有韧性。 */
    public boolean protects() {
        return armor > 0.0F || toughness > 0.0F;
    }

    /**
     * The armour {@code stack} gives worn in {@code slot}: vanilla's {@code ItemStack.applyAttributeModifiers} for that
     * slot (the stack's {@code minecraft:attribute_modifiers}, or the item's defaults when that list is empty, plus
     * enchantment modifiers), folded per attribute the way vanilla folds an attribute instance from a base of 0, the
     * base of both attributes on a player: the {@code ADD_VALUE} amounts summed, then {@code ADD_MULTIPLIED_BASE},
     * then {@code ADD_MULTIPLIED_TOTAL}, clamped to the attribute's range. Only this one stack is read, so a piece's
     * value does not depend on what else is worn.
     * {@code stack} 穿在 {@code slot} 时提供的护甲：原版 {@code ItemStack.applyAttributeModifiers} 在该槽位给出的修饰符（物品堆的
     * {@code minecraft:attribute_modifiers}，列表为空时取物品的默认值，再加上附魔修饰符），按原版计算属性实例的方式逐属性折算，
     * 基础值为 0（两个属性在玩家身上的基础值）：先累加 {@code ADD_VALUE}，再 {@code ADD_MULTIPLIED_BASE}，最后
     * {@code ADD_MULTIPLIED_TOTAL}，并限制在属性的取值范围内。只读取这一个物品堆，因此一件穿戴物的数值与其余穿戴无关。
     */
    public static BodyArmor of(ItemStack stack, EquipmentSlot slot) {
        if (stack.isEmpty()) {
            return NONE;
        }
        Fold armor = new Fold();
        Fold toughness = new Fold();
        stack.applyAttributeModifiers(slot, (attribute, modifier) -> {
            if (attribute.equals(EntityAttributes.GENERIC_ARMOR)) {
                armor.add(modifier);
            } else if (attribute.equals(EntityAttributes.GENERIC_ARMOR_TOUGHNESS)) {
                toughness.add(modifier);
            }
        });
        return new BodyArmor((float) armor.value(EntityAttributes.GENERIC_ARMOR),
                (float) toughness.value(EntityAttributes.GENERIC_ARMOR_TOUGHNESS));
    }

    /**
     * {@code base} with an armour and a toughness modifier of {@code id} for {@code slot} ({@code ADD_VALUE}; a value
     * of 0 adds nothing), each replacing a modifier of the same id on the same attribute. What a DLC armour piece
     * puts in its {@code minecraft:attribute_modifiers}; every other modifier of {@code base} stays.
     * 在 {@code base} 上为 {@code slot} 加上 id 为 {@code id} 的护甲与韧性修饰符（{@code ADD_VALUE}；数值为 0 时不加），各自替换
     * 同一属性上同 id 的修饰符。DLC 护甲写入其 {@code minecraft:attribute_modifiers} 的正是这些；{@code base} 的其余修饰符保留。
     */
    public static AttributeModifiersComponent withArmor(AttributeModifiersComponent base, Identifier id,
                                                        EquipmentSlot slot, float armor, float toughness) {
        AttributeModifierSlot where = AttributeModifierSlot.forEquipmentSlot(slot);
        AttributeModifiersComponent result = base;
        if (armor != 0.0F) {
            result = result.with(EntityAttributes.GENERIC_ARMOR,
                    new EntityAttributeModifier(id, armor, EntityAttributeModifier.Operation.ADD_VALUE), where);
        }
        if (toughness != 0.0F) {
            result = result.with(EntityAttributes.GENERIC_ARMOR_TOUGHNESS,
                    new EntityAttributeModifier(id, toughness, EntityAttributeModifier.Operation.ADD_VALUE), where);
        }
        return result;
    }

    /** One attribute's modifiers, folded as {@code EntityAttributeInstance.computeValue} does. / 按原版方式折算一个属性的修饰符。 */
    private static final class Fold {
        private double added;
        private double multipliedBase;
        private double multipliedTotal = 1.0;

        void add(EntityAttributeModifier modifier) {
            switch (modifier.operation()) {
                case ADD_VALUE -> added += modifier.value();
                case ADD_MULTIPLIED_BASE -> multipliedBase += modifier.value();
                case ADD_MULTIPLIED_TOTAL -> multipliedTotal *= 1.0 + modifier.value();
            }
        }

        double value(RegistryEntry<EntityAttribute> attribute) {
            double value = added + added * multipliedBase;
            return attribute.value().clamp(value * multipliedTotal);
        }
    }
}
