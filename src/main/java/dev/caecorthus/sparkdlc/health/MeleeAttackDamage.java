package dev.caecorthus.sparkdlc.health;

import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.entry.RegistryEntry;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/**
 * The body damage of a melee weapon, carried by the weapon itself as vanilla's {@code generic.attack_damage}
 * attribute (owner, 2026-12-01). A melee weapon of the damage sheet has a main-hand attack-damage modifier under
 * vanilla's {@code Item.BASE_ATTACK_DAMAGE_MODIFIER_ID}, so its vanilla tooltip shows the green "When in Main Hand:
 * V Attack Damage" line, and the weapon's hit on the body-health pool reads that V from the stack it hits with
 * ({@link #of}), in vanilla points (×10 on the pool). A blade's attribute is its plain click; a second move (a blade's
 * stab, the Ceremonial Sword's dash) keeps its own number. Guns, throwables, blasts and abilities have no attribute.
 *
 * <p><b>Vanilla does not use it.</b> Such a weapon is registered with the attack damage vanilla's own attack has
 * always read with it ({@link #keepVanillaAttack}: a bare hand for most, the old sword attributes of the Peachwood
 * and Ceremonial Swords), and that is what reaches the holder's live attribute: {@code
 * mixin.health.LivingEntityMeleeAttackDamageMixin} swaps the modifier where {@code LivingEntity.getEquipmentChanges}
 * applies a held stack to its holder ({@link #vanillaSide}). So every vanilla attack, its knockback through the hurt
 * cooldown, its sweep, a punch outside a round, the attack of a creative player and everything else that reads the
 * live attribute deal what they always dealt, with health mode on or off; only the tooltip and the body hits read the
 * new number. A left-click weapon test that reads the item's modifiers asks {@link #vanillaSide} too (the Bomber's
 * drones). Where a weapon's own handler owns its hit, nothing vanilla lands on top of it: those handlers stop the
 * vanilla attack as before, and a blade's plain click, which is a vanilla attack, is worth what its
 * {@link VanillaHitRule} says.</p>
 *
 * <p>The value is read from the weapon stack, never from the attacker's live attribute: a status effect (Strength,
 * Weakness) changes neither the tooltip value nor the body damage, as before.</p>
 *
 * 近战武器的部位伤害，作为原版 {@code generic.attack_damage} 属性由武器本身携带（所有者，2026-12-01）。伤害表中的近战武器在原版
 * {@code Item.BASE_ATTACK_DAMAGE_MODIFIER_ID} 下带有一个主手攻击伤害修饰，因此其原版提示显示绿色的“在主手时：V 攻击伤害”，
 * 而武器落在部位血量池上的一击从用来打击的物品堆读取这个 V（{@link #of}），单位为原版点数（落到血量池时 ×10）。刀刃的属性是其
 * 普通左键；第二种招式（刀刃的刺击、仪礼剑的冲刺）保留自己的数值。枪械、投掷物、爆炸与技能没有该属性。
 *
 * <p><b>原版不使用它。</b>这类武器登记时附带原版自身攻击一直以来持它所读到的攻击伤害（{@link #keepVanillaAttack}：多数为空手，
 * 桃木剑与仪礼剑为其原有的剑属性），持有者实时属性中得到的正是这个值：{@code mixin.health.LivingEntityMeleeAttackDamageMixin}
 * 在 {@code LivingEntity.getEquipmentChanges} 把手中物品堆应用到持有者身上的地方替换该修饰（{@link #vanillaSide}）。因此每一次
 * 原版攻击、穿过受击冷却的击退、横扫、对局外的拳击、创造模式玩家的攻击以及其余读取实时属性的逻辑，无论血量模式开关，造成的都与
 * 以往相同；只有提示与部位受击读取新的数值。读取物品修饰的左键武器判定同样询问 {@link #vanillaSide}（炸弹客的无人机）。武器自身
 * 处理器负责的那一击之上不会叠加任何原版伤害：这些处理器照旧拦下原版攻击，而刀刃的普通左键本身就是一次原版攻击，其数值由
 * {@link VanillaHitRule} 决定。</p>
 *
 * <p>数值从武器物品堆读取，从不读取攻击者的实时属性：状态效果（力量、虚弱）既不改变提示中的数值，也不改变部位伤害，与以往一致。</p>
 */
public final class MeleeAttackDamage {
    /**
     * A player's base attack damage ({@code PlayerEntity.createPlayerAttributes}; the attribute's own default, 2, is a
     * mob's): what a bare hand deals, and the base the tooltip adds a base-id modifier to.
     * 玩家的基础攻击伤害（{@code PlayerEntity.createPlayerAttributes}；该属性自身的默认值 2 属于生物）：空手造成的伤害，也是提示
     * 为基础 id 修饰所加上的基础值。
     */
    public static final float BARE_HAND = 1.0F;
    private static final Map<Item, Float> VANILLA_ATTACK = new ConcurrentHashMap<>();

    private MeleeAttackDamage() {
    }

    /**
     * The attack damage {@code stack} shows in its vanilla tooltip: a player's base attack damage with the stack's
     * main-hand attack-damage modifiers (its component and its enchantments, {@code ItemStack.applyAttributeModifiers})
     * applied as vanilla applies them. For a melee weapon of the damage sheet, its hit in vanilla points.
     * {@code stack} 在原版提示中显示的攻击伤害：玩家的基础攻击伤害，按原版的方式叠加该物品堆的主手攻击伤害修饰（其组件与附魔，
     * {@code ItemStack.applyAttributeModifiers}）。对伤害表中的近战武器而言，即其一击的原版点数。
     */
    public static float of(ItemStack stack) {
        EntityAttribute attribute = EntityAttributes.GENERIC_ATTACK_DAMAGE.value();
        List<EntityAttributeModifier> modifiers = new ArrayList<>();
        if (stack != null && !stack.isEmpty()) {
            stack.applyAttributeModifiers(EquipmentSlot.MAINHAND, (entry, modifier) -> {
                if (entry.value() == attribute) {
                    modifiers.add(modifier);
                }
            });
        }
        double added = BARE_HAND;
        for (EntityAttributeModifier modifier : modifiers) {
            if (modifier.operation() == EntityAttributeModifier.Operation.ADD_VALUE) {
                added += modifier.value();
            }
        }
        double value = added;
        for (EntityAttributeModifier modifier : modifiers) {
            if (modifier.operation() == EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE) {
                value += added * modifier.value();
            }
        }
        for (EntityAttributeModifier modifier : modifiers) {
            if (modifier.operation() == EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) {
                value *= 1.0 + modifier.value();
            }
        }
        return (float) attribute.clamp(value);
    }

    /**
     * {@code modifiers} with its main-hand attack damage set so that the tooltip shows {@code damage}: the modifier
     * under {@code Item.BASE_ATTACK_DAMAGE_MODIFIER_ID} becomes {@code damage - }{@link #BARE_HAND}, in place (a new
     * one goes first, as on vanilla's tools); every other modifier, the attack speed among them, is kept as it is.
     * 把 {@code modifiers} 的主手攻击伤害设为使提示显示 {@code damage} 的值：{@code Item.BASE_ATTACK_DAMAGE_MODIFIER_ID} 下的修饰
     * 原地改为 {@code damage - }{@link #BARE_HAND}（新加入的排在最前，与原版工具一致）；其余修饰（包括攻击速度）原样保留。
     */
    public static AttributeModifiersComponent withAttackDamage(AttributeModifiersComponent modifiers, float damage) {
        AttributeModifiersComponent.Entry attackDamage = new AttributeModifiersComponent.Entry(
                EntityAttributes.GENERIC_ATTACK_DAMAGE,
                new EntityAttributeModifier(Item.BASE_ATTACK_DAMAGE_MODIFIER_ID, (double) damage - BARE_HAND,
                        EntityAttributeModifier.Operation.ADD_VALUE),
                AttributeModifierSlot.MAINHAND);
        List<AttributeModifiersComponent.Entry> entries = new ArrayList<>();
        boolean replaced = false;
        for (AttributeModifiersComponent.Entry entry : modifiers.modifiers()) {
            if (entry.matches(EntityAttributes.GENERIC_ATTACK_DAMAGE, Item.BASE_ATTACK_DAMAGE_MODIFIER_ID)) {
                if (!replaced) {
                    entries.add(attackDamage);
                    replaced = true;
                }
            } else {
                entries.add(entry);
            }
        }
        if (!replaced) {
            entries.addFirst(attackDamage);
        }
        return new AttributeModifiersComponent(List.copyOf(entries), modifiers.showInTooltip());
    }

    /** {@link #withAttackDamage} on no other modifier. / 在没有其他修饰的基础上的 {@link #withAttackDamage}。 */
    public static AttributeModifiersComponent attackDamage(float damage) {
        return withAttackDamage(AttributeModifiersComponent.DEFAULT, damage);
    }

    /**
     * Registers {@code item} as a melee weapon whose attack-damage attribute is a body hit: vanilla's own attack with
     * it in the main hand keeps reading {@code vanillaDamage} (before status effects), whatever its tooltip says.
     * Called once per weapon at start-up, by the item or by the feature that adds the attribute to it.
     * 将 {@code item} 登记为攻击伤害属性代表部位受击的近战武器：主手持它时，原版自身的攻击仍读取 {@code vanillaDamage}（未计状态
     * 效果），无论其提示显示什么。每把武器在启动时由物品本身或为其添加该属性的功能调用一次。
     */
    public static void keepVanillaAttack(Item item, float vanillaDamage) {
        VANILLA_ATTACK.put(Objects.requireNonNull(item, "item"), vanillaDamage);
    }

    /**
     * The attack damage vanilla's own attack reads with {@code item}, before status effects, if it is a registered
     * melee weapon ({@link #keepVanillaAttack}); null otherwise.
     * 若 {@code item} 是已登记的近战武器（{@link #keepVanillaAttack}），原版自身攻击持它时读取的攻击伤害（未计状态效果）；否则为 null。
     */
    public static @Nullable Float vanillaAttackDamage(Item item) {
        return VANILLA_ATTACK.get(item);
    }

    /**
     * What vanilla sees of one attribute modifier of {@code stack}: for a registered melee weapon
     * ({@link #keepVanillaAttack}) its attack-damage modifier under {@code Item.BASE_ATTACK_DAMAGE_MODIFIER_ID} is the
     * one of its vanilla attack damage instead (none for a bare hand); everything else, and every other stack, is
     * {@code modifier} itself. Null means vanilla sees no such modifier.
     * 原版所看到的 {@code stack} 的某个属性修饰：已登记的近战武器（{@link #keepVanillaAttack}）在
     * {@code Item.BASE_ATTACK_DAMAGE_MODIFIER_ID} 下的攻击伤害修饰被换成其原版攻击伤害对应的修饰（空手时没有）；其余修饰以及其他
     * 物品堆的修饰都是 {@code modifier} 本身。返回 null 表示原版看不到这个修饰。
     */
    public static @Nullable EntityAttributeModifier vanillaSide(ItemStack stack,
                                                                RegistryEntry<EntityAttribute> attribute,
                                                                EntityAttributeModifier modifier) {
        if (!attribute.matches(EntityAttributes.GENERIC_ATTACK_DAMAGE)
                || !modifier.idMatches(Item.BASE_ATTACK_DAMAGE_MODIFIER_ID)) {
            return modifier;
        }
        Float vanillaDamage = VANILLA_ATTACK.get(stack.getItem());
        if (vanillaDamage == null) {
            return modifier;
        }
        double bonus = (double) vanillaDamage - BARE_HAND;
        return bonus == 0.0 ? null : new EntityAttributeModifier(Item.BASE_ATTACK_DAMAGE_MODIFIER_ID, bonus,
                EntityAttributeModifier.Operation.ADD_VALUE);
    }

    /**
     * {@code consumer} seeing {@code stack}'s modifiers as vanilla sees them ({@link #vanillaSide}); {@code consumer}
     * itself for a stack that is no registered melee weapon.
     * 让 {@code consumer} 按原版所见接收 {@code stack} 的修饰（{@link #vanillaSide}）；不是已登记近战武器的物品堆直接返回
     * {@code consumer} 本身。
     */
    public static BiConsumer<RegistryEntry<EntityAttribute>, EntityAttributeModifier> vanillaSide(
            ItemStack stack, BiConsumer<RegistryEntry<EntityAttribute>, EntityAttributeModifier> consumer) {
        if (stack == null || stack.isEmpty() || !VANILLA_ATTACK.containsKey(stack.getItem())) {
            return consumer;
        }
        return (attribute, modifier) -> {
            EntityAttributeModifier seen = vanillaSide(stack, attribute, modifier);
            if (seen != null) {
                consumer.accept(attribute, seen);
            }
        };
    }
}
