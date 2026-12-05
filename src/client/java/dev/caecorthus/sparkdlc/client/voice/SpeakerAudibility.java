package dev.caecorthus.sparkdlc.client.voice;

import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.EXTThreadLocalContext;

/**
 * Read-only bridge from the sound thread's final OpenAL settings to the speaking HUD.
 * 把声音线程上最终的 OpenAL 设置只读地交给说话玩家列表。
 */
public final class SpeakerAudibility {
    private static final boolean PHYSICS_PRESENT = FabricLoader.getInstance().isModLoaded("sound_physics_remastered");
    private static final SpeakerAudibilityState STATE = new SpeakerAudibilityState();

    private SpeakerAudibility() { }

    /** Invoked after Sound Physics applied exactly these direct-filter values to the source. */
    public static void recordEnvironment(int source, float highFrequencyGain, float gain) {
        STATE.recordFilter(context(), source, highFrequencyGain, gain, now());
    }

    /** Sound thread only: sample gain after SVC has configured the source and SPR has evaluated its environment. */
    public static boolean played(UUID channel, int source, float gain, boolean spatial) {
        long now = now();
        STATE.recordPlayback(channel, context(), source, gain, spatial && PHYSICS_PRESENT, now);
        return STATE.canIdentify(channel, now);
    }

    /** Render/client thread: no OpenAL calls; attenuation changes also invalidate pending exit animations. */
    public static boolean canIdentify(UUID channel) {
        return STATE.canIdentify(channel, now());
    }

    public static void clear() {
        STATE.clear();
    }

    private static long context() {
        long threadContext = EXTThreadLocalContext.alcGetThreadContext();
        return threadContext != 0 ? threadContext : ALC10.alcGetCurrentContext();
    }

    private static long now() {
        return System.nanoTime() / 1_000_000;
    }
}
