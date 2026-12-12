package dev.caecorthus.sparkdlc.client.mixin.mapedit;

import dev.caecorthus.sparkdlc.client.mapedit.MapEnvironmentClient;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

/**
 * Runs the environment snow spawner at the tail of the client world tick — the same phase the legacy
 * {@code wathe$addSnowflakes} handler uses, so an inherited blizzard keeps its original cadence. The
 * spawner itself decides everything: it is a no-op in worlds without an environment snapshot, in
 * INHERIT/OFF states that do not snow, or when the player's snow budget is turned off.
 * 在客户端世界 tick 末尾运行环境雪花生成器——与旧 {@code wathe$addSnowflakes} 处理器相同的阶段，因此
 * 继承的暴风雪保持原有节奏。生成器自己决定一切：在没有环境快照的世界、在 INHERIT/OFF 不下雪的状态、
 * 或玩家雪预算关闭时它都是空操作。
 */
@Mixin(ClientWorld.class)
public abstract class MapEnvironmentSnowWorldMixin {
    @Inject(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At("TAIL"))
    private void sparkdlc$environmentSnow(BooleanSupplier shouldKeepTicking, CallbackInfo ci) {
        MapEnvironmentClient.tickSnow((ClientWorld) (Object) this);
    }
}
