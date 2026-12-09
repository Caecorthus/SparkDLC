/*
 * Derived from StarRailExpress InstinctManager (the Sack Ghost realm branch of getDefaultKillerAliveInstinct) at commit
 * 0b90bbf (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.role.killer.sackghost;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostInstinct;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * The Sack Ghost's instinct while its own realm is open (StarRailExpress: "里世界：杀手直觉只保留杀手阵营，平民与中立一律看不到";
 * rules in {@link SackGhostInstinct}), written exactly like {@code usec.UsecInstinctCloakMixin} and
 * {@code furandoru.FurandoruInstinctCloakMixin}: for a player outside the killer team, and only for the local viewer
 * whose real role is the Sack Ghost with its realm open, the whole {@code getInstinctHighlight} runs with Wathe's two
 * keyed instinct gates reading false, i.e. as if the ghost had released the key for that target. Wathe's killer
 * default, keyed event answers and every HEAD answer, RETURN fallback and listener that keys on those gates fall to
 * -1; keyless highlights are untouched. A {@code GetInstinctHighlight} listener cannot do it: the trait HEAD (1000)
 * answers before the event is asked, and a {@code skip()} would also wipe the keyless highlights.
 * <p>Other roles: {@link SackGhostInstinct#hidesFromRealmInstinct} leaves at its first statement unless the local
 * real role is the Sack Ghost, and the two gate wrappers read a per-thread depth that only this mixin's own evaluation
 * raises, so for every other viewer all three wrappers pass straight through.
 * <p>Ordering: MixinExtras applies {@code @WrapMethod} after every {@code @Inject} and {@code @ModifyReturnValue} on
 * {@code WatheClient}, so these wrappers enclose all HEAD answers, RETURN fallbacks and gate enablers. The highlight
 * wrapper never answers by itself and the gate wrappers only veto, like the cloaks beside it at 1000, so their nesting
 * order does not matter; the colour arbiters inside (350, 400) see the gates closed. {@code remap = false}: Wathe is
 * not a Minecraft class. Client presentation only.
 * 布袋鬼在自己的里世界开启期间的本能（StarRailExpress：“里世界：杀手直觉只保留杀手阵营，平民与中立一律看不到”；规则见
 * {@link SackGhostInstinct}），写法与 {@code usec.UsecInstinctCloakMixin}、{@code furandoru.FurandoruInstinctCloakMixin}
 * 完全一致：仅当本地观察者的真实职业是布袋鬼且其里世界开启时，对不属于杀手阵营的玩家，整个 {@code getInstinctHighlight} 在 Wathe
 * 两个按键本能入口读为 false 的状态下运行，即视为布袋鬼对该目标松开了本能键。Wathe 的杀手默认逻辑、按键型事件答复，以及所有依这两个
 * 入口作答的 HEAD 结果、RETURN 兜底与监听器都落为 -1；免按键的高亮不受影响。{@code GetInstinctHighlight} 监听器做不到：词条 HEAD
 * （1000）在询问事件之前就已作答，而 {@code skip()} 会把免按键的高亮一并抹掉。
 * <p>其他职业：{@link SackGhostInstinct#hidesFromRealmInstinct} 的第一条语句在本地真实职业不是布袋鬼时立即返回，两个入口包装读取的是
 * 只有本 mixin 自己的求值才会抬高的按线程深度，因此对其他任何观察者，三个包装都原样通过。
 * <p>顺序：MixinExtras 在 {@code WatheClient} 上的全部 {@code @Inject} 与 {@code @ModifyReturnValue} 之后应用 {@code @WrapMethod}，
 * 因此这些包装包住所有 HEAD 结果、RETURN 兜底与入口启用器。高亮包装自身从不作答，入口包装只会否决，与同在 1000 的各个隐蔽相同，
 * 因此嵌套顺序无关紧要；内层的颜色裁决（350、400）读到的入口是关闭的。{@code remap = false}：Wathe 不是原版类。仅客户端展示。
 */
@Mixin(value = WatheClient.class, remap = false)
public abstract class SackGhostRealmInstinctMixin {
    @WrapMethod(method = "getInstinctHighlight")
    private static int sparkdlc$sackGhostRealmShowsKillerTeamOnly(Entity target, Operation<Integer> original) {
        if (!SackGhostInstinct.hidesFromRealmInstinct(target)) {
            return original.call(target);
        }
        return SackGhostInstinct.evaluateKeyReleased(() -> original.call(target));
    }

    @WrapMethod(method = "isInstinctEnabled()Z")
    private static boolean sparkdlc$closeInstinctForSackGhostRealm(Operation<Boolean> original) {
        return !SackGhostInstinct.inKeyReleasedEvaluation() && original.call();
    }

    @WrapMethod(method = "isInstinctEnabledAndIsKiller()Z")
    private static boolean sparkdlc$closeKillerInstinctForSackGhostRealm(Operation<Boolean> original) {
        return !SackGhostInstinct.inKeyReleasedEvaluation() && original.call();
    }
}
