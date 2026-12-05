package dev.caecorthus.sparkdlc.mixin.role.neutral.dualfaced;

import dev.caecorthus.sparkdlc.role.FeigningVictims;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DancerFeignService;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedWeapons;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The weapon's nonlethal result is applied after the victim's ordinary protections, and to the later bleed-out of a
 * wound it dealt on the pool (the death cause's weapon, owner ruling 5). A feigning victim is untouchable
 * except by the dancer's own execution and by the forced penalties of {@link FeigningVictims#piercesFeign}
 * (the shadow oath's linked death, spent anger, the XiaKe's execution), as for Hiro's feign. Wathe member,
 * {@code remap = false}; the vanilla {@code changeGameMode} target says {@code remap = true}.
 * 在所有普通护盾判定后，将独舞者武器的致死结果替换为假死；其在血量池上造成的伤口之后流血致死时同样如此（死因的武器，所有者裁决 5）。假死者无法被触及，只有独舞者自己的处决与强制的终结惩罚
 * （{@link FeigningVictims#piercesFeign}：影誓同归、愤怒平息、侠客处决）例外，与希罗的假死一致。Wathe 成员，
 * {@code remap = false}；原版 {@code changeGameMode} 目标显式写 {@code remap = true}。 */
@Mixin(value = GameFunctions.class, remap = false)
public abstract class DancerDeathCommitMixin {
    @Inject(method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At("HEAD"), cancellable = true, order = 0)
    private static void sparkdlc$protectFeign(ServerPlayerEntity victim, boolean spawnBody,
                                               @Nullable ServerPlayerEntity killer, Identifier reason,
                                               boolean force, CallbackInfo ci) {
        if (DancerFeignService.isFeigned(victim) && !DancerFeignService.isExecuting(victim)
                && !FeigningVictims.piercesFeign(force, reason)) ci.cancel();
    }

    @Inject(method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerPlayerEntity;changeGameMode(Lnet/minecraft/world/GameMode;)Z",
                    remap = true),
            cancellable = true, order = 1250)
    private static void sparkdlc$replaceCommittedDeath(ServerPlayerEntity victim, boolean spawnBody,
                                                        @Nullable ServerPlayerEntity killer, Identifier reason,
                                                        boolean force, CallbackInfo ci) {
        if (!DancerFeignService.isExecuting(victim) && killer != null && DualFacedWeapons.dancerAttack(killer, victim, reason)) {
            DancerFeignService.tryFeign(killer, victim, reason);
            ci.cancel();
        } else if (!DancerFeignService.isExecuting(victim) && DualFacedWeapons.dancerWoundBledOut(killer, victim, reason)
                && DancerFeignService.tryFeign(killer, victim, reason)) {
            // The bleed-out of a Dancer weapon's wound feigns like its hit would have. A Dancer who can no longer hold
            // a feign (dead, or no longer the Dancer) lets the bleed-out kill: cancelling it would only roll the pool
            // back and keep the victim bleeding without end.
            // 独舞者武器伤口的流血致死与其命中一样转为假死。已无法维持假死的独舞者（已死，或已不是独舞者）让这次流血致死照常
            // 击杀：取消它只会让血量池回滚，受害者无休止地继续流血。
            ci.cancel();
        }
    }
}
