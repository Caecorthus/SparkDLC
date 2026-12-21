package dev.caecorthus.sparkdlc.client.hud.rolecard;

import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.sound.EventSoundGroup;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundInstanceListener;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.sound.SoundCategory;

import java.util.ArrayList;
import java.util.List;

/** The sound listener is notified even when the master gate drops the cue; check the source too.
 * 即使主音量为零导致声音被丢弃，监听器也会收到通知，因此还要检查声源。 */
public final class BoardingAudioCheck {
    private BoardingAudioCheck() {
    }

    public static void run(MinecraftClient client) {
        SoundManager sounds = client.getSoundManager();
        if (sounds.getSoundDevices().isEmpty()
                || SparkDLCClient.configManager().config().effectiveEventSoundVolume(EventSoundGroup.ROUND_MUSIC) == 0) {
            return;
        }
        float master = client.options.getSoundVolume(SoundCategory.MASTER);
        List<SoundInstance> cues = new ArrayList<>();
        SoundInstanceListener listener = (sound, set, range) -> cues.add(sound);
        sounds.registerListener(listener);
        try {
            sounds.updateSoundVolume(SoundCategory.MASTER, 0);
            BoardingAudio.tick(sounds, master, PlatformRoute.GATE, 0);
            if (cues.isEmpty() || sounds.isPlaying(cues.getFirst()) != (master > 0)) {
                throw new IllegalStateException("Boarding entrance did not respect the player's master during blackout");
            }
        } finally {
            sounds.unregisterListener(listener);
            BoardingAudio.stop(sounds);
            sounds.updateSoundVolume(SoundCategory.MASTER, master);
        }
    }
}
