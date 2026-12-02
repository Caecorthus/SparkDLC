package dev.caecorthus.sparkdlc.health;

import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The body damage of a melee weapon, carried by the weapon itself as vanilla's {@code generic.attack_damage}
 * attribute (owner, 2026-12-01). A melee weapon of the damage sheet has a main-hand attack-damage modifier under
 * vanilla's {@code Item.BASE_ATTACK_DAMAGE_MODIFIER_ID}, so its vanilla tooltip shows the green "When in Main Hand:
 * V Attack Damage" line, and the weapon's hit on the body-health pool reads that V from the stack it hits with
 * ({@link #of}), in vanilla points (×10 on the pool). A blade's attribute is its plain click; a second move (a blade's
 * stab, the Ceremonial Sword's dash) keeps its own number. Guns, throwables, blasts and abilities have no attribute.
 *
 * <p><b>Vanilla uses it too</b> (owner, 2026-12-01). The modifier reaches the holder's live attribute as any held
 * item's does, so a vanilla attack with the weapon (a punch outside a round or outside health mode, a creative
 * player's attack, the hurt cooldown's comparison) works with V, and the Bomber's drone weapon test reads the
 * modifier as it is (a positive one makes a weapon). Every attack a
 * player makes on the server reads the stack in the main hand at that moment, also right after a hotbar switch in
 * the same tick ({@code mixin.health.PlayerEntityAttackEquipmentMixin}). In health mode nothing vanilla lands on top
 * of a weapon's own hit: the handlers of the bat's full swing, the tomahawk, the Peachwood Sword, the lightsaber and
 * the Ceremonial Sword stop the vanilla attack on a player as before, and a blade's plain click, which is a vanilla
 * attack, is worth what its {@link VanillaHitRule} says, whatever vanilla worked out. The bat's uncharged click,
 * which Wathe hands to vanilla, is an ordinary vanilla hit of the bat's V scaled by the attack charge.</p>
 *
 * <p>The value is read from the weapon stack, never from the attacker's live attribute: a status effect (Strength,
 * Weakness) changes neither the tooltip value nor the body damage, as before.</p>
 *
 * 近战武器的部位伤害，作为原版 {@code generic.attack_damage} 属性由武器本身携带（所有者，2026-12-01）。伤害表中的近战武器在原版
 * {@code Item.BASE_ATTACK_DAMAGE_MODIFIER_ID} 下带有一个主手攻击伤害修饰，因此其原版提示显示绿色的“在主手时：V 攻击伤害”，
 * 而武器落在部位血量池上的一击从用来打击的物品堆读取这个 V（{@link #of}），单位为原版点数（落到血量池时 ×10）。刀刃的属性是其
 * 普通左键；第二种招式（刀刃的刺击、仪礼剑的冲刺）保留自己的数值。枪械、投掷物、爆炸与技能没有该属性。
 *
 * <p><b>原版同样使用它</b>（所有者，2026-12-01）。该修饰与任何手持物品的修饰一样进入持有者的实时属性，因此持该武器的原版攻击
 * （对局外或血量模式之外的拳击、创造模式玩家的攻击、受击冷却的比较）都以 V 计算，炸弹客无人机的武器判定按修饰原值读取（正值即为武器）。玩家在服务端发起的每一次
 * 攻击都读取此刻主手中的物品堆，同一刻内刚切换快捷栏也是如此（{@code mixin.health.PlayerEntityAttackEquipmentMixin}）。血量模式下
 * 武器自身那一击之上不会叠加任何原版伤害：球棒满蓄力、战术斧、桃木剑、光剑与仪礼剑的处理器照旧拦下对玩家的原版攻击，而刀刃的
 * 普通左键本身就是一次原版攻击，其数值由 {@link VanillaHitRule} 决定，与原版算出的数值无关。Wathe 交给原版的球棒未蓄满点击是一次
 * 普通的原版受击，数值为球棒的 V 按攻击蓄力缩放。</p>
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
}
