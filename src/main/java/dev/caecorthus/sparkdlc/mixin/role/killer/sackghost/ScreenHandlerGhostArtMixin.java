package dev.caecorthus.sparkdlc.mixin.role.killer.sackghost;

import dev.caecorthus.sparkdlc.role.killer.sackghost.art.GhostArtGuards;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps ghost arts out of every container ({@code GhostArtGuards.blocksSlotClick}: in any screen but the player's own
 * inventory a click that involves an art is refused, and so is a creative clone). Server-authoritative: a refused
 * click is cancelled before any slot changes and the client's predicted move is overwritten by a content resync.
 * Reads the item only.
 * 把诡物挡在所有容器之外（{@code GhostArtGuards.blocksSlotClick}：除玩家自己的背包外，任何界面中涉及诡物的点击都被拒绝，创造模式
 * 复制同样拒绝）。由服务端裁定：被拒绝的点击在任何栏位变化之前取消，并通过内容重同步覆盖客户端的预测移动。只看物品。
 */
@Mixin(ScreenHandler.class)
public abstract class ScreenHandlerGhostArtMixin {
    @Inject(
            method = "internalOnSlotClick(IILnet/minecraft/screen/slot/SlotActionType;Lnet/minecraft/entity/player/PlayerEntity;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void sparkdlc$keepGhostArtsOutOfContainers(int slotIndex, int button, SlotActionType actionType,
                                                       PlayerEntity player, CallbackInfo ci) {
        if (player instanceof ServerPlayerEntity
                && GhostArtGuards.blocksSlotClick(player, slotIndex, button, actionType)) {
            player.currentScreenHandler.sendContentUpdates();
            ci.cancel();
        }
    }
}
