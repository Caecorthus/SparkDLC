package dev.caecorthus.sparkdlc.round.mapcontrol;

import dev.caecorthus.sparkdlc.component.LobbyMapResetComponent;
import dev.caecorthus.sparkdlc.round.mapreset.LobbyMapReset;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;

/**
 * The "old rounds" switch. With it on, the shared-lobby / Slime-arena pipeline is switched off and a round starts
 * directly in the current world the way it did before that pipeline existed: the lobby map reset copies the reset
 * template gradually, Wathe then runs its own start, vote and teleport logic untouched. The flag lives in
 * {@link dev.caecorthus.sparkdlc.component.MapControlComponent}, so it is saved with the world and can be toggled in
 * game with {@code /sparkdlc slimeMap legacy on|off}.
 * 旧版开局开关。打开后公共大厅 / Slime 副本流程完全停用，对局像该流程出现之前那样直接在当前世界开局：大厅地图重置渐进复制
 * 重置模板，Wathe 自己的开局、投票与传送逻辑原样运行。标记保存在 {@link dev.caecorthus.sparkdlc.component.MapControlComponent}
 * 里，随存档保存，可用游戏内命令 {@code /sparkdlc slimeMap legacy on|off} 切换。
 */
public final class LegacyMapMode {
    private LegacyMapMode() {
    }

    /** Whether the old rounds are in force on this server. / 本服务器是否处于旧版开局模式。 */
    public static boolean enabled(MinecraftServer server) {
        return server != null && MapControl.state(server).legacyMaps();
    }

    /** World-side read; false for a client world (the flag is server-owned). / 世界侧读取；客户端世界恒为 false。 */
    public static boolean enabled(World world) {
        return world != null && world.getServer() != null && enabled(world.getServer());
    }

    /** Whether any world has a round starting or running, which the switch will not pull the floor out from under. */
    public static boolean anyRoundInProgress(MinecraftServer server) {
        for (var world : server.getWorlds()) {
            if (GameWorldComponent.KEY.get(world).getGameStatus() != GameWorldComponent.GameStatus.INACTIVE) {
                return true;
            }
        }
        return false;
    }

    /**
     * Switches the mode; returns false when a round is in progress and the switch refused to interrupt it.
     * 切换模式；有对局正在进行、开关拒绝打断时返回 false。
     */
    public static boolean set(MinecraftServer server, boolean legacy) {
        var state = MapControl.state(server);
        if (state.legacyMaps() == legacy) {
            return true;
        }
        if (legacy && anyRoundInProgress(server)) {
            return false;
        }
        if (!legacy && LobbyMapReset.isResetting()) {
            // The old reset job owns chunk tickets and a half-written play area; let it finish first.
            // 旧版重置任务持有区块票据和写到一半的游玩区；等它跑完再切回新版。
            return false;
        }
        state.setLegacyMaps(legacy);
        LobbyMapResetComponent progress = LobbyMapResetComponent.KEY.get(server.getScoreboard());
        if (legacy) {
            progress.setAutoStartHeld(false);
            progress.setProgress(-1);
            SlimeMaps.clear(server);
            LobbyMapReset.clear();
            // The new lobby clears the overworld's ready area and spawn; put the saved lobby back so boarding works.
            // 新版大厅会清空主世界的准备区与出生点；把保存的大厅配置写回去，上车判定才能恢复。
            dev.caecorthus.sparkdlc.round.mapreset.SharedLobbyConfig.restoreOverworldLobby(server);
        } else {
            LobbyMapReset.clear();
            SlimeMaps.start(server);
        }
        return true;
    }
}
