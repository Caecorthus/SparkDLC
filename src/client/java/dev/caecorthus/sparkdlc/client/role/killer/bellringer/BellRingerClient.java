package dev.caecorthus.sparkdlc.client.role.killer.bellringer;

import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellEchoPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.bellringer.TollBellGlint;
import dev.caecorthus.sparkdlc.role.killer.bellringer.PlacedBell;
import dev.caecorthus.sparkdlc.role.killer.bellringer.PlacedBellWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.client.network.ClientPlayerEntity;

/**
 * Registers only Bell-Ringer-owned client presentation: the bell glint supplier and the heard hint HUD.
 * Never touches the {@code gui.sparkdlc.skills} inventory panel.
 * 只注册敲钟人自有的客户端展示：钟的光效提供器与“听到钟声”提示 HUD；从不触及 {@code gui.sparkdlc.skills} 背包面板。
 */
public final class BellRingerClient {
    private static void registerLowSanityOutline() {
        dev.doctor4t.wathe.api.event.GetInstinctHighlight.EVENT.register(target -> {
            var viewer = net.minecraft.client.MinecraftClient.getInstance().player;
            if (viewer == null || !(target instanceof net.minecraft.entity.player.PlayerEntity)
                    || !dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerRules.isBellRinger(
                        dev.doctor4t.wathe.cca.GameWorldComponent.KEY.get(viewer.getWorld()).getRole(viewer))
                    || !dev.caecorthus.sparkdlc.role.killer.bellringer.BellEchoPlayerComponent.KEY.get(viewer)
                            .highlightsLowSanity(target.getUuid())) {
                return null;
            }
            return dev.doctor4t.wathe.api.event.GetInstinctHighlight.HighlightResult.withKeybind(0xC57AE6,
                    dev.doctor4t.wathe.api.event.GetInstinctHighlight.HighlightResult.PRIORITY_DEFAULT + 1);
        });
    }

    private static boolean initialized;

    private BellRingerClient() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        registerLowSanityOutline();
        // Reads only the local owner's synced flag; other viewers never receive it. / 只读取本地拥有者的同步标记，其他观察者永远收不到。
        TollBellGlint.install(BellRingerClient::isLocalTollReady);
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            if (SparkDlcServerConnection.isConfirmedServer()) {
                BellEchoHintHud.render(context, tickCounter);
                renderPlacedBellHint(context);
            }
        });
    }

    private static void renderPlacedBellHint(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null || client.player.isSpectator()
                || client.options.hudHidden || client.currentScreen != null
                || !GameFunctions.isPlayerPlayingAndAlive(client.player)
                || WatheClient.trainComponent == null || !WatheClient.trainComponent.hasHud()
                || !(client.crosshairTarget instanceof BlockHitResult hit)
                || !PlacedBellWorldComponent.KEY.get(client.world).containsClientPosition(hit.getBlockPos())
                || !client.world.getBlockState(hit.getBlockPos()).isOf(Blocks.BELL)) return;
        Text message = Text.translatable("hud.sparkdlc.placed_bell.ring",
                client.options.useKey.getBoundKeyLocalizedText(), PlacedBell.RING_COST);
        context.drawCenteredTextWithShadow(client.textRenderer, message, context.getScaledWindowWidth() / 2,
                context.getScaledWindowHeight() / 2 + 13, 0xFFFFFFFF);
    }

    private static boolean isLocalTollReady() {
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            return false;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        return player != null && client.world != null && BellEchoPlayerComponent.KEY.get(player).tollReady();
    }
}
