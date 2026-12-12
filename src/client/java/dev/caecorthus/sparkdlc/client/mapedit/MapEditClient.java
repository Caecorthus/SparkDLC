package dev.caecorthus.sparkdlc.client.mapedit;

import dev.caecorthus.sparkdlc.mapedit.net.MapEditClosedS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditDiscardResultS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditLobbyS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditMapListS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditStateS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditWorkspaceS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.OpenMapEditorS2CPacket;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.world.World;
import org.lwjgl.glfw.GLFW;

/** Authorized tool mode survives folding; the panel, preview and editing session have separate lifetimes. */
public final class MapEditClient {
    private static KeyBinding finishPickKey, drawerKey;
    private static final String KEY = "screen.sparkdlc.mapedit.";
    private MapEditClient() { }

    public static void register() {
        MapTaskPointClient.register();
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(client ->
                MapEditIcons.warmup(client.getWindow().getScaleFactor() / MapEditDrawContext.guiZoom()));
        ClientPlayNetworking.registerGlobalReceiver(OpenMapEditorS2CPacket.ID, (packet, context) -> context.client().execute(() -> {
            if (!SparkDlcServerConnection.isConfirmedServer()) return;
            MapEditClientState.acceptToolCommand(packet);
            if (MapEditClientState.toolsActive() && !MapEditClientState.toolsOffPending()) {
                openDrawer(context.client());
                MapEditClientState.sendRefresh();
            }
        }));
        ClientPlayNetworking.registerGlobalReceiver(MapEditMapListS2CPacket.ID, (packet, context) -> context.client().execute(() -> {
            if (SparkDlcServerConnection.isConfirmedServer()) MapEditClientState.acceptMapList(packet);
        }));
        ClientPlayNetworking.registerGlobalReceiver(MapEditStateS2CPacket.ID, (packet, context) -> context.client().execute(() -> {
            if (SparkDlcServerConnection.isConfirmedServer()) MapEditClientState.acceptState(packet);
        }));
        ClientPlayNetworking.registerGlobalReceiver(MapEditLobbyS2CPacket.ID, (packet, context) -> context.client().execute(() -> {
            if (SparkDlcServerConnection.isConfirmedServer()) MapEditClientState.acceptLobby(packet);
        }));
        ClientPlayNetworking.registerGlobalReceiver(MapEditClosedS2CPacket.ID, (packet, context) -> context.client().execute(() -> {
            if (SparkDlcServerConnection.isConfirmedServer()) MapEditClientState.acceptClosed(packet);
        }));
        ClientPlayNetworking.registerGlobalReceiver(MapEditDiscardResultS2CPacket.ID, (packet, context) -> context.client().execute(() -> {
            if (SparkDlcServerConnection.isConfirmedServer()) MapEditClientState.acceptDiscardResult(packet);
        }));
        ClientPlayNetworking.registerGlobalReceiver(MapEditWorkspaceS2CPacket.ID, (packet, context) -> context.client().execute(() -> {
            if (SparkDlcServerConnection.isConfirmedServer()) MapEditClientState.acceptWorkspace(packet);
        }));
        ClientPlayNetworking.registerGlobalReceiver(dev.caecorthus.sparkdlc.mapedit.net.MapEditMaintenanceS2CPacket.ID, (packet, context) -> context.client().execute(() -> {
            if (SparkDlcServerConnection.isConfirmedServer()) MapEditClientState.acceptMaintenance(packet);
        }));
        // Enter by default: V is Simple Voice Chat's own default (its voice chat menu), and an editor who finished
        // a pick would have opened that menu with the same press. The hint always shows the key actually bound.
        // 默认 Enter：V 是 Simple Voice Chat 自己的默认键（语音菜单），完成拾取的编辑者会用同一次按键把那个菜单打开。
        // 提示始终显示实际绑定的按键。
        finishPickKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.sparkdlc.mapedit_finish_pick",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_ENTER, "category.wathe.keybinds"));
        drawerKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.sparkdlc.mapedit_drawer",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F7, "category.wathe.keybinds"));
        ClientTickEvents.END_CLIENT_TICK.register(MapEditClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            MapEditClientState.reset(); MapEditScreen.clearView(); MapEditWorldRenderer.clearCache();
        });
        MapEditWorldRenderer.register();
        MapEnvironmentAmbience.register();
        HudRenderCallback.EVENT.register((draw, ticks) -> {
            if (MinecraftClient.getInstance().currentScreen == null) MapEditWorldRenderer.renderLabels(draw);
            if (finishPickKey != null) MapEditPicking.renderHint(draw, finishPickKey.getBoundKeyLocalizedText());
            renderToolbar(draw);
        });
    }

    public static boolean drawerKeyMatches(int key, int scanCode) {
        return drawerKey != null && drawerKey.matchesKey(key, scanCode);
    }

    public static void openDrawer(MinecraftClient client) {
        if (!MapEditClientState.toolsActive()) return;
        MapEditClientState.disarmPick();
        MapEditClientState.setDrawerWanted(true);
        client.setScreen(MapEditScreen.reopen());
    }

    private static void tick(MinecraftClient client) {
        MapEditClientState.checkRound(client);
        MapEditClientState.checkPickWorld(client);
        MapEditClientState.resumeAfterTransfer(client);
        if (SparkDlcServerConnection.isConfirmedServer() && (MapEditClientState.hasSession() || MapEditClientState.opening())
                && client.currentScreen instanceof dev.doctor4t.wathe.client.gui.screen.MapVotingScreen) {
            // A vote may have opened before the asynchronous edit membership arrived.
            if (MapEditClientState.drawerWanted()) openDrawer(client);
            else client.setScreen(null);
        }
        if (drawerKey != null) while (drawerKey.wasPressed()) {
            if (!MapEditClientState.toolsActive() || !SparkDlcServerConnection.isConfirmedServer()) continue;
            if (client.currentScreen instanceof MapEditScreen screen) screen.close();
            else if (client.currentScreen == null) openDrawer(client);
        }
        if (finishPickKey == null) return;
        boolean pressed = false;
        while (finishPickKey.wasPressed()) pressed = true;
        if (!pressed || !MapEditPicking.armed() || client.currentScreen != null) return;
        if (client.player == null) { MapEditClientState.disarmPick(); return; }
        MapEditPicking.onFinishKey(client);
    }

    private static void renderToolbar(DrawContext draw) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!MapEditClientState.toolsActive() || client.world == null || client.player == null
                || client.currentScreen != null || MapEditPicking.armed() || drawerKey == null) return;
        double zoom = MapEditDrawContext.guiZoom();
        int canvasWidth = (int) Math.ceil(draw.getScaledWindowWidth() * zoom);
        if (zoom != 1) draw = new MapEditDrawContext(draw, zoom);
        int w = Math.min(244, Math.max(140, canvasWidth / 3));
        int x = canvasWidth - w - 8, y = 10;
        MapEditSurface.fill(draw, x, y, w, 38, 3, 0xFF161616);
        MapEditSurface.stroke(draw, x, y, w, 38, 3, 0xFF333333);
        MapEditIcons.draw(draw, MapEditIcons.Icon.MAP, x + 6, y + 5, 10, 0xFFC5A244);
        String name = MapEditClientState.hasSession() ? MapEditClientState.sessionDisplayName()
                : client.world.getRegistryKey() == World.OVERWORLD ? Text.translatable(KEY + "drawer.lobby_context").getString()
                : client.world.getRegistryKey().getValue().toString();
        draw.drawText(client.textRenderer, client.textRenderer.trimToWidth(name, w - 27), x + 21, y + 6, 0xFFECEAE4, false);
        Text status = MapEditClientState.closing() ? Text.translatable(KEY + "drawer.returning")
                : MapEditClientState.opening() ? Text.translatable(KEY + "workbench.loading")
                : MapEditClientState.resetPending() || MapEditClientState.workspaceResetting()
                    ? Text.translatable(KEY + "reset.pending")
                : Text.translatable(KEY + "drawer.mini", drawerKey.getBoundKeyLocalizedText(),
                        Text.translatable(KEY + (MapEditClientState.previewEnabled() ? "drawer.preview_on" : "drawer.preview_off")),
                        Text.translatable(KEY + (MapEditClientState.dirty() || MapEditClientState.lobbyDirty() ? "drawer.unsaved" : "drawer.synced")));
        draw.drawText(client.textRenderer, client.textRenderer.trimToWidth(status.getString(), w - 12), x + 6, y + 23, 0xFFA19F97, false);
    }
}
