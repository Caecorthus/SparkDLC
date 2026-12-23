package dev.caecorthus.sparkdlc.mixin.gamemode.dualselect;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.gamemode.OpeningLocks;
import dev.caecorthus.sparkdlc.gamemode.dualselect.DualSelectService;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Same-world rounds hold here at full fade. The shared lobby runs the hold before transfer, so the match copy
 * reaches this HEAD with the deal ready, before any start events or equipment.
 * 同世界开局在全黑后于此等待。共享大厅在传送前完成等待，因此比赛副本进入此 HEAD 时已备好身份，尚未触发开局事件或发放装备。
 */
@Mixin(value = GameFunctions.class, remap = false)
public abstract class GameFunctionsDualSelectHoldMixin {
    @Inject(method = "initializeGame", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$holdForDualSelect(ServerWorld world, CallbackInfo ci) {
        if (DualSelectService.holdStart(world)) {
            ci.cancel();
        }
    }

    @ModifyExpressionValue(method = "initializeGame", at = @At(value = "INVOKE",
            target = "Ldev/doctor4t/wathe/game/GameFunctions;getReadyPlayerList(Lnet/minecraft/server/world/ServerWorld;)Ljava/util/List;"))
    private static List<ServerPlayerEntity> sparkdlc$boardingRoster(List<ServerPlayerEntity> ready, ServerWorld world) {
        return OpeningLocks.participants(world, ready);
    }
}
