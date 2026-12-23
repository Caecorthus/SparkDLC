package dev.caecorthus.sparkdlc.role.neutral.koko;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcFactions;
import dev.caecorthus.sparkdlc.role.jiahao.insider.InsiderRules;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveOutcome;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;

/**
 * The pure rules of the reworked 泽渡可可 (owner specs 2026-12-04 and 2026-12-13): the stream payout per split-screen
 * holder and the holders' coins, the latched threshold and the co-win with the winning side (and the round-end rows
 * it completes), the Speed III unlock, the go-live, corpse-stream, speed-toggle and Split Screen give and kill-transfer
 * verdicts, and the lightstick denials. Pure functions only: no player, no world.
 * 重做后的泽渡可可的纯规则（所有者规格 2026-12-04 与 2026-12-13）：按小分屏持有者计算的直播奖励与持有者的金币、锁存的阈值与
 * 跟随获胜方一同获胜（及其补全的结算行）、速度 III 解锁、开播、尸体直播、速度开关、小分屏赠送与击杀传递的判定，以及应援棒的
 * 拒绝原因。只测纯函数：没有玩家，也没有世界。
 */
public final class KokoRulesGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void payoutScalesWithHolders(TestContext context) {
        check(KokoRules.trafficFor(KokoLiveOutcome.SUCCESS, 3, false) == 150, "success pays 50 per holder");
        check(KokoRules.trafficFor(KokoLiveOutcome.SUCCESS, 3, true) == 300, "a hard success pays 100 per holder");
        check(KokoRules.trafficFor(KokoLiveOutcome.FAILURE, 3, false) == 75, "failure pays 25 per holder");
        check(KokoRules.trafficFor(KokoLiveOutcome.FAILURE, 3, true) == 75, "hard does not change failure");
        check(KokoRules.trafficFor(KokoLiveOutcome.SUCCESS, 0, true) == 0, "no holders, no traffic");
        check(KokoRules.trafficFor(KokoLiveOutcome.SUCCESS, -2, false) == 0, "a negative count pays nothing");
        check(KokoRules.trafficFor(KokoLiveOutcome.RUNNING, 5, true) == 0, "a running stream pays nothing");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void holdersEarnCoinsOnlyOnSuccess(TestContext context) {
        check(KokoRules.holderCoinsFor(KokoLiveOutcome.SUCCESS) == 25, "a success pays each holder 25 coins");
        check(KokoRules.holderCoinsFor(KokoLiveOutcome.FAILURE) == 0, "a failure pays nothing");
        check(KokoRules.holderCoinsFor(KokoLiveOutcome.RUNNING) == 0, "a running stream pays nothing");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thresholdLatchesAndJoinsTheWinningSide(TestContext context) {
        check(KokoRules.winTraffic(8) == 700 && KokoRules.speedTraffic(8) == 350, "thresholds keep their formula");
        check(KokoRules.reachesWinTraffic(false, 700, 8), "the threshold latches at 700 with 8 players");
        check(!KokoRules.reachesWinTraffic(false, 699, 8), "not below it");
        check(!KokoRules.reachesWinTraffic(true, 0, 8), "a latched threshold does not latch again, whatever she spent");
        check(KokoRules.statusSide(GameFunctions.WinStatus.PASSENGERS, false) == KokoRules.WinningSide.CIVILIANS,
                "passengers are the civilians");
        check(KokoRules.statusSide(GameFunctions.WinStatus.TIME, false) == KokoRules.WinningSide.CIVILIANS,
                "the clock running out is the civilians' win");
        check(KokoRules.statusSide(GameFunctions.WinStatus.KILLERS, false) == KokoRules.WinningSide.KILLERS,
                "killers are the killers");
        check(KokoRules.statusSide(GameFunctions.WinStatus.NEUTRAL, true) == KokoRules.WinningSide.TEAM_JIAHAO,
                "a neutral win with a Team Jiahao winner is Team Jiahao's");
        check(KokoRules.statusSide(GameFunctions.WinStatus.NEUTRAL, false) == KokoRules.WinningSide.OTHER,
                "any other neutral win is not hers");
        check(KokoRules.statusSide(GameFunctions.WinStatus.LOOSE_END, false) == KokoRules.WinningSide.OTHER,
                "the Loose End is not hers");
        check(KokoRules.statusSide(GameFunctions.WinStatus.NONE, true) == KokoRules.WinningSide.OTHER,
                "no win is not hers");
        check(KokoRules.factionSide(SparkDlcFactions.WITCH) == KokoRules.WinningSide.WITCHES,
                "the witch faction's win is hers to join");
        check(KokoRules.factionSide(SparkDlcFactions.MURDEROUS_WITCH) == KokoRules.WinningSide.OTHER,
                "the Murderous Witch's is not");
        check(KokoRules.joinsWinningSide(KokoRules.WinningSide.KILLERS, true, true), "alive and reached: she joins");
        check(!KokoRules.joinsWinningSide(KokoRules.WinningSide.KILLERS, false, true), "a dead Koko does not");
        check(!KokoRules.joinsWinningSide(KokoRules.WinningSide.WITCHES, true, false), "below the threshold she does not");
        check(!KokoRules.joinsWinningSide(KokoRules.WinningSide.OTHER, true, true), "never another side's solo win");
        check(KokoRules.unlocksSpeed(false, 350, 8), "Speed III unlocks at half the threshold");
        check(!KokoRules.unlocksSpeed(false, 349, 8), "not below it");
        check(!KokoRules.unlocksSpeed(true, 1000, 8), "an unlocked Speed III does not unlock again");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void roundEndRowsLetHerJoinTheWinningSide(TestContext context) {
        UUID koko = UUID.randomUUID();
        UUID lateKoko = UUID.randomUUID();
        UUID killer = UUID.randomUUID();
        Set<UUID> reached = Set.of(koko);
        // Killers win: the reached ALIVE Koko joins ahead of the existing co-winner; the one below the threshold does not.
        // 杀手获胜：达标且存活的可可加入并排在原有共同赢家之前；未达标的不加入。
        GameRoundEndComponent.RoundEndData below = row(lateKoko, KokoRules.ROLE_ID,
                GameRoundEndComponent.PlayerEndStatus.ALIVE, false);
        GameRoundEndComponent.RoundEndData alreadyWon = row(UUID.randomUUID(), KokoRules.ROLE_ID,
                GameRoundEndComponent.PlayerEndStatus.ALIVE, true);
        GameRoundEndComponent.RoundEndData title = row(killer, Identifier.of("wathe", "killer"),
                GameRoundEndComponent.PlayerEndStatus.ALIVE, true);
        List<GameRoundEndComponent.RoundEndData> rows = new ArrayList<>(List.of(
                row(koko, KokoRules.ROLE_ID, GameRoundEndComponent.PlayerEndStatus.ALIVE, false),
                below, alreadyWon, title));
        KokoWinService.completeRoundEndRows(rows, GameFunctions.WinStatus.KILLERS, reached::contains);
        check(rows.size() == 4 && rows.get(0) == below && rows.get(1) == title && rows.get(3) == alreadyWon,
                "only the newly winning row changes; both groups keep their order");
        GameRoundEndComponent.RoundEndData promoted = rows.get(2);
        check(promoted.player().getId().equals(koko) && promoted.isWinner(),
                "the reached Koko wins with the killers, behind the other rows");
        KokoWinService.completeRoundEndRows(rows, GameFunctions.WinStatus.KILLERS, reached::contains);
        check(rows.get(2) == promoted && rows.get(3) == alreadyWon, "another sync keeps both winning Koko rows");

        // A dead Koko never joins. / 死亡的可可永不加入。
        List<GameRoundEndComponent.RoundEndData> dead = new ArrayList<>(List.of(
                row(koko, KokoRules.ROLE_ID, GameRoundEndComponent.PlayerEndStatus.DEAD, false)));
        KokoWinService.completeRoundEndRows(dead, GameFunctions.WinStatus.PASSENGERS, reached::contains);
        check(!dead.get(0).isWinner(), "a dead Koko loses with everyone else");

        // Team Jiahao's neutral win includes her; another neutral's solo win does not.
        // 嘉豪阵营的中立胜利包括她；其他中立的独自胜利不包括。
        List<GameRoundEndComponent.RoundEndData> jiahao = new ArrayList<>(List.of(
                row(koko, KokoRules.ROLE_ID, GameRoundEndComponent.PlayerEndStatus.ALIVE, false),
                row(killer, InsiderRules.CORRUPT_COP_ID, GameRoundEndComponent.PlayerEndStatus.ALIVE, true)));
        KokoWinService.completeRoundEndRows(jiahao, GameFunctions.WinStatus.NEUTRAL, reached::contains);
        check(jiahao.get(1).player().getId().equals(koko) && jiahao.get(1).isWinner()
                && jiahao.get(0).isWinner(), "she wins with Team Jiahao, after its row");
        List<GameRoundEndComponent.RoundEndData> solo = new ArrayList<>(List.of(
                row(koko, KokoRules.ROLE_ID, GameRoundEndComponent.PlayerEndStatus.ALIVE, false),
                row(killer, Identifier.of("sparkdlc", "furandoru"), GameRoundEndComponent.PlayerEndStatus.ALIVE,
                        true)));
        KokoWinService.completeRoundEndRows(solo, GameFunctions.WinStatus.NEUTRAL, reached::contains);
        check(!solo.get(0).isWinner() && solo.get(1).isWinner(), "a neutral's solo win is not hers");

        // A row another writer already made a winner (a witch faction co-winner) keeps it and moves last.
        // 其他写入方已标为获胜的行（魔女阵营的共同赢家）保持获胜并移到最后。
        List<GameRoundEndComponent.RoundEndData> witch = new ArrayList<>(List.of(
                row(koko, KokoRules.ROLE_ID, GameRoundEndComponent.PlayerEndStatus.ALIVE, true),
                row(killer, Identifier.of("sparkdlc", "grand_witch"), GameRoundEndComponent.PlayerEndStatus.ALIVE,
                        true)));
        KokoWinService.completeRoundEndRows(witch, GameFunctions.WinStatus.NEUTRAL, id -> false);
        check(witch.get(1).player().getId().equals(koko) && witch.get(1).isWinner(),
                "a co-winner row is never demoted");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void splitScreenPassesToTheKillerLikeAWitchFactor(TestContext context) {
        check(KokoRules.killTransfer(true, true, true, false, false, true) == KokoRules.KillTransfer.TRANSFER,
                "an eligible killer with room takes it");
        check(KokoRules.killTransfer(false, true, true, false, false, true) == KokoRules.KillTransfer.KEEP,
                "a death the Last Stand intercepted changes nothing");
        check(KokoRules.killTransfer(true, false, true, false, false, true) == KokoRules.KillTransfer.KEEP,
                "nothing to pass without a Split Screen");
        check(KokoRules.killTransfer(true, true, false, false, false, true) == KokoRules.KillTransfer.LOSE,
                "no eligible killer (none, self, dead, offline): it is lost, as a factor is");
        check(KokoRules.killTransfer(true, true, true, true, false, true) == KokoRules.KillTransfer.LOSE,
                "a Koko killer does not take it");
        check(KokoRules.killTransfer(true, true, true, false, true, true) == KokoRules.KillTransfer.LOSE,
                "a killer who already holds one does not take another");
        check(KokoRules.killTransfer(true, true, true, false, false, false) == KokoRules.KillTransfer.LOSE,
                "a full hotbar loses it");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void streamAndCorpseVerdicts(TestContext context) {
        check(KokoRules.streamVerdict(true, true, true, false, false, true, false, true)
                == KokoRules.StreamVerdict.USE, "a ready Koko with mana goes live");
        check(KokoRules.streamVerdict(true, true, true, false, true, true, false, true)
                == KokoRules.StreamVerdict.REFUSE, "not twice at once");
        check(KokoRules.streamVerdict(true, true, true, false, false, false, true, false)
                == KokoRules.StreamVerdict.REFUSE, "cooling refuses before Fear and mana");
        check(KokoRules.streamVerdict(true, true, true, false, false, true, true, false)
                == KokoRules.StreamVerdict.FEARED, "Fear before mana");
        check(KokoRules.streamVerdict(true, true, true, false, false, true, false, false)
                == KokoRules.StreamVerdict.NO_MANA, "then mana");
        check(KokoRules.corpseVerdict(true, true, true, false, true, false, true, true, false)
                == KokoRules.CorpseVerdict.LIVE, "no corpse stream while live");
        check(KokoRules.corpseVerdict(true, true, true, false, true, false, false, false, false)
                == KokoRules.CorpseVerdict.COOLING, "the corpse cooldown refuses");
        check(KokoRules.corpseVerdict(true, true, true, false, true, false, false, true, true)
                == KokoRules.CorpseVerdict.ALREADY_STREAMED, "once per dead player");
        check(KokoRules.corpseVerdict(true, true, true, false, false, false, false, true, false)
                == KokoRules.CorpseVerdict.PASS, "a body out of reach passes the click on");
        check(KokoRules.corpseManaGain(100, 150) == 20, "+20 mana under the cap");
        check(KokoRules.corpseManaGain(140, 150) == 10, "capped at her natural cap");
        check(KokoRules.corpseManaGain(170, 150) == 0, "nothing above the cap");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void speedGiveAndLightstickGates(TestContext context) {
        check(KokoRules.speedToggleVerdict(true, true, true, false, false, true)
                == KokoRules.SpeedToggleVerdict.TOGGLE, "an unlocked living Koko toggles");
        check(KokoRules.speedToggleVerdict(true, true, true, false, false, false)
                == KokoRules.SpeedToggleVerdict.LOCKED, "a locked one is told so");
        check(KokoRules.speedToggleVerdict(true, true, true, true, false, true)
                == KokoRules.SpeedToggleVerdict.REFUSE, "a controlled one is refused silently");
        check(KokoRules.giveVerdict(true, true, false, false, true) == KokoRules.GiveVerdict.GIVE,
                "a living giver hands it to a living non-Koko with room");
        check(KokoRules.giveVerdict(false, true, false, false, true) == KokoRules.GiveVerdict.REFUSE,
                "a dead giver cannot give");
        check(KokoRules.giveVerdict(true, false, false, false, true) == KokoRules.GiveVerdict.INVALID_TARGET,
                "only to a living participant");
        check(KokoRules.giveVerdict(true, true, true, false, true) == KokoRules.GiveVerdict.KOKO, "never to a Koko");
        check(KokoRules.giveVerdict(true, true, false, true, true) == KokoRules.GiveVerdict.ALREADY_HOLDS,
                "never a second one");
        check(KokoRules.giveVerdict(true, true, false, false, false) == KokoRules.GiveVerdict.NO_ROOM,
                "only into a free hotbar slot");
        check(KokoRules.lightstickUseDenial(true, false, false) == null, "a living, idle, uncheered Koko cheers");
        check(KokoRules.lightstickUseDenial(true, true, false) != null, "not while live");
        check(KokoRules.lightstickUseDenial(true, false, true) != null, "not twice");
        check(KokoRules.lightstickUseDenial(false, false, false) != null, "nobody else");
        check(KokoRules.lightstickDenial(true, false, false, true, 200) == null, "200 traffic buys one");
        check(KokoRules.lightstickDenial(true, false, false, true, 199) != null, "199 does not");
        check(KokoRules.lightstickDenial(true, true, false, true, 500) != null, "not while cheered");
        check(KokoRules.lightstickDenial(true, false, true, true, 500) != null, "not while holding one");
        context.complete();
    }

    private static GameRoundEndComponent.RoundEndData row(UUID id, Identifier role,
                                                          GameRoundEndComponent.PlayerEndStatus status, boolean winner) {
        return new GameRoundEndComponent.RoundEndData(new GameProfile(id, "p" + id.toString().substring(0, 8)), role,
                status, winner);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestException(message);
        }
    }
}
