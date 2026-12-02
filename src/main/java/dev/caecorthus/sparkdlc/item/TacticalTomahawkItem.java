package dev.caecorthus.sparkdlc.item;

import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverRules;
import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.Text;

import java.util.List;

/**
 * The stage-2 Undercover's tactical tomahawk (after the Kiba Arms KATT). Attack speed 1: a fully charged left click
 * kills (UndercoverTomahawkService); holding right-click on a door the holder cannot open chops it down
 * (DoorBreachService). Kill and breach share one item cooldown. It never drops. Whoever holds it uses it (owner
 * 2026-11-30: use never reads the role; an Undercover still needs stage 2, see UndercoverRoles#mayUseGear).
 * 二阶段卧底的战术斧（参考 Kiba Arms KATT）。攻速 1：蓄满的左键直接击杀（UndercoverTomahawkService）；对着打不开的门
 * 按住右键会把门拆掉（DoorBreachService）。击杀与拆门共用一个物品冷却。它不会掉落。谁持有谁能用（负责人 2026-11-30：
 * 使用从不读取身份；卧底仍须进入第二阶段，见 UndercoverRoles#mayUseGear）。
 */
public final class TacticalTomahawkItem extends Item {
    public TacticalTomahawkItem(Settings settings) {
        super(settings.attributeModifiers(attributes()));
        // Its attack-damage attribute is its body hit; vanilla's own attack keeps a bare hand (MeleeAttackDamage).
        // 其攻击伤害属性代表部位受击；原版自身攻击仍按空手计算（MeleeAttackDamage）。
        MeleeAttackDamage.keepVanillaAttack(this, MeleeAttackDamage.BARE_HAND);
    }

    /**
     * The swing speed, which sets the full charge a kill needs, and the attack damage of a hit on the body-health
     * pool ({@link UndercoverRules#TOMAHAWK_HIT_DAMAGE}, read from the stack by UndercoverTomahawkService). Kills and
     * every other hit never go through vanilla damage.
     * 挥击速度（决定击杀所需的满蓄力），以及部位血量池上一击的攻击伤害（{@link UndercoverRules#TOMAHAWK_HIT_DAMAGE}，由
     * UndercoverTomahawkService 从物品堆读取）。击杀与其他命中从不走原版伤害。
     */
    private static AttributeModifiersComponent attributes() {
        return MeleeAttackDamage.withAttackDamage(AttributeModifiersComponent.builder()
                .add(EntityAttributes.GENERIC_ATTACK_SPEED, new EntityAttributeModifier(BASE_ATTACK_SPEED_MODIFIER_ID,
                        UndercoverRules.TOMAHAWK_ATTACK_SPEED - 4.0, EntityAttributeModifier.Operation.ADD_VALUE),
                        AttributeModifierSlot.MAINHAND)
                .build(), UndercoverRules.TOMAHAWK_HIT_DAMAGE);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        for (int line = 1; line <= 3; line++) {
            tooltip.add(Text.translatable("item.sparkdlc.tactical_tomahawk.tooltip.line" + line)
                    .styled(style -> style.withColor(0x808080).withItalic(false)));
        }
    }
}
