package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.component.MapControlComponent;
import dev.caecorthus.sparkdlc.round.mapcontrol.MapControl;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import dev.doctor4t.wathe.config.datapack.MapEnhancementsConfiguration;
import dev.doctor4t.wathe.config.datapack.MapRegistry;
import dev.doctor4t.wathe.config.datapack.MapRegistryEntry;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.server.command.CommandOutput;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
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
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Administrator map control: a closed map leaves the vote list built by Wathe's {@code startVoting} and is listed as
 * unavailable with the closed reason; open maps and maps already unavailable for their player count are untouched;
 * the closed set survives a save and load. Wathe registers maps under a logical id whose dimension id may differ, so
 * closing normalizes to the dimension id while every entry point accepts either id, state written under the logical
 * id (before the normalization) still filters, and an explicit {@code on} clears it; opening a stale key of an
 * unregistered map just clears the leftover state. The mixin that calls the filter is applied by the boot audit.
 * 管理员地图控制：被关闭的地图离开 Wathe {@code startVoting} 建好的投票列表，并以关闭原因列为不可用；开启的地图与已因人数
 * 不可用的地图不受影响；关闭集合在保存与读取后保持不变。Wathe 以逻辑 ID 注册地图而维度 ID 可以不同，因此关闭时规范化到
 * 维度 ID，而每个入口两种 ID 都接受；规范化之前以逻辑 ID 写入的状态仍能过滤，显式的 {@code on} 会清除它；开启未注册地图的
 * 残留键只是清除遗留状态。调用过滤的 mixin 由启动审计确认已应用。
 */
public final class MapControlGameTest implements FabricGameTest {
    private static final Identifier CLOSED = Identifier.of("sparkdlc_gametest", "closed_map");
    private static final Identifier OPEN = Identifier.of("sparkdlc_gametest", "open_map");
    private static final Identifier TOO_SMALL = Identifier.of("sparkdlc_gametest", "too_small_map");
    private static final Identifier LOGICAL = Identifier.of("sparkdlc_gametest", "split_map");
    private static final Identifier DIMENSION = Identifier.of("sparkdlc_gametest", "split_map_dim");
    private static final Identifier STALE = Identifier.of("sparkdlc_gametest", "stale_map");

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aClosedMapLeavesTheVoteAndIsListedAsClosed(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        MapControlComponent state = MapControl.state(server);
        Set<Identifier> before = new TreeSet<>(state.disabledMaps());
        try {
            expect(state.setDisabled(CLOSED, true), "closing an open map changes the state");
            expect(!state.setDisabled(CLOSED, true), "closing a closed map again changes nothing");

            List<MapVotingComponent.VotingMapEntry> available = new ArrayList<>(List.of(
                    new MapVotingComponent.VotingMapEntry(CLOSED, "Closed", "", 1, 16),
                    new MapVotingComponent.VotingMapEntry(OPEN, "Open", "", 1, 16)));
            List<MapVotingComponent.UnavailableMapEntry> unavailable = new ArrayList<>(List.of(
                    new MapVotingComponent.UnavailableMapEntry(TOO_SMALL, "Too small", "max_players:2")));
            MapControl.removeClosedMaps(server, available, unavailable);

            expect(available.size() == 1 && available.get(0).dimensionId().equals(OPEN),
                    "only the open map stays in the vote, found " + available);
            expect(unavailable.size() == 2, "the closed map joins the unavailable list, found " + unavailable);
            expect(unavailable.get(0).reason().equals("max_players:2"),
                    "a map unavailable for its player count keeps Wathe's reason");
            expect(unavailable.get(1).dimensionId().equals(CLOSED)
                            && unavailable.get(1).displayName().equals("Closed")
                            && unavailable.get(1).reason().equals(MapControl.CLOSED_REASON),
                    "the closed map is listed with the closed reason, found " + unavailable.get(1));
            expect(!MapControl.CLOSED_REASON.contains(":"),
                    "the closed reason must not look like Wathe's 'min_players:N' / 'max_players:N'");

            NbtCompound saved = new NbtCompound();
            state.writeToNbt(saved, server.getRegistryManager());
            MapControlComponent loaded = new MapControlComponent(server.getScoreboard());
            loaded.readFromNbt(saved, server.getRegistryManager());
            expect(loaded.isDisabled(CLOSED) && !loaded.isDisabled(OPEN), "the closed set survives a save and load");

            expect(state.setDisabled(CLOSED, false), "opening a closed map changes the state");
            List<MapVotingComponent.VotingMapEntry> reopened = new ArrayList<>(List.of(
                    new MapVotingComponent.VotingMapEntry(CLOSED, "Closed", "", 1, 16)));
            MapControl.removeClosedMaps(server, reopened, new ArrayList<>());
            expect(reopened.size() == 1, "a reopened map takes part in the vote again");
        } finally {
            restoreState(state, before);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void logicalAndDimensionIdsShareOneClosedState(TestContext context) {
        ServerWorld world = context.getWorld();
        MinecraftServer server = world.getServer();
        MapRegistry registry = MapRegistry.getInstance();
        HashMap<Identifier, MapRegistryEntry> previous = new HashMap<>(registry.getMaps());
        MapControlComponent state = MapControl.state(server);
        Set<Identifier> before = new TreeSet<>(state.disabledMaps());
        try {
            registry.clear();
            registry.register(LOGICAL, new MapRegistryEntry(DIMENSION, "Split", Optional.empty(), enhancements(), 1, 16));

            // Closing through the logical id normalizes to the dimension id the vote entries carry.
            // 通过逻辑 ID 关闭时规范化到投票条目携带的维度 ID。
            expect(MapControl.close(server, LOGICAL), "closing through the logical id changes the state");
            expect(state.isDisabled(DIMENSION) && !state.isDisabled(LOGICAL),
                    "the closed state is stored under the dimension id, found " + state.disabledMaps());
            expect(MapControl.isClosed(server, LOGICAL) && MapControl.isClosed(server, DIMENSION),
                    "both ids read the shared closed state");

            List<MapVotingComponent.VotingMapEntry> available = new ArrayList<>(List.of(
                    new MapVotingComponent.VotingMapEntry(DIMENSION, "Split", "", 1, 16)));
            MapControl.removeClosedMaps(server, available, new ArrayList<>());
            expect(available.isEmpty(), "a map closed through its logical id leaves the vote");

            // Opening through the dimension id clears the state again.
            // 通过维度 ID 开启时清除状态。
            expect(MapControl.open(server, DIMENSION), "opening through the dimension id changes the state");
            expect(!MapControl.isClosed(server, LOGICAL) && !MapControl.isClosed(server, DIMENSION),
                    "both ids read the reopened state");

            // Closing through the dimension id works just the same.
            // 通过维度 ID 关闭同样生效。
            expect(MapControl.close(server, DIMENSION), "closing through the dimension id changes the state");
            expect(MapControl.isClosed(server, LOGICAL), "the logical id reads the dimension-keyed closed state");
            expect(MapControl.open(server, LOGICAL), "opening through the logical id changes the state");
            expect(!MapControl.isClosed(server, DIMENSION), "the reopened state is shared");

            // State written before the normalization — keyed by the logical id — still filters,
            // and one explicit open through the dimension id clears it.
            // 规范化之前以逻辑 ID 写入的状态仍能过滤，一次通过维度 ID 的显式开启会清除它。
            expect(state.setDisabled(LOGICAL, true), "seeding the pre-normalization logical-keyed state");
            List<MapVotingComponent.VotingMapEntry> legacy = new ArrayList<>(List.of(
                    new MapVotingComponent.VotingMapEntry(DIMENSION, "Split", "", 1, 16)));
            MapControl.removeClosedMaps(server, legacy, new ArrayList<>());
            expect(legacy.isEmpty(), "logical-keyed closed state still filters the dimension entry");
            expect(MapControl.open(server, DIMENSION), "the explicit open changes the legacy state");
            expect(state.disabledMaps().stream().noneMatch(key -> key.equals(LOGICAL) || key.equals(DIMENSION)),
                    "the explicit open cleared every covering key, found " + state.disabledMaps());
        } finally {
            registry.clear();
            previous.forEach(registry::register);
            restoreState(state, before);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void openingAnUnregisteredStaleKeyJustClearsIt(TestContext context) {
        ServerWorld world = context.getWorld();
        MapControlComponent state = MapControl.state(context.getWorld().getServer());
        Set<Identifier> before = new TreeSet<>(state.disabledMaps());
        try {
            expect(MapControl.entryOf(STALE) == null, "the stale key must stay unregistered for this test");
            expect(state.setDisabled(STALE, true), "seeding the stale closed state");
            // The open-validation guards registered maps only: a leftover key of a map the registry no longer
            // lists clears without a template or configuration check.
            // 开启校验只守护已注册的地图：注册表已不列出的地图的遗留键不经模板或配置检查即清除。
            NbtCompound opened = dev.caecorthus.sparkdlc.mapedit.MapMaintenanceService.updateVoteAvailability(world.getServer(), STALE, true);
            expect(opened.getString("state").equals("done"), "opening the stale key succeeds, answered " + opened);
            expect(!state.isDisabled(STALE), "the stale key is cleared");
            expect(world.getServer().getCommandManager().getDispatcher().getRoot().getChild("sparkdlc").getChild("mapControl") == null,
                    "map control belongs to the editor, not a standalone command");
            NbtCompound unknown = dev.caecorthus.sparkdlc.mapedit.MapMaintenanceService.updateVoteAvailability(world.getServer(), STALE, false);
            expect(unknown.getString("state").equals("blocked"),
                    "closing an unregistered key is refused, answered " + unknown);
            expect(!state.isDisabled(STALE), "the refused close writes nothing");
        } finally {
            restoreState(state, before);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapcontrol_editor")
    public void editorRefusesToEnableAnUnconfiguredRegisteredMap(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        MapRegistry registry = MapRegistry.getInstance();
        Identifier map = Identifier.of("sparkdlc_gametest", "editor_unconfigured");
        var previous = new HashMap<>(registry.getMaps());
        var state = MapControl.state(server);
        var before = new TreeSet<>(state.disabledMaps());
        try {
            registry.register(map, new MapRegistryEntry(map, "Unconfigured", Optional.empty(), enhancements(), 1, 16));
            MapControl.close(server, map);
            NbtCompound result = dev.caecorthus.sparkdlc.mapedit.MapMaintenanceService.updateVoteAvailability(server, map, true);
            expect(result.getString("state").equals("blocked"), "unconfigured map unexpectedly enabled: " + result);
            expect(!result.getList("reasons", net.minecraft.nbt.NbtElement.STRING_TYPE).isEmpty(), "the editor needs concrete validation reasons");
            expect(MapControl.isClosed(server, map), "a rejected enable must leave the map closed");
            NbtCompound disabled = dev.caecorthus.sparkdlc.mapedit.MapMaintenanceService.updateVoteAvailability(server, map, false);
            expect(disabled.getString("state").equals("done") && disabled.getBoolean("voteClosed"), "disabling remains idempotent");
        } finally {
            registry.clear(); previous.forEach(registry::register); restoreState(state, before);
        }
        context.complete();
    }

    private static void restoreState(MapControlComponent state, Set<Identifier> before) {
        for (Identifier map : new TreeSet<>(state.disabledMaps())) {
            state.setDisabled(map, false);
        }
        for (Identifier map : before) {
            state.setDisabled(map, true);
        }
    }

    private static MapEnhancementsConfiguration enhancements() {
        return new MapEnhancementsConfiguration(List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty());
    }

    /** Runs a command the way the server does and returns everything it answered. / 按服务器的方式执行命令，返回它的全部应答。 */
    private static List<String> run(ServerWorld world, String command) {
        List<String> answers = new ArrayList<>();
        world.getServer().getCommandManager()
                .executeWithPrefix(source(world, 4, answers), command);
        return answers;
    }

    /** A command source that records what it is told instead of broadcasting it. / 记录收到的消息而不广播的命令源。 */
    private static ServerCommandSource source(ServerWorld world, int level, List<String> answers) {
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
        String name = "MapControlGameTest";
        return new ServerCommandSource(output, Vec3d.ZERO, Vec2f.ZERO, world, level, name, Text.literal(name),
                world.getServer(), null);
    }

    private static void expect(boolean condition, String message) {
        if (!condition) {
            throw new GameTestException(message);
        }
    }
}
