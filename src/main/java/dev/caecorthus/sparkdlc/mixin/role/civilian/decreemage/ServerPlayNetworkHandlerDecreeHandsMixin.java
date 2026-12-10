/*
 * Derived from StarRailExpress DecreePlayerActionsMixin at commit 0b90bbfdc5e942873045db1d8da532369792826f
 * (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.mixin.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeHands;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decrees;
import net.minecraft.network.packet.c2s.play.ButtonClickC2SPacket;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.CraftRequestC2SPacket;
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
 * The server's refusal of a bound player's vanilla hand and inventory packets (vanilla target, remap = true). Every
 * hook sits right after {@code NetworkThreadUtils.forceMainThread} (the Raven Form body lock's pattern), so it only
 * runs on the server thread, and each refusal that the client may have predicted is answered with the true state:
 * <ul>
 *   <li>禁止切换物品, {@code onUpdateSelectedSlot}: a request for another slot is dropped and the selected slot is
 *   sent back. A request for the slot already selected passes (a client answers a server-forced selection that way).
 *   Wathe's psycho bat lock and its wrapper {@code mixin.inventory.PsychoHotbarServerMixin} wrap the whole method
 *   and the Serial Killer's lock runs at its HEAD, all before this hook; whichever refuses first, the slot stays.</li>
 *   <li>禁止切换物品, {@code onPickFromInventory}: dropped (the client predicts nothing for it).</li>
 *   <li>禁止切换物品, {@code onPlayerAction}: the off-hand swap and both drops of the held item are dropped and the
 *   screen handler is resynced. In a round Wathe already refuses the three for living players.</li>
 *   <li>禁止切换物品 and 禁止打开背包, {@code onClickSlot}: {@link DecreeHands#refusesClick}, then a resync.</li>
 *   <li>禁止打开背包, {@code onButtonClick} and {@code onCraftRequest}: dropped, then a resync.</li>
 * </ul>
 * A player in no such domain never takes a branch.
 * 服务端对被约束玩家的原版手部与物品栏数据包的拒绝（原版目标，remap = true）。每个钩子都紧跟在
 * {@code NetworkThreadUtils.forceMainThread} 之后（沿用化鸦本体锁的写法），因此只在服务端线程运行；凡客户端可能已预测的拒绝，都以
 * 真实状态作答：
 * <ul>
 *   <li>“禁止切换物品”，{@code onUpdateSelectedSlot}：选择其他槽位的请求被丢弃，并把当前选中槽位发回。请求当前已选中的槽位放行
 *   （客户端以此回应服务端强制的选槽）。Wathe 的疯魔球棒锁及其包装 {@code mixin.inventory.PsychoHotbarServerMixin} 包住整个方法，
 *   连环杀手的锁在其 HEAD 运行，都先于本钩子；无论谁先拒绝，槽位都保持不变。</li>
 *   <li>“禁止切换物品”，{@code onPickFromInventory}：丢弃（客户端对此不做预测）。</li>
 *   <li>“禁止切换物品”，{@code onPlayerAction}：换手与两种丢弃手持物品的动作被丢弃，并重新同步界面。对局中 Wathe 已对存活玩家拒绝
 *   这三种动作。</li>
 *   <li>“禁止切换物品”与“禁止打开背包”，{@code onClickSlot}：{@link DecreeHands#refusesClick}，然后重新同步。</li>
 *   <li>“禁止打开背包”，{@code onButtonClick} 与 {@code onCraftRequest}：丢弃，然后重新同步。</li>
 * </ul>
 * 不在此类领域内的玩家不会进入任何分支。
 */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPlayNetworkHandlerDecreeHandsMixin {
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
    private void sparkdlc$refuseDecreedSlotSwitch(UpdateSelectedSlotC2SPacket packet, CallbackInfo ci) {
        if (DecreeHands.refusesSelect(player, packet.getSelectedSlot())) {
            player.networkHandler.sendPacket(new UpdateSelectedSlotS2CPacket(player.getInventory().selectedSlot));
            Decrees.notifyBlocked(player);
            ci.cancel();
        }
    }

    @Inject(
            method = "onPickFromInventory(Lnet/minecraft/network/packet/c2s/play/PickFromInventoryC2SPacket;)V",
            at = @At(value = "INVOKE", target = ON_MAIN_THREAD, shift = At.Shift.AFTER),
            cancellable = true
    )
    private void sparkdlc$refuseDecreedPickItem(PickFromInventoryC2SPacket packet, CallbackInfo ci) {
        if (DecreeHands.locksHands(player)) {
            Decrees.notifyBlocked(player);
            ci.cancel();
        }
    }

    @Inject(
            method = "onPlayerAction(Lnet/minecraft/network/packet/c2s/play/PlayerActionC2SPacket;)V",
            at = @At(value = "INVOKE", target = ON_MAIN_THREAD, shift = At.Shift.AFTER),
            cancellable = true
    )
    private void sparkdlc$refuseDecreedSwapAndDrop(PlayerActionC2SPacket packet, CallbackInfo ci) {
        PlayerActionC2SPacket.Action action = packet.getAction();
        if ((action == PlayerActionC2SPacket.Action.SWAP_ITEM_WITH_OFFHAND
                || action == PlayerActionC2SPacket.Action.DROP_ITEM
                || action == PlayerActionC2SPacket.Action.DROP_ALL_ITEMS)
                && DecreeHands.locksHands(player)) {
            sparkdlc$refuse(ci);
        }
    }

    @Inject(
            method = "onClickSlot(Lnet/minecraft/network/packet/c2s/play/ClickSlotC2SPacket;)V",
            at = @At(value = "INVOKE", target = ON_MAIN_THREAD, shift = At.Shift.AFTER),
            cancellable = true
    )
    private void sparkdlc$refuseDecreedClick(ClickSlotC2SPacket packet, CallbackInfo ci) {
        if (DecreeHands.refusesClick(player, player.currentScreenHandler, packet.getSlot(), packet.getActionType())) {
            sparkdlc$refuse(ci);
        }
    }

    @Inject(
            method = "onButtonClick(Lnet/minecraft/network/packet/c2s/play/ButtonClickC2SPacket;)V",
            at = @At(value = "INVOKE", target = ON_MAIN_THREAD, shift = At.Shift.AFTER),
            cancellable = true
    )
    private void sparkdlc$refuseDecreedButton(ButtonClickC2SPacket packet, CallbackInfo ci) {
        if (DecreeHands.locksInventory(player)) {
            sparkdlc$refuse(ci);
        }
    }

    @Inject(
            method = "onCraftRequest(Lnet/minecraft/network/packet/c2s/play/CraftRequestC2SPacket;)V",
            at = @At(value = "INVOKE", target = ON_MAIN_THREAD, shift = At.Shift.AFTER),
            cancellable = true
    )
    private void sparkdlc$refuseDecreedCraft(CraftRequestC2SPacket packet, CallbackInfo ci) {
        if (DecreeHands.locksInventory(player)) {
            sparkdlc$refuse(ci);
        }
    }

    /** The client may have predicted the change: send the true inventory. / 客户端可能已预测了变化：发回真实的物品栏。 */
    @Unique
    private void sparkdlc$refuse(CallbackInfo ci) {
        player.currentScreenHandler.syncState();
        Decrees.notifyBlocked(player);
        ci.cancel();
    }
}
