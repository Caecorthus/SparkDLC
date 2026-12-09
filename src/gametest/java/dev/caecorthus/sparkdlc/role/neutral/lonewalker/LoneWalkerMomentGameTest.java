package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.role.SparkDlcRoleRegistry;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.trait.api.TraitRegistry;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandTrait;
import dev.caecorthus.sparkdlc.trait.civilian.refugee.RefugeeTrait;
import dev.caecorthus.sparkdlc.trait.selection.TraitRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheEntities;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The Refugee trait and the Lone Walker Moment (PR #53, StarRailExpress' Refugee / Loose End): the trait gate, the
 * revival queue, the Moment's clock and skill block, the rewind and the timeout. Every test runs inside one game-test
 * call, drives the world component's tick with explicit ticks and puts the world's round state back afterwards.
 * 难民词条与孤行者时刻（PR #53，StarRailExpress 的难民 / 亡命徒）：词条门槛、复活队列、时刻的时钟与技能封锁、回溯与超时。每个测试
 * 都在一次游戏测试调用内完成，用显式的 tick 驱动世界组件，结束后还原世界的对局状态。
 */
public final class LoneWalkerMomentGameTest implements FabricGameTest {

    /**
     * Last Stand's gate with three threats, exclusive with Last Stand, and never while the Lone Walker is switched off.
     * 与背水一战相同的三威胁门槛，与背水一战互斥，孤行者被关闭时永不出现。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void refugeeGate(TestContext test) {
        try (Round round = new Round(test)) {
            round.add("Civ", WatheRoles.CIVILIAN);
            round.add("K1", WatheRoles.KILLER);
            round.add("K2", WatheRoles.KILLER);
            GameWorldComponent game = round.game;
            test.assertFalse(RefugeeTrait.canSelectRefugee(WatheRoles.CIVILIAN, game), "two threats are not enough");
            round.add("K3", WatheRoles.KILLER);
            test.assertTrue(RefugeeTrait.canSelectRefugee(WatheRoles.CIVILIAN, game), "three threats roll it");
            test.assertFalse(RefugeeTrait.canSelectRefugee(WatheRoles.KILLER, game), "only civilians");
            game.setRoleEnabled(SparkDlcRoleRegistry.loneWalker(), false);
            test.assertFalse(RefugeeTrait.canSelectRefugee(WatheRoles.CIVILIAN, game),
                    "the Lone Walker switched off in the role list switches the trait off");
            test.assertTrue(TraitRules.areIncompatible(TraitRegistry.get(TraitIds.REFUGEE),
                    TraitRegistry.get(LastStandTrait.ID)), "never next to Last Stand");
        }
        test.complete();
    }

    /**
     * A Refugee's death queues the comeback for 2400 ticks; at the due tick the player is alive again as the Lone Walker
     * with the loadout, the trait spent and the body gone; the Moment opens, sets the clock to the old time + 120 s and
     * blocks role skills for everyone.
     * 难民死亡后归来排队 2400 tick；到期时玩家以孤行者身份复活，带着装备、词条已消耗、尸体已移除；时刻开启，时钟设为原时间 + 120
     * 秒，所有人的职业技能被封锁。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void deathQueuesTheRefugeeAndTheMomentOpens(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity refugee = round.add("Refugee", WatheRoles.CIVILIAN);
            ServerPlayerEntity bystander = round.add("Bystander", WatheRoles.CIVILIAN);
            round.add("Killer", WatheRoles.KILLER);
            SparkTraitsApi.restoreActiveTraitsForRuntime(refugee, List.of(TraitIds.REFUGEE), List.of());
            long now = round.world.getTime();

            GameFunctions.killPlayer(refugee, true, null, GameConstants.DeathReasons.KNIFE, true);
            // Set after the kill: Wathe may add time on a death. 在击杀之后设置：Wathe 可能在死亡时加时。
            round.clock.setTime(1000);
            RefugeeComponent component = round.component;
            test.assertEquals(component.countdownTicksFor(refugee.getUuid(), now),
                    LoneWalkerMomentRules.REVIVE_DELAY_TICKS, "queued for two minutes");
            test.assertFalse(round.bodiesOf(refugee).isEmpty(), "the Refugee left a body");
            test.assertFalse(SparkTraitsApi.isRoleSkillBlocked(bystander), "no Moment, no block");

            component.tickAt(round.world, now + LoneWalkerMomentRules.REVIVE_DELAY_TICKS - 1);
            test.assertFalse(GameFunctions.isPlayerPlayingAndAlive(refugee), "not before the due tick");

            component.tickAt(round.world, now + LoneWalkerMomentRules.REVIVE_DELAY_TICKS);
            test.assertTrue(GameFunctions.isPlayerPlayingAndAlive(refugee), "back in the round");
            test.assertTrue(refugee.interactionManager.getGameMode() == GameMode.ADVENTURE, "in adventure mode");
            test.assertTrue(LoneWalkerRules.isLoneWalker(round.game.getRole(refugee)), "as the Lone Walker");
            test.assertTrue(refugee.getInventory().contains(new ItemStack(SparkDlcItems.outlawKnife())),
                    "with the Lone Walker's loadout");
            test.assertFalse(SparkTraitsApi.hasActiveTrait(refugee, TraitIds.REFUGEE), "the trait is spent");
            test.assertTrue(round.bodiesOf(refugee).isEmpty(), "the Refugee's own body is gone");
            test.assertTrue(component.isMomentActive(), "the Moment runs");
            test.assertEquals(round.clock.getTime(), 1000 + LoneWalkerMomentRules.CLOCK_BONUS_TICKS,
                    "the clock is the old time plus 120 s");
            test.assertTrue(SparkTraitsApi.isRoleSkillBlocked(bystander), "role skills are blocked for everyone");
            test.assertTrue(SparkTraitsApi.isRoleSkillBlocked(refugee), "the Lone Walker's too");
        }
        test.complete();
    }

    /**
     * The last Lone Walker dies: a player killed during the Moment comes back with the inventory and money of the
     * snapshot and without the body; the clock goes back; the Lone Walker stays dead; an older body stays.
     * 最后一名孤行者死亡：时刻中被杀的玩家按快照的物品与金币归来，尸体消失；时钟拨回；孤行者保持死亡；更早的尸体保留。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRewindBringsBackTheMomentsDead(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity refugee = round.add("Refugee", WatheRoles.CIVILIAN);
            ServerPlayerEntity victim = round.add("Victim", WatheRoles.CIVILIAN);
            round.add("Killer", WatheRoles.KILLER);
            long now = round.world.getTime();
            PlayerBodyEntity olderBody = round.spawnBody(UUID.randomUUID(), now - 200);
            victim.getInventory().setStack(0, new ItemStack(Items.APPLE, 3));
            PlayerShopComponent.KEY.get(victim).setBalance(123);

            RefugeeComponent component = round.component;
            GameFunctions.killPlayer(refugee, true, null, GameConstants.DeathReasons.KNIFE, true);
            round.clock.setTime(1500);
            component.queue(refugee, now - LoneWalkerMomentRules.REVIVE_DELAY_TICKS);
            component.tickAt(round.world, now);
            test.assertTrue(component.isMomentActive(), "the Moment opened");
            test.assertTrue(olderBody.isAlive(), "an earlier body survives the revival");

            PlayerShopComponent.KEY.get(victim).setBalance(5);
            GameFunctions.killPlayer(victim, true, null, GameConstants.DeathReasons.KNIFE, true);
            victim.getInventory().clear();
            test.assertFalse(round.bodiesOf(victim).isEmpty(), "the victim left a body");

            GameFunctions.killPlayer(refugee, true, null, GameConstants.DeathReasons.KNIFE, true);
            component.tickAt(round.world, now + 1);

            test.assertFalse(component.isMomentActive(), "the Moment is over");
            test.assertEquals(round.clock.getTime(), 1500, "the clock went back");
            test.assertTrue(GameFunctions.isPlayerPlayingAndAlive(victim), "the victim is back");
            test.assertTrue(victim.interactionManager.getGameMode() == GameMode.ADVENTURE, "out of spectator");
            test.assertEquals(PlayerShopComponent.KEY.get(victim).getBalance(), 123, "the money of the snapshot");
            test.assertEquals(victim.getInventory().getStack(0).getCount(), 3, "the inventory of the snapshot");
            test.assertTrue(victim.getInventory().getStack(0).isOf(Items.APPLE), "the very items");
            test.assertTrue(round.bodiesOf(victim).isEmpty(), "the victim's Moment body is gone");
            test.assertTrue(round.game.isPlayerDead(refugee.getUuid()), "the Lone Walker stays dead");
            test.assertTrue(olderBody.isAlive(), "an earlier body survives the rewind");
            test.assertFalse(SparkTraitsApi.isRoleSkillBlocked(victim), "skills are free again");
        }
        test.complete();
    }

    /**
     * 3000 ticks after the revival the Lone Walker dies of the timeout, and the round rewinds.
     * 复活 3000 tick 后孤行者因超时死亡，对局回溯。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theTimeoutKillsTheLoneWalkerAndRewinds(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity refugee = round.add("Refugee", WatheRoles.CIVILIAN);
            ServerPlayerEntity survivor = round.add("Survivor", WatheRoles.CIVILIAN);
            round.add("Killer", WatheRoles.KILLER);
            long now = round.world.getTime();
            Vec3d spot = survivor.getPos();

            RefugeeComponent component = round.component;
            GameFunctions.killPlayer(refugee, true, null, GameConstants.DeathReasons.KNIFE, true);
            round.clock.setTime(800);
            component.queue(refugee, now - LoneWalkerMomentRules.REVIVE_DELAY_TICKS);
            component.tickAt(round.world, now);
            test.assertTrue(GameFunctions.isPlayerPlayingAndAlive(refugee), "the Lone Walker is up");
            survivor.teleport(round.world, spot.x + 3, spot.y, spot.z, Set.of(), 0, 0);

            component.tickAt(round.world, now + LoneWalkerMomentRules.MOMENT_TICKS - 1);
            test.assertTrue(GameFunctions.isPlayerPlayingAndAlive(refugee), "alive until the timeout");
            component.tickAt(round.world, now + LoneWalkerMomentRules.MOMENT_TICKS);
            test.assertTrue(round.game.isPlayerDead(refugee.getUuid()), "the timeout kills the Lone Walker");
            test.assertFalse(component.isMomentActive(), "and ends the Moment");
            test.assertEquals(round.clock.getTime(), 800, "the clock went back");
            test.assertTrue(survivor.getPos().squaredDistanceTo(spot) < 0.01, "the survivor is back where they stood");
        }
        test.complete();
    }

    /** Round state of one test, put back on close. / 单个测试的对局状态，关闭时还原。 */
    private static final class Round implements AutoCloseable {
        final ServerWorld world;
        final GameWorldComponent game;
        final GameTimeComponent clock;
        final MapVariablesWorldComponent map;
        final RefugeeComponent component;
        final BlockPos anchor;
        final NbtCompound previousGame = new NbtCompound();
        final int previousTime;
        final Box previousPlayArea;
        final List<FakePlayer> players = new ArrayList<>();
        final List<Entity> bodies = new ArrayList<>();

        Round(TestContext test) {
            world = test.getWorld();
            game = GameWorldComponent.KEY.get(world);
            clock = GameTimeComponent.KEY.get(world);
            map = MapVariablesWorldComponent.KEY.get(world);
            component = RefugeeComponent.get(world);
            anchor = test.getAbsolutePos(new BlockPos(1, 2, 1));
            game.writeToNbt(previousGame, world.getRegistryManager());
            previousTime = clock.getTime();
            previousPlayArea = map.getPlayArea();
            // A lamp-less play area of one block, so Wathe's blackout scan is instant. / 一格无灯的游戏区，Wathe 的停电扫描瞬间完成。
            map.setPlayArea(new Box(anchor));
            component.resetRound();
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        ServerPlayerEntity add(String name, Role role) {
            FakePlayer player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), name));
            Vec3d at = Vec3d.ofBottomCenter(anchor.add(players.size() * 2, 0, 0));
            player.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
            player.changeGameMode(GameMode.ADVENTURE);
            world.onPlayerConnected(player);
            online(world).put(player.getUuid(), player);
            playerList(world).add(player);
            players.add(player);
            game.addRole(player, role);
            return player;
        }

        List<PlayerBodyEntity> bodiesOf(ServerPlayerEntity player) {
            List<PlayerBodyEntity> found = new ArrayList<>();
            for (Entity entity : world.iterateEntities()) {
                if (entity instanceof PlayerBodyEntity body && body.isAlive()
                        && player.getUuid().equals(body.getPlayerUuid())) {
                    found.add(body);
                }
            }
            return found;
        }

        PlayerBodyEntity spawnBody(UUID owner, long deathTick) {
            PlayerBodyEntity body = WatheEntities.PLAYER_BODY.create(world);
            body.setPlayerUuid(owner);
            body.setDeathGameTime(deathTick);
            body.setDeathReason(GameConstants.DeathReasons.KNIFE);
            Vec3d at = Vec3d.ofBottomCenter(anchor);
            body.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
            world.spawnEntity(body);
            bodies.add(body);
            return body;
        }

        @Override
        public void close() {
            component.resetRound();
            for (FakePlayer player : players) {
                for (PlayerBodyEntity body : bodiesOf(player)) {
                    body.discard();
                }
            }
            for (Entity body : bodies) {
                if (!body.isRemoved()) {
                    body.discard();
                }
            }
            Map<UUID, ServerPlayerEntity> online = online(world);
            List<ServerPlayerEntity> list = playerList(world);
            for (FakePlayer player : players) {
                online.remove(player.getUuid(), player);
                list.remove(player);
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            map.setPlayArea(previousPlayArea);
            clock.setTime(previousTime);
            game.readFromNbt(previousGame, world.getRegistryManager());
        }
    }

    @SuppressWarnings("unchecked")
    private static List<ServerPlayerEntity> playerList(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("players");
            field.setAccessible(true);
            return (List<ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("PlayerManager#players is not reachable", e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> online(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("PlayerManager#playerMap is not reachable", e);
        }
    }
}
