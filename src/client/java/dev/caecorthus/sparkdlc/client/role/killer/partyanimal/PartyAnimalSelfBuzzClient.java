package dev.caecorthus.sparkdlc.client.role.killer.partyanimal;

import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartyAnimalSelfBuzzPackets;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

/**
 * The Party Animal's half of the self voice change confirm (owner 2026-12-14): the server's ask opens a yes/no screen
 * (「确认对自己使用技能吗？」 是 / 否), only when no other screen is open: a screen may own a server session (a repair
 * screen cancels its repair when it is removed), so an ask that arrives over one is dropped, answered 否 at
 * once, and the press does nothing. 是 or 否/Escape sends the answer, which the server checks again, and
 * the screen closes. A dialog left open closes itself, unanswered, 30 s after it opened.
 * 派对狂对自己变声确认的客户端一侧（所有者 2026-12-14）：服务端的询问只在没有其他界面打开时打开“是 / 否”界面
 * （「确认对自己使用技能吗？」）：界面可能持有服务端会话（修理界面被移除时会取消修理），因此在其他界面上收到的询问会被丢弃并立即答复“否”，
 * 本次按键不产生任何效果。“是”或“否”/Esc 发送答复，服务端会再次检查，随后界面关闭。对话框打开 30 秒后若仍未答复，会自行关闭且不发送答复。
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
            if (client.currentScreen == null) {
                client.setScreen(new SelfBuzzScreen(client));
            } else if (ClientPlayNetworking.canSend(PartyAnimalSelfBuzzPackets.Confirm.ID)) {
                // A dropped ask is answered 否 at once, so the server's request does not block her next press.
                // 被丢弃的询问立即答复“否”，这样服务端的请求不会挡住她的下一次按键。
                ClientPlayNetworking.send(new PartyAnimalSelfBuzzPackets.Confirm(false));
            }
        });
    }

    private static final class SelfBuzzScreen extends ConfirmScreen {
        private static final long ANSWER_WINDOW_MS = PartyAnimalSelfBuzzPackets.ANSWER_WINDOW_TICKS * 50L;
        /** When the dialog opened, in wall-clock ms. / 对话框打开的时刻（实际毫秒）。 */
        private final long openedAt = Util.getMeasuringTimeMs();

        private SelfBuzzScreen(MinecraftClient client) {
            super(accepted -> {
                if (ClientPlayNetworking.canSend(PartyAnimalSelfBuzzPackets.Confirm.ID)) {
                    ClientPlayNetworking.send(new PartyAnimalSelfBuzzPackets.Confirm(accepted));
                }
                client.setScreen(null);
            }, Text.translatable("gui.sparkdlc.party_animal.self_buzz.question"),
                    Text.empty(),
                    Text.translatable("gui.sparkdlc.party_animal.self_buzz.yes"),
                    Text.translatable("gui.sparkdlc.party_animal.self_buzz.no"));
        }

        @Override
        public void tick() {
            super.tick();
            // The server forgets the question after its answer window, so the dialog closes then without an answer.
            // 服务端在答复时限后会忘记这次询问，因此对话框届时不作答复直接关闭。
            if (Util.getMeasuringTimeMs() - openedAt >= ANSWER_WINDOW_MS && client.currentScreen == this) {
                client.setScreen(null);
            }
        }

        @Override
        public boolean shouldPause() {
            return false;
        }
    }
}
