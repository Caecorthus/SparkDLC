package dev.caecorthus.sparkdlc.client.mixin.round.mapcontrol;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.round.mapcontrol.MapControl;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import dev.doctor4t.wathe.client.gui.screen.MapVotingScreen;
import java.util.List;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hide private entries from older vote snapshots too. / 旧投票快照中的非公开条目也隐藏。 */
@Mixin(value = MapVotingScreen.class, remap = false)
public abstract class MapVotingScreenMapControlMixin {
    @ModifyExpressionValue(method = "renderVotingCards", at = @At(value = "INVOKE",
            target = "Ldev/doctor4t/wathe/cca/MapVotingComponent;getUnavailableMaps()Ljava/util/List;"))
    private List<MapVotingComponent.UnavailableMapEntry> sparkdlc$publicMaps(List<MapVotingComponent.UnavailableMapEntry> maps) {
        for (var entry : maps) {
            if (MapControl.privateReason(entry.reason())) {
                return maps.stream().filter(map -> !MapControl.privateReason(map.reason())).toList();
            }
        }
        return maps;
    }

    @Inject(method = "parseUnavailableReason", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$unavailableReason(String reason, CallbackInfoReturnable<Text> cir) {
        if (MapControl.FAILED_REASON.equals(reason)) {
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
