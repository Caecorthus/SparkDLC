package dev.caecorthus.sparkdlc.role.killer.specter;

import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.Item;
import net.minecraft.item.SwordItem;
import net.minecraft.item.ToolMaterials;

/**
 * The anti-Specter peachwood sword, given while the Otherworld is open to non-killer players who are cowardly or at
 * effective real sanity 25 or below. It has no durability, so it can never break, and a permanent glint. Only the
 * four-stab hit resolved by {@link SpecterPeachwoodService} deals damage, and only to the Specter; its attack damage
 * is one of those cuts on the body-health pool ({@link SpecterRules#PEACHWOOD_CUT_DAMAGE}, read from the stack), and
 * vanilla's own attack keeps the wooden sword's 4 it always read ({@code health.MeleeAttackDamage}).
 * 反制幽魂的桃木剑。里世界开启期间发给怯懦或有效真实理智不高于 25 的非杀手玩家。没有耐久，永不损坏，并带常驻附魔光效。
 * 真正造成伤害的只有 {@link SpecterPeachwoodService} 结算的 4 次刀刺，且只对幽魂有效；其攻击伤害即部位血量池上的一刀
 * （{@link SpecterRules#PEACHWOOD_CUT_DAMAGE}，从物品堆读取），原版自身攻击仍读取木剑一直以来的 4
 * （{@code health.MeleeAttackDamage}）。
 */
public final class PeachwoodSwordItem extends Item {
    /** The wooden sword's vanilla attack damage, 1 + 3. / 木剑的原版攻击伤害，1 + 3。 */
    private static final float VANILLA_ATTACK_DAMAGE = 4.0F;

    public PeachwoodSwordItem(Settings settings) {
        super(settings);
        MeleeAttackDamage.keepVanillaAttack(this, VANILLA_ATTACK_DAMAGE);
    }

    public static Settings createSettings() {
        return new Settings()
                .maxCount(1)
                .component(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true)
                .attributeModifiers(MeleeAttackDamage.withAttackDamage(
                        SwordItem.createAttributeModifiers(ToolMaterials.WOOD, 3, -2.4F),
                        SpecterRules.PEACHWOOD_CUT_DAMAGE));
    }
}
