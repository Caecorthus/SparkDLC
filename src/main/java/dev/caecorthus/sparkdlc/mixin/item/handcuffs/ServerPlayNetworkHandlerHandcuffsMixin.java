package dev.caecorthus.sparkdlc.mixin.item.handcuffs;

import dev.caecorthus.sparkdlc.item.handcuffs.Handcuffs;
import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffsRules;
import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffsService;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.PickFromInventoryC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.network.packet.s2c.play.UpdateSelectedSlotS2CPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The server's refusal of a cuffed player's own hotbar, hand and inventory packets (Handcuffs, owner 2026-12-16:
 * "无法切换快捷栏物品"; vanilla target, remap = true). Every hook sits right after
 * {@code NetworkThreadUtils.forceMainThread}, the place of the Decree Mage's hooks
 * ({@code mixin.role.civilian.decreemage.ServerPlayNetworkHandlerDecreeHandsMixin}), so it only runs on the server
 * thread; each refusal the client may have predicted is answered with the true state:
 * <ul>
 *   <li>{@code onUpdateSelectedSlot}: a request for another slot is dropped and the selected slot is sent back. A
 *   request for the slot already selected passes, which is how a client answers a selection the server forced; the
 *   server's own {@code selectedSlot} writes never come through here. Wathe's psycho bat lock and its wrapper
 *   {@code mixin.inventory.PsychoHotbarServerMixin} wrap the whole method and the Serial Killer's lock runs at its
 *   HEAD, both before this hook; the decree hook shares this hook's place. Whichever refuses first, the slot
 *   stays.</li>
 *   <li>{@code onPickFromInventory}: dropped (the client predicts nothing for it).</li>
 *   <li>{@code onPlayerAction}: the off-hand swap and both drops of the held item are dropped and the screen handler
 *   is resynced. In a round Wathe already refuses the three for living players.</li>
 *   <li>{@code onClickSlot}: every click is dropped and the screen handler resynced. The wearer may look into the
 *   inventory but moves nothing; buying in the shop is not a slot click and stays free.</li>
 * </ul>
 * A player without cuffs never takes a branch.
 * 服务端对被铐玩家自己的快捷栏、手部与物品栏数据包的拒绝（手铐，所有者 2026-12-16；原版目标，remap = true）。每个钩子都紧跟在
 * {@code NetworkThreadUtils.forceMainThread} 之后，与律令法师的钩子
 * （{@code mixin.role.civilian.decreemage.ServerPlayNetworkHandlerDecreeHandsMixin}）位置相同，因此只在服务端线程运行；凡客户端可能
 * 已预测的拒绝，都以真实状态作答：
 * <ul>
 *   <li>{@code onUpdateSelectedSlot}：选择其他槽位的请求被丢弃，并把当前选中槽位发回。请求当前已选中的槽位放行，客户端正是这样回应
 *   服务端强制的选槽；服务端自己对 {@code selectedSlot} 的写入不经过这里。Wathe 的疯魔球棒锁及其包装
 *   {@code mixin.inventory.PsychoHotbarServerMixin} 包住整个方法，连环杀手的锁在其 HEAD 运行，都先于本钩子；律令的钩子与本钩子
 *   位置相同。无论谁先拒绝，槽位都保持不变。</li>
 *   <li>{@code onPickFromInventory}：丢弃（客户端对此不做预测）。</li>
 *   <li>{@code onPlayerAction}：换手与两种丢弃手持物品的动作被丢弃，并重新同步界面。对局中 Wathe 已对存活玩家拒绝这三种动作。</li>
 *   <li>{@code onClickSlot}：每一次点击都被丢弃，并重新同步界面。佩戴者可以查看背包但不能移动任何东西；在商店购买不是槽位点击，
 *   不受影响。</li>
 * </ul>
 * 没有戴手铐的玩家不会进入任何分支。
 */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPlayNetworkHandlerHandcuffsMixin {
    @Unique
    private static final String ON_MAIN_THREAD =
            "Lnet/minecraft/network/NetworkThreadUtils;forceMainThread(Lnet/minecraft/network/packet/Packet;Lnet/minecraft/network/listener/PacketListener;Lnet/minecraft/server/world/ServerWorld;)V";

    @Shadow
    public ServerPlayerEntity player;

    @Inject(
            method = "onUpdateSelectedSlot(Lnet/minecraft/network/packet/c2s/play/UpdateSelectedSlotC2SPacket;)V",
            at = @At(value = "INVOKE", target = ON_MAIN_THREAD, shift = At.Shift.AFTER),
            cancellable = true
    )
    private void sparkdlc$refuseCuffedSlotSwitch(UpdateSelectedSlotC2SPacket packet, CallbackInfo ci) {
        if (HandcuffsRules.refusesSelect(player, packet.getSelectedSlot())) {
            player.networkHandler.sendPacket(new UpdateSelectedSlotS2CPacket(player.getInventory().selectedSlot));
            HandcuffsService.tellLocked(player);
            ci.cancel();
        }
    }

    @Inject(
            method = "onPickFromInventory(Lnet/minecraft/network/packet/c2s/play/PickFromInventoryC2SPacket;)V",
            at = @At(value = "INVOKE", target = ON_MAIN_THREAD, shift = At.Shift.AFTER),
            cancellable = true
    )
    private void sparkdlc$refuseCuffedPickItem(PickFromInventoryC2SPacket packet, CallbackInfo ci) {
        if (Handcuffs.isCuffed(player)) {
            HandcuffsService.tellLocked(player);
            ci.cancel();
        }
    }

    @Inject(
            method = "onPlayerAction(Lnet/minecraft/network/packet/c2s/play/PlayerActionC2SPacket;)V",
            at = @At(value = "INVOKE", target = ON_MAIN_THREAD, shift = At.Shift.AFTER),
            cancellable = true
    )
    private void sparkdlc$refuseCuffedSwapAndDrop(PlayerActionC2SPacket packet, CallbackInfo ci) {
        PlayerActionC2SPacket.Action action = packet.getAction();
        if ((action == PlayerActionC2SPacket.Action.SWAP_ITEM_WITH_OFFHAND
                || action == PlayerActionC2SPacket.Action.DROP_ITEM
                || action == PlayerActionC2SPacket.Action.DROP_ALL_ITEMS)
                && Handcuffs.isCuffed(player)) {
            sparkdlc$refuseCuffed(ci);
        }
    }

    @Inject(
            method = "onClickSlot(Lnet/minecraft/network/packet/c2s/play/ClickSlotC2SPacket;)V",
            at = @At(value = "INVOKE", target = ON_MAIN_THREAD, shift = At.Shift.AFTER),
            cancellable = true
    )
    private void sparkdlc$refuseCuffedClick(ClickSlotC2SPacket packet, CallbackInfo ci) {
        if (Handcuffs.isCuffed(player)) {
            sparkdlc$refuseCuffed(ci);
        }
    }

    /** The client may have predicted the change: send the true inventory. / 客户端可能已预测了变化：发回真实的物品栏。 */
    @Unique
    private void sparkdlc$refuseCuffed(CallbackInfo ci) {
        player.currentScreenHandler.syncState();
        HandcuffsService.tellLocked(player);
        ci.cancel();
    }
}
