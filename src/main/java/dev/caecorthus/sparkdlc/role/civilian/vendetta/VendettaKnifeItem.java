package dev.caecorthus.sparkdlc.role.civilian.vendetta;

import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.doctor4t.wathe.item.KnifeItem;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.World;

import java.util.List;

/** Wathe-style hold-and-release knife whose payload can name only the owner's bound killer. */
public final class VendettaKnifeItem extends KnifeItem {
    /**
     * Carries the plain click (owner's damage sheet, 2026-11-30) as its main-hand attack damage.
     * 以主手攻击伤害携带普通左键的伤害（所有者伤害表，2026-11-30）。
     */
    public VendettaKnifeItem(Settings settings) {
        super(settings.attributeModifiers(MeleeAttackDamage.attackDamage(BladeRules.VENDETTA_KNIFE_PLAIN_DAMAGE)));
        // Its attack-damage attribute is its body hit; vanilla's own attack keeps a bare hand (MeleeAttackDamage).
        // 其攻击伤害属性代表部位受击；原版自身攻击仍按空手计算（MeleeAttackDamage）。
        MeleeAttackDamage.keepVanillaAttack(this, MeleeAttackDamage.BARE_HAND);
    }

    @Override
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        int heldTicks = getMaxUseTime(stack, user) - remainingUseTicks;
        if (!world.isClient && user instanceof ServerPlayerEntity serverPlayer) {
            VendettaKnifeService.recordServerRelease(serverPlayer, heldTicks);
        }
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.sparkdlc.vendetta_knife.desc").formatted(Formatting.GRAY));
    }
}
