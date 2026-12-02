package dev.caecorthus.sparkdlc.mixin.health;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.entry.RegistryEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.BiConsumer;

/**
 * A melee weapon's attack-damage attribute is its body hit, not vanilla's damage ({@link MeleeAttackDamage}). The
 * two places where {@code LivingEntity.getEquipmentChanges} applies a stack's modifiers to its holder (taking the old
 * stack's off, putting the new one's on) see a registered weapon's attack damage as the one it is registered with
 * ({@code MeleeAttackDamage.vanillaSide}; what vanilla always read with it, except the Ceremonial Sword's 16, which
 * was 14 and never lands), so the holder's live {@code generic.attack_damage} is what it was and
 * every vanilla attack deals what it dealt, with health mode on or off. Both sides; every other modifier and every
 * other stack pass unchanged.
 * 近战武器的攻击伤害属性代表其部位受击，而不是原版伤害（{@link MeleeAttackDamage}）。{@code LivingEntity.getEquipmentChanges}
 * 把物品堆的修饰应用到持有者身上的两处（卸下旧物品堆的、装上新物品堆的）把已登记武器的攻击伤害看作其登记时附带的值
 * （{@code MeleeAttackDamage.vanillaSide}；即原版一直以来持它所读到的值，唯独仪礼剑的 16 以前是 14，且从不落下），
 * 因此持有者实时的 {@code generic.attack_damage} 与以往相同，无论血量模式开关，每一次
 * 原版攻击造成的伤害都与以往一致。两端通用；其余修饰与其余物品堆原样通过。
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMeleeAttackDamageMixin {
    @WrapOperation(
            method = "getEquipmentChanges",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/item/ItemStack;applyAttributeModifiers(Lnet/minecraft/entity/EquipmentSlot;Ljava/util/function/BiConsumer;)V"),
            require = 2,
            allow = 2
    )
    private void sparkdlc$vanillaAttackDamageOfMeleeWeapons(
            ItemStack stack, EquipmentSlot slot,
            BiConsumer<RegistryEntry<EntityAttribute>, EntityAttributeModifier> consumer, Operation<Void> original) {
        original.call(stack, slot, MeleeAttackDamage.vanillaSide(stack, consumer));
    }
}
