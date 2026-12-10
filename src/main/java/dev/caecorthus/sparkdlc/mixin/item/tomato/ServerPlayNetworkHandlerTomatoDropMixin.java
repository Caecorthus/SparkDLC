package dev.caecorthus.sparkdlc.mixin.item.tomato;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.item.tomato.TomatoRules;
import dev.caecorthus.sparkdlc.item.tomato.TomatoThrows;
import net.minecraft.network.NetworkThreadUtils;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * The drop key throws the Tomato (owner 2026-12-09; the Throwing Knife's seam, vanilla target, default remap). Wathe's
 * default-priority {@code @WrapMethod} on {@code onPlayerAction} returns without calling the vanilla handler for a
 * drop of a living player while the train HUD is on, so this wrapper sits outside it at priority 1100 and inside the
 * Last Escape click lock (priority 2000), next to the knife's wrapper; each of the two acts on its own item only, so
 * their mutual order changes nothing. For a drop or drop-stack action of a participant whose main hand holds a tomato
 * it throws ({@link TomatoThrows#throwOnDropKey}) and never calls on: in a round the drop key never drops a tomato.
 * (Wathe refuses the inventory screen's drops while the train HUD is on; one it lets through is counted as its
 * dropper's throw by {@code PlayerEntityTomatoDropMixin}.) A throw that is declined (the cooldown, a lock) resyncs
 * the handler, since the client predicted the stack leaving. Every other action, every other item and every drop outside the participant profile go on unchanged
 * (outside a round the tomato simply drops).
 * 丢弃键投出西红柿（所有者 2026-12-09；沿用飞刀的接缝，原版目标，默认 remap）。Wathe 以默认优先级 {@code @WrapMethod} 包装
 * {@code onPlayerAction}：列车 HUD 开启时存活玩家的丢弃动作不会调用原版处理，因此本包装以优先级 1100 位于其外层、脱险点击锁（优先级
 * 2000）内层，与飞刀的包装相邻；二者各自只处理自己的物品，彼此顺序不影响任何结果。参与者主手持西红柿时的丢弃或整组丢弃动作会投出
 * （{@link TomatoThrows#throwOnDropKey}）且不再向下调用：对局中丢弃键从不把西红柿丢下。（列车 HUD 开启时 Wathe 拒绝背包界面的丢弃；
 * 它放行的丢弃由 {@code PlayerEntityTomatoDropMixin} 记为丢弃者的一次投掷。）被拒绝的投掷（冷却、锁）会重新同步容器，因为
 * 客户端已预测物品离手。其他动作、其他物品以及不满足参与者档案时的丢弃一律照常（对局外西红柿只是被丢下）。
 */
@Mixin(value = ServerPlayNetworkHandler.class, priority = 1100)
public abstract class ServerPlayNetworkHandlerTomatoDropMixin {
    @Shadow
    public ServerPlayerEntity player;

    @WrapMethod(method = "onPlayerAction")
    private void sparkdlc$throwTomatoOnDrop(PlayerActionC2SPacket packet, Operation<Void> original) {
        PlayerActionC2SPacket.Action action = packet.getAction();
        if (action != PlayerActionC2SPacket.Action.DROP_ITEM
                && action != PlayerActionC2SPacket.Action.DROP_ALL_ITEMS) {
            original.call(packet);
            return;
        }
        // No-op on the server thread; from the network thread it re-queues the packet and leaves, like vanilla.
        // 在服务端线程上是空操作；在网络线程上则重新排入该数据包并退出，与原版一致。
        NetworkThreadUtils.forceMainThread(packet, (ServerPlayNetworkHandler) (Object) this, player.getServerWorld());
        if (!TomatoRules.holdsThrowable(player, player.getMainHandStack())) {
            original.call(packet);
            return;
        }
        if (!TomatoThrows.throwOnDropKey(player)) {
            player.currentScreenHandler.syncState();
        }
    }
}
