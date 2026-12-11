/*
 * Derived from StarRailExpress RivalBladesMusic at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The duel music (owner decision 7, spec §7.10): while the local player is a living DUELING duellist, Supplementaries'
 * {@code supplementaries:music_disc.heave_ho} loops on the PLAYERS channel at 0.75, relative to the listener and never
 * fading with distance, so only the two duellists hear it; vanilla's random music waits meanwhile
 * ({@code RivalBladesMusicTrackerMixin}). The track plays only when the sound id is known to the client (the sound
 * registry, or a sounds.json entry of a loaded resource pack) and is silently skipped otherwise: no mod check.
 * 决斗音乐（所有者决定 7，规格 §7.10）：本地玩家是存活且在决斗中的决斗者时，Supplementaries 的
 * {@code supplementaries:music_disc.heave_ho} 在“玩家”声道以 0.75 音量循环播放，相对听者、不随距离衰减，因此只有两名决斗者能听到；
 * 期间原版随机音乐暂停（{@code RivalBladesMusicTrackerMixin}）。只有客户端知道该音效 id（音效注册表，或已加载资源包 sounds.json 中的
 * 条目）时才播放，否则静默跳过：不检查模组是否加载。
 */
public final class RivalBladesMusic {
    public static final Identifier TRACK = Identifier.of("supplementaries", "music_disc.heave_ho");
    private static final float VOLUME = 0.75F;

    private static @Nullable SoundInstance current;

    private RivalBladesMusic() {
    }

    /**
     * Whether vanilla's random music waits: the duel music is on. / 原版随机音乐是否等待：决斗音乐已开启。
     */
    public static boolean suppressesVanillaMusic() {
        return current != null;
    }

    static void tick(MinecraftClient client) {
        SoundEvent event = shouldPlay(client) ? track(client) : null;
        if (event == null) {
            stop(client);
            return;
        }
        SoundInstance sound = current;
        // A resource reload drops playing sounds; start a fresh loop then. / 资源重载会丢弃正在播放的声音；届时重新开始循环。
        if (sound != null && client.getSoundManager().isPlaying(sound)) {
            return;
        }
        DuelMusic music = new DuelMusic(event);
        current = music;
        client.getSoundManager().play(music);
    }

    static void stop(MinecraftClient client) {
        SoundInstance sound = current;
        current = null;
        if (sound != null) {
            client.getSoundManager().stop(sound);
        }
    }

    private static boolean shouldPlay(MinecraftClient client) {
        return client.player != null && client.world != null && RivalDuelWorldComponent.isDueling(client.player)
                && SparkDlcServerConnection.isConfirmedServer()
                && GameFunctions.isPlayerPlayingAndAlive(client.player);
    }

    private static @Nullable SoundEvent track(MinecraftClient client) {
        SoundEvent registered = Registries.SOUND_EVENT.get(TRACK);
        if (registered != null) {
            return registered;
        }
        return client.getSoundManager().get(TRACK) != null ? SoundEvent.of(TRACK) : null;
    }

    private static final class DuelMusic extends MovingSoundInstance {
        private DuelMusic(SoundEvent event) {
            super(event, SoundCategory.PLAYERS, SoundInstance.createRandom());
            this.volume = VOLUME;
            this.pitch = 1.0F;
            this.repeat = true;
            this.repeatDelay = 0;
            this.relative = true;
            this.attenuationType = AttenuationType.NONE;
            this.x = 0.0;
            this.y = 0.0;
            this.z = 0.0;
        }

        @Override
        public void tick() {
            MinecraftClient client = MinecraftClient.getInstance();
            if (!shouldPlay(client)) {
                setDone();
            }
        }
    }
}
