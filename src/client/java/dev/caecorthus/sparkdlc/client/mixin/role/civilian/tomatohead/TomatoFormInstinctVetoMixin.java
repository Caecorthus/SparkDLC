/*
 * Derived from StarRailExpress RoleInstinctRegister (the Tomato Head's target-highlight rule) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.role.civilian.tomatohead;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.client.role.civilian.tomatohead.TomatoFormView;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * A living viewer of the killers' faction gets no instinct outline of a player in the tomato form (rule:
 * {@code TomatoHeadRules.hiddenFromInstinct}, read by {@code TomatoFormView#hiddenFromInstinct}), written exactly like
 * {@code sphinxhao.SphinxHaoInstinctVetoMixin}: a {@code GetInstinctHighlight} listener cannot hide a target (HEAD
 * answers pre-empt it and RETURN fallbacks refill it), and Wathe treats any answer but -1 as an outline, so the whole
 * method is wrapped and -1 is returned without {@code original.call()}.
 * <p>Ordering: priority 2900, Hanna's and the Sphinx Hao's, outside every wrapper that runs the original under changed
 * conditions or can answer by itself and inside the Black Raven veto (3000). This wrap only vetoes, so its order
 * against the other veto-only wrappers never changes the answer. Wathe's {@code hasOutline} and outline colour both
 * ask this method. {@code remap = false}: Wathe is not a Minecraft class. The selector is pinned in
 * {@code gradle/verify/upstream-selectors.gradle}. Client presentation only: the server never asks for instinct.
 * 杀手阵营的存活观察者得不到西红柿形态玩家的本能描边（规则：{@code TomatoHeadRules.hiddenFromInstinct}，由
 * {@code TomatoFormView#hiddenFromInstinct} 读取），写法与 {@code sphinxhao.SphinxHaoInstinctVetoMixin} 完全一致：
 * {@code GetInstinctHighlight} 监听器无法隐藏目标（HEAD 结果会抢先、RETURN 兜底会重新填上），且 Wathe 把 -1 以外的任何答复都视为描边，
 * 因此包装整个方法，不调用 {@code original.call()} 直接返回 -1。
 * <p>顺序：优先级 2900（与汉娜、狮身豪相同），位于所有“在改变的条件下运行原逻辑”或可自行作答的包装之外，并在黑羽鸦否决（3000）之内。
 * 本包装只会否决，因此与其他纯否决包装的先后不影响结果。Wathe 的 {@code hasOutline} 与描边颜色都调用本方法。{@code remap = false}：
 * Wathe 不是原版类。选择器固定在 {@code gradle/verify/upstream-selectors.gradle}。仅客户端展示：服务端从不查询本能。
 */
@Mixin(value = WatheClient.class, remap = false, priority = 2900)
public abstract class TomatoFormInstinctVetoMixin {
    @WrapMethod(method = "getInstinctHighlight")
    private static int sparkdlc$vetoTomatoFormInstinct(Entity target, Operation<Integer> original) {
        if (TomatoFormView.hiddenFromInstinct(MinecraftClient.getInstance().player, target)) {
            return -1;
        }
        return original.call(target);
    }
}
