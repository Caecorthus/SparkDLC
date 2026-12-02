package dev.caecorthus.sparkdlc.role.civilian.savior;

import java.util.List;
import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.MiningToolItem;
import net.minecraft.item.ToolMaterials;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * The Savior's lightsaber. One item per stack and the attack speed of Wathe's bat ({@code ToolMaterials.WOOD}, -3);
 * its attack damage is its hit on the body-health pool ({@link SaviorRules#LIGHTSABER_HIT_DAMAGE}, read from the
 * stack), while vanilla's own attack keeps the bare hand it always read ({@code health.MeleeAttackDamage}). With the
 * optional LambDynamicLights installed, the extended blade lights the holder's surroundings (luminance 15) through
 * the client-only player handler {@code client/savior/SaviorDynamicLightsInitializer}; there is no static item light
 * file.
 * 救世主光剑。每堆一个，攻速与 Wathe 球棒相同（{@code ToolMaterials.WOOD}，-3）；其攻击伤害即部位血量池上的一击
 * （{@link SaviorRules#LIGHTSABER_HIT_DAMAGE}，从物品堆读取），原版自身攻击仍按一直以来的空手计算
 * （{@code health.MeleeAttackDamage}）。安装可选的 LambDynamicLights 时，伸出的光刃通过仅客户端的玩家光源
 * {@code client/savior/SaviorDynamicLightsInitializer} 照亮持有者周围（亮度 15）；没有静态物品光源文件。
 */
public final class SaviorLightsaberItem extends Item {
    public SaviorLightsaberItem(Settings settings) {
        super(settings);
        MeleeAttackDamage.keepVanillaAttack(this, MeleeAttackDamage.BARE_HAND);
    }

    public static Settings createSettings() {
        return new Settings()
                .maxCount(1)
                .attributeModifiers(MeleeAttackDamage.withAttackDamage(
                        MiningToolItem.createAttributeModifiers(ToolMaterials.WOOD, 0.0F, -3.0F),
                        SaviorRules.LIGHTSABER_HIT_DAMAGE));
    }

    /** Two-line role hint, matching the mod's other role weapon tooltips. / 两行职业提示，与本模组其他职业武器提示一致。 */
    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.sparkdlc.savior_lightsaber.tooltip.line1")
                .formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("item.sparkdlc.savior_lightsaber.tooltip.line2")
                .formatted(Formatting.GRAY));
    }
}
