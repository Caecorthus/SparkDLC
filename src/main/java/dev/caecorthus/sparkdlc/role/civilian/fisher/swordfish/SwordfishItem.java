package dev.caecorthus.sparkdlc.role.civilian.fisher.swordfish;

import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.civilian.fisher.FisherRules;
import dev.caecorthus.sparkdlc.role.civilian.fisher.item.FisherItemTooltips;
import dev.doctor4t.wathe.index.WatheSounds;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.world.World;

import java.util.List;

/**
 * Independent item with knife-like charging. Inheriting the knife would also inherit the knife's instant-use
 * replacements (such as the Veteran's); only the target selector is shared. Visible in hand, with ordinary
 * prepare/stab sounds.
 * 独立物品，手感同刀；继承刀还会继承挂在刀上的瞬刺替换（如老兵的），因此仅共享选靶。手持可见，正常播放蓄力与刺击声。
 */
public final class SwordfishItem extends Item {
    private static final int TOOLTIP_LINES = 2;

    public SwordfishItem(Settings settings) {
        super(settings);
        // Its attack-damage attribute is its body hit; vanilla's own attack keeps a bare hand (MeleeAttackDamage).
        // 其攻击伤害属性代表部位受击；原版自身攻击仍按空手计算（MeleeAttackDamage）。
        MeleeAttackDamage.keepVanillaAttack(this, MeleeAttackDamage.BARE_HAND);
    }

    /**
     * One per stack; the plain click (owner's damage sheet, 2026-11-30) is its main-hand attack damage.
     * 每堆一个；普通左键的伤害（所有者伤害表，2026-11-30）即其主手攻击伤害。
     */
    public static Item.Settings createSettings() {
        return new Item.Settings().maxCount(1)
                .attributeModifiers(MeleeAttackDamage.attackDamage(BladeRules.SWORDFISH_PLAIN_DAMAGE));
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (user instanceof ServerPlayerEntity player) {
            SwordfishStabService.clearPlayer(player);
        }
        // The main hand only, as always; in body-health mode the hand the blade mechanic reads, which is the off hand
        // when only it holds a blade (owner 2026-12-01; SwordfishStabService.weaponStack).
        // 一如既往只允许主手；部位血量模式下改为刀刃机制读取的那只手，只有副手持刀时即副手（所有者 2026-12-01；
        // SwordfishStabService.weaponStack）。
        if (stack != SwordfishStabService.weaponStack(user) || user.isSpectator()
                || user.getItemCooldownManager().isCoolingDown(this)
                || SparkTraitsApi.blocksWeaponAction(user, stack)
                || (user instanceof ServerPlayerEntity player && !SwordfishStabService.canUse(player, stack))) {
            return TypedActionResult.fail(stack);
        }
        user.setCurrentHand(hand);
        user.playSound(WatheSounds.ITEM_KNIFE_PREPARE, 1.0F, 1.0F);
        return TypedActionResult.consume(stack);
    }

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.SPEAR;
    }

    @Override
    public int getMaxUseTime(ItemStack stack, LivingEntity user) {
        return SwordfishRules.MAX_USE_TICKS;
    }

    @Override
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        if (!world.isClient && user instanceof ServerPlayerEntity player) {
            if (player.getActiveHand() == Hand.MAIN_HAND && player.getMainHandStack() == stack
                    && player.getActiveItem() == stack) {
                SwordfishStabService.recordServerRelease(player, getMaxUseTime(stack, user) - remainingUseTicks);
            } else {
                SwordfishStabService.clearPlayer(player);
            }
        }
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        super.appendTooltip(stack, context, tooltip, type);
        int first = tooltip.size();
        FisherItemTooltips.append(tooltip, FisherRules.SWORDFISH_ID, TOOLTIP_LINES);
        // Line 1 says how to stab: in body-health mode a release only sharpens (BladeTooltips).
        // 第 1 行说明如何刺出：部位血量模式下松手只是磨刃（BladeTooltips）。
        tooltip.set(first, Text.translatable(dev.caecorthus.sparkdlc.item.blade.BladeTooltips
                .stabLineKey("item.sparkdlc.swordfish.tooltip.line1")).formatted(net.minecraft.util.Formatting.GRAY));
    }
}
