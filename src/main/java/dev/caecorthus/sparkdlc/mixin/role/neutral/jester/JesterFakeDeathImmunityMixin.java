package dev.caecorthus.sparkdlc.mixin.role.neutral.jester;

import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.role.neutral.jester.JesterMomentService;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps the Jester's fake corpse unkillable: the fake corpse's classic kill hook, asking
 * {@code JesterMomentService.answerFakeCorpse} through the classic adapter. Every Wathe kill funnels into this
 * overload, so a cancel at its head stops forced kills too and runs before any KillPlayer.BEFORE listener can spend a
 * shield or record a blocked death. HEAD at default priority 1000, its config entry after the faction veto's.
 * 让小丑的假尸体无法被杀死：假尸体在原模式下的击杀钩子，经原模式适配器询问 {@code JesterMomentService.answerFakeCorpse}。Wathe 的
 * 所有击杀都汇入这个重载，在开头取消即可挡住强制击杀，且早于任何 KillPlayer.BEFORE 监听消耗护盾或记录死亡被挡。HEAD，默认优先级
 * 1000，配置条目在阵营否决之后。
 */
@Mixin(GameFunctions.class)
public abstract class JesterFakeDeathImmunityMixin {
    @Inject(
            method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void sparkdlc$jesterFakeDeathImmunity(
            ServerPlayerEntity victim,
            boolean spawnBody,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason,
            boolean force,
            CallbackInfo ci
    ) {
        if (ClassicProtection.cancels(JesterMomentService.FAKE_CORPSE_PROTECTION, victim, killer, deathReason)) {
            ci.cancel();
        }
    }
}
