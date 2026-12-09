/*
 * Derived from StarRailExpress NoellesrolesClientAmbientSounds (the Nyan Cat ambience) at commit eaabe9d
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; the music itself is CC BY-NC 4.0, see
 * THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.catkiller;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerRules;
import dev.doctor4t.ratatouille.client.util.ambience.AmbienceUtil;
import dev.doctor4t.ratatouille.client.util.ambience.BackgroundAmbience;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * The Cat Killer's psycho music (owner 2026-12-09, StarRailExpress's Nyan Cat ambience): while any player whose real
 * role is the Cat Killer is in Wathe's psycho mode, every client of the world hears
 * {@link SparkDlcSounds#CAT_KILLER_PSYCHO_MUSIC} as background ambience, and Wathe's psycho drone waits meanwhile
 * ({@code WatheClientCatKillerPsychoDroneMixin}), so the music replaces it as in StarRailExpress. Client only.
 * 猫娘杀手的疯魔音乐（所有者 2026-12-09，StarRailExpress 的 Nyan Cat 环境音）：只要有真实职业为猫娘杀手的玩家处于 Wathe
 * 疯魔模式，这个世界的每个客户端都会以背景环境音听到 {@link SparkDlcSounds#CAT_KILLER_PSYCHO_MUSIC}，期间 Wathe 的疯魔低鸣
 * 暂停（{@code WatheClientCatKillerPsychoDroneMixin}），因此与 StarRailExpress 一样由音乐取代它。仅客户端。
 */
public final class CatKillerPsychoMusic {
    /** Fade length in ticks, Wathe's own for its ambiences. / 淡入淡出刻数，与 Wathe 自己的环境音相同。 */
    private static final int FADE_TICKS = 20;
    private static boolean registered;

    private CatKillerPsychoMusic() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        AmbienceUtil.registerBackgroundAmbience(new BackgroundAmbience(
                SparkDlcSounds.CAT_KILLER_PSYCHO_MUSIC,
                CatKillerPsychoMusic::playing,
                FADE_TICKS
        ));
    }

    /**
     * Whether the music plays for this client now: on a confirmed SparkDLC server, some player of the local world is a
     * Cat Killer (real synced role) with psycho ticks left.
     * 此刻该客户端是否播放音乐：在已确认的 SparkDLC 服务器上，本地世界有玩家是猫娘杀手（同步的真实职业）且疯魔还有剩余刻数。
     */
    public static boolean playing(@Nullable ClientPlayerEntity listener) {
        if (listener == null || !SparkDlcServerConnection.isConfirmedServer()) {
            return false;
        }
        World world = listener.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        for (PlayerEntity player : world.getPlayers()) {
            if (CatKillerRules.isCatKiller(game.getRole(player))
                    && PlayerPsychoComponent.KEY.get(player).getPsychoTicks() > 0) {
                return true;
            }
        }
        return false;
    }
}
