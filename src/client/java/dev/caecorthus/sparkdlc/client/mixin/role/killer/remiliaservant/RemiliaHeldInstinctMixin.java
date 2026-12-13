package dev.caecorthus.sparkdlc.client.mixin.role.killer.remiliaservant;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.client.role.killer.remiliaservant.RemiliaServantInstinct;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantComponent;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * No instinct for a player Remilia's kill marked, until they answer the servant question (owner 2026-12-12: "不能用本能
 * 看身份"): a dead spectator's instinct shows every living player in their role colour, and this player may come back
 * as a servant. Read from the owner-synced {@code held} flag of {@link RemiliaServantComponent}, which the server
 * clears on any answer but a postponed "yes" ({@code RemiliaConversionService}). Written like
 * {@code LoneWalkerWatcherInstinctMixin}, at its priority and for its reasons: returning -1 / false without
 * {@code original.call()} drops every answer (Wathe's spectator default, every event result and every other hook's),
 * the two gates also turn off the light the key adds, and all three only veto, so their order against the other
 * veto-only wrappers never changes the answer. Vanilla Glowing is not asked here and stays. {@code remap = false}:
 * Wathe is not a Minecraft class.
 * 被蕾米莉亚的击杀标记的玩家在答复是否成为仆从之前没有本能（所有者 2026-12-12：“不能用本能看身份”）：死亡旁观者的本能会把每名存活
 * 玩家按身份颜色显示，而这名玩家可能作为仆从回来。读取 {@link RemiliaServantComponent} 只同步给本人的 {@code held} 标记，服务端在
 * 除被推迟的“是”之外的任何答复时清除它（{@code RemiliaConversionService}）。写法、优先级与理由同
 * {@code LoneWalkerWatcherInstinctMixin}：不调用 {@code original.call()} 直接返回 -1 / false 会丢弃所有结果（Wathe 的旁观默认
 * 逻辑、所有事件结果以及其他钩子的结果），两个入口同时关闭本能键带来的增亮，三者都只会否决，因此与其他纯否决包装的先后不影响结果。
 * 原版发光不经过这里，照常保留。{@code remap = false}：Wathe 不是原版类。
 */
@Mixin(value = WatheClient.class, remap = false, priority = 2950)
public abstract class RemiliaHeldInstinctMixin {
    @WrapMethod(method = "getInstinctHighlight")
    private static int sparkdlc$vetoRemiliaHeldInstinct(Entity target, Operation<Integer> original) {
        if (RemiliaServantInstinct.isLocalHeld()) {
            return -1;
        }
        return original.call(target);
    }

    @WrapMethod(method = "isInstinctEnabled()Z")
    private static boolean sparkdlc$gateRemiliaHeldInstinct(Operation<Boolean> original) {
        return !RemiliaServantInstinct.isLocalHeld() && original.call();
    }

    @WrapMethod(method = "isInstinctEnabledAndIsKiller()Z")
    private static boolean sparkdlc$gateRemiliaHeldKillerInstinct(Operation<Boolean> original) {
        return !RemiliaServantInstinct.isLocalHeld() && original.call();
    }
}
