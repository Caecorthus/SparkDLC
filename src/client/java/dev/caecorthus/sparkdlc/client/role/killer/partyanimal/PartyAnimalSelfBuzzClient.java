package dev.caecorthus.sparkdlc.client.role.killer.partyanimal;

import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartyAnimalSelfBuzzPackets;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * The Party Animal's half of the self voice change confirm (owner 2026-12-14): the server's ask opens a yes/no screen
 * (「确认对自己使用技能吗？」 是 / 否). 是 sends the confirm, which the server checks again; 否, Escape or closing sends
 * nothing. Either way the screen returns to the one it replaced. Same shape as the revival offer's screen.
 * 派对狂对自己变声确认的客户端一侧（所有者 2026-12-14）：服务端的询问打开“是 / 否”界面（「确认对自己使用技能吗？」）。
 * “是”发送确认，服务端会再次检查；“否”、Esc 或关闭不发送任何东西。两种情况都回到被替换的界面。与复活邀请界面同形。
 */
public final class PartyAnimalSelfBuzzClient {
    private static boolean registered;

    private PartyAnimalSelfBuzzClient() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientPlayNetworking.registerGlobalReceiver(PartyAnimalSelfBuzzPackets.Ask.ID, (payload, context) -> {
            MinecraftClient client = context.client();
            if (!(client.currentScreen instanceof SelfBuzzScreen)) {
                client.setScreen(new SelfBuzzScreen(client, client.currentScreen));
            }
        });
    }

    private static final class SelfBuzzScreen extends ConfirmScreen {
        private SelfBuzzScreen(MinecraftClient client, Screen previous) {
            super(accepted -> {
                if (accepted && ClientPlayNetworking.canSend(PartyAnimalSelfBuzzPackets.Confirm.ID)) {
                    ClientPlayNetworking.send(new PartyAnimalSelfBuzzPackets.Confirm());
                }
                client.setScreen(previous);
            }, Text.translatable("gui.sparkdlc.party_animal.self_buzz.question"),
                    Text.empty(),
                    Text.translatable("gui.sparkdlc.party_animal.self_buzz.yes"),
                    Text.translatable("gui.sparkdlc.party_animal.self_buzz.no"));
        }

        @Override
        public boolean shouldPause() {
            return false;
        }
    }
}
