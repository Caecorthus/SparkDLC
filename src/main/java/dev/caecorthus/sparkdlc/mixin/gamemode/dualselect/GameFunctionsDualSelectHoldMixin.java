package dev.caecorthus.sparkdlc.mixin.gamemode.dualselect;

import dev.caecorthus.sparkdlc.gamemode.dualselect.DualSelectService;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Holds murder and dual select during boarding and any pick. The map reset wrapper dispatches the lobby to the
 * match copy before this HEAD runs. Wathe retries every tick at full fade, before any start events or equipment.
 * 普通局和双选局登车及抉择期间按住开局。地图重置的外层包装先把大厅分发到比赛副本，再进入此 HEAD。
 * Wathe 全黑后逐刻重试，此时还未触发开局事件或发放装备。
 */
@Mixin(value = GameFunctions.class, remap = false)
public abstract class GameFunctionsDualSelectHoldMixin {
    @Inject(method = "initializeGame", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$holdForDualSelect(ServerWorld world, CallbackInfo ci) {
        if (DualSelectService.holdStart(world)) {
            ci.cancel();
        }
    }
}
