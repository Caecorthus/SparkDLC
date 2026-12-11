package dev.caecorthus.sparkdlc.client.mixin.role.neutral.lonewalker;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.client.lonewalker.LoneWalkerWatcherClient;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * No instinct for a watcher of a Lone Walker Moment (owner 2026-12-11, {@link LoneWalkerWatcherClient}): a dead
 * spectator's instinct shows every living player in their role colour, and a player killed during the Moment is back
 * alive at the rewind. Written like {@code HannaInstinctVetoMixin} and {@code ControlExpertInstinctGateMixin}: the
 * faction instinct policies are not asked for dead viewers, and MixinExtras applies {@code @WrapMethod} after every
 * {@code @Inject} and {@code @ModifyReturnValue} on {@code WatheClient}, so returning -1 / false without
 * {@code original.call()} drops every answer: Wathe's spectator default, every event result and every other hook's.
 * The two gates also turn off the light the key adds. All three only veto, so their order against the other veto-only
 * wrappers never changes the answer; priority 2950 keeps them outside the wrappers that can answer by themselves
 * (1000 and below) and inside the Black Raven veto (3000). Vanilla Glowing is not asked here and stays.
 * {@code remap = false}: Wathe is not a Minecraft class.
 * 孤行者时刻的观看者没有本能（所有者 2026-12-11，{@link LoneWalkerWatcherClient}）：死亡旁观者的本能会把每名存活玩家按身份颜色显示，
 * 而在时刻中被杀的玩家会在回溯时复活。写法同 {@code HannaInstinctVetoMixin} 与 {@code ControlExpertInstinctGateMixin}：阵营本能策略
 * 不会为死亡观察者询问，而 MixinExtras 在 {@code WatheClient} 上的全部 {@code @Inject} 与 {@code @ModifyReturnValue} 之后应用
 * {@code @WrapMethod}，因此不调用 {@code original.call()} 直接返回 -1 / false 会丢弃所有结果：Wathe 的旁观默认逻辑、所有事件结果以及
 * 其他钩子的结果。两个入口同时关闭本能键带来的增亮。三者都只会否决，因此与其他纯否决包装的先后不影响结果；优先级 2950 使它们位于可以
 * 自行作答的包装（1000 及以下）之外、黑羽鸦否决（3000）之内。原版发光不经过这里，照常保留。{@code remap = false}：Wathe 不是原版类。
 */
@Mixin(value = WatheClient.class, remap = false, priority = 2950)
public abstract class LoneWalkerWatcherInstinctMixin {
    @WrapMethod(method = "getInstinctHighlight")
    private static int sparkdlc$vetoLoneWalkerWatcherInstinct(Entity target, Operation<Integer> original) {
        if (LoneWalkerWatcherClient.isLocalWatcher()) {
            return -1;
        }
        return original.call(target);
    }

    @WrapMethod(method = "isInstinctEnabled()Z")
    private static boolean sparkdlc$gateLoneWalkerWatcherInstinct(Operation<Boolean> original) {
        return !LoneWalkerWatcherClient.isLocalWatcher() && original.call();
    }

    @WrapMethod(method = "isInstinctEnabledAndIsKiller()Z")
    private static boolean sparkdlc$gateLoneWalkerWatcherKillerInstinct(Operation<Boolean> original) {
        return !LoneWalkerWatcherClient.isLocalWatcher() && original.call();
    }
}
