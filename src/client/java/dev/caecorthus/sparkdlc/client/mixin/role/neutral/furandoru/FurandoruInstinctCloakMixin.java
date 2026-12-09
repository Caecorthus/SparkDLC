package dev.caecorthus.sparkdlc.client.mixin.role.neutral.furandoru;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.client.role.neutral.furandoru.FurandoruInstinctCloak;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * The Devil's Sister's cloak from the killers' instinct (owner 2026-12-09, passive 3: "在一定游戏时间内，你将无法被普通杀手
 * 直觉看到"; rules in {@link FurandoruInstinctCloak}), written exactly like {@code usec.UsecInstinctCloakMixin}. Wathe
 * folds every event result, HEAD answer and RETURN fallback into one int colour, which no longer says whether a key
 * was needed, and a listener returning {@code skip()} would also wipe the always-on highlights (Remilia's 5-block
 * sight of her among them). Instead, for a cloaked sister only, the whole {@code getInstinctHighlight} runs with
 * Wathe's two keyed instinct gates reading false, i.e. as if the killer had released the key.
 * <p>Ordering: MixinExtras applies {@code @WrapMethod} after every {@code @Inject} and {@code @ModifyReturnValue} on
 * {@code WatheClient} from any mod and at any priority, so these wrappers enclose all HEAD answers, RETURN fallbacks
 * and gate enablers. The highlight wrapper never answers by itself and the gate wrappers only veto, like the USEC
 * cloak, the blackout sight and the Morphling corpse cloak beside it at 1000, so their nesting order does not matter;
 * the servant's colour arbiter (350) is inside and sees the gates closed. {@code remap = false}: Wathe is not a
 * Minecraft class.
 * 恶魔之妹对杀手本能的隐蔽（所有者 2026-12-09，被动 3：“在一定游戏时间内，你将无法被普通杀手直觉看到”；规则见
 * {@link FurandoruInstinctCloak}），写法与 {@code usec.UsecInstinctCloakMixin} 完全一致。Wathe 把所有事件结果、HEAD 结果与
 * RETURN 兜底合并成一个 int 颜色，已无法得知是否需要按键；而返回 {@code skip()} 的监听器会连常驻高亮（其中包括蕾米莉亚对她的
 * 5 格视野）一起抹掉。因此仅对被隐蔽的恶魔之妹，整个 {@code getInstinctHighlight} 在 Wathe 两个按键本能入口读为 false 的状态下
 * 运行，即视为这名杀手松开了本能键。
 * <p>顺序：MixinExtras 在任何模组、任意优先级对 {@code WatheClient} 的全部 {@code @Inject} 与 {@code @ModifyReturnValue} 之后
 * 应用 {@code @WrapMethod}，因此这些包装包住所有 HEAD 结果、RETURN 兜底与入口启用器。高亮包装自身从不作答，入口包装只会否决，
 * 与同在 1000 的 USEC 隐蔽、停电视野、变形者尸体隐蔽相同，因此嵌套顺序无关紧要；仆从的颜色裁决（350）在其内层，读到的入口是关闭
 * 的。{@code remap = false}：Wathe 不是原版类。
 */
@Mixin(value = WatheClient.class, remap = false)
public abstract class FurandoruInstinctCloakMixin {
    @WrapMethod(method = "getInstinctHighlight")
    private static int sparkdlc$cloakFurandoruFromKillerInstinct(Entity target, Operation<Integer> original) {
        if (!FurandoruInstinctCloak.cloaks(target)) {
            return original.call(target);
        }
        return FurandoruInstinctCloak.evaluateCloaked(() -> original.call(target));
    }

    @WrapMethod(method = "isInstinctEnabled()Z")
    private static boolean sparkdlc$closeInstinctForCloakedFurandoru(Operation<Boolean> original) {
        return !FurandoruInstinctCloak.inCloakedEvaluation() && original.call();
    }

    @WrapMethod(method = "isInstinctEnabledAndIsKiller()Z")
    private static boolean sparkdlc$closeKillerInstinctForCloakedFurandoru(Operation<Boolean> original) {
        return !FurandoruInstinctCloak.inCloakedEvaluation() && original.call();
    }
}
