package dev.caecorthus.sparkdlc.client.gamemode.rainvillage;

import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillagePhaseService;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRoundComponent;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageSkipVoteC2SPacket;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

/**
 * The client half of the Rain-Prayer Village mode (owner 2026-12-15): the key that votes to leave the surface world
 * early, and what shows the objectives ({@link RainVillageRiteHud}, {@link RainVillageRiteMarkers}). Wathe keeps the
 * chat and command keys from living players, so a vote has to be a key; the server's action bar names it and counts the
 * votes ({@link RainVillagePhaseService}).
 * 祈雨村模式的客户端部分（所有者 2026-12-15）：投票提前离开表世界的按键，以及目标的显示（{@link RainVillageRiteHud}、
 * {@link RainVillageRiteMarkers}）。Wathe 会压制存活玩家的聊天与命令键，因此投票只能用按键；服务端的动作栏会显示该按键并统计票数
 * （{@link RainVillagePhaseService}）。
 */
public final class RainVillageClient {
    private static KeyBinding skipKey;

    private RainVillageClient() {
    }

    public static void register() {
        skipKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(RainVillagePhaseService.SKIP_KEY,
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, "category.wathe.keybinds"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (skipKey.wasPressed()) {
                if (client.world != null && RainVillageRoundComponent.KEY.get(client.world).onSurface()
                        && ClientPlayNetworking.canSend(RainVillageSkipVoteC2SPacket.ID)) {
                    ClientPlayNetworking.send(new RainVillageSkipVoteC2SPacket());
                }
            }
        });
        HudRenderCallback.EVENT.register((context, tickCounter) -> RainVillageRiteHud.render(context));
        WorldRenderEvents.LAST.register(RainVillageRiteMarkers::render);
    }
}
