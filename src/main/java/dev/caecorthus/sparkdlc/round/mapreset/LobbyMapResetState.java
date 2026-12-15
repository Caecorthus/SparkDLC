package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.component.LobbyMapResetComponent;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.world.World;

/**
 * Side-agnostic reads of the synced lobby map reset progress. The client must hold Wathe's auto-start countdown the
 * same way the server does, or its locally ticked copy would wrap around and show the full countdown again.
 * 同步的大厅地图重置进度的两端通用读取。客户端必须与服务端一样停住 Wathe 的自动开局倒计时，
 * 否则客户端本地 tick 的副本会回绕并重新显示完整倒计时。
 */
public final class LobbyMapResetState {
    private LobbyMapResetState() {
    }

    public static boolean isResetting(World world) {
        return LobbyMapResetComponent.KEY.get(world.getScoreboard()).isResetting();
    }

    /**
     * Client side of {@code SlimeMaps.blocksAutoStart}: the countdown stays at its start value in every world but
     * the shared lobby, and in the lobby while the server says so.
     * {@code SlimeMaps.blocksAutoStart} 的客户端一侧：除共享大厅外的每个世界里倒计时都停在起始值，大厅里则在服务端这样说时停住。
     */
    public static boolean autoStartParked(World world) {
        return !World.OVERWORLD.equals(world.getRegistryKey())
                || LobbyMapResetComponent.KEY.get(world.getScoreboard()).isAutoStartHeld();
    }

    /** Wathe {@code AutoStartComponent.tick}: true when this tick must be skipped. / 为 true 时跳过本次 tick。 */
    public static boolean holdsAutoStart(World world, int startTime, int time) {
        if (!isResetting(world)) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        GameMode gameMode = game.getGameMode();
        if (game.getGameStatus() != GameWorldComponent.GameStatus.INACTIVE || gameMode == null) {
            return false;
        }
        // Wathe restarts the countdown during a vote; the hold must not keep it at zero through one.
        // 投票期间 Wathe 会重置倒计时；等待不能让它在投票中一直停在零。
        if (MapVotingComponent.KEY.get(world.getScoreboard()).isVotingActive()) {
            return false;
        }
        // A client may track fewer players in a long ready area than the server sees, so it holds on the synced
        // progress alone; the server's own countdown resets still reach it as syncs.
        // 客户端在较长的准备区中追踪到的玩家可能少于服务端，因此只按同步进度等待；服务端自身的倒计时重置仍会同步过来。
        int threshold = dev.caecorthus.sparkdlc.component.LobbyMapResetComponent.KEY.get(world.getScoreboard())
                .autoStartThreshold(gameMode.minPlayerCount);
        int readyPlayers = world.isClient() ? threshold : GameFunctions.getReadyPlayerCount(world);
        return LobbyMapResetRules.holdsAutoStart(true, startTime, time, readyPlayers, threshold);
    }
}
