package dev.caecorthus.sparkdlc.client.mixin.wathe;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.client.instinct.InstinctMoodles;
import dev.doctor4t.wathe.client.WatheClient;
import org.spongepowered.asm.mixin.Mixin;

/**
 * The instinct moodles' rights probe ({@link InstinctMoodles#hasInstinct}): while it runs, Wathe's two keyed instinct
 * gates answer as if the key were held and nothing blocked it, so the instinct-light chain says whether the local
 * player's role has instinct sight at all; the killer entry then answers with the native grants its body would give
 * ({@link InstinctMoodles#nativeInstinctRights}). Priority 5000, above every other mod wrapper of these two methods, keeps
 * this the outermost wrapper, so the probe skips every block; outside the probe it only delegates. Wathe member:
 * {@code remap = false}.
 * 本能 moodle 的权限探测（{@link InstinctMoodles#hasInstinct}）：探测期间，Wathe 的两个按键本能入口按“按住本能键且无任何屏蔽”
 * 作答，因此本能亮度链能回答本地玩家的职业究竟有没有本能透视；杀手入口此时以其方法体本会给出的原生授权作答
 * （{@link InstinctMoodles#nativeInstinctRights}）。优先级 5000 高于本模组在这两个方法上的其他所有包装，使它位于最外层，
 * 探测时跳过所有屏蔽；探测之外只委托原方法。Wathe 成员：{@code remap = false}。
 */
@Mixin(value = WatheClient.class, remap = false, priority = 5000)
public abstract class InstinctMoodleProbeMixin {
    @WrapMethod(method = "isInstinctEnabled()Z")
    private static boolean sparkdlc$probeInstinctRights(Operation<Boolean> original) {
        return InstinctMoodles.probingRights() || original.call();
    }

    @WrapMethod(method = "isInstinctEnabledAndIsKiller()Z")
    private static boolean sparkdlc$probeKillerInstinctRights(Operation<Boolean> original) {
        if (InstinctMoodles.probingRights()) {
            return InstinctMoodles.nativeInstinctRights();
        }
        return original.call();
    }
}
