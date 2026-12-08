package dev.caecorthus.sparkdlc.mixin.item.throwingknife;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.item.throwingknife.ThrowingKnifeRules;
import dev.caecorthus.sparkdlc.item.throwingknife.ThrowingKnifeThrows;
import net.minecraft.network.NetworkThreadUtils;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Server half of the Throwing Knife's drop-key throw (owner 2026-12-08, StarRailExpress "按Q投掷飞刀"; vanilla target,
 * default remap). The Saint's gun drop is the pattern: Wathe's default-priority {@code @WrapMethod} on
 * {@code onPlayerAction} returns without calling the vanilla handler for a drop of a living player while the train HUD
 * is on, so this wrapper sits outside it at priority 1100 (a later-applied {@code @WrapMethod} is the outer one) and
 * inside the Last Escape click lock (priority 2000). For a drop or drop-stack action whose main hand holds a knife the
 * player may throw now, it throws the knife ({@link ThrowingKnifeThrows#throwOnDropKey}) instead of calling on. The
 * client lets the key through and predicts the drop (the stack leaves its hand, as it does on a throw); when the
 * server declines the throw of a knife it would have allowed by the round state, it resyncs the handler, since Wathe's
 * wrapper below answers nothing. Every other action, every other item and every drop outside an active round go on
 * unchanged (outside a round the knife simply drops). The drop actions are first moved to the server thread, as the
 * vanilla handler itself does on entry.
 * 飞刀丢弃键投掷的服务端部分（所有者 2026-12-08，StarRailExpress“按Q投掷飞刀”；原版目标，默认重映射）。沿用圣徒丢枪的做法：
 * Wathe 在 {@code onPlayerAction} 上的默认优先级 {@code @WrapMethod} 在列车 HUD 开启时对存活玩家的丢弃直接返回、不调用原版处理，
 * 因此本包装以优先级 1100 位于其外层（后应用的 {@code @WrapMethod} 在外层），并位于绝境逃生点击锁（优先级 2000）之内。对主手是此刻
 * 可投出的飞刀的丢弃或整组丢弃动作，它投出飞刀（{@link ThrowingKnifeThrows#throwOnDropKey}）而不再向内调用。客户端放行该键并预测
 * 丢弃（物品离手，与投掷时相同）；按对局状态本应允许、服务端却拒绝投掷时重新同步界面，因为下面 Wathe 的包装不作任何应答。
 * 其他动作、其他物品以及进行中对局之外的丢弃都原样继续（对局之外飞刀只是被丢下）。两种丢弃动作会先被移交到服务端线程，
 * 与原版处理在入口处所做的一致。
 */
@Mixin(value = ServerPlayNetworkHandler.class, priority = 1100)
public abstract class ServerPlayNetworkHandlerThrowingKnifeDropMixin {
    @Shadow
    public ServerPlayerEntity player;

    @WrapMethod(method = "onPlayerAction")
    private void sparkdlc$throwKnifeOnDrop(PlayerActionC2SPacket packet, Operation<Void> original) {
        PlayerActionC2SPacket.Action action = packet.getAction();
        if (action != PlayerActionC2SPacket.Action.DROP_ITEM
                && action != PlayerActionC2SPacket.Action.DROP_ALL_ITEMS) {
            original.call(packet);
            return;
        }
        // No-op on the server thread; from the network thread it re-queues the packet and leaves, like vanilla.
        // 在服务端线程上是空操作；在网络线程上则重新排入该数据包并退出，与原版一致。
        NetworkThreadUtils.forceMainThread(packet, (ServerPlayNetworkHandler) (Object) this, player.getServerWorld());
        if (ThrowingKnifeThrows.throwOnDropKey(player)) {
            return;
        }
        if (ThrowingKnifeRules.isKnife(player.getMainHandStack()) && ThrowingKnifeRules.THROWER.test(player)) {
            player.currentScreenHandler.syncState();
        }
        original.call(packet);
    }
}
