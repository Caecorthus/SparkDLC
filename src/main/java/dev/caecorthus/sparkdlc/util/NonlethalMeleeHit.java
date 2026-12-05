package dev.caecorthus.sparkdlc.util;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;

/** Applies a real vanilla hurt reaction while leaving the role's execution to its own rules.
 * 触发原版受伤反馈，职业自身规则仍负责处决。 */
public final class NonlethalMeleeHit {
    private NonlethalMeleeHit() {}

    public static void apply(ServerPlayerEntity attacker, ServerPlayerEntity target) {
        float damage = Math.min(1.0F, Math.max(0.0F, target.getHealth() - 1.0F));
        if (damage > 0.0F && target.damage(target.getDamageSources().playerAttack(attacker), damage)) {
            ChargedMeleeKnockback.applyAdditional(attacker, target);
            return;
        }
        // A protected target or one already at one health still receives the accepted hit's feedback and knockback.
        // 目标受保护或只剩一点生命值时，已受理的命中仍有受击反馈和击退。
        target.getServerWorld().sendEntityStatus(target, (byte) 2);
        target.playSound(SoundEvents.ENTITY_PLAYER_HURT, 1.0F, 1.0F);
        ChargedMeleeKnockback.apply(attacker, target);
    }
}
