package dev.caecorthus.sparkdlc.client.voice;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Immutable OpenAL observations, consumed on the render thread without accessing the sound context there.
 * 不可变的 OpenAL 观察结果，在渲染线程上读取，且不在那里访问声音上下文。
 */
public final class SpeakerAudibilityState {
    // Speech itself expires after 300ms in the tracker; keep its acoustic permission through the 220ms exit fade.
    private static final long PLAYBACK_MS = 650;
    private static final long ENVIRONMENT_MS = 2000;
    private static final float MIN_GAIN = 0.02f;
    private static final float MIN_HIGH_FREQUENCY_GAIN = 0.1f;
    private final Map<Source, Filter> filters = new ConcurrentHashMap<>();
    private final Map<UUID, Playback> channels = new ConcurrentHashMap<>();

    private record Source(long context, int id) { }
    private record Filter(float highFrequencyGain, float gain, long at) { }
    private record Playback(Source source, float gain, boolean physicsRequired, long at) { }

    public void recordFilter(long context, int source, float highFrequencyGain, float gain, long now) {
        if (source <= 0) return;
        if (filters.size() >= 512) filters.entrySet().removeIf(entry -> now - entry.getValue().at() > ENVIRONMENT_MS);
        Source key = new Source(context, source);
        if (filters.size() >= 512 && !filters.containsKey(key)) return;
        filters.put(key, new Filter(highFrequencyGain, gain, now));
    }

    public void recordPlayback(UUID channel, long context, int source, float gain,
                               boolean physicsRequired, long now) {
        if (channel == null) return;
        if (channels.size() >= 128) channels.entrySet().removeIf(entry -> now - entry.getValue().at() > PLAYBACK_MS);
        if (channels.size() >= 128 && !channels.containsKey(channel)) return;
        channels.put(channel, new Playback(new Source(context, source), gain, physicsRequired, now));
    }

    public boolean canIdentify(UUID channel, long now) {
        Playback playback = channel == null ? null : channels.get(channel);
        if (playback == null || playback.source().id() <= 0 || !recent(playback.at(), now, PLAYBACK_MS)
                || !Float.isFinite(playback.gain()) || playback.gain() < MIN_GAIN) return false;
        if (!playback.physicsRequired()) return true;
        Filter filter = filters.get(playback.source());
        return filter != null && recent(filter.at(), now, ENVIRONMENT_MS)
                && Float.isFinite(filter.highFrequencyGain()) && filter.highFrequencyGain() >= MIN_HIGH_FREQUENCY_GAIN
                && Float.isFinite(filter.gain()) && filter.gain() * playback.gain() >= MIN_GAIN;
    }

    public void clear() {
        channels.clear();
        filters.clear();
    }

    private static boolean recent(long at, long now, long lifetime) {
        return now >= at && now - at <= lifetime;
    }
}
