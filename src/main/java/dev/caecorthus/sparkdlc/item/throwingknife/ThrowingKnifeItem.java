/*
 * Derived from StarRailExpress ThrowingKnife at commit 398b503c46e278a11b310343c47264121cebacea (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.throwingknife;

import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.doctor4t.wathe.item.KnifeItem;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;

/**
 * The Throwing Knife (飞刀, owner 2026-12-08), sold in the Maid Sakuya's and Dio's shops and usable by whoever holds it.
 * It has two uses (owner 2026-12-11):
 * <ul>
 *     <li>The use key is the Wathe knife's: it is a {@link KnifeItem} of its own, as the Outlaw Knife is, and the blade
 *     mechanic's profile {@code item.knife.WatheKnife.PROFILE} counts it as a Wathe knife. Its charge-stab, the stance
 *     and its three stabs, the plain click ({@link BladeRules#KNIFE_PLAIN_DAMAGE}) and the knife cooldown on this item
 *     are the Wathe knife's in both damage modes.</li>
 *     <li>The drop key with the knife in the main hand
 *     ({@code mixin/item/throwingknife/ServerPlayNetworkHandlerThrowingKnifeDropMixin}) throws it as a
 *     {@link dev.caecorthus.sparkdlc.entity.ThrowingKnifeEntity} ({@link ThrowingKnifeThrows}): one per stack, no
 *     cooldown (StarRailExpress dropped it so that several knives can be thrown inside one time stop), and in health
 *     mode 1.5 times a knife stab ({@link ThrowingKnifeRules#DAMAGE}).</li>
 * </ul>
 * Until 2026-12-11 a charged release threw the knife too, and it never stabbed.
 * 飞刀（所有者 2026-12-08），在女仆长咲夜与 DIO 的商店出售，谁持有谁能用。它有两种用法（所有者 2026-12-11）：
 * <ul>
 *     <li>使用键即 Wathe 小刀的使用键：它与亡命徒之刀一样是一把独立的 {@link KnifeItem}，刀刃机制的配置
 *     {@code item.knife.WatheKnife.PROFILE} 把它算作 Wathe 小刀。蓄力刺击、架势及其三刺、普通左键
 *     （{@link BladeRules#KNIFE_PLAIN_DAMAGE}）以及记在本物品上的小刀冷却，在两种伤害模式下都与 Wathe 小刀相同。</li>
 *     <li>主手持刀时按丢弃键（{@code mixin/item/throwingknife/ServerPlayNetworkHandlerThrowingKnifeDropMixin}）把它作为
 *     {@link dev.caecorthus.sparkdlc.entity.ThrowingKnifeEntity} 投出（{@link ThrowingKnifeThrows}）：每组一把，没有冷却
 *     （StarRailExpress 去掉了冷却，以便在一次时停中扔出多把飞刀），血量模式下伤害为小刀刺击的 1.5 倍
 *     （{@link ThrowingKnifeRules#DAMAGE}）。</li>
 * </ul>
 * 2026-12-11 之前，蓄力松手同样是投掷，飞刀不能刺击。
 */
public class ThrowingKnifeItem extends KnifeItem {
    /**
     * The knife carries the Wathe knife's plain-click damage, which the blade mechanic reads as its plain click
     * ({@code MeleeAttackDamage}); every blade must carry one.
     * 本刀带有 Wathe 小刀的普通左键伤害，刀刃机制把它读作普通左键（{@code MeleeAttackDamage}）；每把刀都必须带有。
     */
    public ThrowingKnifeItem(Settings settings) {
        super(settings.attributeModifiers(MeleeAttackDamage.attackDamage(BladeRules.KNIFE_PLAIN_DAMAGE)));
    }

    public static Settings createSettings() {
        return new Settings().maxCount(1);
    }

    /**
     * The custom model data of the Maid Sakuya's look, StarRailExpress's {@code CustomModelData(1)}: the item model's
     * override draws {@code throwing_knife_sakuya} for it, a knife without it draws the plain knife (StarRailExpress's
     * two textures). A look only: no rule reads it, and the thrown knife's item sprite is not drawn in flight.
     * 女仆长咲夜外观的自定义模型数据，即 StarRailExpress 的 {@code CustomModelData(1)}：物品模型的 override 为它绘制
     * {@code throwing_knife_sakuya}，没有它的飞刀绘制普通飞刀（StarRailExpress 的两张贴图）。仅是外观：没有规则读取它，
     * 飞行中也不绘制飞刀的物品图片。
     */
    public static final int SAKUYA_MODEL_DATA = 1;

    /** {@code stack} with the Maid Sakuya's look. / 带女仆长咲夜外观的 {@code stack}。 */
    public static ItemStack withSakuyaLook(ItemStack stack) {
        stack.set(DataComponentTypes.CUSTOM_MODEL_DATA, new CustomModelDataComponent(SAKUYA_MODEL_DATA));
        return stack;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.sparkdlc.throwing_knife.desc").formatted(Formatting.GRAY));
    }
}
