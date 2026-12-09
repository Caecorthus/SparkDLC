package dev.caecorthus.sparkdlc.client.mixin.round.mapreset;

import dev.caecorthus.sparkdlc.client.round.mapreset.SlimeTransitionClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.DownloadingTerrainScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep vanilla's chunk-ready gate, replacing only this already-black transition's loading screen visuals. */
@Mixin(DownloadingTerrainScreen.class)
public abstract class SlimeDownloadingTerrainMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$continueOpaqueFade(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!SlimeTransitionClient.masksTerrainScreen()) return;
        context.fill(0, 0, context.getScaledWindowWidth(), context.getScaledWindowHeight(), 0xFF000000);
        ci.cancel();
    }
}
