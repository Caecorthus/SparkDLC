package dev.caecorthus.sparkdlc.client.mixin.mapedit;

import dev.caecorthus.sparkdlc.client.mapedit.MapEditScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps chat, hotbar and round HUD out of the workbench; closing it restores the normal HUD. */
@Mixin(value = InGameHud.class, priority = 1100)
public abstract class MapEditWorkbenchHudMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$workbenchOwnsItsChrome(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        if (MinecraftClient.getInstance().currentScreen instanceof MapEditScreen) ci.cancel();
    }
}
