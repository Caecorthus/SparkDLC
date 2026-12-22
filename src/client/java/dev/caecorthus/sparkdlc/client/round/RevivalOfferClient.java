package dev.caecorthus.sparkdlc.client.round;

import dev.caecorthus.sparkdlc.round.revive.RevivalOfferPackets.Offer;
import dev.caecorthus.sparkdlc.round.revive.RevivalOfferPackets.Reply;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * The dead player's half of a revival offer: a confirm screen that sends one reply and returns to the screen it
 * replaced (Escape declines), closed again when the server withdraws that offer.
 * 复活邀请的死者一侧：确认界面只发送一次答复并回到被它替换的界面（Esc 即拒绝）；服务端撤回该邀请时再次关闭。
 */
public final class RevivalOfferClient {
    private static @Nullable RevivalScreen pending;

    private RevivalOfferClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Offer.ID, (offer, context) -> {
            if (!offer.open()) {
                close(context.client(), offer.token());
            } else if (pending == null || !pending.token.equals(offer.token())) {
                pending = new RevivalScreen(context.client(), offer.token());
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(RevivalOfferClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> pending = null);
    }

    // A container packet can replace or clear the screen without answering the offer.
    // 容器数据包可能顶掉或关闭界面，但不等于玩家已答复复活邀请。
    private static void tick(MinecraftClient client) {
        RevivalScreen screen = pending;
        if (screen == null || client.currentScreen == screen || client.player == null || client.world == null) {
            return;
        }
        if (client.currentScreen instanceof HandledScreen<?>) {
            client.player.closeHandledScreen();
        } else if (screen.shown && client.currentScreen != null) {
            return;
        }
        screen.previous = client.currentScreen;
        client.setScreen(screen);
        if (!screen.shown && client.currentScreen == screen) {
            screen.shown = true;
            client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.0F));
        }
    }

    private static boolean close(MinecraftClient client, UUID token) {
        RevivalScreen screen = pending;
        if (screen == null || !screen.token.equals(token)) {
            return false;
        }
        pending = null;
        if (client.currentScreen == screen) {
            client.setScreen(screen.previous);
        }
        return true;
    }

    private static final class RevivalScreen extends ConfirmScreen {
        private final UUID token;
        private @Nullable Screen previous;
        private boolean shown;

        private RevivalScreen(MinecraftClient client, UUID token) {
            super(accepted -> {
                if (RevivalOfferClient.close(client, token) && ClientPlayNetworking.canSend(Reply.ID)) {
                    ClientPlayNetworking.send(new Reply(token, accepted));
                }
            }, Text.translatable("message.sparkdlc.revive_offer.whisper"),
                    Text.translatable("message.sparkdlc.revive_offer.question"),
                    Text.translatable("message.sparkdlc.revive_offer.accept"),
                    Text.translatable("message.sparkdlc.revive_offer.decline"));
            this.token = token;
        }

        @Override
        public boolean shouldPause() {
            return false;
        }
    }
}
