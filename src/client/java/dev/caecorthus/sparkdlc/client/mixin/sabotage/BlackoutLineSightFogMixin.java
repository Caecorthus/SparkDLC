package dev.caecorthus.sparkdlc.client.mixin.sabotage;

import dev.caecorthus.sparkdlc.client.sabotage.linesight.BlackoutLineSightView;
import net.minecraft.client.render.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lifts the terrain fog end around the single {@code setupTerrain} call in {@code WorldRenderer#render} while the
 * blackout line vision is drawn, and puts it back right after. Sodium's fog occlusion reads the fog end only inside
 * {@code setupTerrain} (its section search reaches {@code fogEnd + 0.5}; Blindness gives about 5 blocks), so the
 * sections within the line radius stay in the captured depth, while the terrain layers, entities and everything else
 * drawn after it still use the real Blindness fog. Vanilla reads nothing fog-related between {@code setupTerrain} and the
 * first terrain layer. Targets the call site, which Sodium's {@code setupTerrain} overwrite leaves in place; a no-op
 * unless the view is active this frame. The Blind's own lift at the same call site never runs together with this one
 * (the line vision is off while the Blind view is active).
 * 熄灯线条视野绘制期间，在 {@code WorldRenderer#render} 中唯一一次 {@code setupTerrain} 调用前抬高地形雾终点，调用后立即恢复。
 * Sodium 的雾遮挡只在 {@code setupTerrain} 内读取雾终点（区块段搜索到 {@code 雾终点 + 0.5}；失明约为 5 格），因此线条半径内的
 * 区块段会留在捕获的深度中，而之后绘制的地形层、实体及其他一切仍使用真实的失明雾。原版在 {@code setupTerrain} 与第一层地形之间
 * 不读取任何雾参数。注入点是调用处，Sodium 覆写 {@code setupTerrain} 方法体不影响它；本帧视图未生效时不做任何事。
 * 盲人在同一调用处的抬高永远不会与此同时运行（盲人视图生效时线条视野关闭）。
 */
@Mixin(WorldRenderer.class)
public abstract class BlackoutLineSightFogMixin {
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/WorldRenderer;"
            + "setupTerrain(Lnet/minecraft/client/render/Camera;Lnet/minecraft/client/render/Frustum;ZZ)V"))
    private void sparkdlc$liftBlackoutLineFog(CallbackInfo ci) {
        BlackoutLineSightView.beforeTerrainSetup();
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/WorldRenderer;"
            + "setupTerrain(Lnet/minecraft/client/render/Camera;Lnet/minecraft/client/render/Frustum;ZZ)V",
            shift = At.Shift.AFTER))
    private void sparkdlc$restoreBlackoutLineFog(CallbackInfo ci) {
        BlackoutLineSightView.afterTerrainSetup();
    }
}
