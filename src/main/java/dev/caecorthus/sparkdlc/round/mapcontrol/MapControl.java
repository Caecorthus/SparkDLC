package dev.caecorthus.sparkdlc.round.mapcontrol;

import dev.caecorthus.sparkdlc.component.MapControlComponent;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Identifier;

import java.util.Iterator;
import java.util.List;

/**
 * Administrator map control: a closed map never enters Wathe's map vote, so it can neither be voted for nor drawn
 * by the roulette, nor picked as the only eligible map. It is listed as unavailable instead, with
 * {@link #CLOSED_REASON}. A change applies from the next vote; a vote already running keeps its list.
 * 管理员地图控制：被关闭的地图不进入 Wathe 的地图投票，因此既不能被投票、不会被轮盘抽中，也不会作为唯一可选地图被直接选中，
 * 而是以 {@link #CLOSED_REASON} 列为不可用。修改从下一次投票开始生效；正在进行的投票保持原列表。
 */
public final class MapControl {
    /**
     * The unavailable reason Wathe syncs for a closed map. It has no ':' on purpose: Wathe's vote screen reads
     * "min_players:N" / "max_players:N" and shows its generic "unavailable" for anything else, which is what a client
     * without this mod's screen hook sees; this mod's client shows its own line.
     * Wathe 为被关闭地图同步的不可用原因。有意不含 ':'：Wathe 的投票界面只解析 "min_players:N" / "max_players:N"，其余一律显示
     * 通用的“不可用”，未装本模组界面钩子的客户端看到的就是这个；本模组的客户端显示自己的文字。
     */
    public static final String CLOSED_REASON = "sparkdlc.map_closed";

    private MapControl() {
    }

    public static MapControlComponent state(MinecraftServer server) {
        return MapControlComponent.KEY.get(server.getScoreboard());
    }

    public static boolean isClosed(MinecraftServer server, Identifier map) {
        return state(server).isDisabled(map);
    }

    /**
     * Moves every closed map of a freshly built vote list to the unavailable list. Called by Wathe's
     * {@code startVoting} after it sorted the registered maps by player count, before it sizes the vote counts.
     * 把刚建好的投票列表中每张被关闭的地图移到不可用列表。由 Wathe 的 {@code startVoting} 在按人数分好已注册地图之后、
     * 确定票数数组大小之前调用。
     */
    public static void removeClosedMaps(
            MinecraftServer server,
            List<MapVotingComponent.VotingMapEntry> available,
            List<MapVotingComponent.UnavailableMapEntry> unavailable
    ) {
        MapControlComponent state = state(server);
        if (state.disabledMaps().isEmpty()) {
            return;
        }
        Iterator<MapVotingComponent.VotingMapEntry> it = available.iterator();
        while (it.hasNext()) {
            MapVotingComponent.VotingMapEntry entry = it.next();
            if (state.isDisabled(entry.dimensionId())) {
                it.remove();
                unavailable.add(new MapVotingComponent.UnavailableMapEntry(
                        entry.dimensionId(), entry.displayName(), CLOSED_REASON));
            }
        }
        // A map that is also outside its player range keeps Wathe's player-count reason: it is unavailable either way.
        // 同时超出人数范围的地图保留 Wathe 的人数原因：无论如何它都不可用。
    }
}
