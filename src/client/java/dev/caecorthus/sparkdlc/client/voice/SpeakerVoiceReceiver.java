package dev.caecorthus.sparkdlc.client.voice;

import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.OpenALSoundEvent;
import de.maxhenkel.voicechat.api.events.ClientVoicechatConnectionEvent;
import de.maxhenkel.voicechat.api.events.DestroyOpenALContextEvent;
import dev.caecorthus.sparkdlc.client.hud.voice.SpeakerHudClient;
import dev.caecorthus.sparkdlc.voice.hud.SpeakerActivityPayload;
import dev.caecorthus.sparkdlc.voice.hud.SpeakerActivityTracker;
import java.util.UUID;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.lwjgl.openal.AL10;

/**
 * Observes decoded incoming audio after the existing effects. Never changes PCM, playback, volume or routing.
 * 在现有效果之后观察解码后的传入音频。从不改变 PCM、播放、音量或路由。
 */
public final class SpeakerVoiceReceiver {
    private static final Map<UUID, SpeakerActivityTracker.Audio> PENDING = new ConcurrentHashMap<>();

    private SpeakerVoiceReceiver() { }

    public static void register(EventRegistration registration) {
        registration.registerEvent(ClientReceiveSoundEvent.EntitySound.class, SpeakerVoiceReceiver::heard, Integer.MIN_VALUE);
        registration.registerEvent(ClientReceiveSoundEvent.LocationalSound.class, SpeakerVoiceReceiver::heard, Integer.MIN_VALUE);
        registration.registerEvent(ClientReceiveSoundEvent.StaticSound.class, SpeakerVoiceReceiver::heard, Integer.MIN_VALUE);
        registration.registerEvent(OpenALSoundEvent.Post.class, SpeakerVoiceReceiver::played, Integer.MIN_VALUE);
        registration.registerEvent(ClientVoicechatConnectionEvent.class, event -> clear());
        registration.registerEvent(DestroyOpenALContextEvent.class, event -> clear());
    }

    private static void heard(ClientReceiveSoundEvent event) {
        if (event.isCancelled() || event.getVoicechat().isDisabled() || event.getVoicechat().isDisconnected()
                || event.getVoicechat().getClientConfig().getDouble("voice_chat_volume", 1) <= 0) return;
        short[] samples = event.getRawAudio();
        if (samples == null || samples.length == 0) return;
        double energy = 0;
        for (short sample : samples) energy += (double) sample * sample;
        float level = (float) (Math.sqrt(energy / samples.length) / 32768.0);
        if (level < 0.002f) return;
        UUID entity = null;
        byte kind = SpeakerActivityPayload.GROUP;
        float distance = 0;
        double x = 0, y = 0, z = 0;
        if (event instanceof ClientReceiveSoundEvent.EntitySound sound) {
            entity = sound.getEntityId();
            kind = SpeakerActivityPayload.PROXIMITY;
            distance = sound.getDistance();
        } else if (event instanceof ClientReceiveSoundEvent.LocationalSound sound) {
            if (sound.getPosition() == null) return;
            kind = SpeakerActivityPayload.RADIO;
            distance = sound.getDistance();
            x = sound.getPosition().getX();
            y = sound.getPosition().getY();
            z = sound.getPosition().getZ();
        }
        if (PENDING.size() >= 128 && !PENDING.containsKey(event.getId())) return;
        PENDING.put(event.getId(), new SpeakerActivityTracker.Audio(event.getId(), entity, kind,
                distance, x, y, z, level, System.nanoTime() / 1_000_000));
    }

    private static void played(OpenALSoundEvent.Post event) {
        UUID channel = event.getChannelId();
        SpeakerActivityTracker.Audio audio = channel == null ? null : PENDING.remove(channel);
        if (audio == null || event.getSource() <= 0
                || (audio.kind() == SpeakerActivityPayload.GROUP) != (event.getPosition() == null)) return;
        long now = System.nanoTime() / 1_000_000;
        if (now < audio.heardAt() || now - audio.heardAt() > 150) return;
        // This event runs with SVC's OpenAL context current. The source already carries its player/category volume
        // and Sound Physics has applied the same obstruction filter the listener actually hears.
        float gain = AL10.alGetSourcef(event.getSource(), AL10.AL_GAIN);
        if (audio.level() * gain < 0.002f) gain = 0;
        if (SpeakerAudibility.played(channel, event.getSource(), gain, event.getPosition() != null)) {
            SpeakerHudClient.acceptAudio(audio);
        }
    }

    private static void clear() {
        PENDING.clear();
        SpeakerAudibility.clear();
    }
}
