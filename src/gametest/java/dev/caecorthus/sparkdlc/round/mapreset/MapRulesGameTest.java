package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.component.LobbyMapResetComponent;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectService;
import dev.caecorthus.sparkdlc.mapedit.MapEditConfig;
import dev.caecorthus.sparkdlc.mapedit.MapEditSpawnPoint;
import dev.caecorthus.sparkdlc.mapedit.MapRules;
import dev.caecorthus.sparkdlc.round.mapcontrol.MapControl;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.cca.AutoStartComponent;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import dev.doctor4t.wathe.config.datapack.MapEnhancementsConfiguration;
import dev.doctor4t.wathe.config.datapack.MapRegistry;
import dev.doctor4t.wathe.config.datapack.MapRegistryEntry;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.server.MinecraftServer;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.Vec3d;

/**
 * The round rules a map and the shared lobby set: resolution, the automatic start, the vote, the round start, the vote
 * registration and the lobby file. / 地图与共享大厅设定的对局规则：解析、自动开始、投票、开局、投票登记与大厅文件。
 */
public final class MapRulesGameTest implements FabricGameTest {
    private static NbtCompound root() { return new NbtCompound(); }

    private static NbtCompound withRooms(int... capacities) {
        NbtCompound config = new NbtCompound();
        List<MapEditConfig.Room> rooms = new ArrayList<>();
        for (int capacity : capacities) {
            rooms.add(new MapEditConfig.Room(List.of(new MapEditSpawnPoint(0.5, 65, 0.5, 0, 0)), capacity, null));
        }
        MapEditConfig.writeRooms(config, rooms);
        return config;
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "map_rules_resolution")
    public void aMapsRulesWinOverTheLobbysWhichWinOverTheOldBehaviour(TestContext context) {
        NbtCompound lobby = root();
        MapRules.set(lobby, MapRules.Field.TIME_OF_DAY, MapRules.NIGHT);
        MapRules.set(lobby, MapRules.Field.TIME_FLOW, MapRules.FLOW_FROZEN);
        MapRules.set(lobby, MapRules.Field.ROUND_MINUTES, 12);
        MapRules.set(lobby, MapRules.Field.MIN_PLAYERS, 4);
        MapRules.setGameMode(lobby, WatheGameModes.DISCOVERY_ID.toString());
        NbtCompound map = withRooms(3, 2);
        MapRules.set(map, MapRules.Field.TIME_OF_DAY, MapRules.MAP_TIME);

        context.assertTrue(MapRules.timeOfDay(map, lobby) == MapRules.MAP_TIME, "the map's own time lost to the lobby's");
        context.assertTrue(MapRules.timeFlow(map, lobby) == MapRules.FLOW_FROZEN, "the lobby's time flow was not inherited");
        context.assertTrue(MapRules.roundMinutes(map, lobby) == 12, "the lobby's round length was not inherited");
        context.assertTrue(MapRules.gameMode(map, lobby).equals(WatheGameModes.DISCOVERY_ID.toString()), "the lobby's mode was not inherited");
        context.assertTrue(MapRules.minPlayers(map, lobby) == 4 && MapRules.maxPlayers(map, 50) == 5,
                "inherited bounds: " + MapRules.minPlayers(map, lobby) + "-" + MapRules.maxPlayers(map, 50));
        context.assertTrue(MapRules.timeOfDay(root(), root()) == MapRules.MAP_TIME && MapRules.roundMinutes(root(), root()) == 0
                        && MapRules.gameMode(root(), root()).isEmpty() && MapRules.minPlayers(root(), root()) == MapRules.DEFAULT_MIN_PLAYERS,
                "an empty rule set changed the old behaviour");
        context.assertTrue(MapRules.maxPlayers(root(), 40) == 40, "a map without rooms did not fall back to the server cap");

        NbtCompound definition = new NbtCompound();
        definition.putInt("MinPlayers", 2);
        definition.putInt("MaxPlayers", 8);
        map.put("MapDefinition", definition);
        context.assertTrue(MapRules.minPlayers(map, lobby) == 2 && MapRules.maxPlayers(map, 50) == 8
                        && MapRules.minSource(map) == MapRules.BoundSource.DEFINITION,
                "the imported definition's bounds were not the fallback");
        MapRules.set(map, MapRules.Field.MIN_PLAYERS, 3);
        context.assertTrue(MapRules.minPlayers(map, lobby) == 3 && MapRules.minSource(map) == MapRules.BoundSource.OWN,
                "the map's own minimum did not win");
        MapRules.set(map, MapRules.Field.MAX_PLAYERS, 2);
        context.assertTrue(MapRules.validate(map).contains("rules.players:order"), "a minimum above the maximum validated");
        int[] bounds = MapRules.voteBounds(map, lobby, 50);
        context.assertTrue(bounds[0] <= bounds[1], "vote bounds out of order");
        MapRules.set(map, MapRules.Field.MAX_PLAYERS, null);

        // The lobby patch carries only changed leaves, an empty compound clears one. / 大厅补丁只带改动的叶子，空 compound 清除。
        NbtCompound draft = lobby.copy();
        MapRules.set(draft, MapRules.Field.ROUND_MINUTES, null);
        MapRules.set(draft, MapRules.Field.VOTE_SECONDS, 45);
        NbtCompound patch = new NbtCompound();
        MapRules.addLobbyPatch(patch, lobby, draft);
        NbtCompound applied = lobby.copy();
        MapRules.apply(applied, patch);
        context.assertTrue(applied.equals(draft), "the lobby patch did not reproduce the draft: " + applied);
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "map_rules_vote")
    public void theVoteSkipsRecentMapsAndDrawsTheCandidateCount(TestContext context) {
        List<MapVotingComponent.VotingMapEntry> available = new ArrayList<>();
        for (String id : new String[]{"a", "b", "c", "d"}) {
            available.add(new MapVotingComponent.VotingMapEntry(Identifier.of("test", id), id, "", 1, 16));
        }
        List<MapVotingComponent.UnavailableMapEntry> unavailable = new ArrayList<>();
        MapControl.applyVoteRules(available, unavailable, List.of(Identifier.of("test", "a")), 2, new Random(7));
        context.assertTrue(available.size() == 2 && available.stream().noneMatch(entry -> entry.dimensionId().getPath().equals("a")),
                "candidates after the rules: " + available);
        context.assertTrue(unavailable.stream().anyMatch(entry -> entry.reason().equals(MapControl.RECENT_REASON))
                        && unavailable.stream().filter(entry -> entry.reason().equals(MapControl.NOT_DRAWN_REASON)).count() == 1,
                "unavailable after the rules: " + unavailable);
        // Every map recent: nothing would be left, so the recent rule steps back. / 全部最近玩过：规则退让。
        List<MapVotingComponent.VotingMapEntry> only = new ArrayList<>(List.of(
                new MapVotingComponent.VotingMapEntry(Identifier.of("test", "a"), "a", "", 1, 16)));
        MapControl.applyVoteRules(only, new ArrayList<>(), List.of(Identifier.of("test", "a")), 0, new Random(1));
        context.assertTrue(only.size() == 1, "the only map left the vote");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "map_rules_vote")
    public void theLastRoundsCountARepeatedMapEachTime(TestContext context) {
        Identifier a = Identifier.of("sparkdlc_test", "recent_a"), b = Identifier.of("sparkdlc_test", "recent_b");
        LobbyRules.recordRound(b);
        LobbyRules.recordRound(a);
        LobbyRules.recordRound(a);
        List<Identifier> recent = LobbyRules.recent(2);
        context.assertTrue(recent.equals(List.of(a, a)), "the last two rounds: " + recent);
        List<MapVotingComponent.VotingMapEntry> available = new ArrayList<>(List.of(
                new MapVotingComponent.VotingMapEntry(a, "a", "", 1, 16), new MapVotingComponent.VotingMapEntry(b, "b", "", 1, 16)));
        MapControl.applyVoteRules(available, new ArrayList<>(), recent, 0, new Random(1));
        context.assertTrue(available.size() == 1 && available.getFirst().dimensionId().equals(b),
                "a map played three rounds ago sat out the vote: " + available);
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "map_rules_autostart")
    public void theAutomaticStartFollowsTheLobbyRules(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        AutoStartComponent autoStart = AutoStartComponent.KEY.get(server.getOverworld());
        int original = autoStart.startTime;
        NbtCompound before = LobbyRules.root();
        try {
            NbtCompound rules = root();
            MapRules.set(rules, MapRules.Field.AUTO_START, 1);
            MapRules.set(rules, MapRules.Field.AUTO_START_SECONDS, 7);
            MapRules.set(rules, MapRules.Field.AUTO_START_PLAYERS, 3);
            MapRules.set(rules, MapRules.Field.VOTE_SECONDS, 12);
            LobbyRules.adopt(server, rules);
            var lobbyComponent = LobbyMapResetComponent.KEY.get(server.getScoreboard());
            context.assertTrue(autoStart.startTime == 140, "countdown ticks: " + autoStart.startTime);
            context.assertTrue(lobbyComponent.autoStartThreshold(2) == 3, "the auto-start threshold did not follow the rules");
            // A start below the game mode's own minimum is refused, so the countdown never waits for fewer. / 低于游戏模式
            // 自身最少人数的开局会被拒绝，倒计时因此不会等待更少的人数。
            context.assertTrue(lobbyComponent.autoStartThreshold(6) == 6, "the auto-start threshold went below the mode's minimum");
            context.assertTrue(LobbyRules.voteTicks() == 240, "vote ticks: " + LobbyRules.voteTicks());
            MapRules.set(rules, MapRules.Field.AUTO_START, 0);
            LobbyRules.adopt(server, rules);
            context.assertTrue(autoStart.startTime == 0, "a switched-off automatic start still counts down");
            LobbyRules.adopt(server, root());
            context.assertTrue(lobbyComponent.autoStartThreshold(6) == 6 && LobbyRules.voteTicks() == 600,
                    "rules nobody set changed the old behaviour");
        } finally {
            LobbyRules.adopt(server, before);
            autoStart.setStartTime(original);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "map_rules_autostart")
    public void countdownSecondsAloneRetimeARunningCountdownAndNeverStartOne(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        AutoStartComponent autoStart = AutoStartComponent.KEY.get(server.getOverworld());
        int original = autoStart.startTime;
        NbtCompound before = LobbyRules.root();
        try {
            NbtCompound rules = root();
            MapRules.set(rules, MapRules.Field.AUTO_START_SECONDS, 9);
            autoStart.setStartTime(30 * 20);
            LobbyRules.adopt(server, rules);
            context.assertTrue(autoStart.startTime == 9 * 20, "a running countdown kept its length: " + autoStart.startTime);
            autoStart.setStartTime(0);
            LobbyRules.adopt(server, rules);
            context.assertTrue(autoStart.startTime == 0, "seconds alone started a stopped countdown: " + autoStart.startTime);
        } finally {
            LobbyRules.adopt(server, before);
            autoStart.setStartTime(original);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "map_rules_resolution")
    public void editorHudShowsTheDraftInsteadOfTheIdleWorldMode(TestContext context) {
        NbtCompound lobby = root();
        MapRules.setGameMode(lobby, WatheGameModes.DISCOVERY_ID.toString());
        NbtCompound draft = root();
        MapRules.setGameMode(draft, SelfSelectService.MODE_ID.toString());
        var idle = WatheGameModes.MURDER;
        context.assertTrue(MapRules.editorMode(draft, lobby, idle).identifier.equals(SelfSelectService.MODE_ID),
                "the idle world's murder mode hid the map draft's self-select mode");
        MapRules.setGameMode(draft, null);
        context.assertTrue(MapRules.editorMode(draft, lobby, idle) == WatheGameModes.DISCOVERY,
                "clearing the map override did not show the inherited lobby mode");
        MapRules.setGameMode(draft, "");
        context.assertTrue(MapRules.editorMode(draft, lobby, idle) == idle, "the explicit world mode was ignored");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "map_rules_start")
    public void aRoundStartsWithTheRulesModeAndLength(TestContext context) {
        NbtCompound map = root();
        MapRules.setGameMode(map, WatheGameModes.DISCOVERY_ID.toString());
        NbtCompound lobby = root();
        Identifier id = Identifier.of("test", "rules_start");
        var murder = WatheGameModes.MURDER;
        context.assertTrue(SlimeMaps.roundMode(murder, map, lobby, id, 6) == WatheGameModes.DISCOVERY, "the map's mode was not used");
        context.assertTrue(SlimeMaps.roundTicks(4800, murder, WatheGameModes.DISCOVERY, map, lobby)
                        == WatheGameModes.DISCOVERY.defaultStartTime * 1200,
                "a changed mode did not bring its own length");
        MapRules.set(lobby, MapRules.Field.ROUND_MINUTES, 3);
        context.assertTrue(SlimeMaps.roundTicks(4800, murder, WatheGameModes.DISCOVERY, map, lobby) == 3 * 1200,
                "the lobby's round length was not used");
        context.assertTrue(SlimeMaps.roundTicks(4800, murder, murder, root(), root()) == 4800, "no rules changed the length");
        MapRules.setGameMode(map, "test:no_such_mode");
        context.assertTrue(SlimeMaps.roundMode(murder, map, lobby, id, 6) == murder, "an unknown mode replaced the lobby's");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "map_rules_start")
    public void aRulesModeTheRosterIsTooSmallForFallsBackToTheLobbysMode(TestContext context) {
        NbtCompound map = root();
        MapRules.setGameMode(map, WatheGameModes.MURDER_ID.toString());
        Identifier id = Identifier.of("test", "rules_start_roster");
        var murder = WatheGameModes.MURDER;
        var discovery = WatheGameModes.DISCOVERY;
        var chosen = SlimeMaps.roundMode(discovery, map, root(), id, murder.minPlayerCount - 1);
        context.assertTrue(chosen == discovery, "a mode started below its own player count: " + chosen.identifier);
        context.assertTrue(SlimeMaps.roundTicks(4800, discovery, chosen, map, root()) == 4800,
                "the fallback mode did not keep the length the lobby started with");
        context.assertTrue(SlimeMaps.roundMode(discovery, map, root(), id, murder.minPlayerCount) == murder,
                "a full roster did not get the rule's mode");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "map_rules_registration")
    public void publishingRegistersTheRulesNameAndBounds(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        Identifier id = Identifier.of("sparkdlc_test", "rules_registration");
        MapRegistry.getInstance().register(id, new MapRegistryEntry(id, "Old name", Optional.empty(),
                new MapEnhancementsConfiguration(List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
                        Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                        Optional.empty(), Optional.empty()), 6, 16));
        NbtCompound metadata = withRooms(4, 4);
        MapRules.setText(metadata, MapRules.DISPLAY_NAME, "Rules map");
        MapRules.setText(metadata, MapRules.DESCRIPTION, "A map with rules");
        MapRules.set(metadata, MapRules.Field.MIN_PLAYERS, 3);
        SlimeMapImports.refreshRegistration(server, id, metadata);
        var entry = MapRegistry.getInstance().getMap(id);
        context.assertTrue(entry.displayName().equals("Rules map") && entry.description().orElse("").equals("A map with rules"),
                "the vote text was not registered: " + entry);
        context.assertTrue(entry.minPlayers() == 3 && entry.maxPlayers() == 8, "bounds: " + entry.minPlayers() + "-" + entry.maxPlayers());
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "map_rules_lobby_file")
    public void lobbyRulesAreSavedInTheLobbyFile(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Path file = server.getSavePath(WorldSavePath.ROOT).resolve(SharedLobbyConfig.FILE);
        byte[] backup = Files.exists(file) ? Files.readAllBytes(file) : null;
        NbtCompound before = LobbyRules.root();
        try {
            NbtCompound patch = root();
            MapRules.set(patch, MapRules.Field.VOTE_CANDIDATES, 3);
            MapRules.set(patch, MapRules.Field.TIME_OF_DAY, MapRules.SUNDOWN);
            var effects = List.of(new MapRules.LobbyEffect(Identifier.ofVanilla("speed"), 2, 30),
                    new MapRules.LobbyEffect(Identifier.ofVanilla("night_vision"), 1, -1));
            MapRules.setLobbyEffects(patch, effects);
            // A leaf that is no rule, and a rule of the wrong type, never reach the file. / 不是规则的叶子与类型不符的规则都不会进文件。
            NbtCompound patchRules = patch.getCompound(MapEditConfig.KEY_MAP_CONFIGURATION).getCompound(MapRules.KEY);
            patchRules.putString("no_such_rule", "x".repeat(1024));
            patchRules.putString(MapRules.Field.VOTE_SECONDS.key, "45");
            SharedLobbyConfig.save(server, null, null, patch);
            NbtCompound saved = NbtIo.readCompressed(file, NbtSizeTracker.ofUnlimitedBytes());
            NbtCompound savedRules = saved.getCompound(MapEditConfig.KEY_MAP_CONFIGURATION).getCompound(MapRules.KEY);
            context.assertTrue(!savedRules.contains("no_such_rule") && !savedRules.contains(MapRules.Field.VOTE_SECONDS.key),
                    "the lobby file holds leaves that are no rules: " + savedRules);
            context.assertTrue(MapRules.get(saved, MapRules.Field.VOTE_CANDIDATES).orElse(-1) == 3
                            && MapRules.get(saved, MapRules.Field.TIME_OF_DAY).orElse(-2) == MapRules.SUNDOWN,
                    "the lobby file lacks the rules: " + saved);
            context.assertTrue(LobbyRules.voteCandidates() == 3, "the saved rules were not adopted");
            context.assertTrue(MapRules.lobbyEffects(saved).equals(effects)
                    && MapRules.lobbyEffects(LobbyRules.root()).equals(effects), "the lobby lost its effects");
            var installed = new ArrayList<MapRules.LobbyEffect>();
            for (Identifier id : net.minecraft.registry.Registries.STATUS_EFFECT.getIds()) {
                installed.add(new MapRules.LobbyEffect(id, 1, -1));
            }
            var missing = new MapRules.LobbyEffect(Identifier.of("removed_mod", "old_effect"), 1, -1);
            installed.add(missing);
            MapRules.setLobbyEffects(saved, installed);
            NbtIo.writeCompressed(saved, file);
            SharedLobbyConfig.load(server);
            context.assertTrue(LobbyRules.voteCandidates() == 3 && MapRules.lobbyEffects(LobbyRules.root()).contains(missing),
                    "a smaller effect registry invalidated the saved lobby rules");
            MapRules.setLobbyEffects(patch, List.of(missing, effects.getFirst()));
            SharedLobbyConfig.save(server, null, null, patch);
            context.assertTrue(MapRules.lobbyEffects(LobbyRules.root()).equals(List.of(missing, effects.getFirst())),
                    "editing an available effect discarded an unavailable one");
            var cleared = LobbyRules.root();
            MapRules.setLobbyEffects(cleared, List.of());
            var difference = root();
            MapRules.addLobbyPatch(difference, LobbyRules.root(), cleared);
            SharedLobbyConfig.save(server, null, null, difference);
            context.assertTrue(MapRules.lobbyEffects(LobbyRules.root()).isEmpty(), "empty effects patch did not clear the list");
            NbtCompound wrapper = root();
            MapRules.set(wrapper, MapRules.Field.VOTE_CANDIDATES, 3);
            NbtCompound rules = wrapper.getCompound(MapEditConfig.KEY_MAP_CONFIGURATION).getCompound(MapRules.KEY);
            rules.put(MapRules.Field.VOTE_CANDIDATES.key, new NbtCompound());
            SharedLobbyConfig.save(server, null, null, wrapper);
            context.assertTrue(LobbyRules.voteCandidates() == 0
                            && MapRules.get(LobbyRules.root(), MapRules.Field.TIME_OF_DAY).orElse(-2) == MapRules.SUNDOWN,
                    "clearing one rule did not keep the others: " + LobbyRules.root());
        } finally {
            if (backup != null) Files.write(file, backup);
            else Files.deleteIfExists(file);
            LobbyRules.adopt(server, before);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "map_rules_effects")
    public void lobbyEffectsExpireAndRestartOnEveryReturn(TestContext context) {
        var server = context.getWorld().getServer();
        var player = net.fabricmc.fabric.api.entity.FakePlayer.get(server.getOverworld(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "LobbyEffects"));
        var before = LobbyRules.root();
        try {
            var rules = root();
            MapRules.setLobbyEffects(rules, List.of(new MapRules.LobbyEffect(Identifier.ofVanilla("speed"), 2, 3),
                    new MapRules.LobbyEffect(Identifier.ofVanilla("jump_boost"), 1, -1),
                    new MapRules.LobbyEffect(Identifier.ofVanilla("night_vision"), 1, -1)));
            LobbyRules.adopt(server, rules);
            var existing = new StatusEffectInstance(StatusEffects.NIGHT_VISION, 700, 1);
            player.addStatusEffect(existing);
            for (int visit = 0; visit < 2; visit++) {
                int now = visit * 100;
                LobbyEffects.refresh(player, now);
                var speed = player.getStatusEffect(StatusEffects.SPEED);
                context.assertTrue(speed != null && speed.getDuration() == 60 && speed.getAmplifier() == 1,
                        "timed effect missing on visit " + visit);
                context.assertTrue(player.getStatusEffect(StatusEffects.JUMP_BOOST).isInfinite(), "jump boost was timed");
                MapRules.set(rules, MapRules.Field.VOTE_SECONDS, 15 + visit);
                LobbyRules.adopt(server, rules);
                LobbyEffects.refresh(player, now + 61);
                LobbyEffects.refresh(player, now + 62);
                context.assertTrue(!player.hasStatusEffect(StatusEffects.SPEED), "timed effect kept renewing");
                context.assertTrue(player.hasStatusEffect(StatusEffects.JUMP_BOOST), "unlimited effect expired");
                // A shorter potion changes the particle flags of the same live instance, even when its timer loses.
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.JUMP_BOOST, 20, 0));
                player.teleport(server.getWorld(net.minecraft.world.World.NETHER), 0.5, 80, 0.5, 0, 0);
                context.assertTrue(!player.hasStatusEffect(StatusEffects.JUMP_BOOST), "lobby effect survived world transfer");
                LobbyEffects.refresh(player, now + 63);
                context.assertTrue(!player.hasStatusEffect(StatusEffects.SPEED) && !player.hasStatusEffect(StatusEffects.JUMP_BOOST),
                        "effects granted outside lobby");
                context.assertTrue(player.getStatusEffect(StatusEffects.NIGHT_VISION) == existing, "removed a foreign effect");
                SlimeMaps.moveToLobby(player, server.getOverworld());
            }
            LobbyEffects.refresh(player, 200);
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 20, 1));
            LobbyEffects.leave(player);
            context.assertTrue(!player.hasStatusEffect(StatusEffects.SPEED), "a shorter potion kept the timed lobby effect");
            LobbyEffects.refresh(player, 205);
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 200, 1));
            LobbyEffects.leave(player);
            var extended = player.getStatusEffect(StatusEffects.SPEED);
            context.assertTrue(extended != null && extended.getDuration() == 200, "removed a longer potion of the same level");
            player.removeStatusEffect(StatusEffects.SPEED);
            LobbyEffects.refresh(player, 210);
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.JUMP_BOOST, 100, 3));
            MapRules.setLobbyEffects(rules, List.of());
            LobbyRules.adopt(server, rules);
            var upgraded = player.getStatusEffect(StatusEffects.JUMP_BOOST);
            context.assertTrue(upgraded != null && upgraded.getAmplifier() == 3
                    && !((NbtCompound) upgraded.writeNbt()).contains("hidden_effect"), "wrong hidden effect after cleanup");
            context.assertTrue(!player.hasStatusEffect(StatusEffects.SPEED), "removed rule left a timed effect");
        } finally {
            LobbyEffects.leave(player);
            player.clearStatusEffects();
            player.discard();
            LobbyRules.adopt(server, before);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "map_rules_instant")
    public void instantEffectsApplyOncePerLobbyVisit(TestContext context) {
        var server = context.getWorld().getServer();
        var player = net.fabricmc.fabric.api.entity.FakePlayer.get(server.getOverworld(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "LobbyInstant"));
        var before = LobbyRules.root();
        try {
            var rules = root();
            MapRules.setLobbyEffects(rules, List.of(new MapRules.LobbyEffect(Identifier.ofVanilla("instant_health"), 1, -1)));
            LobbyRules.adopt(server, rules);
            player.setHealth(5);
            LobbyEffects.refresh(player, 10);
            float healed = player.getHealth();
            LobbyEffects.refresh(player, 11);
            context.assertTrue(healed > 5 && player.getHealth() == healed, "instant effect missing or repeated");
            LobbyEffects.leave(player);
            LobbyEffects.refresh(player, 12);
            context.assertTrue(player.getHealth() > healed, "instant effect did not rearm");
        } finally {
            LobbyEffects.leave(player);
            player.discard();
            LobbyRules.adopt(server, before);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "map_rules_peaceful")
    public void lobbyIsPeacefulAndRejectsMonsters(TestContext context) {
        var lobby = context.getWorld().getServer().getOverworld();
        var save = lobby.getServer().getSaveProperties();
        var original = save.getDifficulty();
        try {
            save.setDifficulty(net.minecraft.world.Difficulty.HARD);
            context.assertTrue(lobby.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL,
                    "the lobby inherited the save's difficulty");
            context.assertTrue(save.getDifficulty() == net.minecraft.world.Difficulty.HARD,
                    "the lobby changed the difficulty of the whole save");
        } finally {
            save.setDifficulty(original);
        }
        var zombie = new net.minecraft.entity.mob.ZombieEntity(lobby);
        var cow = net.minecraft.entity.EntityType.COW.create(lobby);
        try {
            var pos = context.getAbsolutePos(new net.minecraft.util.math.BlockPos(2, 2, 2));
            zombie.setPosition(Vec3d.ofBottomCenter(pos));
            cow.setPosition(Vec3d.ofBottomCenter(pos));
            context.assertTrue(!lobby.spawnEntity(zombie), "a hostile mob entered the lobby");
            context.assertTrue(lobby.spawnEntity(cow), "a peaceful animal was blocked");
        } finally {
            zombie.discard();
            cow.discard();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "map_rules_bots")
    public void testBotsUseCarpetsCommandAndOnlyTouchTheirOwn(TestContext context) {
        context.assertTrue(LobbyBots.isBot("carpet.patches.EntityPlayerMPFake", "BOT12"), "a Carpet bot was not recognised");
        for (String name : List.of("Bot1", "bot2", "Bot3", "bOT4", "Bot5", "BOT6")) {
            context.assertTrue(LobbyBots.isBot("carpet.patches.EntityPlayerMPFake", name), "missed a Carpet bot: " + name);
            context.assertTrue(!LobbyBots.isBot("net.minecraft.server.network.ServerPlayerEntity", name), "matched a real account");
        }
        context.assertTrue(!LobbyBots.isBot("carpet.patches.EntityPlayerMPFake", "Bot6extra"), "partial name match");
        context.assertTrue(!LobbyBots.isBot("net.minecraft.server.network.ServerPlayerEntity", "BOT1"), "a real BOT1 was treated as a bot");
        context.assertTrue(!LobbyBots.isBot("carpet.patches.EntityPlayerMPFake", "Steve"), "another fake player was treated as a test bot");
        context.assertTrue(LobbyBots.spawnCommand("BOT3", new Vec3d(1.5, 64, -2.5), 90, 10)
                        .equals("player BOT3 spawn at 1.500 64.000 -2.500 facing 90.00 10.00 in minecraft:overworld in survival"),
                "spawn command: " + LobbyBots.spawnCommand("BOT3", new Vec3d(1.5, 64, -2.5), 90, 10));
        context.assertTrue(LobbyBots.killCommand("Bot3").equals("player Bot3 kill"), "kill changed the profile name");
        var targets = java.util.Set.of("BOT1", "BOT2", "BOT6");
        var actor = java.util.UUID.randomUUID();
        var summon = new LobbyBots.Request(actor, false, targets, 300);
        var remove = new LobbyBots.Request(actor, true, targets, 300);
        var partial = java.util.Set.of("BOT1", "BOT2", "BOT3");
        context.assertTrue(summon.completed(partial) == 2 && remove.completed(partial) == 1,
                "a queued command or unrelated player was counted as success");
        context.assertTrue(summon.completed(targets) == 3 && remove.completed(java.util.Set.of()) == 3,
                "the last async result was not reflected");
        context.complete();
    }
}
