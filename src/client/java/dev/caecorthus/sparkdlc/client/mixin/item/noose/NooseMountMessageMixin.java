package dev.caecorthus.sparkdlc.client.mixin.item.noose;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.caecorthus.sparkdlc.item.noose.NooseEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.util.NarratorManager;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Vanilla greets a new rider with "Press Shift to dismount" (overlay and narration, {@code mount.onboard}) in
 * {@code onEntityPassengersSet}, right after the local player starts riding. A hanged player cannot get off a Noose,
 * so neither is shown when the local player's new vehicle is a {@link NooseEntity}. {@code @WrapWithCondition} applies
 * after the Partygoer's {@code @ModifyArg} on the same overlay call ({@code PartygoerGrabbedMessageMixin}), and a
 * player is never both carried and hanged, so the two never decide the same message.
 * 原版在 {@code onEntityPassengersSet} 中、本地玩家开始骑乘后立即提示“按 Shift 下来”（叠加信息与旁白，{@code mount.onboard}）。
 * 被吊起的玩家无法离开套绳，因此本地玩家的新载具是 {@link NooseEntity} 时两者都不显示。{@code @WrapWithCondition} 在派对客对
 * 同一叠加信息调用的 {@code @ModifyArg}（{@code PartygoerGrabbedMessageMixin}）之后应用；玩家不会同时被抱着又被吊着，两者从不
 * 决定同一条信息。
 */
@Mixin(ClientPlayNetworkHandler.class)
public abstract class NooseMountMessageMixin {
    @WrapWithCondition(
            method = "onEntityPassengersSet",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/hud/InGameHud;setOverlayMessage(Lnet/minecraft/text/Text;Z)V")
    )
    private boolean sparkdlc$noDismountHintOnNoose(InGameHud hud, Text message, boolean tinted) {
        return !sparkdlc$mountedNoose();
    }

    @WrapWithCondition(
            method = "onEntityPassengersSet",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/NarratorManager;narrate(Lnet/minecraft/text/Text;)V")
    )
    private boolean sparkdlc$noDismountNarrationOnNoose(NarratorManager narrator, Text message) {
        return !sparkdlc$mountedNoose();
    }

    private static boolean sparkdlc$mountedNoose() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.player != null && client.player.getVehicle() instanceof NooseEntity;
    }
}
