package dev.caecorthus.sparkdlc.client.mixin.mapedit;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.client.mapedit.MapEnvironmentClient;
import dev.doctor4t.wathe.client.WatheClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The environment profile fed into Wathe's two shared render gates, which every scenery, snow, fog,
 * camera-shake and Sodium path already reads. {@code isTrainMoving} only answers the resolved
 * presentation while an environment snapshot drives the current world; {@code getTrainSpeed} likewise,
 * so a STATIC scene freezes and a forced TRAIN scene scrolls at the reference speed. Both fall through
 * to the exact vanilla answer the moment no environment applies, and a private reimplementation of
 * {@code isAmbienceActive} lets the ambience loops follow the profile's sound identities and its
 * moving/game rules — the only change being the resolved values, never the loops themselves.
 * 环境解析接入 Wathe 的两个共享渲染闸门——每个外景、雪、雾、镜头抖动与 Sodium 路径都已读取它们。
 * {@code isTrainMoving} 仅在环境快照驱动当前世界时回答解析后的呈现；{@code getTrainSpeed} 同理，因此
 * STATIC 场景冻结、强制 TRAIN 场景以参考速度滚动。一旦没有环境适用，两者都精确回落到原版答案；
 * {@code isAmbienceActive} 的私有重实现让氛围循环跟随解析的声音身份与行进/对局规则——唯一的改变是
 * 解析值，循环本身从不动。
 */
@Mixin(value = WatheClient.class, remap = false)
public abstract class MapEnvironmentWatheClientMixin {
    @ModifyReturnValue(method = "isTrainMoving", at = @At("RETURN"))
    private static boolean sparkdlc$environmentPresentation(boolean moving) {
        Boolean override = MapEnvironmentClient.trainMovingOverride();
        return override == null ? moving : override;
    }

    @ModifyReturnValue(method = "getTrainSpeed", at = @At("RETURN"))
    private static float sparkdlc$environmentSpeed(float speed) {
        Float override = MapEnvironmentClient.trainSpeedOverride();
        return override == null ? speed : override;
    }

    @Inject(method = "isAmbienceActive", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$environmentAmbience(String soundId, boolean inside, CallbackInfoReturnable<Boolean> cir) {
        Boolean override = MapEnvironmentClient.ambienceActive(soundId, inside);
        if (override != null) {
            cir.setReturnValue(override);
        }
    }
}
