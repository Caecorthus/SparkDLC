package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

/**
 * The one definition of who takes part in Wathe's map vote and round preparation: every online player except
 * players holding a real editing membership. A membership exists from {@code SlimeMapEdits.open} until the close
 * becomes durable, so it covers the whole tool mode — loading, editing and the close-save window — independent of
 * which world the player currently stands in. Wathe counts population by iterating every world's player list, so
 * participants are counted over the exact same lists, only filtered.
 * 谁参与 Wathe 地图投票与比赛预热的唯一定义：除持有真实编辑成员资格的玩家外的所有在线玩家。成员资格从
 * {@code SlimeMapEdits.open} 持续到关闭落盘，因此覆盖整个工具模式——加载、编辑与关闭保存窗口——与玩家当前所在世界无关。
 * Wathe 通过遍历每个世界的玩家列表统计人数，因此参与者按完全相同的列表统计，只是经过过滤。
 */
public final class VoteParticipation {
    private VoteParticipation() { }

    /** Real editing membership, including the loading window before the copy becomes ready. */
    public static boolean isToolUser(ServerPlayerEntity player) {
        return SlimeMapEdits.current(player) != null
                || dev.caecorthus.sparkdlc.mapedit.MapEditService.isSwitching(player);
    }

    /**
     * The population of one world as Wathe's vote should see it. Returns a copy: callers must never mutate the
     * world's live player list, and the vote component only ever reads the list size.
     */
    public static List<ServerPlayerEntity> filterParticipants(List<ServerPlayerEntity> players) {
        List<ServerPlayerEntity> participants = new ArrayList<>(players.size());
        for (ServerPlayerEntity player : players) {
            if (!isToolUser(player)) participants.add(player);
        }
        return participants;
    }

    /** Participant count over every world, mirroring how Wathe's vote counts the online population. */
    public static int participantsOnline(MinecraftServer server) {
        int count = 0;
        for (ServerWorld world : server.getWorlds()) {
            for (ServerPlayerEntity player : world.getPlayers()) {
                if (!isToolUser(player)) count++;
            }
        }
        return count;
    }

    public static boolean hasParticipants(MinecraftServer server) {
        for (ServerWorld world : server.getWorlds()) {
            for (ServerPlayerEntity player : world.getPlayers()) {
                if (!isToolUser(player)) return true;
            }
        }
        return false;
    }

    /**
     * Resolves an online player over the same world player lists the vote counts. The player manager can lag or
     * miss entries in ways the vote itself never sees, so participation checks never go through it.
     * 按投票统计所用的世界玩家列表解析在线玩家。玩家管理器可能滞后或缺项，而投票本身从不经过它，
     * 因此参与检查一律不走玩家管理器。
     */
    public static net.minecraft.server.network.ServerPlayerEntity resolveOnline(MinecraftServer server, UUID playerId) {
        for (ServerWorld world : server.getWorlds()) {
            for (ServerPlayerEntity player : world.getPlayers()) {
                if (player.getUuid().equals(playerId)) return player;
            }
        }
        return null;
    }

    /**
     * Withdraws the in-flight participation of players who entered a tool session after casting their vote:
     * their entries leave {@code playerVotes} and their contribution leaves {@code voteCounts}, so neither the
     * all-voted countdown shortcut nor the weighted selection keeps counting a player who is no longer part of
     * the round population. Stale entries whose index no longer matches the current list are dropped without
     * touching the counts. Returns true when anything changed.
     * 撤出进入工具会话前已投票玩家的在途参与：其条目离开 {@code playerVotes}、贡献离开 {@code voteCounts}，
     * 使全员投票倒计时捷径与加权选择都不再计入一名已不属于比赛人群的玩家。索引已不匹配的残留条目只丢弃、不动计数。
     */
    public static boolean pruneEditorVotes(MinecraftServer server, Map<UUID, Integer> playerVotes, int[] voteCounts) {
        if (playerVotes.isEmpty()) return false;
        // Resolve membership over the same world player lists the vote counts: the player manager can lag or
        // miss entries in ways the vote itself never sees. / 按投票统计所用的世界玩家列表解析成员资格：
        // 玩家管理器可能滞后或缺项，而投票本身从不经过它。
        java.util.Set<UUID> editors = null;
        for (ServerWorld world : server.getWorlds()) {
            for (ServerPlayerEntity player : world.getPlayers()) {
                if (!playerVotes.containsKey(player.getUuid()) || !isToolUser(player)) continue;
                if (editors == null) editors = new java.util.HashSet<>();
                editors.add(player.getUuid());
            }
        }
        if (editors == null) return false;
        boolean changed = false;
        Iterator<Map.Entry<UUID, Integer>> entries = playerVotes.entrySet().iterator();
        while (entries.hasNext()) {
            Map.Entry<UUID, Integer> entry = entries.next();
            if (!editors.contains(entry.getKey())) continue;
            int index = entry.getValue() == null ? -1 : entry.getValue();
            entries.remove();
            if (index >= 0 && index < voteCounts.length) {
                voteCounts[index] = Math.max(0, voteCounts[index] - 1);
            }
            changed = true;
        }
        return changed;
    }
}
