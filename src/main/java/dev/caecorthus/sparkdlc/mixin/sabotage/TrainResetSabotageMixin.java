package dev.caecorthus.sparkdlc.mixin.sabotage;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.sabotage.SabotageService;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;

/**
 * The round's train copy really finished: {@code tryResetTrain} returns false on success ("no retry needed"). Only
 * then are junction boxes and breakers scanned, so a pending or retried copy never looks like a map without them.
 * 本局的车厢复制真正完成：tryResetTrain 成功时返回 false（无需重试）。只有这时才扫描接线箱与电闸，
 * 因此排队中或重试中的复制不会被误认为是没有这些方块的地图。
 */
@Mixin(value = GameFunctions.class, remap = false)
public abstract class TrainResetSabotageMixin {
    @WrapMethod(method = "tryResetTrain")
    private static boolean sparkdlc$afterTrainReset(ServerWorld world, Operation<Boolean> original) {
        // This outer wrapper also sees Slime's completed reset without running the legacy block copy.
        // 外层包装同时接收 Slime 的恢复完成结果，沿用破坏系统扫描，避免执行旧逐块复制。
        boolean retry = original.call(world);
        if (!retry) {
            SabotageService.onTrainReset(world);
        }
        return retry;
    }
}
