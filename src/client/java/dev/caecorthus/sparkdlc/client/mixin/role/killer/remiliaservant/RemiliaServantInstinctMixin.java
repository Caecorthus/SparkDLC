package dev.caecorthus.sparkdlc.client.mixin.role.killer.remiliaservant;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.client.role.killer.remiliaservant.RemiliaServantInstinct;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Colour arbiter of Remilia's Servant (owner 2026-12-09: "杀手透视只能区分吸血鬼大小姐和其他玩家"; rules in
 * {@link RemiliaServantInstinct}): while a living servant holds the instinct key, every other player Wathe outlines is
 * the passenger green and Remilia her role colour. A {@code GetInstinctHighlight} listener cannot do it: the trait
 * HEAD (1000) answers a fellow killer's special colours (Commander, Morphling disguise, Impostor, Coroner disguise)
 * before the event is asked, and Wathe's killer default paints the rest red. MixinExtras applies {@code @WrapMethod}
 * after every {@code @Inject} and {@code @ModifyReturnValue} on {@code WatheClient}, so this wrapper reads the one
 * folded colour and changes only that; it always runs the original and never turns -1 into an outline, so every hide
 * and veto holds whatever the nesting.
 * <p>Ordering: a higher {@code @WrapMethod} priority wraps further out. 350 is the innermost wrapper, inside the
 * Undercover arbiter (400; a stage-2 Undercover keeps its silver for a servant), the Perfumer (500), the cloaks and
 * key-releasing wrappers at 1000 (USEC, blackout, Morphling corpse, the Devil's Sister) and the vetoes above, so an
 * evaluation they run with the key released reaches this one with {@code isInstinctEnabled()} false and passes through
 * unchanged. {@code remap = false}: Wathe is not a Minecraft class. Client presentation only.
 * 大小姐的仆从的颜色裁决（所有者 2026-12-09：“杀手透视只能区分吸血鬼大小姐和其他玩家”；规则见 {@link RemiliaServantInstinct}）：
 * 存活的仆从按住本能键时，Wathe 会描边的其他玩家一律是乘客绿，蕾米莉亚是她的身份色。{@code GetInstinctHighlight} 监听器做不到：
 * 词条 HEAD（1000）会在询问事件之前就答出同伙杀手的特殊颜色（指挥官、变形者伪装、内鬼、验尸官伪装），其余的由 Wathe 的杀手默认逻辑
 * 涂成红色。MixinExtras 在 {@code WatheClient} 上的全部 {@code @Inject} 与 {@code @ModifyReturnValue} 之后应用
 * {@code @WrapMethod}，因此本包装读到的是合并后的那一个颜色，并且只改它；它总是运行原逻辑，从不把 -1 变成描边，所以无论嵌套顺序
 * 如何，所有隐藏与否决都成立。
 * <p>顺序：{@code @WrapMethod} 优先级越高越在外层。350 是最内层的包装，位于卧底裁决（400；二阶段卧底对仆从仍是银色）、调香师
 * （500）、1000 的各个隐蔽与松键包装（USEC、停电、变形者尸体、恶魔之妹）以及更外层的否决之内，因此它们在松开按键状态下运行的求值
 * 到达这里时 {@code isInstinctEnabled()} 为 false，原样通过。{@code remap = false}：Wathe 不是原版类。仅客户端展示。
 */
@Mixin(value = WatheClient.class, remap = false, priority = 350)
public abstract class RemiliaServantInstinctMixin {
    @WrapMethod(method = "getInstinctHighlight")
    private static int sparkdlc$remiliaServantSeesPassengers(Entity target, Operation<Integer> original) {
        return RemiliaServantInstinct.recolor(target, original.call(target));
    }
}
