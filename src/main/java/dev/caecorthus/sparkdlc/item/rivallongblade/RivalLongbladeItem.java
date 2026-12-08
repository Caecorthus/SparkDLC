/*
 * Derived from StarRailExpress RivalLongbladeItem at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.rivallongblade;

import dev.caecorthus.sparkdlc.SparkDlcDataComponents;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.combat.RivalBladeCombat;
import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.world.World;

import java.util.List;

/**
 * The Rival Blades longblade ({@code sparkdlc:rival_longblade}, owner 2026-12-08), an item of no role: whoever holds
 * it uses it. Two forms on the stack ({@link RivalLongbladeForm}, data component {@code sparkdlc:rival_longblade_form}):
 * the awakened duel blade (four-step combo, right-click parry, blade clash), whose blows land only between the two
 * duellists of a pair while they are DUELING (the duel state of holder and target, never the role, like the Knight's
 * Cross Sword), and the blank blade (白板长刀), a plain melee blade for anyone. One per stack; its base attack speed is
 * StarRailExpress's 1.8 swings a second. Vanilla damage never lands with it (Wathe's punching rule).
 *
 * <p>The right click of the awakened blade (main hand) is the parry ({@code RivalBladeCombat.tryStartParry}); its
 * blows are routed by {@link RivalLongbladeService}, the blank blade's by {@link RivalLongbladeBlankStrike}. Neither
 * reads the holder's role.</p>
 *
 * 对立双刃的长刀（{@code sparkdlc:rival_longblade}，所有者 2026-12-08），不属于任何职业的物品：谁持有谁使用。物品堆上有两种形态
 * （{@link RivalLongbladeForm}，数据组件 {@code sparkdlc:rival_longblade_form}）：觉醒的决斗之刃（四段连招、右键格挡、拼刀），其
 * 攻击只在决斗中的一对决斗者之间生效（读取持有者与目标的决斗状态，从不读职业，与骑士的十字剑相同）；以及白板长刀，任何人都能用的
 * 普通近战刀。每组一把；基础攻速沿用 StarRailExpress 的每秒 1.8 次。它从不造成原版伤害（Wathe 的徒手攻击规则）。
 *
 * <p>觉醒长刀的右键（主手）即格挡（{@code RivalBladeCombat.tryStartParry}）；其攻击由 {@link RivalLongbladeService} 分派，白板长刀的
 * 攻击由 {@link RivalLongbladeBlankStrike} 处理。两者都不读取持有者职业。</p>
 */
public class RivalLongbladeItem extends Item {
    public RivalLongbladeItem(Settings settings) {
        super(settings);
    }

    public static Settings createSettings() {
        return new Settings()
                .maxCount(1)
                .component(SparkDlcDataComponents.RIVAL_LONGBLADE_FORM, RivalLongbladeForm.AWAKENED)
                .attributeModifiers(AttributeModifiersComponent.builder()
                        .add(EntityAttributes.GENERIC_ATTACK_SPEED, new EntityAttributeModifier(
                                        BASE_ATTACK_SPEED_MODIFIER_ID, RivalBladesRules.LONGBLADE_ATTACK_SPEED,
                                        EntityAttributeModifier.Operation.ADD_VALUE),
                                AttributeModifierSlot.MAINHAND)
                        .build());
    }

    /** A new awakened longblade. / 一把新的觉醒长刀。 */
    public static ItemStack createAwakened() {
        return new ItemStack(SparkDlcItems.rivalLongblade());
    }

    /** A new blank longblade (白板长刀). / 一把新的白板长刀。 */
    public static ItemStack createBlank() {
        ItemStack stack = createAwakened();
        setForm(stack, RivalLongbladeForm.BLANK);
        return stack;
    }

    public static boolean isLongblade(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof RivalLongbladeItem;
    }

    /** The stack's form; a non-longblade answers {@link RivalLongbladeForm#AWAKENED}. / 物品堆的形态。 */
    public static RivalLongbladeForm form(ItemStack stack) {
        return stack.getOrDefault(SparkDlcDataComponents.RIVAL_LONGBLADE_FORM, RivalLongbladeForm.AWAKENED);
    }

    public static boolean isAwakened(ItemStack stack) {
        return isLongblade(stack) && form(stack) == RivalLongbladeForm.AWAKENED;
    }

    public static boolean isBlank(ItemStack stack) {
        return isLongblade(stack) && form(stack) == RivalLongbladeForm.BLANK;
    }

    /** Server: sets the form on a longblade stack. / 服务端：设置长刀物品堆的形态。 */
    public static void setForm(ItemStack stack, RivalLongbladeForm form) {
        if (isLongblade(stack)) {
            stack.set(SparkDlcDataComponents.RIVAL_LONGBLADE_FORM, form);
        }
    }

    /**
     * The parry: on the server it opens, extends or buffers the window (a clash takes the press as input B); the client
     * predicts it for a DUELING holder so the use starts at once. The blank blade and the off hand do nothing.
     * 格挡：服务端打开、续接或缓冲格挡窗口（拼刀中这次按键是 B 键）；客户端为决斗中的持有者预测，使使用立即开始。白板长刀与副手
     * 什么也不做。
     */
    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (hand != Hand.MAIN_HAND || !isAwakened(stack)) {
            return TypedActionResult.pass(stack);
        }
        boolean started = user instanceof ServerPlayerEntity player
                ? RivalBladeCombat.tryStartParry(player)
                : world.isClient && RivalDuelWorldComponent.isDueling(user);
        if (!started) {
            return TypedActionResult.fail(stack);
        }
        user.setCurrentHand(hand);
        return TypedActionResult.consume(stack);
    }

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.NONE;
    }

    @Override
    public int getMaxUseTime(ItemStack stack, LivingEntity user) {
        return isAwakened(stack) ? RivalBladesRules.PARRY_USE_TICKS : 0;
    }

    @Override
    public Text getName(ItemStack stack) {
        return form(stack) == RivalLongbladeForm.BLANK
                ? Text.translatable(getTranslationKey() + ".blank")
                : super.getName(stack);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        if (form(stack) == RivalLongbladeForm.BLANK) {
            tooltip.add(Text.translatable(getTranslationKey() + ".tooltip.blank").formatted(Formatting.GRAY));
            return;
        }
        tooltip.add(Text.translatable(getTranslationKey() + ".tooltip.combo").formatted(Formatting.RED));
        tooltip.add(Text.translatable(getTranslationKey() + ".tooltip.clash").formatted(Formatting.GRAY));
    }
}
