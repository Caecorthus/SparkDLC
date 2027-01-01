package dev.caecorthus.sparkdlc.mixin.role.neutral.newyearpig;

import dev.caecorthus.sparkdlc.role.neutral.newyearpig.NewYearPigLives;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Both damage modes reach Wathe's spectator switch only after shields. Spend a life after the other death-savers
 * (Sack Ghost: 1300), before any death mark, corpse or reward.
 * 两种伤害模式都会在护盾判定后走到 Wathe 切换旁观的位置。在其他保命效果（布袋鬼：1300）之后、死亡标记、尸体和奖励之前扣命。
 */
@Mixin(GameFunctions.class)
public abstract class NewYearPigDeathCommitMixin {
    @Inject(
            method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;Z"
                    + "Lnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/network/ServerPlayerEntity;changeGameMode(Lnet/minecraft/world/GameMode;)Z"
            ),
            cancellable = true,
            require = 1,
            allow = 1,
            order = 1350
    )
    private static void sparkdlc$spendLife(ServerPlayerEntity victim, boolean spawnBody,
                                           @Nullable ServerPlayerEntity killer, Identifier reason,
                                           boolean force, CallbackInfo ci) {
        if (NewYearPigLives.onDeathCommit(victim, reason)) {
            ci.cancel();
        }
    }
}
