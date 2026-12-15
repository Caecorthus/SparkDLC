package dev.caecorthus.sparkdlc.client.mixin.round.mapcontrol;

import dev.caecorthus.sparkdlc.round.mapcontrol.MapControl;
import dev.doctor4t.wathe.client.gui.screen.MapVotingScreen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Shows a map an administrator closed ({@link MapControl#CLOSED_REASON}) as "closed by an administrator" in Wathe's
 * map vote screen, instead of Wathe's generic "unavailable".
 * 在 Wathe 的地图投票界面中把管理员关闭的地图（{@link MapControl#CLOSED_REASON}）显示为“已被管理员关闭”，
 * 而不是 Wathe 通用的“不可用”。
 */
@Mixin(value = MapVotingScreen.class, remap = false)
public abstract class MapVotingScreenMapControlMixin {
    @Inject(method = "parseUnavailableReason", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$closedMapReason(String reason, CallbackInfoReturnable<Text> cir) {
        if (MapControl.CLOSED_REASON.equals(reason)) {
            cir.setReturnValue(Text.translatableWithFallback(
                    "gui.sparkdlc.map_voting.unavailable.closed", "Closed by an admin"));
        } else if (MapControl.INCOMPLETE_REASON.equals(reason)) {
            cir.setReturnValue(Text.translatableWithFallback(
                    "gui.sparkdlc.map_voting.unavailable.incomplete", "Setup incomplete"));
        } else if (MapControl.FAILED_REASON.equals(reason)) {
            cir.setReturnValue(Text.translatableWithFallback(
                    "gui.sparkdlc.map_voting.unavailable.failed", "Could not be loaded"));
        } else if (MapControl.PREPARING_REASON.equals(reason)) {
            cir.setReturnValue(Text.translatableWithFallback(
                    "gui.sparkdlc.map_voting.unavailable.preparing", "Not ready yet"));
        } else if (MapControl.OLD_ROUNDS_REASON.equals(reason)) {
            cir.setReturnValue(Text.translatableWithFallback(
                    "gui.sparkdlc.map_voting.unavailable.old_rounds", "Not available in old rounds"));
        } else if (MapControl.RECENT_REASON.equals(reason)) {
            cir.setReturnValue(Text.translatableWithFallback(
                    "gui.sparkdlc.map_voting.unavailable.recent", "Played recently"));
        } else if (MapControl.NOT_DRAWN_REASON.equals(reason)) {
            cir.setReturnValue(Text.translatableWithFallback(
                    "gui.sparkdlc.map_voting.unavailable.not_drawn", "Not drawn this vote"));
        }
    }
}
