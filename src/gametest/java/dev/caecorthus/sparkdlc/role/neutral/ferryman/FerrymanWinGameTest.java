package dev.caecorthus.sparkdlc.role.neutral.ferryman;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.CheckWinCondition;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.taotie.TaotiePlayerComponent;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The Soul Moment settles for the whole moment: the Charon and every soul it raised win together — the fallen included,
 * as long as somebody was still standing to win it — and a moment whose souls are all down never hands the Charon a win
 * of his own.
 * 亡魂时刻按整个时刻结算：卡戎与它复活过的每一名灵魂一起获胜——阵亡的也算，只要还有人站着把这场胜利拿下；灵魂全部倒下时，
 * 时刻绝不把一场只属于卡戎的胜利送给他。
 */
public final class FerrymanWinGameTest implements FabricGameTest {
    /**
     * The pure verdict: the win gate counts standing souls, not members. A moment whose members are all down blocks its
     * own tick (the moment's tick then kills the Charon) instead of winning alone.
     * 纯判定：获胜门数的是站立的灵魂，而不是成员。成员全部倒下时时刻阻断自己这一 tick（随后由时刻的 tick 处死卡戎），
     * 而不是独自获胜。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void verdictCountsStandingSoulsOnly(TestContext test) {
        test.assertEquals(FerrymanWinService.Verdict.WIN,
                FerrymanWinService.verdict(true, 2, 2, GameFunctions.WinStatus.NONE, 0),
                "a standing soul beside a clear field wins");
        test.assertEquals(FerrymanWinService.Verdict.WIN,
                FerrymanWinService.verdict(true, 2, 1, GameFunctions.WinStatus.NONE, 0),
                "one standing soul still wins for the whole roster");
        test.assertEquals(FerrymanWinService.Verdict.BLOCK,
                FerrymanWinService.verdict(true, 2, 1, GameFunctions.WinStatus.NONE, 1),
                "an outsider still blocks");
        test.assertEquals(FerrymanWinService.Verdict.BLOCK,
                FerrymanWinService.verdict(true, 1, 0, GameFunctions.WinStatus.NONE, 0),
                "a moment whose members are all down never wins alone");
        test.assertEquals(FerrymanWinService.Verdict.ABSTAIN,
                FerrymanWinService.verdict(true, 0, 0, GameFunctions.WinStatus.NONE, 0),
                "a moment that raised nobody abstains");
        test.assertEquals(FerrymanWinService.Verdict.ABSTAIN,
                FerrymanWinService.verdict(true, 1, 1, GameFunctions.WinStatus.TIME, 1),
                "the train clock still settles the round on time");
        test.assertEquals(FerrymanWinService.Verdict.END_AND_ABSTAIN,
                FerrymanWinService.verdict(false, 1, 1, GameFunctions.WinStatus.NONE, 0),
                "a gone owner ends the moment");
        test.complete();
    }

    /**
     * Every soul the moment raised is a co-winner, the fallen ones included, and Wathe's round-end rows say so: one
     * fell on an earlier tick and was already pruned from the members by the moment's tick, one fell on the winning
     * tick.
     * 时刻复活过的每一名灵魂都是并列胜者，倒下的也算，Wathe 的结算行同样如此：一名在更早的 tick 倒下、已被时刻的 tick
     * 从成员中剔除，一名在获胜的那个 tick 倒下。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void fallenSoulsWinBesideTheStandingOne(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        NbtCompound oldGame = new NbtCompound();
        game.writeToNbt(oldGame, world.getRegistryManager());
        List<FakePlayer> players = new ArrayList<>();
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            FakePlayer charon = add(world, players, "Charon", SparkDlcRoles.ferryman());
            FakePlayer standing = add(world, players, "StandingSoul", SparkDlcRoles.lostSoul());
            FakePlayer fallen = add(world, players, "FallenSoul", SparkDlcRoles.lostSoul());
            FakePlayer pruned = add(world, players, "EarlierSoul", SparkDlcRoles.lostSoul());
            FakePlayer outsider = add(world, players, "Passenger", WatheRoles.CIVILIAN);
            FerrymanMomentWorldComponent moment = FerrymanMomentWorldComponent.get(world);
            moment.start(charon.getUuid(), Set.of(standing.getUuid(), fallen.getUuid(), pruned.getUuid()));

            // Fell earlier in the fight: the moment's end-of-tick prune already dropped it from the members.
            // 在战斗中更早倒下：时刻的 tick 末剔除已把它移出成员。
            GameFunctions.killPlayer(pruned, false, null, GameConstants.DeathReasons.KNIFE, true);
            moment.removeSoul(pruned.getUuid());
            GameFunctions.killPlayer(fallen, false, null, GameConstants.DeathReasons.KNIFE, true);
            GameFunctions.killPlayer(outsider, false, null, GameConstants.DeathReasons.KNIFE, true);
            test.assertEquals(1, FerrymanWinService.standingSouls(world, moment).size(),
                    "exactly one soul is still standing");

            CheckWinCondition.WinResult result = FerrymanWinService.checkWin(world, game,
                    GameFunctions.WinStatus.KILLERS);
            test.assertTrue(result != null, "the moment answers at all");
            test.assertEquals(GameFunctions.WinStatus.NEUTRAL, result.status(), "the moment wins neutral");
            test.assertTrue(result.winner() != null && result.winner().getUuid().equals(charon.getUuid()),
                    "the Charon leads the win");
            test.assertTrue(result.coWinners().contains(standing), "the standing soul is a co-winner");
            test.assertTrue(result.coWinners().contains(fallen), "the fallen soul is a co-winner too");
            test.assertTrue(result.coWinners().contains(pruned), "the earlier fallen soul is a co-winner too");
            test.assertFalse(result.coWinners().contains(outsider), "the outsider is no co-winner");

            LinkedHashSet<UUID> winners = new LinkedHashSet<>();
            winners.add(charon.getUuid());
            result.coWinners().forEach(coWinner -> winners.add(coWinner.getUuid()));
            GameRoundEndComponent roundEnd = GameRoundEndComponent.KEY.get(world.getScoreboard());
            roundEnd.setRoundEndData(world, winners);
            test.assertTrue(roundEnd.didWin(charon.getUuid()), "the Charon's row is a winning row");
            test.assertTrue(roundEnd.didWin(standing.getUuid()), "the standing soul's row is a winning row");
            test.assertTrue(roundEnd.didWin(fallen.getUuid()), "the fallen soul's row is a winning row");
            test.assertTrue(roundEnd.didWin(pruned.getUuid()), "the earlier fallen soul's row is a winning row");
            test.assertFalse(roundEnd.didWin(outsider.getUuid()), "the dead outsider loses");
        } finally {
            FerrymanMomentWorldComponent.get(world).clear();
            for (FakePlayer player : players) {
                online(world).remove(player.getUuid());
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            game.readFromNbt(oldGame, world.getRegistryManager());
        }
        test.complete();
    }

    /**
     * Every soul down on the same tick as the last outsider: the moment must block instead of crediting the Charon
     * alone. The moment still holds both souls as members here, exactly the window Wathe's own tick order leaves open.
     * 灵魂与最后一名外部者在同一 tick 全部倒下：时刻必须阻断，而不是只把胜利记给卡戎。此处时刻仍把两名灵魂当作成员，
     * 正是 Wathe 自身 tick 顺序留下的那个窗口。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aFallenRosterNeverLeavesTheCharonWinningAlone(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        NbtCompound oldGame = new NbtCompound();
        game.writeToNbt(oldGame, world.getRegistryManager());
        List<FakePlayer> players = new ArrayList<>();
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            FakePlayer charon = add(world, players, "LoneCharon", SparkDlcRoles.ferryman());
            FakePlayer soul = add(world, players, "FallenSoul", SparkDlcRoles.lostSoul());
            FakePlayer outsider = add(world, players, "LastPassenger", WatheRoles.CIVILIAN);
            FerrymanMomentWorldComponent moment = FerrymanMomentWorldComponent.get(world);
            moment.start(charon.getUuid(), Set.of(soul.getUuid()));

            GameFunctions.killPlayer(soul, false, null, GameConstants.DeathReasons.KNIFE, true);
            GameFunctions.killPlayer(outsider, false, null, GameConstants.DeathReasons.KNIFE, true);
            test.assertEquals(1, moment.soulCount(), "the moment still holds the member");
            test.assertEquals(0, FerrymanWinService.standingSouls(world, moment).size(),
                    "nobody is standing any more");

            CheckWinCondition.WinResult result = FerrymanWinService.checkWin(world, game,
                    GameFunctions.WinStatus.KILLERS);
            test.assertTrue(result != null, "the moment answers at all");
            test.assertEquals(GameFunctions.WinStatus.NONE, result.status(),
                    "no neutral win is handed to a Charon whose souls are all down");
            test.assertTrue(result.winner() == null, "the Charon is not named as a winner");
        } finally {
            FerrymanMomentWorldComponent.get(world).clear();
            for (FakePlayer player : players) {
                online(world).remove(player.getUuid());
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            game.readFromNbt(oldGame, world.getRegistryManager());
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void taotieCanWinDuringTheSoulMoment(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        NbtCompound oldGame = new NbtCompound();
        game.writeToNbt(oldGame, world.getRegistryManager());
        List<FakePlayer> players = new ArrayList<>();
        try {
            game.clearRoleMap();
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            FakePlayer taotie = add(world, players, "Taotie", Noellesroles.TAOTIE);
            FakePlayer charon = add(world, players, "Charon", SparkDlcRoles.ferryman());
            FakePlayer soul = add(world, players, "Soul", SparkDlcRoles.lostSoul());
            FakePlayer passenger = add(world, players, "Passenger", WatheRoles.CIVILIAN);
            for (FakePlayer player : players) {
                player.setPosition(test.getAbsolutePos(new BlockPos(1, 1, 1)).toCenterPos());
                player.changeGameMode(GameMode.ADVENTURE);
            }
            FerrymanMomentWorldComponent.get(world).start(charon.getUuid(), Set.of(soul.getUuid()));
            TaotiePlayerComponent stomach = TaotiePlayerComponent.KEY.get(taotie);
            stomach.initializeForGame(players.size());
            for (FakePlayer target : List.of(soul, charon)) {
                stomach.setSwallowCooldown(0);
                test.assertTrue(stomach.swallowPlayer(target), "the soul and Charon can be swallowed");
            }
            stomach.checkAndTriggerMoment(2);
            CheckWinCondition wins = CheckWinCondition.EVENT.invoker();
            test.assertEquals(GameFunctions.WinStatus.NONE,
                    wins.checkWin(world, game, GameFunctions.WinStatus.PASSENGERS).status(),
                    "the Soul Moment still blocks a faction win before the Taotie wins");

            for (int i = 0; i < TaotiePlayerComponent.TAOTIE_MOMENT_DURATION; i++) {
                stomach.serverTick();
            }
            test.assertTrue(stomach.hasTaotieMomentCompleted() && !stomach.hasSwallowedEveryone(),
                    "the Taotie clock expired with a passenger still outside");
            CheckWinCondition.WinResult timed = wins.checkWin(world, game, GameFunctions.WinStatus.NONE);

            // Each condition must win on its own. / 两个条件都应能单独获胜。
            stomach.endTaotieMoment();
            stomach.setSwallowCooldown(0);
            test.assertTrue(stomach.swallowPlayer(passenger) && stomach.hasSwallowedEveryone(),
                    "the last passenger is in the stomach");
            CheckWinCondition.WinResult full = wins.checkWin(world, game, GameFunctions.WinStatus.NONE);
            test.assertTrue(full.status() == GameFunctions.WinStatus.NEUTRAL && full.winner() == taotie,
                    "swallowing everyone wins immediately during the Soul Moment");
            test.assertTrue(timed.status() == GameFunctions.WinStatus.NEUTRAL && timed.winner() == taotie,
                    "surviving the Taotie Moment wins even without swallowing everyone");
        } finally {
            FerrymanMomentWorldComponent.get(world).clear();
            for (FakePlayer player : players) {
                online(world).remove(player.getUuid());
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            game.readFromNbt(oldGame, world.getRegistryManager());
        }
        test.complete();
    }

    private static FakePlayer add(ServerWorld world, List<FakePlayer> players, String name, Role role) {
        FakePlayer player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), name));
        world.onPlayerConnected(player);
        players.add(player);
        online(world).put(player.getUuid(), player);
        // The participant overload also records the profile, which Wathe's round-end rows need.
        // 参与者重载同时记录档案，Wathe 的结算行需要它。
        GameWorldComponent.KEY.get(world).addRole(player, role);
        return player;
    }

    /**
     * The server's online index, so the connectionless test players answer the same online lookup production uses
     * (the {@code RoleTuningGameTest} / {@code LoneDancerGameTest} precedent), without running a login.
     * 服务器的在线索引：让无连接的测试玩家能被生产代码使用的同一在线查找找到（沿用 {@code RoleTuningGameTest} /
     * {@code LoneDancerGameTest} 的做法），而不必走登录流程。
     */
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
