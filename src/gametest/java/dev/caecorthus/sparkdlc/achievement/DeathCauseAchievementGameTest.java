package dev.caecorthus.sparkdlc.achievement;

import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionRules;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.record.DeathRecordEnricher;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordEvent;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.GameMode;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Records and achievements after a bleed-out (owner ruling 5, 2026-12-03): the server writes the wounding weapon on the
 * death record of a death that came later than its attack ({@code weapon_reason}, the raw {@code death_reason} still the
 * bleed-out), and the achievement rules, which read the record on the client after the round, judge that death by the
 * weapon. Played through a real match record, then evaluated as the client does.
 * 流血致死之后的记录与成就（所有者裁决 5，2026-12-03）：服务端在晚于其攻击的死亡的记录上写下造成伤口的武器（{@code weapon_reason}，
 * 原始的 {@code death_reason} 仍是流血致死），而在对局结束后于客户端读取记录的成就规则按该武器评判这次死亡。通过一份真实的对局
 * 记录进行，再像客户端那样评估。
 */
public final class DeathCauseAchievementGameTest implements FabricGameTest {
    /**
     * 老兵不死 (the Veteran knifes 3 different 非好人 in one round) counts a killer who bled out of the Veteran's knife
     * wound; the same record without the weapon field counts only the two stabs that killed at once.
     * 老兵不死（老兵在一局内用刀击杀 3 名不同的非好人）计入因老兵刀伤流血而死的杀手；同一份记录去掉武器字段后只计入当场刺死的两人。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aBleedOutOfTheVeteransKnifeCountsAsAKnifeKill(TestContext context) throws ReflectiveOperationException {
        ServerWorld world = context.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        HealthModeComponent mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
        GameWorldComponent.GameStatus statusBefore = game.getGameStatus();
        boolean modeBefore = mode.isEnabled();
        if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
            game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
        }
        check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
        Map<UUID, ServerPlayerEntity> online = playerMap(world);
        List<ServerPlayerEntity> players = new ArrayList<>();
        BlockPos anchor = context.getAbsolutePos(new BlockPos(1, 2, 1));
        boolean recording = false;
        try {
            ServerPlayerEntity veteran = add(world, game, online, players, WatheRoles.VETERAN, anchor);
            ServerPlayerEntity first = add(world, game, online, players, WatheRoles.KILLER, anchor);
            ServerPlayerEntity second = add(world, game, online, players, WatheRoles.KILLER, anchor);
            ServerPlayerEntity bled = add(world, game, online, players, WatheRoles.KILLER, anchor);
            add(world, game, online, players, WatheRoles.KILLER, anchor);
            add(world, game, online, players, WatheRoles.CIVILIAN, anchor);
            mode.setEnabled(true);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            GameRecordManager.startMatch(world, game);
            recording = true;

            GameFunctions.killPlayer(first, true, veteran, GameConstants.DeathReasons.KNIFE);
            GameFunctions.killPlayer(second, true, veteran, GameConstants.DeathReasons.KNIFE);
            BodyHit stab = BodyHit.of(bled, world.getDamageSources().playerAttack(veteran), veteran,
                    GameConstants.DeathReasons.KNIFE).on(EnumSet.of(BodyPart.CHEST), 7.0F).build();
            AttackOutcome outcome = Attacks.strike(stab,
                    () -> GameFunctions.killPlayer(bled, true, veteran, GameConstants.DeathReasons.KNIFE));
            check(outcome == AttackOutcome.WOUNDED, "the third stab only wounds: " + outcome);
            BodyConditionService.settleWounds();
            BodyConditionComponent condition = BodyConditionComponent.KEY.get(bled);
            check(condition.isBleeding(BodyPart.CHEST), "the third killer bleeds from the knife wound");
            BodyHealthComponent.KEY.get(bled).setHealth(BodyPart.CHEST, 1);
            int interval = BodyConditionRules.bleedInterval(condition.bleedingTier(BodyPart.CHEST));
            for (int tick = 0; tick < interval && GameFunctions.isPlayerPlayingAndAlive(bled); tick++) {
                BodyConditionService.tick(bled);
            }
            check(game.isPlayerDead(bled.getUuid()), "the third killer bled out");

            GameRecordManager.MatchRecord match = GameRecordManager.getCurrentMatch();
            check(match != null, "the match is recorded");
            List<MatchEvent> events = new ArrayList<>();
            for (GameRecordEvent event : match.getEvents()) {
                NbtCompound data = event.data();
                events.add(new MatchEvent(event.type(), (int) Math.max(0L, event.worldTick() - match.getStartTick()),
                        data.containsUuid("actor") ? data.getUuid("actor") : null,
                        data.containsUuid("target") ? data.getUuid("target") : null,
                        RecordFlattener.flatten(data)));
            }
            MatchEvent bleedOut = deathOf(events, bled);
            check(SparkDlcDeathReasons.BLEED_OUT.toString().equals(bleedOut.value(Rules.DEATH_REASON))
                            && GameConstants.DeathReasons.KNIFE.toString().equals(
                            bleedOut.value(DeathRecordEnricher.KEY_WEAPON_REASON)),
                    "the bleed-out's record keeps the raw reason and names the knife: " + bleedOut.values());
            check(!deathOf(events, first).has(DeathRecordEnricher.KEY_WEAPON_REASON),
                    "a death at once has no weapon field");

            check(NoellesCivilianRules.veteranKnifedThree(contextOf(veteran, events)),
                    "the bleed-out is the third knife kill");
            List<MatchEvent> stripped = events.stream().map(event -> {
                Map<String, String> values = new HashMap<>(event.values());
                values.remove(DeathRecordEnricher.KEY_WEAPON_REASON);
                return new MatchEvent(event.type(), event.tick(), event.actor(), event.target(), values);
            }).toList();
            check(!NoellesCivilianRules.veteranKnifedThree(contextOf(veteran, stripped)),
                    "without the weapon field only two knife kills count");
        } finally {
            if (recording) {
                GameRecordManager.endMatch(world);
            }
            for (ServerPlayerEntity player : players) {
                ResetPlayer.EVENT.invoker().onReset(player);
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : players) {
                UUID uuid = player.getUuid();
                BodyConditionService.reset(player);
                BodyHealthComponent.KEY.get(player).restoreAll();
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                world.getEntitiesByClass(PlayerBodyEntity.class, new Box(player.getPos(), player.getPos()).expand(16.0),
                        corpse -> uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
                online.remove(uuid);
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            mode.setEnabled(modeBefore);
        }
        context.complete();
    }

    private static MatchEvent deathOf(List<MatchEvent> events, ServerPlayerEntity victim) {
        return events.stream().filter(event -> event.is(MatchEvent.DEATH) && victim.getUuid().equals(event.target()))
                .findFirst().orElseThrow(() -> new GameTestException("no death of " + victim.getNameForScoreboard()));
    }

    /** The context the client builds for {@code self} at round settlement. / 客户端在对局结算时为 {@code self} 构建的上下文。 */
    private static AchievementContext contextOf(ServerPlayerEntity self, List<MatchEvent> events) {
        RoundFacts facts = new RoundFacts(self.getUuid(), List.of(WatheRoles.VETERAN.identifier().toString()),
                Factions.CIVILIAN, events.size(), 1, null, 0L, -1L, null, 0, 0, List.of(), Set.of(), List.of(), null);
        RoundOutcome outcome = new RoundOutcome("PASSENGERS", true, Factions.CIVILIAN, List.of(), events);
        return new AchievementContext(facts, outcome, LifetimeStats.fromJson(new JsonObject()),
                AchievementLedger.empty());
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> playerMap(ServerWorld world) throws ReflectiveOperationException {
        Field field = PlayerManager.class.getDeclaredField("playerMap");
        field.setAccessible(true);
        return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
    }

    private static ServerPlayerEntity add(ServerWorld world, GameWorldComponent game,
                                          Map<UUID, ServerPlayerEntity> online, List<ServerPlayerEntity> players,
                                          Role role, BlockPos anchor) {
        ServerPlayerEntity player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(),
                "death-cause-" + players.size()));
        player.setPosition(anchor.east(players.size()).toCenterPos());
        players.add(player);
        player.changeGameMode(GameMode.SURVIVAL);
        world.onPlayerConnected(player);
        online.put(player.getUuid(), player);
        game.addRole(player, role);
        return player;
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
