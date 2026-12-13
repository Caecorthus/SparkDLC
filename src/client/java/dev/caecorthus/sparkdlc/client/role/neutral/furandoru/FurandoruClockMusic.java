package dev.caecorthus.sparkdlc.client.role.neutral.furandoru;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.client.role.killer.music.RolePsychoMusic;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.neutral.furandoru.FurandoruWorldComponent;
import dev.doctor4t.ratatouille.client.util.ambience.AmbienceUtil;
import dev.doctor4t.ratatouille.client.util.ambience.BackgroundAmbience;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.client.network.ClientPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * The Devil's Sister's clock music (owner 2026-12-12: "芙兰朵露拨快时针后应该有音乐"; the track is owner-supplied,
 * {@code sparkdlc:ambient.furandoru_clock_music}, streamed, about 250 s). Once her passive 2 has cut the clock
 * ({@code FurandoruWorldComponent#lastStand}, synced to everyone), every player of the world hears it, as everyone
 * hears the line that announces the cut and Remilia's psycho theme ({@link RolePsychoMusic}): one background ambience,
 * not positional, until the round leaves ACTIVE (the cut lasts as long as the round, and the flag is cleared at every
 * round boundary). The track outlasts the 90 s the clock is cut to, so it is never heard to loop in a round. While a
 * role psycho theme plays (Remilia, the Cat Killer, Dream's mask) it fades out and comes back after, so two themes
 * never play at once; Wathe's plain psycho drone is ambience and may sound under it. Client presentation only; on the
 * Ambient slider (Wathe locks Music at 0) and with its own row in the event volume settings.
 * 恶魔之妹的拨快时针音乐（所有者 2026-12-12：“芙兰朵露拨快时针后应该有音乐”；音轨由所有者提供，
 * {@code sparkdlc:ambient.furandoru_clock_music}，流式播放，约 250 秒）。她的被动 2 缩短倒计时之后（
 * {@code FurandoruWorldComponent#lastStand}，同步给所有人），本世界的每名玩家都会听到，正如每个人都会看到宣布拨快的那一行、
 * 听到蕾米莉亚的疯魔配乐（{@link RolePsychoMusic}）：一条背景环境音，不随位置变化，持续到回合离开 ACTIVE（拨快的效果持续整局，
 * 该标记在每个回合边界清除）。音轨长于倒计时被缩短到的 90 秒，因此一局中不会听到循环。职业疯魔配乐（蕾米莉亚、猫娘杀手、巨幕的面具）
 * 播放期间它淡出、之后再回来，两首配乐绝不同时播放；Wathe 的普通疯魔低鸣是环境音，可以在其下方响起。仅客户端表现；使用环境音滑块
 * （Wathe 把音乐锁定为 0），并在事件音量设置中有自己的一行。
 */
public final class FurandoruClockMusic {
    private static final int FADE_TICKS = 20;
    private static boolean registered;

    private FurandoruClockMusic() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        AmbienceUtil.registerBackgroundAmbience(new BackgroundAmbience(
                SparkDlcSounds.FURANDORU_CLOCK_MUSIC, FurandoruClockMusic::plays, FADE_TICKS));
    }

    /** Whether the local player hears the clock music now. / 本地玩家此刻是否听到拨快时针音乐。 */
    public static boolean plays(@Nullable ClientPlayerEntity listener) {
        if (listener == null || !SparkDlcServerConnection.isConfirmedServer()) {
            return false;
        }
        FurandoruWorldComponent round = FurandoruWorldComponent.KEY.getNullable(listener.getWorld());
        return round != null && round.lastStand()
                && GameWorldComponent.KEY.get(listener.getWorld()).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && !RolePsychoMusic.replacesDrone(listener);
    }
}
