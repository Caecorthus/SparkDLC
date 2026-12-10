package dev.caecorthus.sparkdlc.mixin.sabotage;

import dev.caecorthus.sparkdlc.round.clock.RoundClockHolds;
import dev.caecorthus.sparkdlc.sabotage.EngineHalt;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While the engine is wrecked the round timer skips its natural tick on both sides. The whole tick is skipped, so a
 * frozen value that happens to be a multiple of 400 does not sync every tick; {@code setTime}/{@code addTime} (kills,
 * Timekeeper, Time Stealer ...) still change and sync the time, and zero still ends the round.
 * 动力损毁期间，回合倒计时在两端都跳过自然 tick。跳过的是整个 tick，所以冻结值恰好是 400 的倍数时也不会每 tick 同步；
 * setTime/addTime（击杀、计时员、窃时者……）照常修改并同步时间，减到零仍会结束对局。
 *
 * <p>The same skip serves every rule in the core's {@code RoundClockHolds} (2026-12-09: the Priest's time
 * acceleration, which writes the clock itself each tick). A rule answers on both sides from its own synced state.
 * 核心 {@code RoundClockHolds} 中的每条规则也使用同一处跳过（2026-12-09：神父的时间加速，它每 tick 自己写时钟）。规则在两端
 * 都依据自己的同步状态作答。</p>
 */
@Mixin(value = GameTimeComponent.class, remap = false)
public abstract class GameTimeComponentHaltMixin {
    @Shadow
    @Final
    public World world;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$pauseWhileEngineWrecked(CallbackInfo ci) {
        if (EngineHalt.freezesRoundTimer(world) || RoundClockHolds.holdsNaturalTick(world)) {
            ci.cancel();
        }
    }
}
