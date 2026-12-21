package dev.caecorthus.sparkdlc.round.mapcontrol;

import dev.caecorthus.sparkdlc.component.LobbyMapResetComponent;
import dev.caecorthus.sparkdlc.round.mapreset.LobbyMapReset;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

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
     * Why a map cannot be voted for under the old rounds, as the reason Wathe syncs for an unavailable map; null
     * when it can. A round is played in the map's own dimension, and the dimension of a map that already has a
     * published template is not loaded (it is not created at start-up and is unloaded after its first capture):
     * Wathe's vote would otherwise end on it and move nobody.
     * 旧版开局下地图不能被投票的原因，即 Wathe 为不可用地图同步的原因；可以投票时为 null。对局在地图自己的维度里进行，
     * 而已有发布模板的地图其维度并未加载（启动时不创建，首次捕获后被卸载）：否则 Wathe 的投票会选中它却谁也传送不了。
     */
    static @Nullable String voteBlock(MinecraftServer server, Identifier dimension) {
        return server.getWorld(RegistryKey.of(RegistryKeys.WORLD, dimension)) == null
                ? MapControl.OLD_ROUNDS_REASON : null;
    }

    /**
     * Switches the mode; returns false when the switch is refused: in either direction while a round is starting or
     * running, a map vote is open or the old reset runs, and towards the old rounds also while the Slime pipeline
     * has work somebody would lose ({@link SlimeMaps#busy}).
     * 切换模式；被拒绝时返回 false：任一方向上，有对局正在开始或进行、地图投票未结束或旧版重置在运行时都拒绝；
     * 切到旧版开局时，Slime 流程里还有会丢失的工作（{@link SlimeMaps#busy}）也拒绝。
     */
    public static boolean set(MinecraftServer server, boolean legacy) {
        var state = MapControl.state(server);
        if (state.legacyMaps() == legacy) {
            return true;
        }
        // The other flow would finish what this one began: the round would be cancelled or never cleaned up, the
        // ballot would be finalized under the other routing.
        // 否则另一套流程会接手这一套开了头的事：对局被取消或无人收尾，投票按另一套路由定图。
        if (anyRoundInProgress(server) || MapVotingComponent.KEY.get(server.getScoreboard()).isVotingActive()) {
            return false;
        }
        if (LobbyMapReset.isResetting()) {
            // The old reset job owns chunk tickets and a half-written play area; let it finish first.
            // 旧版重置任务持有区块票据和写到一半的游玩区；等它跑完再切换。
            return false;
        }
        if (legacy && SlimeMaps.busy(server)) {
            return false;
        }
        state.setLegacyMaps(legacy);
        LobbyMapReset.clearForSwitch();
        if (legacy) {
            // SlimeMaps.tick takes the pipeline down at the end of this tick, the only place a world may be removed,
            // and then puts the saved lobby back onto the overworld so boarding works.
            // SlimeMaps.tick 在本 tick 末尾拆掉 Slime 流程（世界只能在那里移除），随后把保存的大厅写回主世界，上车判定才能恢复。
            LobbyMapResetComponent progress = LobbyMapResetComponent.KEY.get(server.getScoreboard());
            progress.setAutoStartHeld(false);
            progress.setProgress(-1);
        } else {
            SlimeMaps.resume(server);
        }
        return true;
    }
}
