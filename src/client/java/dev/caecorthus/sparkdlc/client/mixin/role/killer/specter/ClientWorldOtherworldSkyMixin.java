package dev.caecorthus.sparkdlc.client.mixin.role.killer.specter;

import dev.caecorthus.sparkdlc.role.killer.specter.SpecterOtherworldComponent;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Client-only presentation: blends {@code ClientWorld#getSkyColor} toward indigo for a kind Specter, dark ghost-fire green
 * otherwise ("Yin realm", owner pick 2026-11-11; it was crimson before), ramped over the first 1.5 seconds, the
 * time the screen filter's opening wave needs to reach the horizon. Two vanilla readers see it: the sky dome, and the
 * fog/clear colour, which {@code BackgroundRenderer} pulls part-way toward the sky colour. Wathe's
 * {@code WorldRendererMixin} skips the sky dome while the train moves (except at sundown), so on a moving train this
 * mostly tints the horizon fog and clear colour; the full dome only shows on a stopped train or at sundown. It applies
 * to every client in the window, dead or alive and including players whose screen filter yields to another shader, and
 * snaps back as soon as the window closes (the screen filter fades over five seconds instead).
 * 纯客户端表现：里世界期间把 {@code ClientWorld#getSkyColor} 混向靛蓝（善良幽魂）或暗鬼火绿（「阴间」画面，所有者 2026-11-11 选定；此前为
 * 猩红），在最初 1.5 秒内渐变，即画面滤镜的开场波纹扫到地平线所需的时间。原版有两处读取：天空穹顶，以及雾/清屏颜色
 * （{@code BackgroundRenderer} 会把它部分混向天空色）。Wathe 的 {@code WorldRendererMixin} 在列车行驶时（日落除外）跳过
 * 天空穹顶，因此行驶中的列车上主要是地平线雾与清屏颜色被染色；完整的天空穹顶只在列车停止或日落时出现。窗口内所有客户端
 * 都生效（无论生死，也包括画面滤镜让路给其他着色器的人）；窗口一结束立即恢复（画面滤镜则在 5 秒内渐隐）。
 */
@Mixin(ClientWorld.class)
public abstract class ClientWorldOtherworldSkyMixin {
    private static final Vec3d GHOST_SKY = new Vec3d(0.03D, 0.13D, 0.12D);
    private static final Vec3d KIND_SKY = new Vec3d(0.19D, 0.20D, 0.48D);
    private static final float RAMP_TICKS = 30.0F;

    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
    private void sparkdlc$ghostOtherworldSky(
            Vec3d cameraPos,
            float tickDelta,
            CallbackInfoReturnable<Vec3d> cir
    ) {
        ClientWorld world = (ClientWorld) (Object) this;
        SpecterOtherworldComponent otherworld = SpecterOtherworldComponent.KEY.get(world);
        if (!otherworld.isActive()) {
            return;
        }
        Vec3d vanilla = cir.getReturnValue();
        if (vanilla == null) {
            return;
        }
        Vec3d sky = otherworld.isKind() ? KIND_SKY : GHOST_SKY;
        float ramp = Math.min(1.0F, (otherworld.getElapsedTicks() + tickDelta) / RAMP_TICKS);
        cir.setReturnValue(new Vec3d(
                vanilla.x + (sky.x - vanilla.x) * ramp,
                vanilla.y + (sky.y - vanilla.y) * ramp,
                vanilla.z + (sky.z - vanilla.z) * ramp
        ));
    }
}
