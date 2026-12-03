package dev.caecorthus.sparkdlc.client.role.killer.dream;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.role.killer.dream.DreamMaskMusicS2CPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.sound.SoundCategory;
import org.jetbrains.annotations.Nullable;

/** Whole-round audience music independent of the listener's position or camera. / 全场配乐不依赖听众的位置和镜头。 */
public final class DreamMaskMusicClient {
    private static @Nullable SoundInstance music;

    private DreamMaskMusicClient() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(DreamMaskMusicS2CPacket.ID,
                (packet, context) -> setPlaying(context.client(), packet.playing()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> setPlaying(client, false));
    }

    private static void setPlaying(MinecraftClient client, boolean playing) {
        if (playing && music == null) {
            music = new PositionedSoundInstance(SparkDlcSounds.DREAM_MASK_MUSIC_ID, SoundCategory.MASTER,
                    1F, 1F, SoundInstance.createRandom(), false, 0, SoundInstance.AttenuationType.NONE, 0, 0, 0, true);
            client.getSoundManager().play(music);
        } else if (!playing && music != null) {
            client.getSoundManager().stop(music);
            music = null;
        }
    }
}
