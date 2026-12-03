package dev.caecorthus.sparkdlc.mixin.gamemode.dualselect;

import dev.caecorthus.sparkdlc.gamemode.dualselect.DualSelectService;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Holds the start of a dual-select round while its players pick. Wathe calls {@code initializeGame} every tick once
 * the STARTING fade is fully black, until the round is ACTIVE; skipping a call leaves everything as it was, so the
 * round simply starts later, once, with the picked roles.
 * 双选局的玩家抉择期间按住开局。STARTING 黑屏完全变黑后，Wathe 每刻调用一次 {@code initializeGame}，直到对局变为 ACTIVE；
 * 跳过一次调用不改变任何东西，因此对局只是稍晚、且只开始一次，用的就是选定的身份。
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
