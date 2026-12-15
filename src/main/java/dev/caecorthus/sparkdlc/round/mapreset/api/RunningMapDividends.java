package dev.caecorthus.sparkdlc.round.mapreset.api;

import dev.caecorthus.sparkdlc.mapedit.MapRules;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import net.minecraft.server.world.ServerWorld;

/**
 * The role dividends a match copy's map sets for the draws SparkDLC does itself: the third faction and the ghosts.
 * Wathe's own three (killer, vigilante, neutral) are written into the copy's game component when the round starts
 * ({@code SlimeMaps.applyRoleDividends}). A map that sets none, and a world that is no match copy, keep the server's.
 * 比赛副本的地图为 SparkDLC 自行抽取的部分所设的阵营除数：第三方阵营与幽灵。Wathe 自己的三项（杀手、义警、中立）在开局时写入副本的
 * 对局组件（{@code SlimeMaps.applyRoleDividends}）。未设置的地图以及不是比赛副本的世界沿用服务器的设置。
 */
public final class RunningMapDividends {
    private RunningMapDividends() {
    }

    public static int thirdFaction(ServerWorld world, int serverDividend) {
        return dividend(world, MapRules.Field.THIRD_FACTION_DIVIDEND, serverDividend);
    }

    public static int ghost(ServerWorld world, int serverDividend) {
        return dividend(world, MapRules.Field.GHOST_DIVIDEND, serverDividend);
    }

    private static int dividend(ServerWorld world, MapRules.Field field, int serverDividend) {
        NativeSlimeWorld copy = NativeSlimeWorld.find(world);
        return copy == null ? serverDividend : MapRules.get(copy.configDocument(), field).orElse(serverDividend);
    }
}
