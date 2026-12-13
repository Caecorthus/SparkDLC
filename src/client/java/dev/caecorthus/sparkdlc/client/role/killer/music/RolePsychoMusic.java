/*
 * Derived from StarRailExpress NoellesrolesClientAmbientSounds (the Nyan Cat ambience) at commit eaabe9d
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; the Nyan Cat track is CC BY-NC 4.0, see
 * THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.music;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.client.role.killer.dream.DreamMaskMusicClient;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.music.PsychoMusicTrack;
import dev.doctor4t.ratatouille.client.util.ambience.AmbienceUtil;
import dev.doctor4t.ratatouille.client.util.ambience.BackgroundAmbience;
import net.minecraft.client.network.ClientPlayerEntity;
import org.jetbrains.annotations.Nullable;

/** Ratatouille plays every matching ambience. The drone and both themes must use the same selection.
 * Ratatouille 会同时播放所有条件成立的环境音。低鸣和两种配乐共用一次选择规则。
 * Dream stays on its world packet ({@link DreamMaskMusicClient}, AMBIENT). / 巨幕仍由全场包控制（{@link DreamMaskMusicClient}，环境声道）。 */
public final class RolePsychoMusic {
    private static final int FADE_TICKS = 20;
    private static boolean registered;

    private RolePsychoMusic() {}

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        AmbienceUtil.registerBackgroundAmbience(new BackgroundAmbience(
                SparkDlcSounds.CAT_KILLER_PSYCHO_MUSIC,
                listener -> selected(listener) == PsychoMusicTrack.CAT_KILLER, FADE_TICKS));
        AmbienceUtil.registerBackgroundAmbience(new BackgroundAmbience(
                SparkDlcSounds.REMILIA_PSYCHO_MUSIC,
                listener -> selected(listener) == PsychoMusicTrack.REMILIA, FADE_TICKS));
    }

    public static boolean replacesDrone(@Nullable ClientPlayerEntity listener) {
        return selected(listener) != PsychoMusicTrack.NONE;
    }

    private static PsychoMusicTrack selected(@Nullable ClientPlayerEntity listener) {
        if (listener == null || !SparkDlcServerConnection.isConfirmedServer()) return PsychoMusicTrack.NONE;
        return PsychoMusicTrack.select(listener.getWorld(), DreamMaskMusicClient.playing());
    }
}
