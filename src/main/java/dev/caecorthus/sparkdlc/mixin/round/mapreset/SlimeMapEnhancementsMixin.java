package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent;
import dev.doctor4t.wathe.config.datapack.MapEnhancementsConfiguration;
import dev.doctor4t.wathe.config.datapack.MapEnhancementsConfigurationManager;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Native server getters must resolve the logical map, not fall back for the private runtime dimension id.
 * 副本使用与模板同版的外景、跳跃和房间配置；制作源继续沿用原有数据包读取机制。
 */
@Mixin(value = MapEnhancementsWorldComponent.class, remap = false)
public abstract class SlimeMapEnhancementsMixin {
    @Shadow @Final private World world;

    @Inject(method = "getConfigForCurrentWorld", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$logicalMapConfiguration(CallbackInfoReturnable<MapEnhancementsConfiguration> cir) {
        if (!NativeSlimeWorld.isRuntime(world)) return;
        var instance = NativeSlimeWorld.find(world);
        if (instance != null) {
            cir.setReturnValue(instance.configuration());
            return;
        }
        var manager = MapEnhancementsConfigurationManager.getInstance();
        var config = manager.getConfiguration(NativeSlimeWorld.sourceKey(world).getValue());
        cir.setReturnValue(config == null ? manager.getConfiguration() : config);
    }
}
