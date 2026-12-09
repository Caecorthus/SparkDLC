package dev.caecorthus.sparkdlc.round.mapreset;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeNbt;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import dev.doctor4t.wathe.config.datapack.MapEnhancementsConfiguration;
import dev.doctor4t.wathe.config.datapack.MapRegistry;
import dev.doctor4t.wathe.config.datapack.MapRegistryEntry;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.SharedConstants;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ChunkSerializer;

/**
 * The vote/editing isolation regression, replaying the production incident shape on a real server: a player deep
 * inside a map editing session is in tool mode for the whole membership, so the match vote treats them as absent.
 * Five stages, in order:
 * <ol>
 * <li>One real editor online and nobody else: {@code startVoting} never arms the vote, and the selection pipeline
 * demands no match copy — the exact heap pressure the frozen 1 GiB production server folded onto itself.</li>
 * <li>A participant's ballot cast before entering the editing session is withdrawn within a tick of the open, and
 * a ballot cast while editing never lands.</li>
 * <li>With zero participants the in-flight vote freezes exactly in place instead of finishing; the moment a
 * participant is back it resumes counting down.</li>
 * <li>The preheat demand parked while only editors were online resumes by itself once a participant is online:
 * the copy reaches READY without any new selection, and the editing session is untouched throughout.</li>
 * </ol>
 * 真实服务端上的投票/编辑隔离回归，按生产事故形态重放：深入地图编辑会话的玩家在整个成员资格期间处于工具模式，
 * 因此比赛投票视其不在场。四个阶段依次：仅一名真实编辑者在线时投票不武装且选图管线不要副本；进入编辑前的在途票
 * 被撤出、编辑中的投票不落地；零参与者时在途投票原地冻结、参与者回来即恢复倒计时；被搁置的预热需求在参与者在线后
 * 自行恢复到 READY，编辑会话全程不受干扰。
 */
public final class SlimeEditorVoteGameTest implements FabricGameTest {
    private static final Identifier VOTE_MAP_A = Identifier.of("sparkdlc_gametest", "vote_map_a");
    private static final Identifier VOTE_MAP_B = Identifier.of("sparkdlc_gametest", "vote_map_b");

    // ---------------------------------------------------------------------------------------------
    // Step sequencer, same discipline as the editing lifecycle suite
    // ---------------------------------------------------------------------------------------------

    @FunctionalInterface
    private interface StepBody {
        boolean run(TestContext context) throws Exception;
    }

    private record Step(String name, StepBody body, int timeoutTicks) {
    }

    private static void poll(TestContext context, List<Step> steps, int index, int attempt) {
        Step step = steps.get(index);
        context.assertTrue(attempt <= step.timeoutTicks(), "editor vote step timed out: " + step.name());
        context.waitAndRun(1, () -> {
            boolean finished;
            try {
                finished = step.body().run(context);
            } catch (RuntimeException failure) {
                throw failure;
            } catch (Exception failure) {
                throw new net.minecraft.test.GameTestException("editor vote step crashed: " + step.name() + ": " + failure);
            }
            if (finished) {
                if (index + 1 == steps.size()) {
                    context.complete();
                } else {
                    poll(context, steps, index + 1, 0);
                }
            } else {
                poll(context, steps, index, attempt + 1);
            }
        });
    }

    private static final class Editor extends FakePlayer {
        private Editor(ServerWorld world, GameProfile profile) {
            super(world, profile);
        }

        static Editor create(ServerWorld world, String name) {
            return new Editor(world, new GameProfile(UUID.randomUUID(), name));
        }
    }

    /** A player that actually populates a world's player list, exactly like the managed lifecycle fixture. */
    private static ServerPlayerEntity onlineActor(ServerWorld world, String name) {
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world,
                new GameProfile(UUID.randomUUID(), name),
                net.minecraft.network.packet.c2s.common.SyncedClientOptions.createDefault()) {
            @Override public void tick() { }
        };
        player.networkHandler = new net.fabricmc.fabric.impl.event.interaction.FakePlayerNetworkHandler(player);
        world.onPlayerConnected(player);
        return player;
    }

    private static void removeOnline(ServerPlayerEntity player) {
        player.getServerWorld().removePlayer(player, net.minecraft.entity.Entity.RemovalReason.DISCARDED);
    }

    private static SlimeTemplateStore realStore(MinecraftServer server) {
        return new SlimeTemplateStore(server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/slime-templates"));
    }

    private static void writeInitialTemplate(ServerWorld source, SlimeTemplateStore store, String mapId,
            net.minecraft.world.chunk.WorldChunk chunk) throws Exception {
        NbtCompound chunkTag = ChunkSerializer.serialize(source, chunk);
        NbtCompound properties = source.getServer().getSaveProperties().cloneWorldNbt(source.getRegistryManager(), null);
        properties.put("GameRules", source.getGameRules().toNbt());
        NbtCompound metadata = new NbtCompound();
        metadata.putString("MapId", mapId);
        metadata.putInt("DataVersion", SharedConstants.getGameVersion().getSaveVersion().getId());
        metadata.put("Properties", properties);
        NbtCompound variables = new NbtCompound();
        MapVariablesWorldComponent.KEY.get(source).writeToNbt(variables, source.getRegistryManager());
        // A template is prepared only when it can host a round: the fixture map enters at a spawn inside its
        // (Wathe default) play area, next to its spectator spawn.
        // 模板只有在能够开局时才会被准备：夹具地图从其（Wathe 默认）游玩区内、旁观出生点旁边的出生点入场。
        variables.putDouble("spawnPosX", -60.0);
        variables.putDouble("spawnPosY", 133.0);
        variables.putDouble("spawnPosZ", -535.5);
        metadata.put("MapVariables", variables);
        try (SlimeTemplateStore.Writer writer = store.begin(mapId)) {
            writer.put("metadata.nbt", SlimeNbt.encode(metadata));
            writer.put(SlimeChunkIo.entry("region", chunk.getPos()), SlimeNbt.encode(chunkTag));
            writer.publish();
        }
    }

    private static void removeStoredMap(MinecraftServer server, String mapId) throws java.io.IOException {
        Path storeDir = server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/slime-templates");
        int colon = mapId.indexOf(':');
        Path dir = storeDir.resolve(escapeSegmentForTest(mapId.substring(0, colon)));
        String[] segments = mapId.substring(colon + 1).split("/", -1);
        for (int i = 0; i < segments.length - 1; i++) {
            dir = dir.resolve(escapeSegmentForTest(segments[i]));
        }
        java.nio.file.Files.deleteIfExists(dir.resolve(escapeSegmentForTest(segments[segments.length - 1]) + ".sparkmap"));
        java.nio.file.Files.deleteIfExists(draftFile(server, mapId));
    }

    private static String escapeSegmentForTest(String segment) {
        StringBuilder out = new StringBuilder(segment.length() + 4);
        for (int i = 0; i < segment.length(); i++) {
            char c = segment.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-') {
                out.append(c);
            } else {
                out.append('=').append(Character.forDigit((c >> 4) & 0xF, 16)).append(Character.forDigit(c & 0xF, 16));
            }
        }
        return out.toString();
    }

    private static Path draftFile(MinecraftServer server, String mapId) {
        StringBuilder escaped = new StringBuilder();
        for (int i = 0; i < mapId.length(); i++) {
            char c = mapId.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-') {
                escaped.append(c);
            } else {
                escaped.append('=').append(Character.forDigit((c >> 4) & 0xF, 16)).append(Character.forDigit(c & 0xF, 16));
            }
        }
        String namespace = mapId.substring(0, mapId.indexOf(':'));
        return server.getSavePath(WorldSavePath.ROOT)
                .resolve("sparkdlc/slime-templates").resolve(namespace).resolve("_drafts")
                .resolve(escaped + ".sdraft");
    }

    private static MapEnhancementsConfiguration enhancements() {
        return new MapEnhancementsConfiguration(List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty());
    }

    // ---------------------------------------------------------------------------------------------
    // The suite: one sequential test because the vote component and the editing sessions are server-wide singletons
    // ---------------------------------------------------------------------------------------------

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_editor_vote_suite", tickLimit = 6000)
    public void editorVoteIsolationEndToEnd(TestContext context) throws Exception {
        ServerWorld source = context.getWorld();
        MinecraftServer server = source.getServer();
        String mapId = source.getRegistryKey().getValue().toString();
        BlockPos chestPos = context.getAbsolutePos(new BlockPos(1, 2, 1));

        MapVotingComponent voting = MapVotingComponent.KEY.get(server.getScoreboard());
        HashMap<Identifier, MapRegistryEntry> previousMaps = new HashMap<>(MapRegistry.getInstance().getMaps());
        AtomicReference<ServerPlayerEntity> editor = new AtomicReference<>();
        AtomicReference<ServerPlayerEntity> participant = new AtomicReference<>();
        AtomicReference<SlimeMapEdits.Session> session = new AtomicReference<>();
        int[] freezeProbe = {-1, 0};
        int[] resumeProbe = {-1};

        List<Step> steps = new ArrayList<>();

        // 1. Fixture: a real template for the overworld source map, two registered vote entries, a clean vote.
        steps.add(new Step("fixture", ctx -> {
            voting.reset();
            removeStoredMap(server, mapId);
            source.setBlockState(chestPos, Blocks.CHEST.getDefaultState());
            ((ChestBlockEntity) source.getBlockEntity(chestPos)).setStack(0, new ItemStack(Items.EMERALD, 1));
            writeInitialTemplate(source, realStore(server), mapId, source.getChunk(chestPos.getX() >> 4, chestPos.getZ() >> 4));
            // A map without a template is listed as unavailable instead of being offered, so the two vote
            // entries are published templates too.
            // 没有模板的地图会被列为不可用而不是供人选择，因此两个投票条目同样是已发布的模板。
            for (Identifier voteMap : List.of(VOTE_MAP_A, VOTE_MAP_B)) {
                removeStoredMap(server, voteMap.toString());
                writeInitialTemplate(source, realStore(server), voteMap.toString(),
                        source.getChunk(chestPos.getX() >> 4, chestPos.getZ() >> 4));
            }
            MapRegistry registry = MapRegistry.getInstance();
            registry.clear();
            registry.register(VOTE_MAP_A, new MapRegistryEntry(VOTE_MAP_A, "Vote A", Optional.empty(), enhancements(), 1, 16));
            registry.register(VOTE_MAP_B, new MapRegistryEntry(VOTE_MAP_B, "Vote B", Optional.empty(), enhancements(), 1, 16));
            return true;
        }, 20));

        // 2. Stage one — the production shape: exactly one real editor online, nobody else. The vote must not arm
        //    at all, and the selection pipeline must not materialize a match copy for an empty round population.
        steps.add(new Step("editor-only-online", ctx -> {
            editor.set(onlineActor(source, "vote-editor"));
            session.set(SlimeMapEdits.open(source, editor.get()));
            ctx.assertTrue(SlimeMapEdits.current(editor.get()) == session.get(),
                    "the editor has no real editing membership");
            return true;
        }, 20));

        steps.add(new Step("vote-refused-without-participants", ctx -> {
            ctx.assertTrue(!voting.isVotingActive(), "a leftover vote survived the fixture reset");
            voting.startVoting();
            ctx.assertTrue(!voting.isVotingActive(),
                    "the vote armed for a population of exactly one editor");
            return true;
        }, 30));

        steps.add(new Step("selection-demands-no-copy", ctx -> {
            SlimeMaps.registerMap(source);
            SlimeMaps.selected(server, source.getRegistryKey().getValue());
            return true;
        }, 20));

        steps.add(new Step("no-copy-materialized", ctx -> {
            assertNotFailed(ctx, source);
            ctx.assertTrue(matchCopyOf(server, source) == null,
                    "a match copy was materialized while nobody but editors was online");
            return true;
        }, 120));

        // 3. Stage two — with a participant back the vote arms and runs; the in-flight ballot of a player entering
        //    editing is withdrawn, and a ballot cast while editing never lands.
        steps.add(new Step("vote-arms-with-participant", ctx -> {
            participant.set(onlineActor(source, "VoteParticipant"));
            voting.startVoting();
            ctx.assertTrue(voting.isVotingActive(),
                    "the vote did not arm with a real participant online");
            voting.castVote(participant.get().getUuid(), 0);
            ctx.assertTrue(voting.getVotedMapIndex(participant.get().getUuid()) == 0,
                    "the participant's ballot did not land");
            return true;
        }, 20));

        steps.add(new Step("participant-enters-editing", ctx -> {
            // The participant opens an editing membership of their own: two editors now, zero participants —
            // the ballot they already cast must leave the tally within a tick.
            SlimeMapEdits.open(source, participant.get());
            ctx.assertTrue(VoteParticipation.isToolUser(participant.get()),
                    "the participant's own editing membership is invisible");
            return true;
        }, 20));

        steps.add(new Step("inflight-ballot-withdrawn", ctx -> {
            if (voting.getVotedMapIndex(participant.get().getUuid()) != -1) return false;
            ctx.assertTrue(voting.getPlayerVoteCount() == 0,
                    "the withdrawn ballot still counts toward the tally");
            ctx.assertTrue(voting.getVoteCounts()[0] == 0,
                    "the withdrawn ballot still weighs in the weighted selection");
            return true;
        }, 60));

        steps.add(new Step("editor-ballot-refused", ctx -> {
            voting.castVote(participant.get().getUuid(), 1);
            ctx.assertTrue(voting.getVotedMapIndex(participant.get().getUuid()) == -1,
                    "a ballot cast inside the editing session landed");
            ctx.assertTrue(voting.getVoteCounts()[1] == 0,
                    "a refused ballot still moved the tally");
            return true;
        }, 20));

        // 4. Stage three — zero participants: the vote freezes exactly in place instead of finishing. Fifteen
        //    consecutive observations of one unchanged countdown value prove the freeze; a finishing vote would
        //    have raced past it long before.
        steps.add(new Step("countdown-frozen", ctx -> {
            ctx.assertTrue(voting.isVotingActive(), "the vote concluded while nobody but editors was online");
            int current = voting.getVotingTicksRemaining();
            if (freezeProbe[0] < 0) {
                freezeProbe[0] = current;
                freezeProbe[1] = 0;
                return false;
            }
            ctx.assertTrue(current == freezeProbe[0],
                    "the vote countdown advanced with zero participants: " + freezeProbe[0] + " -> " + current);
            freezeProbe[1]++;
            return freezeProbe[1] >= 15;
        }, 40));

        // 5. A returning participant unfreezes the vote and the countdown drops again. The participant's own
        //    editing membership is force-closed first, so the rejoined player is a plain lobby player.
        steps.add(new Step("vote-unfreezes-on-return", ctx -> {
            SlimeMapEdits.close(participant.get());
            removeOnline(participant.get());
            participant.set(null);
            participant.set(onlineActor(source, "VoteParticipant"));
            return VoteParticipation.participantsOnline(server) > 0;
        }, 30));

        steps.add(new Step("countdown-resumes", ctx -> {
            ctx.assertTrue(voting.isVotingActive(), "the vote concluded instead of resuming");
            int current = voting.getVotingTicksRemaining();
            if (resumeProbe[0] < 0) {
                resumeProbe[0] = current;
                return false;
            }
            if (current < resumeProbe[0]) return true;
            return false;
        }, 40));

        // 6. Stage four — the parked preheat demand resumes on its own with a participant online: no new selection
        //    is issued anywhere in this suite, yet the copy finishes preparing and reaches READY.
        steps.add(new Step("preheat-resumes", ctx -> {
            assertNotFailed(ctx, source);
            if (matchCopyOf(server, source) == null) return false;
            var status = SlimeMaps.status(source);
            return status != null && status.phase() == SlimeMaps.Phase.READY;
        }, 900));

        steps.add(new Step("edit-session-untouched", ctx -> {
            ctx.assertTrue(SlimeMapEdits.current(editor.get()) == session.get(),
                    "the vote machinery disturbed the editing session");
            ctx.assertTrue(!session.get().failed(), "the editing session failed: " + session.get().failure());
            return true;
        }, 10));

        // 7. Cleanup: the vote, the editing memberships and the registry return to their fixture state. With the
        //    participant gone the population is editors-only again, so the unused prepared copy is parked rather
        //    than left resident — the suite must not leak a whole world into later tests.
        steps.add(new Step("cleanup", ctx -> {
            voting.reset();
            removeOnline(participant.get());
            participant.set(null);
            SlimeMapEdits.close(editor.get());
            removeOnline(editor.get());
            MapRegistry registry = MapRegistry.getInstance();
            registry.clear();
            previousMaps.forEach(registry::register);
            removeStoredMap(server, VOTE_MAP_A.toString());
            removeStoredMap(server, VOTE_MAP_B.toString());
            return true;
        }, 10));

        steps.add(new Step("copy-parked-again", ctx -> {
            return VoteParticipation.participantsOnline(server) == 0
                    && matchCopyOf(server, source) == null;
        }, 900));

        poll(context, steps, 0, 0);
    }

    private static void assertNotFailed(TestContext ctx, ServerWorld source) {
        var status = SlimeMaps.status(source);
        if (status != null && status.phase() == SlimeMaps.Phase.FAILED) {
            ctx.assertTrue(false, "Slime map entered FAILED during the vote isolation suite: " + status.failure());
        }
    }

    /**
     * The round-lifecycle copy of one source map, or null. {@code NativeSlimeWorld.forSource} picks whichever
     * instance streams first — including the editing copy this suite deliberately keeps open — so the assertions
     * must distinguish: a copy is a match copy exactly when it is a runtime of the source and not an editor copy.
     * {@code NativeSlimeWorld.forSource} 取到的是流中第一个实例——包括本套件故意保持打开的编辑副本——因此断言必须区分：
     * 一个副本是比赛副本，当且仅当它是该源的运行时且不是编辑副本。
     */
    private static net.minecraft.server.world.ServerWorld matchCopyOf(MinecraftServer server, ServerWorld source) {
        for (ServerWorld world : server.getWorlds()) {
            NativeSlimeWorld instance = NativeSlimeWorld.find(world);
            if (instance != null && !instance.editor()
                    && instance.sourceKey().equals(source.getRegistryKey())) {
                return world;
            }
        }
        return null;
    }
}
