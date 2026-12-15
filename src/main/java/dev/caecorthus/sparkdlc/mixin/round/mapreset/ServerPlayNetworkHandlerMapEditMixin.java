package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import net.minecraft.network.packet.c2s.play.ButtonClickC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vanilla packets that change an editing copy without passing {@code interactBlock}, {@code interactItem},
 * {@code tryBreakBlock} or a slot click: sign text, command blocks and command block minecarts, structure blocks,
 * jigsaws, the beacon's effects, the crafter's slot toggle and the buttons of a screen (the lectern's pages and
 * "take book", the enchanting table, the loom, the stonecutter). Each counts as unsaved work of the copy the editor
 * stands in; without it the change is dropped when the editor leaves without saving.
 * <p>
 * These handlers first run on the network thread and reschedule themselves onto the server thread
 * ({@code NetworkThreadUtils.forceMainThread}); only the server-thread pass counts. A sign is the exception: its
 * public handler stays on the network thread and hands the filtered text to {@code onSignUpdate} on the server
 * thread, so that is the method hooked. A player outside every editing copy costs one volatile read.
 * <p>
 * A button click also opens a ledger scope, because the lectern writes block states (the book taken, the page pulse):
 * they are the editor's own writes and enter the personal undo list like a block placed by hand.
 * <p>
 * 不经过 {@code interactBlock}、{@code interactItem}、{@code tryBreakBlock} 或格子点击就改动编辑副本的原版数据包：告示牌文字、
 * 命令方块与命令方块矿车、结构方块、拼图方块、信标效果、合成器的格子开关，以及界面上的按钮（讲台翻页与“取书”、附魔台、织布机、
 * 切石机）。它们都计为编辑者所在副本的未保存工作；否则编辑者不保存就离开时，这些改动会被丢掉。
 * <p>
 * 这些处理方法先在网络线程上运行，再把自己重新排到服务端线程（{@code NetworkThreadUtils.forceMainThread}）；只有服务端线程上的
 * 那一次才计入。告示牌是例外：它的公开处理方法留在网络线程，把过滤后的文字交给服务端线程上的 {@code onSignUpdate}，因此挂的是
 * 后者。不在任何编辑副本内的玩家只花一次 volatile 读取。
 * <p>
 * 按钮点击还会开启账本作用域，因为讲台会写方块状态（书被取走、翻页脉冲）：这些是编辑者自己的写入，与亲手放置的方块一样进入个人
 * 撤销列表。
 */
@Mixin(ServerPlayNetworkHandler.class)
abstract class ServerPlayNetworkHandlerMapEditMixin {
    @Shadow public ServerPlayerEntity player;

    @Inject(method = {
            "onSignUpdate(Lnet/minecraft/network/packet/c2s/play/UpdateSignC2SPacket;Ljava/util/List;)V",
            "onUpdateCommandBlock",
            "onUpdateCommandBlockMinecart",
            "onUpdateStructureBlock",
            "onUpdateJigsaw",
            "onJigsawGenerating",
            "onUpdateBeacon",
            "onSlotChangedState"
    }, at = @At("HEAD"))
    private void sparkdlc$countPacketEdit(CallbackInfo ci) {
        if (player.server.isOnThread()) SlimeMapEdits.markPlayerEdit(player);
    }

    @WrapMethod(method = "onButtonClick(Lnet/minecraft/network/packet/c2s/play/ButtonClickC2SPacket;)V")
    private void sparkdlc$attributeButtonClick(ButtonClickC2SPacket packet, Operation<Void> original) {
        if (!player.server.isOnThread() || !SlimeMapEdits.isEditingCopy(player.getWorld())) {
            original.call(packet);
            return;
        }
        SlimeMapEdits.markPlayerEdit(player);
        try (var edit = MapEditChangeLedger.begin(player)) {
            original.call(packet);
        }
    }
}
