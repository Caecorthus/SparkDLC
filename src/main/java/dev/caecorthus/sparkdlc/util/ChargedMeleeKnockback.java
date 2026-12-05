package dev.caecorthus.sparkdlc.util;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.MathHelper;

/** Applies vanilla target knockback for melee strikes resolved by role rules.
 * 为由职业规则结算的近战命中应用原版击退。 */
public final class ChargedMeleeKnockback {
    private ChargedMeleeKnockback() {}

    public static void apply(ServerPlayerEntity attacker, ServerPlayerEntity target) {
        // Use the same two impulses as vanilla damage and PlayerEntity.attack without spending health.
        // 沿用原版受伤与玩家攻击的两段击退，生命值仍由职业规则结算。
        var previousVelocity = target.getVelocity();
        target.takeKnockback(0.4F, attacker.getX() - target.getX(), attacker.getZ() - target.getZ());

        applyAdditional(attacker, target);
        if (!target.getVelocity().equals(previousVelocity)) target.velocityModified = true;
    }

    /** Vanilla's attacker-driven sprint and enchantment impulse after the victim's damage knockback.
     * 受害者伤害击退后，补上原版攻击方的冲刺与附魔击退。 */
    public static void applyAdditional(ServerPlayerEntity attacker, ServerPlayerEntity target) {
        var previousVelocity = target.getVelocity();
        float extra = EnchantmentHelper.modifyKnockback(attacker.getServerWorld(), attacker.getMainHandStack(), target,
                attacker.getDamageSources().playerAttack(attacker),
                (float) attacker.getAttributeValue(EntityAttributes.GENERIC_ATTACK_KNOCKBACK));
        if (attacker.isSprinting()) extra += 1.0F;
        if (extra > 0.0F) {
            float facing = attacker.getYaw() * MathHelper.RADIANS_PER_DEGREE;
            target.takeKnockback(extra * 0.5F, MathHelper.sin(facing), -MathHelper.cos(facing));
            attacker.setVelocity(attacker.getVelocity().multiply(0.6, 1.0, 0.6));
            attacker.setSprinting(false);
            attacker.velocityModified = true;
        }
        if (!target.getVelocity().equals(previousVelocity)) target.velocityModified = true;
    }
}
