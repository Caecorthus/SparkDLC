package dev.caecorthus.sparkdlc.mixin.gamemode.selfselect;

import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectService;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Holds a self-select round's start while its opening runs. Wathe calls {@code initializeGame} every tick once the
 * STARTING fade is fully black, so cancelling it keeps the round in that fade (every player behind a black screen)
 * until the picks are settled and read; then it runs once, with the final roles and traits. Same seam as the
 * dual-select hold, and like it, it sits inside the map workflow's wrap of this method, which treats any held start
 * the same way.
 * 在自选局的开局阶段进行期间按住开局。Wathe 的 STARTING 黑屏完全变黑后每刻都会调用 {@code initializeGame}，因此取消它会让对局
 * 停在该黑屏中（每名玩家都处于黑屏之后），直到选择结果确定并阅读完毕；随后它只运行一次，使用最终的身份与词条。与双选的按住是同一个
 * 接缝，并且同样位于地图流程对该方法的包裹之内，后者对任何被按住的开局一视同仁。
 */
@Mixin(value = GameFunctions.class, remap = false)
public abstract class GameFunctionsSelfSelectHoldMixin {
    @Inject(method = "initializeGame", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$holdForSelfSelect(ServerWorld world, CallbackInfo ci) {
        if (SelfSelectService.holdStart(world)) {
            ci.cancel();
        }
    }
}
