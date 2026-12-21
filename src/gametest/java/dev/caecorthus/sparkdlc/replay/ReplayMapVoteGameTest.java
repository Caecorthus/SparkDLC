package dev.caecorthus.sparkdlc.replay;

import dev.caecorthus.sparkdlc.replay.net.ReplaySnapshot;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandOutput;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The map vote in the replay: a drawn vote belongs to the one round that starts on its map and to no other (not the
 * round already running when it was drawn, not the round after, not a round on another map), a result is void once
 * Wathe picks a map without a ballot, the voter list is cut to the codec cap, and the snapshot carries the vote, with
 * the name of a voter who is not in the roster, through its packet codec; with {@code /sparkdlc mapVoteNames off} the
 * replay shows nothing of the vote, and a world saved before the switch existed keeps naming voters; every ballot of
 * a vote, with its date and time, stays readable to administrators through {@code /sparkdlc mapVoteNames log}
 * whatever the switch says, survives a save and the log keeps only the latest votes. The mixin that feeds the record
 * from Wathe's vote is applied by the boot audit.
 * 回放中的地图投票：抽中的投票只属于在其地图上开始的那一局，不属于别的局（不是抽出时仍在进行的那一局，不是再下一局，也不是在
 * 别的地图上开的局）；Wathe 不经投票直接定图后原结果作废；投票者名单按编解码上限截断；快照经由数据包编解码带上投票，以及
 * 不在名单中的投票者的名字；{@code /sparkdlc mapVoteNames off} 之后回放不显示任何投票信息，开关出现之前保存的世界继续点名
 * 投票者；无论开关如何，管理员都能通过 {@code /sparkdlc mapVoteNames log} 查看一次投票的每一张选票及其日期时间，它们经得起
 * 存档，日志只保留最近的投票。把 Wathe 投票的结果喂给记录的 mixin 由启动审计确认已应用。
 */
public final class ReplayMapVoteGameTest implements FabricGameTest {
    private static final Identifier OTHER_MAP = Identifier.of("sparkdlc_gametest", "replay_vote_other_map");

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "replay_map_vote")
    public void aDrawnVoteBelongsToTheRoundThatStartsOnItsMap(TestContext context) {
        ServerWorld world = context.getWorld();
        MinecraftServer server = world.getServer();
        Identifier map = SlimeMaps.logicalKey(world).getValue();
        UUID first = new UUID(0L, 1L);
        UUID second = new UUID(0L, 2L);
        UUID later = new UUID(0L, 3L);
        ReplayMapVote.clear();
        try {
            ReplayMapVote.drawn(server, map, List.of(second, first));
            expect(ReplayMapVote.current().isEmpty(), "a drawn vote belongs to no round before one starts");

            ReplayMapVote.roundStarted(world);
            expect(voters(ReplayMapVote.current()).equals(List.of(first, second)),
                    "the round on the drawn map shows its voters in a stable order, found " + ReplayMapVote.current());
            expect(ReplayMapVote.current().orElseThrow().map().equals(map), "the vote keeps the drawn map");

            ReplayMapVote.roundStarted(world);
            expect(voters(ReplayMapVote.current()).equals(List.of(first, second)),
                    "a second initialization of the same round must not drop its vote");

            // A vote drawn while the round still runs is the next round's. 对局仍在进行时抽出的投票属于下一局。
            ReplayMapVote.drawn(server, map, List.of(later));
            expect(voters(ReplayMapVote.current()).equals(List.of(first, second)),
                    "a vote drawn mid-round replaced the running round's voters");

            ReplayMapVote.roundReplayed();
            expect(ReplayMapVote.current().isEmpty(), "a vote is spent once its round's replay is made");

            ReplayMapVote.roundStarted(world);
            expect(voters(ReplayMapVote.current()).equals(List.of(later)), "the next round takes the waiting vote");
            ReplayMapVote.roundReplayed();

            ReplayMapVote.roundStarted(world);
            expect(ReplayMapVote.current().isEmpty(), "a round that no vote opened shows the previous round's voters");

            ReplayMapVote.drawn(server, map, List.of(first));
            ReplayMapVote.decidedWithoutBallots();
            ReplayMapVote.roundStarted(world);
            expect(ReplayMapVote.current().isEmpty(),
                    "a round on a map picked without a ballot shows the voters of an earlier vote");

            // A vote for another map is void once a round starts elsewhere: it must not wait for a later round on
            // the map it drew. 投给别的地图的结果在别处开局后即作废，不得等到之后在其地图上开的局。
            ServerWorld elsewhere = null;
            for (ServerWorld candidate : server.getWorlds()) {
                if (!SlimeMaps.logicalKey(candidate).getValue().equals(map)) {
                    elsewhere = candidate;
                    break;
                }
            }
            expect(elsewhere != null, "the test server has only one dimension");
            ReplayMapVote.drawn(server, SlimeMaps.logicalKey(elsewhere).getValue(), List.of(first));
            ReplayMapVote.roundStarted(world);
            expect(ReplayMapVote.current().isEmpty(), "a round on another map shows the voters of the drawn map");
            ReplayMapVote.roundStarted(elsewhere);
            expect(ReplayMapVote.current().isEmpty(), "a vote that lost its round waited for a later one");

            List<UUID> crowd = new ArrayList<>();
            for (int i = 0; i < ReplaySnapshot.MAX_PLAYERS + 5; i++) {
                crowd.add(new UUID(1L, i));
            }
            ReplayMapVote.drawn(server, map, crowd);
            ReplayMapVote.roundStarted(world);
            expect(voters(ReplayMapVote.current()).size() == ReplaySnapshot.MAX_PLAYERS,
                    "the voter list must be cut to the codec cap, or the snapshot cannot be encoded");
        } finally {
            ReplayMapVote.clear();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "replay_map_vote")
    public void theSnapshotCarriesTheVoteThroughItsCodec(TestContext context) {
        ServerWorld world = context.getWorld();
        UUID outsider = new UUID(0L, 7L);
        ReplaySnapshot.MapVote vote = new ReplaySnapshot.MapVote(OTHER_MAP,
                List.of(new ReplaySnapshot.Voter(outsider, "LeftEarly"), new ReplaySnapshot.Voter(new UUID(0L, 8L), "")));

        ReplaySnapshot with = roundTrip(world, snapshot(Optional.of(vote)));
        expect(with.mapVote().equals(Optional.of(vote)),
                "the vote, with the name of a voter outside the roster, must survive the codec, found " + with.mapVote());

        ReplaySnapshot without = roundTrip(world, snapshot(Optional.empty()));
        expect(without.mapVote().isEmpty(), "a round without a vote must stay without one, found " + without.mapVote());
        expect(without.withEndedSecondsAgo(9).mapVote().isEmpty() && with.withEndedSecondsAgo(9).mapVote().equals(Optional.of(vote)),
                "restamping the end time must keep the vote as it is");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "replay_map_vote")
    public void theSwitchKeepsTheVoteOutOfTheReplay(TestContext context) {
        ServerWorld world = context.getWorld();
        MinecraftServer server = world.getServer();
        MapVoteNamesComponent state = MapVoteNamesComponent.KEY.get(server.getScoreboard());
        boolean before = state.isNamed();
        ReplayMapVote.clear();
        try {
            state.setNamed(true);
            ReplayMapVote.drawn(server, SlimeMaps.logicalKey(world).getValue(), List.of(new UUID(0L, 1L)));
            ReplayMapVote.roundStarted(world);
            expect(ReplayMapVote.shown(server).isPresent(), "with the switch on the replay names the voters");

            server.getCommandManager().executeWithPrefix(server.getCommandSource(), "sparkdlc mapVoteNames off");
            expect(ReplayMapVote.shown(server).isEmpty(), "with the switch off the replay must show nothing of the vote");

            // An existing world has no key and must keep naming voters; an "off" must survive a restart.
            // 现有世界没有这个键，必须继续点名投票者；“关闭”必须在重启后仍然有效。
            NbtCompound saved = new NbtCompound();
            state.writeToNbt(saved, server.getRegistryManager());
            MapVoteNamesComponent loaded = new MapVoteNamesComponent(server.getScoreboard(), server);
            loaded.readFromNbt(new NbtCompound(), server.getRegistryManager());
            expect(loaded.isNamed(), "a save from before the switch existed must load as on");
            loaded.readFromNbt(saved, server.getRegistryManager());
            expect(!loaded.isNamed(), "a saved off must load as off");

            server.getCommandManager().executeWithPrefix(server.getCommandSource(), "sparkdlc mapVoteNames on");
            expect(ReplayMapVote.shown(server).isPresent(),
                    "turning the switch back on before the round ends names its voters again");
        } finally {
            state.setNamed(before);
            ReplayMapVote.clear();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "replay_map_vote")
    public void administratorsSeeEveryBallotWhateverTheSwitchSays(TestContext context) {
        ServerWorld world = context.getWorld();
        MinecraftServer server = world.getServer();
        Identifier map = SlimeMaps.logicalKey(world).getValue();
        UUID winner = new UUID(0L, 1L);
        UUID loser = new UUID(0L, 2L);
        MapVoteNamesComponent state = MapVoteNamesComponent.KEY.get(server.getScoreboard());
        boolean before = state.isNamed();
        ReplayMapVote.clear();
        try {
            state.setNamed(false);
            ReplayMapVote.balloted(server, map, Map.of(winner, map, loser, OTHER_MAP));
            ReplayMapVote.roundStarted(world);
            expect(ReplayMapVote.shown(server).isEmpty(), "the switch is off: the replay must name nobody");

            // Neither voter has a known name, so the log shows them by UUID. 两名投票者都没有已知的名字，日志以 UUID 显示。
            List<String> answers = new ArrayList<>();
            server.getCommandManager().executeWithPrefix(recording(world, answers), "sparkdlc mapVoteNames log");
            expect(answers.size() == 3
                            && answers.get(0).matches(".*\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}.*")
                            && answers.get(0).contains(map.toString()),
                    "the log must give the date, the time and the drawn map, then one line per voted map, answered "
                            + answers);
            expect(answers.stream().anyMatch(line -> line.contains(map.toString()) && line.contains(winner.toString()))
                            && answers.stream().anyMatch(
                                    line -> line.contains(OTHER_MAP.toString()) && line.contains(loser.toString())),
                    "the log must name every voter under the map of their ballot, answered " + answers);

            state.setNamed(true);
            expect(voters(ReplayMapVote.shown(server)).equals(List.of(winner)),
                    "the replay names the voters of the drawn map only, found " + ReplayMapVote.shown(server));

            NbtCompound saved = new NbtCompound();
            state.writeToNbt(saved, server.getRegistryManager());
            MapVoteNamesComponent loaded = new MapVoteNamesComponent(server.getScoreboard(), server);
            loaded.readFromNbt(saved, server.getRegistryManager());
            expect(loaded.latest(1).equals(state.latest(1)), "the log must survive a save, found " + loaded.latest(1));

            for (int i = 0; i < MapVoteNamesComponent.MAX_LOGGED_VOTES + 3; i++) {
                loaded.log(new MapVoteNamesComponent.Vote(i, map, List.of()));
            }
            List<MapVoteNamesComponent.Vote> kept = loaded.latest(Integer.MAX_VALUE);
            expect(kept.size() == MapVoteNamesComponent.MAX_LOGGED_VOTES && kept.get(0).endedAtMillis() == 3L,
                    "the log keeps the latest votes and drops the oldest, kept " + kept.size());
        } finally {
            state.setNamed(before);
            ReplayMapVote.clear();
        }
        context.complete();
    }

    private static ReplaySnapshot snapshot(Optional<ReplaySnapshot.MapVote> vote) {
        return new ReplaySnapshot(new UUID(4L, 2L), Identifier.of("wathe", "murder"), Identifier.of("wathe", "none"),
                60, 0, Optional.empty(), vote, List.of(), List.of());
    }

    private static ReplaySnapshot roundTrip(ServerWorld world, ReplaySnapshot snapshot) {
        ByteBuf raw = Unpooled.buffer();
        try {
            RegistryByteBuf buf = new RegistryByteBuf(raw, world.getServer().getRegistryManager());
            ReplaySnapshot.CODEC.encode(buf, snapshot);
            ReplaySnapshot decoded = ReplaySnapshot.CODEC.decode(buf);
            expect(!buf.isReadable(), "the decoder left " + buf.readableBytes() + " bytes unread");
            return decoded;
        } finally {
            raw.release();
        }
    }

    /** A level-4 command source that records what it is told. / 记录收到的消息的 4 级命令源。 */
    private static ServerCommandSource recording(ServerWorld world, List<String> answers) {
        CommandOutput output = new CommandOutput() {
            @Override
            public void sendMessage(Text message) {
                answers.add(message.getString());
            }

            @Override
            public boolean shouldReceiveFeedback() {
                return true;
            }

            @Override
            public boolean shouldTrackOutput() {
                return true;
            }

            @Override
            public boolean shouldBroadcastConsoleToOps() {
                return false;
            }
        };
        String name = "ReplayMapVoteGameTest";
        return new ServerCommandSource(output, Vec3d.ZERO, Vec2f.ZERO, world, 4, name, Text.literal(name),
                world.getServer(), null);
    }

    private static List<UUID> voters(Optional<ReplaySnapshot.MapVote> vote) {
        return vote.map(v -> v.voters().stream().map(ReplaySnapshot.Voter::uuid).toList()).orElse(List.of());
    }

    private static void expect(boolean condition, String message) {
        if (!condition) {
            throw new GameTestException(message);
        }
    }
}
