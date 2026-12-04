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
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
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
     * Every soul the moment raised is a co-winner, the one that fell included, and Wathe's round-end rows say so.
     * 时刻复活过的每一名灵魂都是并列胜者，倒下的那名也算，Wathe 的结算行同样如此。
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
            FakePlayer outsider = add(world, players, "Passenger", WatheRoles.CIVILIAN);
            FerrymanMomentWorldComponent moment = FerrymanMomentWorldComponent.get(world);
            moment.start(charon.getUuid(), Set.of(standing.getUuid(), fallen.getUuid()));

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

            LinkedHashSet<UUID> winners = new LinkedHashSet<>();
            winners.add(charon.getUuid());
            result.coWinners().forEach(coWinner -> winners.add(coWinner.getUuid()));
            GameRoundEndComponent roundEnd = GameRoundEndComponent.KEY.get(world.getScoreboard());
            roundEnd.setRoundEndData(world, winners);
            test.assertTrue(roundEnd.didWin(charon.getUuid()), "the Charon's row is a winning row");
            test.assertTrue(roundEnd.didWin(standing.getUuid()), "the standing soul's row is a winning row");
            test.assertTrue(roundEnd.didWin(fallen.getUuid()), "the fallen soul's row is a winning row");
            test.assertFalse(roundEnd.didWin(outsider.getUuid()), "the dead outsider loses");
        } finally {
            FerrymanMomentWorldComponent.get(world).clear();
            for (FakePlayer player : players) {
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
        // The participant overload also records the profile, which Wathe's round-end rows need.
        // 参与者重载同时记录档案，Wathe 的结算行需要它。
        GameWorldComponent.KEY.get(world).addRole(player, role);
        return player;
    }
}
