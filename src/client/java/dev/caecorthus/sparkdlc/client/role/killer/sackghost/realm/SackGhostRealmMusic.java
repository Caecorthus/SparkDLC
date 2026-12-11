/*
 * Derived from StarRailExpress NoellesrolesClientAmbientSounds (the realm's clock ambience) and MyBackgroundAmbience
 * at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; the
 * music itself is CC BY-NC 4.0, see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.sound.SoundCategory;
import org.jetbrains.annotations.Nullable;

/**
 * The realm's looped music (StarRailExpress's {@code noellesroles.clock} background ambience, track from sre-lib):
 * {@link SparkDlcSounds#SACK_GHOST_REALM_MUSIC} loops at volume 0.8 for a living participant of an open realm
 * ({@link SackGhostRealmFx#inRealm}), fading in over 10 ticks and out over 10 when the realm ends, the player dies or
 * the round stops; a disconnect stops it at once (vanilla stops every sound). Non-positional. StarRailExpress played
 * it on MASTER; here it is on AMBIENT like the mod's other role music (Wathe locks MUSIC), with its own event-volume
 * group {@code sack_ghost_realm_music}.
 * 里世界的循环音乐（StarRailExpress 的 {@code noellesroles.clock} 背景环境音，曲目来自 sre-lib）：开启中的里世界的存活参与者
 * （{@link SackGhostRealmFx#inRealm}）会以 0.8 音量循环听到 {@link SparkDlcSounds#SACK_GHOST_REALM_MUSIC}，10 刻淡入；里世界结束、
 * 玩家死亡或对局停止时 10 刻淡出；断线时立即停止（原版会停止所有声音）。无方位。StarRailExpress 用 MASTER 类别播放；这里与本模组
 * 其他职业音乐一样走 AMBIENT（Wathe 锁定了 MUSIC），并有自己的事件音量分组 {@code sack_ghost_realm_music}。
 */
public final class SackGhostRealmMusic {
    private static final float VOLUME = 0.8F;
    private static final int FADE_IN_TICKS = 10;
    private static final int FADE_OUT_TICKS = 10;
    /** Wait before another start when the sound system took none (muted). / 声音系统没有接收（静音）时，再次尝试前的等待。 */
    private static final int RETRY_TICKS = 20;

    private static boolean registered;
    private static @Nullable Loop current;
    private static int retryCooldown;

    private SackGhostRealmMusic() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.register(SackGhostRealmMusic::tick);
        // Vanilla stops every sound on disconnect; forget the instance so the next connection starts fresh.
        // 原版断线时会停止所有声音；同时忘掉实例，让下一次连接重新开始。
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> forget());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> forget());
    }

    private static void forget() {
        current = null;
        retryCooldown = 0;
    }

    private static void tick(MinecraftClient client) {
        if (retryCooldown > 0) {
            retryCooldown--;
        }
        if (!SackGhostRealmFx.inRealm(client) || client.isPaused()) {
            return;
        }
        // A loop that is fading out is left to end; the next one starts once it is gone, as StarRailExpress's
        // ambience did. / 正在淡出的循环让它自行结束；它消失后才开始下一个，与 StarRailExpress 的环境音一致。
        if (current != null && client.getSoundManager().isPlaying(current)) {
            return;
        }
        if (retryCooldown > 0) {
            return;
        }
        retryCooldown = RETRY_TICKS;
        current = new Loop();
        client.getSoundManager().play(current);
    }

    /** The looping track; fades by its own tick and ends itself. / 循环曲目；靠自身的刻渐变并自行结束。 */
    private static final class Loop extends MovingSoundInstance {
        private int fade;
        private boolean leaving;

        private Loop() {
            super(SparkDlcSounds.SACK_GHOST_REALM_MUSIC, SoundCategory.AMBIENT, SoundInstance.createRandom());
            this.repeat = true;
            this.repeatDelay = 0;
            this.relative = true;
            this.attenuationType = SoundInstance.AttenuationType.NONE;
            this.x = 0.0D;
            this.y = 0.0D;
            this.z = 0.0D;
            this.volume = 0.0F;
        }

        /** Starts at volume 0 for the fade-in; keep the source instead of skipping it. / 从 0 音量淡入，不跳过声源。 */
        @Override
        public boolean shouldAlwaysPlay() {
            return true;
        }

        @Override
        public void tick() {
            if (!leaving && SackGhostRealmFx.inRealm(MinecraftClient.getInstance())) {
                fade = Math.min(FADE_IN_TICKS, fade + 1);
                volume = VOLUME * fade / FADE_IN_TICKS;
                return;
            }
            if (!leaving) {
                // Rescale what was reached to the fade-out length. / 把已达到的音量换算到淡出时长上。
                leaving = true;
                fade = Math.round(fade * (float) FADE_OUT_TICKS / FADE_IN_TICKS);
            }
            if (--fade < 0) {
                setDone();
                return;
            }
            volume = VOLUME * fade / FADE_OUT_TICKS;
        }
    }
}
