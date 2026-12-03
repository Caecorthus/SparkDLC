package dev.caecorthus.sparkdlc.util;

import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;

/** Vanilla hit feedback for charged melee attacks resolved by role rules. / 由职业规则结算的蓄力近战命中，沿用原版声效和粒子。 */
public final class ChargedMeleeFeedback {
    private ChargedMeleeFeedback() {}

    public static void play(ServerPlayerEntity attacker, ServerPlayerEntity target, boolean sword) {
        boolean critical = attacker.fallDistance > 0 && !attacker.isOnGround() && !attacker.isClimbing()
                && !attacker.isTouchingWater() && !attacker.hasStatusEffect(StatusEffects.BLINDNESS)
                && !attacker.hasVehicle() && !attacker.isSprinting();
        boolean sweep = sword && attacker.isOnGround() && !attacker.isSprinting()
                && attacker.getVelocity().horizontalLengthSquared()
                        < attacker.getMovementSpeed() * attacker.getMovementSpeed();
        var sound = critical ? SoundEvents.ENTITY_PLAYER_ATTACK_CRIT
                : sweep ? SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP : SoundEvents.ENTITY_PLAYER_ATTACK_STRONG;
        attacker.getServerWorld().playSound(null, attacker.getX(), attacker.getY(), attacker.getZ(), sound,
                SoundCategory.PLAYERS, 1.0F, 1.0F);
        if (critical) attacker.addCritParticles(target);
        if (sweep) attacker.spawnSweepAttackParticles();
    }
}
