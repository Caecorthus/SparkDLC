package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateCommandBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateJigsawC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSignC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateStructureBlockC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Reject normal gameplay edits during the short source snapshot freeze, after vanilla schedules main-thread work. */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class SlimeResetInteractionFreezeMixin {
    @Shadow public ServerPlayerEntity player;

    private boolean sparkdlc$resetFrozen() {
        return player.getServer() != null && player.getServer().isOnThread() && SlimeMapEdits.resetFrozen(player.getWorld());
    }

    @Inject(method = "onClickSlot", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$freezeContainer(ClickSlotC2SPacket packet, CallbackInfo ci) {
        if (sparkdlc$resetFrozen()) { player.currentScreenHandler.syncState(); ci.cancel(); }
    }

    @Inject(method = {"onPlayerInteractBlock", "onPlayerInteractItem", "onCreativeInventoryAction", "onJigsawGenerating", "onUpdateCommandBlockMinecart", "onButtonClick", "onSelectMerchantTrade"}, at = @At("HEAD"), cancellable = true)
    private void sparkdlc$freezeUse(CallbackInfo ci) {
        if (sparkdlc$resetFrozen()) { player.currentScreenHandler.syncState(); ci.cancel(); }
    }

    @Inject(method = "onPlayerInteractEntity", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$freezeEntity(PlayerInteractEntityC2SPacket packet, CallbackInfo ci) {
        if (sparkdlc$resetFrozen()) ci.cancel();
    }

    @Inject(method = "onUpdateSign", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$freezeSign(UpdateSignC2SPacket packet, CallbackInfo ci) {
        if (sparkdlc$resetFrozen()) ci.cancel();
    }

    @Inject(method = "onUpdateCommandBlock", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$freezeCommandBlock(UpdateCommandBlockC2SPacket packet, CallbackInfo ci) {
        if (sparkdlc$resetFrozen()) ci.cancel();
    }

    @Inject(method = "onUpdateStructureBlock", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$freezeStructure(UpdateStructureBlockC2SPacket packet, CallbackInfo ci) {
        if (sparkdlc$resetFrozen()) ci.cancel();
    }

    @Inject(method = "onUpdateJigsaw", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$freezeJigsaw(UpdateJigsawC2SPacket packet, CallbackInfo ci) {
        if (sparkdlc$resetFrozen()) ci.cancel();
    }

    @Inject(method = "onPlayerAction", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$freezeDrops(PlayerActionC2SPacket packet, CallbackInfo ci) {
        if (!sparkdlc$resetFrozen()) return;
        switch (packet.getAction()) {
            case DROP_ITEM, DROP_ALL_ITEMS, RELEASE_USE_ITEM -> { player.currentScreenHandler.syncState(); ci.cancel(); }
            default -> { }
        }
    }
}
