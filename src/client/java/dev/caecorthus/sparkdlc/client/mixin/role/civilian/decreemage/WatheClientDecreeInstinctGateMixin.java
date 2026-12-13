package dev.caecorthus.sparkdlc.client.mixin.role.civilian.decreemage;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeHands;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Nobody a 禁止光明 domain binds can use instinct (owner 2026-12-12; {@code DecreeHands.blocksInstinct} on the local
 * player, whose domains are synced to them). Both keyed Wathe gates are wrapped, like the Barbarian's smoke, so
 * instinct light and every key-gated highlight turn off together and come back by themselves when the decree ends
 * ({@code InstinctKeyController} probes the same gate, so a toggled instinct stays on); keyless outlines stay. The
 * wrapper only ever answers false or delegates, so its place among the other {@code @WrapMethod}s on these two methods
 * cannot let an answer past another veto. Decided by the client, like all of Wathe's instinct. Wathe member:
 * {@code remap = false}.
 * 被“禁止光明”领域约束的人都无法使用本能（所有者 2026-12-12；对本地玩家调用 {@code DecreeHands.blocksInstinct}，其领域已同步给本人）。
 * 与野人烟雾一样包装 Wathe 的两个按键入口，因此本能增亮与所有需按键的高亮一起关闭，律令结束时自动恢复（{@code InstinctKeyController}
 * 询问同一入口，因此切换式本能保持开启）；无需按键的描边不受影响。该包装器只会返回 false 或委托原方法，因此它在这两个方法的其他
 * {@code @WrapMethod} 之间处于什么位置，都不会让某个结果越过别的否决。与 Wathe 的全部本能一样由客户端判定。Wathe 成员：
 * {@code remap = false}。
 */
@Mixin(value = WatheClient.class, remap = false)
public abstract class WatheClientDecreeInstinctGateMixin {
    @WrapMethod(method = "isInstinctEnabled()Z")
    private static boolean sparkdlc$gateDecreeLightInstinct(Operation<Boolean> original) {
        return !DecreeHands.blocksInstinct(MinecraftClient.getInstance().player) && original.call();
    }

    @WrapMethod(method = "isInstinctEnabledAndIsKiller()Z")
    private static boolean sparkdlc$gateDecreeLightKillerInstinct(Operation<Boolean> original) {
        return !DecreeHands.blocksInstinct(MinecraftClient.getInstance().player) && original.call();
    }
}
