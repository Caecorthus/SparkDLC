package dev.caecorthus.sparkdlc.client.mixin.role.civilian.barbarian;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.client.role.civilian.barbarian.BarbarianSmokeClientHooks;
import dev.doctor4t.wathe.client.WatheClient;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Nobody inside the Barbarian's smoke ball can use instinct (owner 2026-12-09). Both keyed Wathe gates are wrapped
 * (like the reality anchor's gate), so instinct light and every key-gated highlight turn off together; outlines that
 * need no key stay untouched, and a viewer who may see spectator information is never gated
 * ({@code BarbarianSmokeClientHooks.blocksLocalInstinct}). The wrapper only ever answers false or delegates, so its
 * place among the other {@code @WrapMethod}s on these two methods cannot let an answer past another veto. Decided by
 * the client, like all of Wathe's instinct: a modified client is not bound by it. Wathe member: {@code remap = false}.
 * 身处野人烟雾球内的任何人都无法使用本能（所有者 2026-12-09）。与现实稳定锚的拦截一样包装 Wathe 的两个按键入口，因此本能增亮与
 * 所有需按键的高亮一起关闭；无需按键的描边不受影响，可查看旁观信息的观察者永不受拦截
 * （{@code BarbarianSmokeClientHooks.blocksLocalInstinct}）。该包装器只会返回 false 或委托原方法，因此它在这两个方法的其他
 * {@code @WrapMethod} 之间处于什么位置，都不会让某个结果越过别的否决。与 Wathe 的全部本能一样由客户端判定：修改过的客户端不受
 * 其约束。Wathe 成员：{@code remap = false}。
 */
@Mixin(value = WatheClient.class, remap = false)
public abstract class BarbarianSmokeInstinctGateMixin {
    @WrapMethod(method = "isInstinctEnabled()Z")
    private static boolean sparkdlc$gateBarbarianSmokeInstinct(Operation<Boolean> original) {
        return !BarbarianSmokeClientHooks.blocksLocalInstinct() && original.call();
    }

    @WrapMethod(method = "isInstinctEnabledAndIsKiller()Z")
    private static boolean sparkdlc$gateBarbarianSmokeKillerInstinct(Operation<Boolean> original) {
        return !BarbarianSmokeClientHooks.blocksLocalInstinct() && original.call();
    }
}
