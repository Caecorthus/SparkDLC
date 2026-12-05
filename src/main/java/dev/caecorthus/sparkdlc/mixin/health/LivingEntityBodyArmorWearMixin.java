package dev.caecorthus.sparkdlc.mixin.health;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Each piece is worn once per hit. Vanilla's own armour wear ({@code LivingEntity.damageEquipment}) skips a stack for
 * which {@link BodyDamageService#keepsVanillaWearOff} says so: a {@code WornOnlyByBodyDamage} item always (its
 * durability exists for body damage only, so a lobby hit or an anvil in a round with health mode off never wears it),
 * and, for a player the body-health pool covers, any piece the pool counts as armour, which body damage wears for the
 * same hit ({@link BodyDamageService#damageThroughArmor}). For such a player the hook cancels {@code applyDamage} and
 * with it {@code damageArmor}; what is left is {@code damageHelmet}, an anvil or falling block on a worn helmet, which
 * runs in {@code damage()} ahead of the hook. This skips that one {@code ItemStack.damage} call for such a stack; every
 * other stack is worn as in vanilla.
 * 每件穿戴物每次受击只损耗一次。原版自身的护甲损耗（{@code LivingEntity.damageEquipment}）跳过
 * {@link BodyDamageService#keepsVanillaWearOff} 认定的物品堆：{@code WornOnlyByBodyDamage} 物品始终跳过（其耐久只为部位伤害而
 * 存在，因此大厅里的受击、血量模式关闭时对局中的铁砧都不会损耗它）；对部位血量池覆盖的玩家，血量池视为护甲的任何穿戴物也跳过，
 * 因为部位伤害会为同一击损耗它（{@link BodyDamageService#damageThroughArmor}）。对这类玩家，钩子取消了 {@code applyDamage}，
 * 连同其中的 {@code damageArmor}；剩下的只有 {@code damageHelmet}，即铁砧或下落方块砸在所戴头盔上，它在 {@code damage()} 中、
 * 早于钩子执行。这里对这类物品堆跳过那一次 {@code ItemStack.damage} 调用；其余物品堆的损耗与原版一致。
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
        return !BodyDamageService.keepsVanillaWearOff(wearer, stack, slot);
    }
}
