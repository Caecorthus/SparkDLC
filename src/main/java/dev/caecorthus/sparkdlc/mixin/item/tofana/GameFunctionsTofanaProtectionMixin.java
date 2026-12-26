package dev.caecorthus.sparkdlc.mixin.item.tofana;

import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.item.ceremonialsword.CeremonialSwordProtectionPolicy;
import dev.caecorthus.sparkdlc.item.tofana.TofanaProtectionService;
import dev.caecorthus.sparkdlc.role.civilian.saint.SaintGunShotService;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Tofana precedes the Last Escape trait's priority-900 terminal escape injection at the same invocation.
// 同一调用点上，托法娜先于 Last Escape 天赋 priority=900 的最终脱险判定。
@Mixin(value = GameFunctions.class, priority = 1000)
public abstract class GameFunctionsTofanaProtectionMixin {
    @Inject(
            method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/network/ServerPlayerEntity;changeGameMode(Lnet/minecraft/world/GameMode;)Z",
                    shift = At.Shift.BEFORE
            ),
            cancellable = true,
            require = 1,
            allow = 1
    )
    private static void sparkdlc$protectWithTofana(
            ServerPlayerEntity victim,
            boolean spawnBody,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason,
            boolean force,
            CallbackInfo ci
    ) {
        // The Saint's root and glow run one instruction later, including on a replayed shot.
        // 圣徒的禁锢和发光在下一条指令处理，重放的枪击也一样。
        if (SparkTraitsApi.isLastEscapeActive(victim) || SaintGunShotService.isNonLethalShot(victim, killer, deathReason)) {
            return;
        }
        // Consume and retaliate even when the blade will kill the holder; retaliation has its own death reason.
        // 即使剑将杀死持有者，仍消耗并反噬；反杀使用独立死因。
        if (CeremonialSwordProtectionPolicy.cancelsDeath(
                TofanaProtectionService.protect(victim, killer, force), deathReason)) {
            ci.cancel();
        }
    }
}
