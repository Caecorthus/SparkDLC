package dev.caecorthus.sparkdlc.mixin.role.neutral.stowaway;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawayKillRewardService;
import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawaySkills;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Camouflage is captured before death cleanup; the reward waits for the confirmed death. Bookkeeping only: the earned
 * shield's kill hook is {@code GameFunctionsStowawayShieldMixin}.
 * 在死亡清理前读取变色状态，确认死亡后才发奖励。只做记账：奖励护盾的击杀钩子是 {@code GameFunctionsStowawayShieldMixin}。 */
@Mixin(value = GameFunctions.class, remap = false)
public abstract class GameFunctionsStowawayRewardMixin {
    @Inject(method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At("HEAD"))
    private static void sparkdlc$captureCamouflage(ServerPlayerEntity victim, boolean spawnBody,
            @Nullable ServerPlayerEntity killer, Identifier reason, boolean force, CallbackInfo ci,
            @Share("stowawayCamouflage") LocalBooleanRef camouflage) {
        camouflage.set(StowawaySkills.isCamouflaged(victim));
    }

    @Inject(method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At("TAIL"))
    private static void sparkdlc$afterConfirmedDeath(ServerPlayerEntity victim, boolean spawnBody,
            @Nullable ServerPlayerEntity killer, Identifier reason, boolean force, CallbackInfo ci,
            @Share("stowawayCamouflage") LocalBooleanRef camouflage) {
        StowawayKillRewardService.afterConfirmedDeath(victim, killer, camouflage.get());
    }
}
