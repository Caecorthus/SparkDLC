package dev.caecorthus.sparkdlc.mixin.health;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.caecorthus.sparkdlc.SparkDlcDataComponents;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Vanilla's own armour wear stays off body armour. A piece that carries {@code sparkdlc:body_armor} has durability so
 * that body damage can wear it ({@link BodyDamageService#damageThroughArmor}); being damageable, an {@code ArmorItem}
 * among them would also be worn by {@code LivingEntity.damageEquipment}: for every vanilla hit outside a round
 * ({@code applyArmorToDamage}), and for an anvil or falling block on a worn helmet even in a round, health mode on
 * or off ({@code damageHelmet} runs in {@code damage()}, before the {@code applyDamage} Wathe cancels). This skips
 * that one {@code ItemStack.damage} call for such a stack, so its durability moves only by the rule of the body
 * damage and a round with health mode off never wears it. Every other stack is worn as in vanilla.
 * 原版自身的护甲损耗不作用于部位护甲。带有 {@code sparkdlc:body_armor} 的穿戴物之所以有耐久，是为了让部位伤害损耗它
 * （{@link BodyDamageService#damageThroughArmor}）；但既然可损耗，其中的 {@code ArmorItem} 也会被
 * {@code LivingEntity.damageEquipment} 损耗：对局之外的每次原版受击（{@code applyArmorToDamage}），以及铁砧或下落方块砸在所戴
 * 头盔上时——即使在对局中、无论血量模式开关（{@code damageHelmet} 在 {@code damage()} 里执行，早于被 Wathe 取消的
 * {@code applyDamage}）。这里对这类物品堆跳过那一次 {@code ItemStack.damage} 调用，使其耐久只按部位伤害的规则变化，血量模式关闭的
 * 对局也绝不会损耗它。其余物品堆的损耗与原版一致。
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityBodyArmorWearMixin {
    @WrapWithCondition(
            method = "damageEquipment",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/item/ItemStack;damage(ILnet/minecraft/entity/LivingEntity;Lnet/minecraft/entity/EquipmentSlot;)V"),
            require = 1,
            allow = 1
    )
    private boolean sparkdlc$bodyArmorWearsOnlyByBodyDamage(ItemStack stack, int amount, LivingEntity wearer,
                                                           EquipmentSlot slot) {
        return !stack.contains(SparkDlcDataComponents.BODY_ARMOR);
    }
}
