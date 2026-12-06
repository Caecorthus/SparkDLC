package dev.caecorthus.sparkdlc.mixin.gamemode.demolition;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.gamemode.demolition.DemolitionService;
import net.minecraft.network.NetworkThreadUtils;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Server half of dropping the demolition bomb (owner 2026-12-06: the bomb is dropped whatever Wathe's limit; vanilla
 * target, default remap). The same seam as the Saint's gun drop
 * ({@code ServerPlayNetworkHandlerSaintGunDropMixin}): Wathe's default-priority {@code @WrapMethod} on
 * {@code onPlayerAction} swallows {@code DROP_ITEM} and {@code DROP_ALL_ITEMS} of a living player while the train HUD
 * is on, and priority 1100 puts this wrapper outside it and inside the Last Escape click lock (priority 2000). For a
 * player whose selected stack is the bomb it performs the selected-slot drop itself
 * ({@link DemolitionService#dropSelectedBomb}); every other action and every other stack goes on unchanged. The two
 * drop actions are first moved to the server thread, as the vanilla handler does on entry.
 * 丢出爆破炸弹的服务端部分（所有者 2026-12-06：炸弹可以无视 Wathe 的限制丢出；原版目标，默认重映射）。与圣徒丢枪是同一处接缝
 * （{@code ServerPlayNetworkHandlerSaintGunDropMixin}）：Wathe 以默认优先级的 {@code @WrapMethod} 包裹 {@code onPlayerAction}，
 * 列车 HUD 开启时吞掉存活玩家的 {@code DROP_ITEM} 与 {@code DROP_ALL_ITEMS}；优先级 1100 使本包装处于它之外、绝境逃生点击锁
 * （优先级 2000）之内。选中物品堆是炸弹的玩家由它自行执行选中栏位的丢弃（{@link DemolitionService#dropSelectedBomb}）；其他动作与
 * 其他物品堆原样向内传递。两种丢弃动作会先被移交到服务端线程，与原版处理在入口处所做的一致。
 */
@Mixin(value = ServerPlayNetworkHandler.class, priority = 1100)
public abstract class ServerPlayNetworkHandlerBombDropMixin {
    @Shadow
    public ServerPlayerEntity player;

    @WrapMethod(method = "onPlayerAction")
    private void sparkdlc$bombIsDropped(PlayerActionC2SPacket packet, Operation<Void> original) {
        PlayerActionC2SPacket.Action action = packet.getAction();
        if (action != PlayerActionC2SPacket.Action.DROP_ITEM
                && action != PlayerActionC2SPacket.Action.DROP_ALL_ITEMS) {
            original.call(packet);
            return;
        }
        // No-op on the server thread; from the network thread it re-queues the packet and leaves, like vanilla.
        // 在服务端线程上是空操作；在网络线程上则重新排入该数据包并退出，与原版一致。
        NetworkThreadUtils.forceMainThread(packet, (ServerPlayNetworkHandler) (Object) this, player.getServerWorld());
        if (DemolitionService.mayDropSelectedBomb(player)) {
            DemolitionService.dropSelectedBomb(player);
            return;
        }
        original.call(packet);
    }
}
