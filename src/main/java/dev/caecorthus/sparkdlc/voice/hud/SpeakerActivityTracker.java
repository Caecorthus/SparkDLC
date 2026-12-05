package dev.caecorthus.sparkdlc.voice.hud;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Joins authorised channel identities with recent decoded audio; a roster alone never makes a HUD row.
 * 把服务端授权的频道身份与最近实际解码的音频对应起来；仅有名单绝不会生成列表行。
 */
public final class SpeakerActivityTracker {
    private static final long AUDIO_LIFETIME_MS = 300;
    private static final long ROSTER_LIFETIME_MS = 1500;
    private static final int MAX_AUDIO_CHANNELS = 128;
    private final ConcurrentHashMap<UUID, Stamped> audio = new ConcurrentHashMap<>();
    private final Map<UUID, SpeakerActivityPayload.Entry> authorized = new HashMap<>();
    private volatile boolean enabled = true;
    private volatile int generation;
    private long rosterUntil;

    public record Audio(UUID channel, UUID entity, byte kind, float distance, double x, double y, double z,
                        float level, long heardAt) { }
    public record Match(SpeakerActivityPayload.Entry entry, Audio audio) { }
    private record Stamped(Audio audio, int generation) { }

    /** Client thread only. */
    public void authorize(List<SpeakerActivityPayload.Entry> entries, long now) {
        authorized.clear();
        if (!enabled) return;
        for (var entry : entries) authorized.put(entry.channel(), entry);
        rosterUntil = now + ROSTER_LIFETIME_MS;
    }

    /** Audio thread: immutable observations only, with no world or rendering access. */
    public void heard(Audio sample) {
        int epoch = generation;
        if (!enabled || sample == null || sample.channel() == null || !Float.isFinite(sample.level())
                || sample.level() < 0.002f || !Float.isFinite(sample.distance()) || sample.distance() < 0
                || !Double.isFinite(sample.x()) || !Double.isFinite(sample.y()) || !Double.isFinite(sample.z())) return;
        if (audio.size() >= MAX_AUDIO_CHANNELS && !audio.containsKey(sample.channel())) return;
        audio.put(sample.channel(), new Stamped(sample, epoch));
    }

    /** Client thread. Caller applies current geometry and presentation permissions before drawing any candidate. */
    public List<Match> current(long now) {
        audio.entrySet().removeIf(entry -> now - entry.getValue().audio().heardAt() > AUDIO_LIFETIME_MS);
        if (!enabled || now > rosterUntil) return List.of();
        List<Match> matches = new ArrayList<>();
        for (var entry : authorized.values()) {
            Stamped stamped = audio.get(entry.channel());
            if (stamped == null || stamped.generation() != generation) continue;
            Audio heard = stamped.audio();
            if (heard.heardAt() > now || heard.kind() != entry.kind()) continue;
            if (entry.kind() == SpeakerActivityPayload.PROXIMITY && !entry.speaker().equals(heard.entity())) continue;
            matches.add(new Match(entry, heard));
        }
        return matches;
    }

    public boolean enabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        if (this.enabled == enabled) return;
        this.enabled = enabled;
        clear();
    }

    public void clear() {
        generation++;
        authorized.clear();
        audio.clear();
        rosterUntil = 0;
    }
}
