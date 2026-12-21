package dev.caecorthus.sparkdlc.replay;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.replay.net.ReplaySnapshot;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.UserCache;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The map vote that opens a round: the map the roulette drew and who had voted for it, kept for that round's replay.
 * A drawn vote waits ({@code pending}) until a round starts on its map, then belongs to that round ({@code active})
 * until the round's replay is made. So a vote opened while a round still runs cannot replace that round's voters, and a
 * round that starts without a vote of its own (the next vote was refused: lobby map reset, nobody but editors online)
 * shows none. A waiting result is replaced by the next draw and void when Wathe picks the only eligible map without a
 * ballot; a vote that merely opens does not touch it. Names are taken when the pick
 * lands, so a voter who leaves before the round, or only watches it, is still named. An administrator can keep the
 * vote out of the replay ({@link #shown}); every ballot still goes into the administrators' log
 * ({@link #balloted}, {@link MapVoteNamesComponent}). Server-side and in memory, like
 * {@link ReplayArchive}; server thread only.
 * 开启一局的地图投票：轮盘抽中的地图与投过它的人，留给这一局的回放使用。抽中的结果先等待（{@code pending}），直到有一局在这张图上
 * 开始，随后归这一局所有（{@code active}），直到这一局的回放生成。所以对局进行中开启的投票不会顶掉这一局的投票者；没有自己投票的
 * 一局（下一次投票被拒绝：大厅地图重置中、在线者只有编辑者）什么都不显示。等待中的结果会被下一次抽取覆盖，在 Wathe 因只有一张
 * 可选地图而不经投票直接定图时作废；仅仅开启一次投票不会动它。
 * 名字在抽中落定时取得，所以开局前离开或只旁观的投票者仍能被点名。管理员可以让回放不显示投票（{@link #shown}）；每一张选票仍会
 * 写入管理员日志（{@link #balloted}、{@link MapVoteNamesComponent}）。仅服务端、仅内存，与 {@link ReplayArchive} 相同；只在服务器线程使用。
 */
public final class ReplayMapVote {
    private static volatile @Nullable ReplaySnapshot.MapVote pending;
    private static volatile @Nullable ReplaySnapshot.MapVote active;

    private ReplayMapVote() {
    }

    /**
     * Wathe picked the map itself, without a ballot (one eligible map): the round that follows has no voters, and a
     * result still waiting for a round is void.
     * Wathe 不经投票直接定了图（只有一张可选地图）：随后的那一局没有投票者，仍在等待对局的结果作废。
     */
    public static void decidedWithoutBallots() {
        pending = null;
    }

    /**
     * A vote ended and the roulette drew {@code drawn}; {@code ballots} is every ballot it held, voter to map. All of
     * them go into the administrators' log with the time and the voters' names, whatever the switch says
     * ({@link MapVoteNamesComponent}); those for the drawn map are what the round's replay may show ({@link #drawn}).
     * 一次投票结束，轮盘抽中了 {@code drawn}；{@code ballots} 是当时的每一张选票（投票者到地图）。无论开关如何，它们都连同时间与
     * 投票者的名字写入管理员日志（{@link MapVoteNamesComponent}）；其中投给抽中地图的那些是这一局回放可以显示的（{@link #drawn}）。
     */
    public static void balloted(MinecraftServer server, Identifier drawn, Map<UUID, Identifier> ballots) {
        List<MapVoteNamesComponent.Ballot> named = new ArrayList<>(ballots.size());
        List<UUID> voters = new ArrayList<>();
        ballots.forEach((voter, map) -> {
            named.add(new MapVoteNamesComponent.Ballot(voter, name(server, voter), map));
            if (map.equals(drawn)) {
                voters.add(voter);
            }
        });
        // Ballots live in a HashMap; sort so the log reads the same every time. 选票存在 HashMap 中；排序使日志每次显示一致。
        named.sort(Comparator.comparing(MapVoteNamesComponent.Ballot::map)
                .thenComparing(MapVoteNamesComponent.Ballot::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(MapVoteNamesComponent.Ballot::voter));
        MapVoteNamesComponent.KEY.get(server.getScoreboard())
                .log(new MapVoteNamesComponent.Vote(System.currentTimeMillis(), drawn, named));
        drawn(server, drawn, voters);
    }

    /**
     * The roulette drew {@code map}; {@code voters} are the players whose ballot was on it. Replaces a result still
     * waiting. The list is cut to the codec cap, because the snapshot codec throws on a longer one.
     * 轮盘抽中了 {@code map}，{@code voters} 是把票投给它的玩家。覆盖仍在等待的结果。名单按编解码上限截断，因为快照编解码遇到更长的
     * 列表会抛异常。
     */
    static void drawn(@Nullable MinecraftServer server, Identifier map, Collection<UUID> voters) {
        List<ReplaySnapshot.Voter> named = new ArrayList<>(voters.size());
        for (UUID uuid : voters) {
            named.add(new ReplaySnapshot.Voter(uuid, name(server, uuid)));
        }
        // Ballots live in a HashMap; sort so the line reads the same every time. 选票存在 HashMap 中；排序使每次显示一致。
        named.sort(Comparator.comparing(ReplaySnapshot.Voter::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(ReplaySnapshot.Voter::uuid));
        if (named.size() > ReplaySnapshot.MAX_PLAYERS) {
            named = named.subList(0, ReplaySnapshot.MAX_PLAYERS);
        }
        pending = new ReplaySnapshot.MapVote(map, named);
    }

    /**
     * A round finished initializing in {@code world}. A waiting result becomes this round's when the round is played on
     * the map it drew (a match copy counts as its map), and is void otherwise: somebody started another map by hand.
     * Without a waiting result nothing changes, because a game mode may initialize one round more than once.
     * 一局在 {@code world} 中完成初始化。等待中的结果若抽中的正是这一局所用的地图（比赛副本按其源地图算），就归这一局；否则作废
     * （有人手动开了别的地图）。没有等待中的结果时什么都不改，因为有的游戏模式会对同一局初始化不止一次。
     */
    static void roundStarted(ServerWorld world) {
        ReplaySnapshot.MapVote vote = pending;
        if (vote == null) {
            return;
        }
        pending = null;
        Identifier played = SlimeMaps.logicalKey(world).getValue();
        if (played.equals(vote.map())) {
            active = vote;
        } else {
            active = null;
            SparkDLC.LOGGER.info("The map vote drew {} but the round started on {}; its replay names no voters",
                    vote.map(), played);
        }
    }

    /** The vote of the round being played, if that round was opened by one. 当前这一局的投票；这一局不是由投票开启时为空。 */
    static Optional<ReplaySnapshot.MapVote> current() {
        return Optional.ofNullable(active);
    }

    /**
     * What the replay made now shows of {@link #current()}: all of it while the named map vote is on
     * ({@link MapVoteNamesComponent}), nothing while an administrator has turned it off. The vote itself is kept
     * either way, so turning the switch back on before the round ends names its voters again.
     * 此刻生成的回放对 {@link #current()} 的显示：实名地图投票开启时（{@link MapVoteNamesComponent}）全部显示，管理员关闭时
     * 什么都不显示。投票本身照常保留，所以在这一局结束前重新打开开关，仍会点名这一局的投票者。
     */
    static Optional<ReplaySnapshot.MapVote> shown(MinecraftServer server) {
        return MapVoteNamesComponent.KEY.get(server.getScoreboard()).isNamed() ? current() : Optional.empty();
    }

    /** The round's replay was made: its vote is spent, and the next round must not show it again. 这一局的回放已生成，其投票用完。 */
    static void roundReplayed() {
        active = null;
    }

    /** Drops everything; the state is static and must not reach another world of an integrated server. 全部丢弃。 */
    static void clear() {
        pending = null;
        active = null;
    }

    /** Online name, else the server's profile cache (no lookup), else empty. 在线名字，否则读服务器档案缓存（不联网），否则为空。 */
    private static String name(@Nullable MinecraftServer server, UUID uuid) {
        if (server == null) {
            return "";
        }
        ServerPlayerEntity online = server.getPlayerManager().getPlayer(uuid);
        String name = null;
        if (online != null) {
            name = online.getGameProfile().getName();
        } else {
            UserCache cache = server.getUserCache();
            if (cache != null) {
                name = cache.getByUuid(uuid).map(GameProfile::getName).orElse(null);
            }
        }
        if (name == null) {
            return "";
        }
        return name.length() > ReplaySnapshot.MAX_NAME_LENGTH ? name.substring(0, ReplaySnapshot.MAX_NAME_LENGTH) : name;
    }
}
