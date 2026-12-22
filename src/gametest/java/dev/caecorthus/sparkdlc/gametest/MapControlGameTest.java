package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.component.MapControlComponent;
import dev.caecorthus.sparkdlc.mapedit.MapRules;
import dev.caecorthus.sparkdlc.round.mapcontrol.LegacyMapMode;
import dev.caecorthus.sparkdlc.round.mapcontrol.MapControl;
import dev.caecorthus.sparkdlc.round.mapreset.LobbyRules;
import dev.caecorthus.sparkdlc.round.mapreset.SharedLobbyConfig;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.doctor4t.wathe.WatheConfig;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import dev.doctor4t.wathe.config.datapack.MapEnhancementsConfiguration;
import dev.doctor4t.wathe.config.datapack.MapRegistry;
import dev.doctor4t.wathe.config.datapack.MapRegistryEntry;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.CommonPongC2SPacket;
import net.minecraft.network.packet.s2c.common.CommonPingS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandOutput;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Administrator map control: a closed map leaves both lists built by Wathe's {@code startVoting};
 * open maps and maps unavailable only for their player count are untouched;
 * the closed set survives a save and load. Wathe registers maps under a logical id whose dimension id may differ, so
 * closing normalizes to the dimension id while every entry point accepts either id, state written under the logical
 * id (before the normalization) still filters, and an explicit {@code on} clears it; opening a stale key of an
 * unregistered map just clears the leftover state. {@code /sparkdlc mapControl} lists and switches the maps from a
 * source without a player (console, RCON, command block) through the same server path as the map editor, prints why
 * a map cannot be turned on, and asks the administrator permission. The mixin that calls the filter is applied by
 * the boot audit.
 *
 * <p>The old-rounds switch ({@code /sparkdlc slimeMap legacy}) keeps its flag in the same component and is tested
 * here too: it is refused in both directions during a round, switching it off selects the map of the last vote
 * again, its lobby repair also covers a lobby file without a ready area, and its vote leaves out a map whose
 * dimension is not loaded.
 * 管理员地图控制：被关闭的地图离开 Wathe {@code startVoting} 建好的两份投票列表，开启的地图与仅因人数不可用的地图
 * 不受影响；关闭集合在保存与读取后保持不变。Wathe 以逻辑 ID 注册地图而维度 ID 可以不同，因此关闭时规范化到
 * 维度 ID，而每个入口两种 ID 都接受；规范化之前以逻辑 ID 写入的状态仍能过滤，显式的 {@code on} 会清除它；开启未注册地图的
 * 残留键只是清除遗留状态。{@code /sparkdlc mapControl} 可由没有玩家的命令源（控制台、RCON、命令方块）列出并开关地图，
 * 走的是与地图编辑器相同的服务端路径，会输出地图无法开启的原因，并要求管理员权限。调用过滤的 mixin 由启动审计确认已应用。
 *
 * <p>旧版开局开关（{@code /sparkdlc slimeMap legacy}）的标记存在同一个组件里，也在这里测试：对局期间两个方向的切换都被拒绝；
 * 关闭它会重新选中上一次投票的地图；它的大厅修复也覆盖不带准备区的大厅文件；它的投票不列出维度未加载的地图。
 */
public final class MapControlGameTest implements FabricGameTest {
    private static final Identifier CLOSED = Identifier.of("sparkdlc_gametest", "closed_map");
    private static final Identifier OPEN = Identifier.of("sparkdlc_gametest", "open_map");
    private static final Identifier TOO_SMALL = Identifier.of("sparkdlc_gametest", "too_small_map");
    private static final Identifier LOGICAL = Identifier.of("sparkdlc_gametest", "split_map");
    private static final Identifier DIMENSION = Identifier.of("sparkdlc_gametest", "split_map_dim");
    private static final Identifier STALE = Identifier.of("sparkdlc_gametest", "stale_map");

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aClosedMapLeavesBothVoteLists(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        MapControlComponent state = MapControl.state(server);
        Set<Identifier> before = new TreeSet<>(state.disabledMaps());
        try {
            expect(state.setDisabled(CLOSED, true), "closing an open map changes the state");
            expect(!state.setDisabled(CLOSED, true), "closing a closed map again changes nothing");

            List<MapVotingComponent.VotingMapEntry> available = new ArrayList<>(List.of(
                    new MapVotingComponent.VotingMapEntry(CLOSED, "Closed", "", 1, 16),
                    new MapVotingComponent.VotingMapEntry(OPEN, "Open", "", 1, 16)));
            var tooSmall = new MapVotingComponent.UnavailableMapEntry(TOO_SMALL, "Too small", "max_players:2");
            List<MapVotingComponent.UnavailableMapEntry> unavailable = new ArrayList<>(List.of(
                    tooSmall, new MapVotingComponent.UnavailableMapEntry(CLOSED, "Closed", "min_players:8"),
                    new MapVotingComponent.UnavailableMapEntry(STALE, "Old vote", MapControl.CLOSED_REASON),
                    new MapVotingComponent.UnavailableMapEntry(DIMENSION, "Incomplete", MapControl.INCOMPLETE_REASON)));
            MapControl.removeClosedMaps(server, available, unavailable);

            expect(available.size() == 1 && available.get(0).dimensionId().equals(OPEN),
                    "only the open map stays in the vote, found " + available);
            expect(unavailable.equals(List.of(tooSmall)),
                    "only the public map with its original player-count reason should stay, found " + unavailable);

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

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapcontrol_vote")
    public void aRunningVoteNeverSyncsOrSelectsHiddenMaps(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        var registry = MapRegistry.getInstance();
        var previous = new HashMap<>(registry.getMaps());
        var state = MapControl.state(server);
        var before = new TreeSet<>(state.disabledMaps());
        boolean legacyBefore = state.legacyMaps();
        boolean ignoreLimit = WatheConfig.ignoreMapPlayerLimit;
        var vote = MapVotingComponent.KEY.get(server.getScoreboard());
        NbtCompound saved = new NbtCompound();
        vote.writeToNbt(saved, server.getRegistryManager());
        try {
            // Two registrations of the loaded dimension keep the vote open without requiring extra worlds.
            state.setLegacyMaps(true);
            WatheConfig.ignoreMapPlayerLimit = false;
            restoreState(state, Set.of(CLOSED));
            registry.clear();
            for (Identifier key : List.of(OPEN, LOGICAL)) {
                registry.register(key, new MapRegistryEntry(World.OVERWORLD.getValue(), key.getPath(),
                        Optional.empty(), enhancements(), 0, 100));
            }
            registry.register(CLOSED, new MapRegistryEntry(CLOSED, "Private", Optional.of("Secret"), enhancements(), 0, 100));
            registry.register(TOO_SMALL, new MapRegistryEntry(TOO_SMALL, "Public", Optional.empty(), enhancements(), 100, 200));
            vote.setLastSelectedDimensionDirect(CLOSED);
            vote.startVoting();
            expect(vote.isVotingActive() && vote.getAvailableMaps().size() == 2 && vote.getVoteCounts().length == 2,
                    "the filter must run before Wathe sizes its vote counts");
            var publicLimit = new MapVotingComponent.UnavailableMapEntry(TOO_SMALL, "Public", "min_players:100");
            var client = syncedVote(server, vote);
            expect(client.isVotingActive() && client.getAvailableMaps().equals(vote.getAvailableMaps())
                            && client.getUnavailableMaps().equals(List.of(publicLimit)) && client.getLastSelectedDimension() == null,
                    "a private map leaked, or the public player-count entry was lost");
            expect(CLOSED.equals(vote.getLastSelectedDimension()), "sync erased the server's last map");

            UUID voter = UUID.randomUUID();
            vote.castVote(voter, 0);
            MapControl.close(server, TOO_SMALL);
            expect(syncedVote(server, vote).getUnavailableMaps().isEmpty(), "a join before the next tick leaked a closed map");
            vote.serverTick();
            expect(vote.getUnavailableMaps().isEmpty() && vote.getVotedMapIndex(voter) == 0,
                    "hiding a non-candidate must preserve the ballot");

            // A persisted roulette is one tick from selecting a now-closed map. Rebuild before it can finish.
            NbtCompound stale = new NbtCompound();
            vote.writeToNbt(stale, server.getRegistryManager());
            stale.getList("AvailableMaps", net.minecraft.nbt.NbtElement.COMPOUND_TYPE).getCompound(0)
                    .putString("DimensionId", CLOSED.toString());
            stale.putBoolean("RoulettePhase", true);
            stale.putInt("SelectedMapIndex", 0);
            stale.putInt("RouletteTicksRemaining", 1);
            vote.readFromNbt(stale, server.getRegistryManager());
            client = syncedVote(server, vote);
            expect(!client.isVotingActive() && client.getAvailableMaps().isEmpty() && client.getVoteCounts().length == 0,
                    "the stale roulette reached a joining player");
            vote.serverTick();
            expect(vote.isVotingActive() && !vote.isRoulettePhase() && vote.getSelectedMapIndex() == -1
                            && vote.getPlayerVoteCount() == 0 && vote.getAvailableMaps().size() == 2
                            && vote.getAvailableMaps().stream().noneMatch(map -> map.dimensionId().equals(CLOSED)),
                    "the vote retained a hidden candidate or stale indices");

            // A public candidate can also stop being playable, e.g. a dimension missing after reload.
            // 公开候选也可能失效，例如重载后维度不再可用。
            stale.getList("AvailableMaps", net.minecraft.nbt.NbtElement.COMPOUND_TYPE).getCompound(0)
                    .putString("DimensionId", STALE.toString());
            vote.readFromNbt(stale, server.getRegistryManager());
            var player = net.fabricmc.fabric.api.entity.FakePlayer.get(server.getOverworld(),
                    new com.mojang.authlib.GameProfile(voter, "DelayedVote"));
            var pings = new ArrayList<Integer>();
            player.networkHandler = new ServerPlayNetworkHandler(server, new ClientConnection(NetworkSide.CLIENTBOUND),
                    player, ConnectedClientData.createDefault(player.getGameProfile(), false)) {
                @Override
                public void send(Packet<?> packet, PacketCallbacks callbacks) {
                    if (packet instanceof CommonPingS2CPacket ping) {
                        pings.add(ping.getParameter());
                    }
                }
            };
            server.getOverworld().onPlayerConnected(player);
            try {
                vote.serverTick();
                expect(vote.isVotingActive() && !vote.isRoulettePhase() && vote.getPlayerVoteCount() == 0,
                        "an unloaded dimension stayed in the roulette");
                vote.castVote(voter, 1);
                expect(vote.getPlayerVoteCount() == 0, "an old index counted against the replacement ballot");
                player.networkHandler.onPong(new CommonPongC2SPacket(pings.getLast()));
                vote.castVote(voter, 1);
                expect(vote.getVotedMapIndex(voter) == 1, "the replacement ballot never accepted a fresh vote");
            } finally {
                server.getOverworld().removePlayer(player, net.minecraft.entity.Entity.RemovalReason.DISCARDED);
            }
            MapControl.close(server, LOGICAL);
            vote.castVote(voter, 0);
            expect(vote.getVotedMapIndex(voter) == 1, "a stale ballot landed before the next tick");
            vote.serverTick();
            expect(!vote.isVotingActive() && vote.getAvailableMaps().isEmpty() && vote.getUnavailableMaps().isEmpty(),
                    "an all-private vote stayed open");
        } finally {
            registry.clear();
            previous.forEach(registry::register);
            state.setLegacyMaps(legacyBefore);
            WatheConfig.ignoreMapPlayerLimit = ignoreLimit;
            restoreState(state, before);
            vote.readFromNbt(saved, server.getRegistryManager());
        }
        context.complete();
    }

    private static MapVotingComponent syncedVote(MinecraftServer server, MapVotingComponent vote) {
        RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), server.getRegistryManager());
        try {
            vote.writeSyncPacket(buf, null);
            var client = new MapVotingComponent(server.getScoreboard(), null);
            client.applySyncPacket(buf);
            return client;
        } finally {
            buf.release();
        }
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

    /**
     * The command from a source without a player (what the console, RCON and a command block are): the list, off,
     * off again, the refused on of a map that is not ready with its reasons, an unknown map, and a leftover key
     * that on clears. The old colon spelling runs the same command.
     * 由没有玩家的命令源（控制台、RCON、命令方块即是如此）执行命令：列表、关闭、重复关闭、尚未就绪的地图被拒绝开启并给出原因、
     * 未知地图，以及由 on 清除的残留键。旧的冒号写法执行的是同一条命令。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapcontrol_editor")
    public void theCommandListsAndSwitchesMapsFromTheConsole(TestContext context) {
        ServerWorld world = context.getWorld();
        MinecraftServer server = world.getServer();
        MapRegistry registry = MapRegistry.getInstance();
        HashMap<Identifier, MapRegistryEntry> previous = new HashMap<>(registry.getMaps());
        MapControlComponent state = MapControl.state(server);
        Set<Identifier> before = new TreeSet<>(state.disabledMaps());
        try {
            restoreState(state, Set.of());
            registry.clear();
            registry.register(LOGICAL, new MapRegistryEntry(DIMENSION, "Split", Optional.empty(), enhancements(), 1, 16));

            List<String> list = run(world, "sparkdlc mapControl");
            expect(list.size() == 2 && list.get(0).contains("0") && list.get(1).contains("Split")
                            && list.get(1).contains(LOGICAL.toString()) && list.get(1).endsWith("on"),
                    "the list names the one registered map as on, answered " + list);

            List<String> off = run(world, "sparkdlc mapControl " + LOGICAL + " off");
            expect(off.size() == 1 && off.get(0).contains("Split") && MapControl.isClosed(server, DIMENSION),
                    "off closes the map and says so once, answered " + off);
            List<String> offAgain = run(world, "sparkdlc:mapControl " + DIMENSION + " off");
            expect(offAgain.size() == 1 && !offAgain.equals(off) && MapControl.isClosed(server, LOGICAL),
                    "a second off (old spelling, dimension id) reports that nothing changed, answered " + offAgain);
            List<String> closedList = run(world, "sparkdlc:mapControl");
            expect(closedList.size() == 2 && closedList.get(0).contains("1") && closedList.get(1).endsWith("off"),
                    "the list shows the closed map as off, answered " + closedList);

            // The registered map has no world and no template: the open-validation of the editor path refuses,
            // the command prints one line per reason and the map stays closed.
            // 这张已注册地图没有世界也没有模板：编辑器路径的开启校验拒绝，命令逐条输出原因，地图保持关闭。
            int problems = dev.caecorthus.sparkdlc.mapedit.MapMaintenanceService
                    .updateVoteAvailability(server, LOGICAL, true)
                    .getList("reasons", net.minecraft.nbt.NbtElement.STRING_TYPE).size();
            expect(problems > 0, "the fixture map must fail the open-validation");
            List<String> refused = run(world, "sparkdlc mapControl " + LOGICAL + " on");
            expect(refused.size() == 1 + problems && refused.get(0).contains("Split")
                            && refused.stream().skip(1).allMatch(line -> line.startsWith("  - ") && line.length() > 6)
                            && MapControl.isClosed(server, LOGICAL),
                    "a refused on names every reason and changes nothing, answered " + refused);

            Identifier unknown = Identifier.of("sparkdlc_gametest", "no_such_map");
            for (String action : List.of("on", "off")) {
                List<String> answer = run(world, "sparkdlc mapControl " + unknown + " " + action);
                expect(!answer.isEmpty() && answer.get(0).contains(unknown.toString())
                                && !state.isDisabled(unknown),
                        "an unknown map is reported and nothing is stored, answered " + answer);
            }

            // A closed key no registration covers is listed and can only be cleared.
            // 不被任何注册覆盖的已关闭键会被列出，并且只能被清除。
            expect(state.setDisabled(STALE, true), "seeding the stale closed state");
            List<String> withStale = run(world, "sparkdlc mapControl");
            expect(withStale.size() == 3 && withStale.get(0).contains("2")
                            && withStale.stream().anyMatch(line -> line.contains(STALE.toString())
                                    && line.endsWith("off")),
                    "the list shows the leftover key as off, answered " + withStale);
            List<String> cleared = run(world, "sparkdlc mapControl " + STALE + " on");
            expect(cleared.size() == 1 && cleared.get(0).contains(STALE.toString()) && !state.isDisabled(STALE),
                    "on clears the leftover key and says so once, answered " + cleared);
        } finally {
            registry.clear();
            previous.forEach(registry::register);
            restoreState(state, before);
        }
        context.complete();
    }

    /**
     * The command asks the administrator permission under both spellings: a source below op level 2 cannot use the
     * node, gets the unknown-command answer and changes nothing.
     * 两种写法都要求管理员权限：低于 2 级 OP 的命令源不能使用该节点，得到未知命令的应答，并且不会修改任何内容。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapcontrol_editor")
    public void theCommandAsksTheAdministratorPermission(TestContext context) {
        ServerWorld world = context.getWorld();
        MinecraftServer server = world.getServer();
        MapRegistry registry = MapRegistry.getInstance();
        HashMap<Identifier, MapRegistryEntry> previous = new HashMap<>(registry.getMaps());
        MapControlComponent state = MapControl.state(server);
        Set<Identifier> before = new TreeSet<>(state.disabledMaps());
        try {
            restoreState(state, Set.of());
            registry.clear();
            registry.register(OPEN, new MapRegistryEntry(OPEN, "Open", Optional.empty(), enhancements(), 1, 16));
            var root = server.getCommandManager().getDispatcher().getRoot();
            var node = root.getChild("sparkdlc").getChild("mapControl");
            var oldNode = root.getChild("sparkdlc:mapControl");
            expect(node != null && oldNode != null && node.getRequirement() == oldNode.getRequirement()
                            && node.getCommand() == oldNode.getCommand(),
                    "/sparkdlc mapControl and /sparkdlc:mapControl must be the same command");
            expect(!node.canUse(source(world, 0, new ArrayList<>())) && !node.canUse(source(world, 1, new ArrayList<>()))
                            && node.canUse(source(world, 2, new ArrayList<>())),
                    "map control is an administrator command: op level 2 without a permission provider");
            for (String command : List.of("sparkdlc mapControl " + OPEN + " off", "sparkdlc:mapControl " + OPEN + " off",
                    "sparkdlc mapControl")) {
                List<String> answers = new ArrayList<>();
                server.getCommandManager().executeWithPrefix(source(world, 0, answers), command);
                expect(!answers.isEmpty() && !MapControl.isClosed(server, OPEN)
                                && answers.stream().noneMatch(line -> line.contains("Open")),
                        "'" + command + "' must be refused without the permission, answered " + answers);
            }
            List<String> allowed = run(world, "sparkdlc mapControl " + OPEN + " off");
            expect(allowed.size() == 1 && MapControl.isClosed(server, OPEN),
                    "the same command closes the map for an administrator, answered " + allowed);
        } finally {
            registry.clear();
            previous.forEach(registry::register);
            restoreState(state, before);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theOldRoundsSwitchIsRefusedInBothDirectionsDuringARound(TestContext context) {
        ServerWorld world = context.getWorld();
        MinecraftServer server = world.getServer();
        MapControlComponent state = MapControl.state(server);
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        boolean legacyBefore = state.legacyMaps();
        GameWorldComponent.GameStatus statusBefore = game.getGameStatus();
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            state.setLegacyMaps(false);
            expect(!LegacyMapMode.set(server, true) && !state.legacyMaps(),
                    "the old rounds must not be switched on while a round runs");
            state.setLegacyMaps(true);
            expect(!LegacyMapMode.set(server, false) && state.legacyMaps(),
                    "the old rounds must not be switched off while a round runs");
        } finally {
            state.setLegacyMaps(legacyBefore);
            game.setGameStatus(statusBefore);
        }
        context.complete();
    }

    /**
     * Switching the old rounds on takes the Slime pipeline down at the end of the tick; switching them off starts it
     * from nothing and must select the map of the last vote again, or the lobby would wait for a new vote. The
     * pipeline then knows the fixture map, so one more switch, back and forth, makes it forget it again. Alone in
     * its batch: the server runs without the pipeline for two ticks.
     * 开启旧版开局会在 tick 末尾拆掉 Slime 流程；关闭它则从零启动流程，并且必须重新选中上一次投票的地图，否则大厅要等新一轮投票。
     * 此后流程认识了这张测试地图，所以再来回切换一次让它重新忘掉。独占一个批次：服务器有两个 tick 没有这套流程。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapcontrol_old_rounds_switch")
    public void switchingTheOldRoundsOffSelectsTheLastVotedMapAgain(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        MapRegistry registry = MapRegistry.getInstance();
        HashMap<Identifier, MapRegistryEntry> previous = new HashMap<>(registry.getMaps());
        MapVotingComponent voting = MapVotingComponent.KEY.get(server.getScoreboard());
        Identifier votedBefore = voting.getLastSelectedDimension();
        MapVariablesWorldComponent lobby = MapVariablesWorldComponent.KEY.get(server.getOverworld());
        Box readyAreaBefore = lobby.getReadyArea();
        MapVariablesWorldComponent.PosWithOrientation spawnBefore = lobby.getSpawnPos();
        Runnable restoreMaps = () -> {
            registry.clear();
            previous.forEach(registry::register);
            voting.setLastSelectedDimensionDirect(votedBefore);
        };
        Identifier map = Identifier.of("sparkdlc_gametest", "old_rounds_voted");
        registry.clear();
        registry.register(map, new MapRegistryEntry(map, "Voted", Optional.empty(), enhancements(), 1, 16));
        voting.setLastSelectedDimensionDirect(map);
        NbtCompound rulesBefore = LobbyRules.root();
        NbtCompound rules = LobbyRules.root();
        MapRules.set(rules, MapRules.Field.VOTE_SECONDS, 45);
        LobbyRules.adopt(server, rules);
        if (LegacyMapMode.enabled(server) || !LegacyMapMode.set(server, true)) {
            LobbyRules.adopt(server, rulesBefore);
            restoreMaps.run();
            throw new GameTestException("the idle test server must accept switching the old rounds on");
        }
        context.waitAndRun(1, () -> {
            RuntimeException failure = null;
            try {
                expect(SlimeMaps.status(server).isEmpty(), "the Slime pipeline must be taken down under the old rounds");
                expect(LobbyRules.root().isEmpty(), "the lobby rules must be out of force under the old rounds");
                expect(LegacyMapMode.set(server, false), "the idle test server must accept switching the old rounds off");
                expect(SlimeMaps.isPreparing(), "the map of the last vote must be selected again");
            } catch (RuntimeException caught) {
                failure = caught;
            }
            restoreMaps.run();
            LegacyMapMode.set(server, true);
            RuntimeException thrown = failure;
            context.waitAndRun(1, () -> {
                // The pipeline starts from the lobby as it stood before the test, and leaves it so.
                // 流程从测试前的大厅状态启动，结束后也保持该状态。
                lobby.setReadyArea(readyAreaBefore);
                lobby.setSpawnPos(spawnBefore);
                LegacyMapMode.set(server, false);
                lobby.setReadyArea(readyAreaBefore);
                lobby.setSpawnPos(spawnBefore);
                LobbyRules.adopt(server, rulesBefore);
                if (thrown != null) {
                    throw thrown;
                }
                context.complete();
            });
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aLobbyFileWithoutAReadyAreaStillGetsTheStockRepair(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        ServerWorld overworld = server.getOverworld();
        MapVariablesWorldComponent lobby = MapVariablesWorldComponent.KEY.get(overworld);
        MapVariablesWorldComponent stock = new MapVariablesWorldComponent(overworld);
        Path file = server.getSavePath(WorldSavePath.ROOT).resolve(SharedLobbyConfig.FILE);
        Box playAreaBefore = lobby.getPlayArea();
        Box readyAreaBefore = lobby.getReadyArea();
        MapVariablesWorldComponent.PosWithOrientation spawnBefore = lobby.getSpawnPos();
        try {
            byte[] fileBefore = Files.isRegularFile(file) ? Files.readAllBytes(file) : null;
            try {
                // What saving the lobby's role settings alone leaves behind: a lobby file without a ready area.
                // 只保存大厅职业设置时留下的东西：一个不带准备区的大厅文件。
                lobby.setPlayArea(stock.getPlayArea());
                lobby.setReadyArea(new Box(0, 0, 0, 0, 0, 0));
                SharedLobbyConfig.save(server, null, null, new NbtCompound());
                SharedLobbyConfig.restoreOverworldLobby(server);
                expect(stock.getReadyArea().equals(lobby.getReadyArea()),
                        "a stock-layout overworld gets Wathe's ready area back, found " + lobby.getReadyArea());
            } finally {
                if (fileBefore == null) {
                    Files.deleteIfExists(file);
                } else {
                    Files.write(file, fileBefore);
                }
                lobby.setPlayArea(playAreaBefore);
                lobby.setReadyArea(readyAreaBefore);
                lobby.setSpawnPos(spawnBefore);
            }
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void underTheOldRoundsAMapWhoseDimensionIsNotLoadedLeavesTheVote(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        MapControlComponent state = MapControl.state(server);
        Set<Identifier> before = new TreeSet<>(state.disabledMaps());
        boolean legacyBefore = state.legacyMaps();
        try {
            restoreState(state, Set.of());
            state.setLegacyMaps(true);
            Identifier loaded = World.OVERWORLD.getValue();
            List<MapVotingComponent.VotingMapEntry> available = new ArrayList<>(List.of(
                    new MapVotingComponent.VotingMapEntry(OPEN, "Template only", "", 1, 16),
                    new MapVotingComponent.VotingMapEntry(loaded, "Loaded", "", 1, 16)));
            List<MapVotingComponent.UnavailableMapEntry> unavailable = new ArrayList<>();
            MapControl.removeClosedMaps(server, available, unavailable);
            expect(available.size() == 1 && available.get(0).dimensionId().equals(loaded),
                    "only the map whose dimension is loaded stays in the vote, found " + available);
            expect(unavailable.size() == 1 && unavailable.get(0).dimensionId().equals(OPEN)
                            && unavailable.get(0).reason().equals(MapControl.OLD_ROUNDS_REASON),
                    "the other map is listed with the old-rounds reason, found " + unavailable);
        } finally {
            state.setLegacyMaps(legacyBefore);
            restoreState(state, before);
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
