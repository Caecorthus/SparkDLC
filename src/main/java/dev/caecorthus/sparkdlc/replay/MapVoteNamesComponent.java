package dev.caecorthus.sparkdlc.replay;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.Component;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;

/**
 * Stable CCA contract {@code sparkdlc:map_vote_names}: who voted for which map, and who may know it (owner
 * 2026-12-15). Two things, both saved with the scoreboard and never synced, because only the server makes replays
 * and answers commands:
 * <ul>
 * <li>The switch of the named map vote (key {@code Named}; on by default and when the key is missing, as every world
 * behaved before the switch existed). While it is on, a round's replay names the players who had voted for the map
 * the roulette drew ({@link ReplayMapVote}); while it is off the replay shows nothing of the vote. Read when a replay
 * is made, so a change applies from the next replay on and a replay already made keeps what it showed.</li>
 * <li>The administrators' log (key {@code Votes}): every ballot of the latest {@link #MAX_LOGGED_VOTES} votes, with
 * the time each vote ended. It is written whatever the switch says: a vote is always named to administrators.</li>
 * </ul>
 * Both are reached through {@code /sparkdlc mapVoteNames [on|off|log]}.
 * 稳定 CCA 契约 {@code sparkdlc:map_vote_names}：谁把票投给了哪张地图，以及谁可以知道（所有者 2026-12-15）。包含两样东西，都随
 * 计分板保存、从不同步，因为只有服务端生成回放并应答命令：
 * 实名地图投票的开关（键 {@code Named}；默认开启，键缺失时也按开启读取，与开关出现之前每个世界的表现相同）。开启时，一局的回放会
 * 点名把票投给轮盘抽中地图的玩家（{@link ReplayMapVote}）；关闭时回放不显示任何投票信息。在生成回放时读取，所以改动从下一份回放
 * 起生效，已经生成的回放保持原样。
 * 管理员日志（键 {@code Votes}）：最近 {@link #MAX_LOGGED_VOTES} 次投票的每一张选票，以及每次投票结束的时间。无论开关如何都会
 * 写入：投票对管理员始终实名。
 * 两者都通过 {@code /sparkdlc mapVoteNames [on|off|log]} 使用。
 */
public final class MapVoteNamesComponent implements Component {
    public static final ComponentKey<MapVoteNamesComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("map_vote_names"),
            MapVoteNamesComponent.class
    );

    /**
     * Votes the log keeps, the oldest dropped first: several evenings of play, a few kilobytes in the save.
     * 日志保留的投票次数，最旧的先丢弃：相当于好几个晚上的对局，在存档中只占几 KB。
     */
    public static final int MAX_LOGGED_VOTES = 50;

    private static final String NAMED_KEY = "Named";
    private static final boolean DEFAULT_NAMED = true;
    private static final String VOTES_KEY = "Votes";
    private static final String TIME_KEY = "Time";
    private static final String DRAWN_KEY = "Drawn";
    private static final String BALLOTS_KEY = "Ballots";
    private static final String VOTER_KEY = "Voter";
    private static final String NAME_KEY = "Name";
    private static final String MAP_KEY = "Map";

    private boolean named = DEFAULT_NAMED;
    private final Deque<Vote> log = new ArrayDeque<>();

    /** One ballot: who cast it (the name as it was then, empty when unknown) and the map it was for. 一张选票。 */
    public record Ballot(UUID voter, String name, Identifier map) {
    }

    /**
     * One finished vote: when it ended (epoch milliseconds, the server's clock), the map the roulette drew and every
     * ballot it held.
     * 一次结束的投票：结束时间（纪元毫秒，服务器时钟）、轮盘抽中的地图，以及当时的每一张选票。
     */
    public record Vote(long endedAtMillis, Identifier drawn, List<Ballot> ballots) {
        public Vote {
            ballots = List.copyOf(ballots);
        }
    }

    public MapVoteNamesComponent(Scoreboard scoreboard, @Nullable MinecraftServer server) {
    }

    public boolean isNamed() {
        return named;
    }

    public void setNamed(boolean named) {
        this.named = named;
    }

    public void log(Vote vote) {
        log.addLast(vote);
        while (log.size() > MAX_LOGGED_VOTES) {
            log.removeFirst();
        }
    }

    /** The latest {@code count} logged votes, oldest first. 最近 {@code count} 次记录的投票，从旧到新。 */
    public List<Vote> latest(int count) {
        List<Vote> all = List.copyOf(log);
        return all.subList(Math.max(0, all.size() - count), all.size());
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        this.named = tag.contains(NAMED_KEY, NbtElement.NUMBER_TYPE) ? tag.getBoolean(NAMED_KEY) : DEFAULT_NAMED;
        log.clear();
        NbtList votes = tag.getList(VOTES_KEY, NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < votes.size(); i++) {
            NbtCompound saved = votes.getCompound(i);
            Identifier drawn = Identifier.tryParse(saved.getString(DRAWN_KEY));
            if (drawn == null) {
                continue;
            }
            List<Ballot> ballots = new ArrayList<>();
            NbtList savedBallots = saved.getList(BALLOTS_KEY, NbtElement.COMPOUND_TYPE);
            for (int j = 0; j < savedBallots.size(); j++) {
                NbtCompound ballot = savedBallots.getCompound(j);
                Identifier map = Identifier.tryParse(ballot.getString(MAP_KEY));
                if (map != null) {
                    ballots.add(new Ballot(ballot.getUuid(VOTER_KEY), ballot.getString(NAME_KEY), map));
                }
            }
            log.addLast(new Vote(saved.getLong(TIME_KEY), drawn, ballots));
        }
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        tag.putBoolean(NAMED_KEY, named);
        NbtList votes = new NbtList();
        for (Vote vote : log) {
            NbtCompound saved = new NbtCompound();
            saved.putLong(TIME_KEY, vote.endedAtMillis());
            saved.putString(DRAWN_KEY, vote.drawn().toString());
            NbtList savedBallots = new NbtList();
            for (Ballot ballot : vote.ballots()) {
                NbtCompound savedBallot = new NbtCompound();
                savedBallot.putUuid(VOTER_KEY, ballot.voter());
                savedBallot.putString(NAME_KEY, ballot.name());
                savedBallot.putString(MAP_KEY, ballot.map().toString());
                savedBallots.add(savedBallot);
            }
            saved.put(BALLOTS_KEY, savedBallots);
            votes.add(saved);
        }
        tag.put(VOTES_KEY, votes);
    }
}
