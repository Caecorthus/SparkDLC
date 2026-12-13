package dev.caecorthus.sparkdlc.client.role.killer.dream;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.role.killer.dream.DreamMaskMusicS2CPacket;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.sound.SoundCategory;
import org.jetbrains.annotations.Nullable;

/**
 * Whole-round audience music ("Trance Music For Racing Game") independent of the listener's position or camera, on
 * while the server's world signal says so (a living Dream masked or in psycho). It plays on {@link #CATEGORY}
 * AMBIENT like the mod's other role music: Wathe locks the Music slider at 0, so on MUSIC (2026-12-03 to 2026-12-12)
 * nobody heard it. The client tick restarts a loop the sound system dropped (a sound engine reset, {@code stopAll}
 * on a world change, a start skipped at volume 0) while the signal is still on.
 * 全场配乐（《Trance Music For Racing Game》）不依赖听众的位置和镜头，在服务端全场信号开启期间播放（存活的巨幕戴着面具或
 * 疯魔）。与本模组其他职业音乐一样走 {@link #CATEGORY} 环境声道：Wathe 把音乐滑块锁定为 0，因此放在音乐声道时
 * （2026-12-03 至 2026-12-12）没有人听得到。信号仍开启时，客户端每刻会重新播放被声音系统丢掉的循环（声音引擎重置、切换世界时的
 * {@code stopAll}、音量为 0 时被跳过的开始）。
 */
public final class DreamMaskMusicClient {
    /** Not MUSIC: Wathe locks that slider at 0. / 不用音乐声道：Wathe 把该滑块锁定为 0。 */
    public static final SoundCategory CATEGORY = SoundCategory.AMBIENT;
    /** Wait before another start when the sound system took none. / 声音系统没有接收时，再次尝试前的等待。 */
    private static final int RETRY_TICKS = 20;

    private static boolean wanted;
    private static @Nullable SoundInstance music;
    private static int retryCooldown;

    private DreamMaskMusicClient() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(DreamMaskMusicS2CPacket.ID, (packet, context) -> {
            wanted = packet.playing();
            retryCooldown = 0;
            sync(context.client());
        });
        ClientTickEvents.END_CLIENT_TICK.register(DreamMaskMusicClient::sync);
        // Vanilla stops every sound on disconnect. / 原版断线时会停止所有声音。
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            wanted = false;
            sync(client);
        });
    }

    /** Whether the server's signal is on, which replaces the other psycho themes. / 服务端信号是否开启；开启时取代其他疯魔配乐。 */
    public static boolean playing() {
        return wanted;
    }

    private static void sync(MinecraftClient client) {
        if (retryCooldown > 0) retryCooldown--;
        if (!wanted) {
            if (music != null) {
                client.getSoundManager().stop(music);
                music = null;
            }
            return;
        }
        if (music != null && client.getSoundManager().isPlaying(music) || retryCooldown > 0) return;
        retryCooldown = RETRY_TICKS;
        music = new PositionedSoundInstance(SparkDlcSounds.DREAM_MASK_MUSIC_ID, CATEGORY,
                1F, 1F, SoundInstance.createRandom(), true, 0, SoundInstance.AttenuationType.NONE, 0, 0, 0, true);
        client.getSoundManager().play(music);
    }
}
