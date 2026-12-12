package dev.caecorthus.sparkdlc.client.mixin.mapedit;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.client.mapedit.MapEnvironmentClient;
import dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent;
import dev.doctor4t.wathe.config.datapack.MapEnhancementsConfiguration;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The environment profile's veto over the camera shake, layered behind the sabotage adapter: priority
 * 900 means this handler sees the already motion-scaled config, and it only ever switches the shake
 * OFF when the resolved profile says so — never inventing one the map turned off. Without an
 * environment the scaled config passes through untouched. / 环境解析对镜头抖动的否决，叠在破坏适配之后：
 * 优先级 900 意味着本处理器看到的已是运动缩放后的配置，且它只在解析要求时把抖动关掉——绝不在地图
 * 关闭抖动的地方凭空造出抖动。没有环境时缩放后的配置原样透传。
 */
@Mixin(value = MapEnhancementsWorldComponent.class, remap = false, priority = 900)
public abstract class MapEnvironmentEnhancementsMixin {
    @Shadow
    @Final
    private World world;

    @ModifyReturnValue(method = "getCameraShakeConfig", at = @At("RETURN"))
    private MapEnhancementsConfiguration.CameraShakeConfig sparkdlc$environmentVeto(
            MapEnhancementsConfiguration.CameraShakeConfig config) {
        if (world == null || !world.isClient() || config == null || !config.enabled()) {
            return config;
        }
        if (!MapEnvironmentClient.cameraShakeEnabled(true)) {
            return new MapEnhancementsConfiguration.CameraShakeConfig(false, config.amplitudeIndoor(),
                    config.amplitudeOutdoor(), config.strengthIndoor(), config.strengthOutdoor());
        }
        return config;
    }
}
