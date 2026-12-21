package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DancerFeignService;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedDancer;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedRoles;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendMomentWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendParticipation;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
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
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.Noellesroles;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class LoneDancerGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void feignRevivalAndSoloFinish(TestContext context) throws ReflectiveOperationException {
        ServerWorld world = context.getWorld();
        PlayerManager manager = world.getServer().getPlayerManager();
        // Give Fabric's connectionless actors the same online lookup used by production without
        // running login, external cosmetics fetches, or the version handshake in a gameplay test.
        // 将无连接测试玩家登记到在线索引，避免玩法测试触发登录、外观查询或版本握手。
        var field = PlayerManager.class.getDeclaredField("playerMap");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<UUID, ServerPlayerEntity> online = (Map<UUID, ServerPlayerEntity>) field.get(manager);
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        GameRoundEndComponent results = GameRoundEndComponent.KEY.get(world.getScoreboard());
        NbtCompound previousGame = new NbtCompound();
        NbtCompound previousResults = new NbtCompound();
        game.writeToNbt(previousGame, world.getRegistryManager());
        results.writeToNbt(previousResults, world.getRegistryManager());
        List<ServerPlayerEntity> actors = new ArrayList<>();
        try {
            game.clearRoleMap();
            ServerPlayerEntity dancer = participant(context, actors, online);
            ServerPlayerEntity target = participant(context, actors, online);
            ServerPlayerEntity other = participant(context, actors, online);
            ServerPlayerEntity killer = participant(context, actors, online);
            ServerPlayerEntity cop = participant(context, actors, online);
            ServerPlayerEntity insider = participant(context, actors, online);
            game.addRole(cop, Noellesroles.CORRUPT_COP);
            game.addRole(insider, SparkDlcRoles.insider());
            game.addRole(dancer, DualFacedRoles.resolve(DualFacedRoles.DANCER));
            game.addRole(target, WatheRoles.CIVILIAN);
            game.addRole(other, WatheRoles.KILLER);
            game.addRole(killer, WatheRoles.KILLER);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            target.getInventory().setStack(0, new ItemStack(WatheItems.REVOLVER));
            target.getInventory().setStack(1, new ItemStack(Items.APPLE));
            check(DancerFeignService.tryFeign(dancer, target, GameConstants.DeathReasons.GUN), "the hit starts a feign");
            check(DancerFeignService.isFeigned(target) && !game.isPlayerDead(target.getUuid()), "fake death keeps the living ledger");
            check(target.getInventory().getStack(0).isEmpty() && target.getInventory().getStack(1).isOf(Items.APPLE),
                    "only the gun leaves the inventory");
            List<ServerPlayerEntity> team = List.of(cop, insider);
            for (ServerPlayerEntity member : team) {
                member.getInventory().setStack(0, new ItemStack(WatheItems.REVOLVER));
                check(DancerFeignService.tryFeign(dancer, member, GameConstants.DeathReasons.GUN), "Team Jiahao feign");
                check(member.getInventory().getStack(0).isOf(WatheItems.REVOLVER),
                        game.getRole(member).identifier() + " keeps the revolver during the feign");
            }
            killer.getInventory().setStack(0, new ItemStack(WatheItems.REVOLVER));
            killer.currentScreenHandler.setCursorStack(new ItemStack(WatheItems.REVOLVER));
            check(DancerFeignService.tryFeign(dancer, killer, GameConstants.DeathReasons.KNIFE), "the killer is feigned");
            check(killer.getInventory().count(WatheItems.REVOLVER) == 2, "the killer keeps both inventory and cursor guns");
            GameFunctions.killPlayer(dancer, true, other, GameConstants.DeathReasons.GUN, true);
            for (ServerPlayerEntity member : team) {
                check(!DancerFeignService.isFeigned(member) && !member.isSpectator()
                        && member.getInventory().count(WatheItems.REVOLVER) == 1,
                        game.getRole(member).identifier() + " returns with exactly one revolver");
            }
            check(!DancerFeignService.isFeigned(killer) && killer.getInventory().count(WatheItems.REVOLVER) == 2,
                    "the released killer still has both guns");
            check(!DancerFeignService.isFeigned(target) && !game.isPlayerDead(target.getUuid())
                    && target.interactionManager.getGameMode() == GameMode.ADVENTURE, "the dancer's death restores the victim");

            game.clearRoleMap();
            game.addRole(dancer, DualFacedRoles.resolve(DualFacedRoles.DANCER));
            game.addRole(target, WatheRoles.CIVILIAN);
            game.addRole(other, WatheRoles.KILLER);
            dancer.changeGameMode(GameMode.ADVENTURE);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(DancerFeignService.tryFeign(dancer, target, GameConstants.DeathReasons.GUN), "second round feign");
            // The last available opponent leaves; a stale role row must never hold the round open.
            // 最后一个未假死的对手离线，残存的角色记录不能阻止结算。
            UUID disconnected = UUID.randomUUID();
            game.addRole(disconnected, WatheRoles.CIVILIAN);
            GameFunctions.killPlayer(other, true, null, GameConstants.DeathReasons.ESCAPED, true);
            DualFacedDancer.checkWin(world, game, GameFunctions.WinStatus.PASSENGERS);
            check(game.getGameStatus() == GameWorldComponent.GameStatus.STOPPING
                    && game.isPlayerDead(target.getUuid()) && game.isPlayerDead(dancer.getUuid()),
                    "the remaining victim and the dancer die before the round stops");
            check(results.didWin(dancer.getUuid()) && !results.didWin(target.getUuid()) && !results.didWin(other.getUuid()),
                    "only the dancer wins");
        } finally {
            game.clearRoleMap();
            game.readFromNbt(previousGame, world.getRegistryManager());
            results.readFromNbt(previousResults, world.getRegistryManager());
            for (ServerPlayerEntity actor : actors) {
                online.remove(actor.getUuid());
                manager.getPlayerList().remove(actor);
                world.removePlayer(actor, Entity.RemovalReason.DISCARDED);
            }
        }
        context.complete();
    }

    /**
     * Owner 2026-12-16 ("因独舞者陷入假死的玩家假死期间不会再掉san"): a pending task drains no sanity from the Dancer's
     * feigned victim, while a passenger beside them drains as always, and the victim drains again once released.
     * 所有者 2026-12-16（“因独舞者陷入假死的玩家假死期间不会再掉san”）：待办任务不会让被独舞者假死的人掉理智，旁边的乘客照常掉，
     * 受害者被放出后也恢复消耗。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void feignedVictimLosesNoSanity(TestContext context) throws ReflectiveOperationException {
        ServerWorld world = context.getWorld();
        PlayerManager manager = world.getServer().getPlayerManager();
        var field = PlayerManager.class.getDeclaredField("playerMap");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<UUID, ServerPlayerEntity> online = (Map<UUID, ServerPlayerEntity>) field.get(manager);
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        NbtCompound previousGame = new NbtCompound();
        game.writeToNbt(previousGame, world.getRegistryManager());
        List<ServerPlayerEntity> actors = new ArrayList<>();
        try {
            game.clearRoleMap();
            ServerPlayerEntity dancer = participant(context, actors, online);
            ServerPlayerEntity target = participant(context, actors, online);
            ServerPlayerEntity passenger = participant(context, actors, online);
            game.addRole(dancer, DualFacedRoles.resolve(DualFacedRoles.DANCER));
            game.addRole(target, WatheRoles.CIVILIAN);
            game.addRole(passenger, WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            PlayerMoodComponent feigned = PlayerMoodComponent.KEY.get(target);
            PlayerMoodComponent awake = PlayerMoodComponent.KEY.get(passenger);
            feigned.tasks.put(PlayerMoodComponent.Task.EAT, new PlayerMoodComponent.EatTask());
            awake.tasks.put(PlayerMoodComponent.Task.EAT, new PlayerMoodComponent.EatTask());
            check(DancerFeignService.tryFeign(dancer, target, GameConstants.DeathReasons.GUN), "the hit starts a feign");
            float feignedBefore = feigned.getMood();
            float awakeBefore = awake.getMood();
            for (int tick = 0; tick < 40; tick++) {
                feigned.serverTick();
                awake.serverTick();
            }
            check(feigned.getMood() == feignedBefore, "a feigned victim keeps their sanity");
            check(awake.getMood() < awakeBefore, "a passenger who is not feigned still drains");
            GameFunctions.killPlayer(dancer, true, null, GameConstants.DeathReasons.GUN, true);
            check(!DancerFeignService.isFeigned(target), "the dancer's death ends the feign");
            feigned.serverTick();
            check(feigned.getMood() < feignedBefore, "the released victim drains again");
        } finally {
            game.clearRoleMap();
            game.readFromNbt(previousGame, world.getRegistryManager());
            for (ServerPlayerEntity actor : actors) {
                online.remove(actor.getUuid());
                manager.getPlayerList().remove(actor);
                world.removePlayer(actor, Entity.RemovalReason.DISCARDED);
            }
        }
        context.complete();
    }

    /**
     * A living Fiend, dormant (unkillable, so it could never be feigned) or the owner of a running Fiend Moment, does
     * not hold up the curtain call: feigning the last other participant finishes it, and the Fiend is left alive.
     * 存活的魔人，无论休眠（无法击杀，因此永远无法被假死）还是正处于魔人时刻，都不会阻止谢幕：假死最后一名其他参与者即完成谢幕，
     * 魔人保持存活。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void fiendNeverHoldsUpTheSoloFinish(TestContext context) throws ReflectiveOperationException {
        ServerWorld world = context.getWorld();
        PlayerManager manager = world.getServer().getPlayerManager();
        var field = PlayerManager.class.getDeclaredField("playerMap");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<UUID, ServerPlayerEntity> online = (Map<UUID, ServerPlayerEntity>) field.get(manager);
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        GameRoundEndComponent results = GameRoundEndComponent.KEY.get(world.getScoreboard());
        FiendMomentWorldComponent moment = FiendMomentWorldComponent.KEY.get(world);
        NbtCompound previousGame = new NbtCompound();
        NbtCompound previousResults = new NbtCompound();
        game.writeToNbt(previousGame, world.getRegistryManager());
        results.writeToNbt(previousResults, world.getRegistryManager());
        List<ServerPlayerEntity> actors = new ArrayList<>();
        try {
            for (boolean inMoment : new boolean[]{false, true}) {
                String state = inMoment ? "moment Fiend" : "dormant Fiend";
                results.readFromNbt(previousResults, world.getRegistryManager());
                game.clearRoleMap();
                ServerPlayerEntity dancer = participant(context, actors, online);
                ServerPlayerEntity target = participant(context, actors, online);
                ServerPlayerEntity fiend = participant(context, actors, online);
                game.addRole(dancer, DualFacedRoles.resolve(DualFacedRoles.DANCER));
                game.addRole(target, WatheRoles.CIVILIAN);
                game.addRole(fiend, SparkDlcRoles.fiend());
                game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
                if (inMoment) moment.start(fiend.getUuid(), 2400, null);
                check(inMoment ? FiendParticipation.isMomentFiend(fiend) : FiendParticipation.isDormantFiend(fiend),
                        "the Fiend is a " + state);
                check(DancerFeignService.tryFeign(dancer, target, GameConstants.DeathReasons.GUN),
                        "the last other participant is feigned beside a " + state);
                check(game.getGameStatus() == GameWorldComponent.GameStatus.STOPPING
                        && game.isPlayerDead(target.getUuid()) && game.isPlayerDead(dancer.getUuid())
                        && !game.isPlayerDead(fiend.getUuid()), "a " + state + " does not hold up the curtain call");
                check(results.didWin(dancer.getUuid()) && !results.didWin(fiend.getUuid()),
                        "only the dancer wins beside a " + state);
                moment.clear();
            }
        } finally {
            moment.clear();
            game.clearRoleMap();
            game.readFromNbt(previousGame, world.getRegistryManager());
            results.readFromNbt(previousResults, world.getRegistryManager());
            for (ServerPlayerEntity actor : actors) {
                online.remove(actor.getUuid());
                manager.getPlayerList().remove(actor);
                world.removePlayer(actor, Entity.RemovalReason.DISCARDED);
            }
        }
        context.complete();
    }

    private static ServerPlayerEntity participant(TestContext context, List<ServerPlayerEntity> actors,
                                                  Map<UUID, ServerPlayerEntity> online) {
        ServerWorld world = context.getWorld();
        ServerPlayerEntity player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "dancer-test-" + actors.size()));
        actors.add(player);
        online.put(player.getUuid(), player);
        world.getServer().getPlayerManager().getPlayerList().add(player);
        player.setPosition(context.getAbsolutePos(new net.minecraft.util.math.BlockPos(1, 1, 1)).toCenterPos());
        world.onPlayerConnected(player);
        player.changeGameMode(GameMode.ADVENTURE);
        return player;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestException(message);
    }
}
