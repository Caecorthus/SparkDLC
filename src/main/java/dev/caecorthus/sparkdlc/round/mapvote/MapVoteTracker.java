package dev.caecorthus.sparkdlc.round.mapvote;

import dev.caecorthus.sparkdlc.replay.net.ReplaySnapshot;
import net.minecraft.util.Identifier;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Remembers the result of the most recent opening map vote so the replay of that round can say which map won and who
 * voted for it. Server-side only and in memory: the replay archive lives in memory too, and a result never outlives
 * the round it opened.
 * 记住最近一次开局地图投票的结果，好让这一局的回放能说出抽中哪张地图、谁投了它。仅服务端、仅内存：回放存档本就存在内存里，
 * 投票结果也不会比它开启的那一局活得更久。
 */
public final class MapVoteTracker {
    private static volatile ReplaySnapshot.MapVote latest;

    private MapVoteTracker() {
    }

    /** Stores a result; replaces the previous one. 保存一次结果，覆盖上一次。 */
    public static void record(Identifier map, List<UUID> voters) {
        latest = new ReplaySnapshot.MapVote(map, voters);
    }

    public static Optional<ReplaySnapshot.MapVote> latest() {
        return Optional.ofNullable(latest);
    }

    /** Drops the stored result, so a round that starts without a vote shows nothing. 清除结果，使没有投票的一局不显示。 */
    public static void clear() {
        latest = null;
    }
}
