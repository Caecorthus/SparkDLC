package dev.caecorthus.sparkdlc.mixin.role.killer.dream;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecShieldPierce;
import dev.caecorthus.sparkdlc.role.killer.dream.DreamRole;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Wathe seam: while the Dream's brewed strength lasts, each non-forced kill he makes runs inside a one-layer
 * {@code UsecShieldPierce} scope with no round, keyed to that kill's own reason, so exactly one shield layer
 * (psycho armour, whiskey / Iron Man, Guardian Angel and the other pierce-aware layers) is pierced. A kill already
 * inside a scope (an AXMC shot) keeps that scope. On the body-health pool, where shields answer each hit before its
 * kill, the same layer comes from {@code DreamRole.strengthPierce}. / Wathe 接缝：巨幕的药水力量持续期间，他发起的每次非强制击杀都在一个
 * 不带弹种、以该次击杀自身死因为键、预算为一层的 {@code UsecShieldPierce} 作用域内执行，因此恰好击穿一层护盾（疯魔护甲、
 * 威士忌 / 铁人、守护天使及其他支持穿透的护盾层）。已处于作用域内的击杀（AXMC 射击）保持原作用域。在部位血量池上，护盾在每一击的击杀之前就已作答，同样的一层由
 * {@code DreamRole.strengthPierce} 提供。
 */
@Mixin(value = GameFunctions.class, remap = false)
public abstract class GameFunctionsDreamStrengthMixin {
    @WrapMethod(method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V")
    private static void sparkdlc$applyStrength(ServerPlayerEntity victim, boolean body,
            @Nullable ServerPlayerEntity killer, Identifier reason, boolean force, Operation<Void> original) {
        if (!force && killer != null && killer != victim && reason != null && DreamRole.strengthActive(killer)
                && !UsecShieldPierce.isScoped(victim, killer, reason)) {
            UsecShieldPierce.run(killer.getUuid(), victim.getUuid(), reason, null, 1,
                    () -> original.call(victim, body, killer, reason, force));
        } else {
            original.call(victim, body, killer, reason, force);
        }
    }
}
