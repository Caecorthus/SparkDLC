package dev.caecorthus.sparkdlc.replay;

import dev.caecorthus.sparkdlc.replay.net.ReplaySnapshot;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The map vote in the replay: a drawn vote belongs to the one round that starts on its map and to no other (not the
 * round already running when it was drawn, not the round after, not a round on another map), a result is void once
 * Wathe picks a map without a ballot, the voter list is cut to the codec cap, and the snapshot carries the vote, with
 * the name of a voter who is not in the roster, through its packet codec. The mixin that feeds the record from Wathe's
 * vote is applied by the boot audit.
 * 回放中的地图投票：抽中的投票只属于在其地图上开始的那一局，不属于别的局（不是抽出时仍在进行的那一局，不是再下一局，也不是在
 * 别的地图上开的局）；Wathe 不经投票直接定图后原结果作废；投票者名单按编解码上限截断；快照经由数据包编解码带上投票，以及
 * 不在名单中的投票者的名字。把 Wathe 投票的结果喂给记录的 mixin 由启动审计确认已应用。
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

    private static List<UUID> voters(Optional<ReplaySnapshot.MapVote> vote) {
        return vote.map(v -> v.voters().stream().map(ReplaySnapshot.Voter::uuid).toList()).orElse(List.of());
    }

    private static void expect(boolean condition, String message) {
        if (!condition) {
            throw new GameTestException(message);
        }
    }
}
