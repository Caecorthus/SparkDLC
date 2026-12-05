package dev.caecorthus.sparkdlc.role.neutral.koko;

import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveOutcome;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;

/**
 * The pure rules of the reworked 泽渡可可 (owner spec 2026-12-04): the stream payout per split-screen holder, the win
 * without the live requirement, the Speed III unlock, the go-live, corpse-stream, speed-toggle and Split Screen give
 * verdicts, and the lightstick denials. Pure functions only: no player, no world.
 * 重做后的泽渡可可的纯规则（所有者规格 2026-12-04）：按小分屏持有者计算的直播奖励、不再要求直播的胜利、速度 III 解锁、
 * 开播、尸体直播、速度开关与小分屏赠送的判定，以及应援棒的拒绝原因。只测纯函数：没有玩家，也没有世界。
 */
public final class KokoRulesGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void payoutScalesWithHolders(TestContext context) {
        check(KokoRules.trafficFor(KokoLiveOutcome.SUCCESS, 3, false) == 300, "success pays 100 per holder");
        check(KokoRules.trafficFor(KokoLiveOutcome.SUCCESS, 3, true) == 600, "a hard success pays 200 per holder");
        check(KokoRules.trafficFor(KokoLiveOutcome.FAILURE, 3, false) == 150, "failure pays 50 per holder");
        check(KokoRules.trafficFor(KokoLiveOutcome.FAILURE, 3, true) == 150, "hard does not change failure");
        check(KokoRules.trafficFor(KokoLiveOutcome.SUCCESS, 0, true) == 0, "no holders, no traffic");
        check(KokoRules.trafficFor(KokoLiveOutcome.SUCCESS, -2, false) == 0, "a negative count pays nothing");
        check(KokoRules.trafficFor(KokoLiveOutcome.RUNNING, 5, true) == 0, "a running stream pays nothing");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void winNoLongerNeedsTheStream(TestContext context) {
        check(KokoRules.winTraffic(8) == 700 && KokoRules.speedTraffic(8) == 350, "thresholds keep their formula");
        check(KokoRules.wins(true, true, false, 700, 8), "alive at the threshold wins, live or not");
        check(!KokoRules.wins(true, true, false, 699, 8), "below the threshold does not win");
        check(!KokoRules.wins(true, false, false, 700, 8), "a dead Koko does not win");
        check(!KokoRules.wins(true, true, true, 700, 8), "a swallowed Koko does not win");
        check(!KokoRules.wins(false, true, false, 700, 8), "only a Koko wins this way");
        check(KokoRules.unlocksSpeed(false, 350, 8), "Speed III unlocks at half the threshold");
        check(!KokoRules.unlocksSpeed(false, 349, 8), "not below it");
        check(!KokoRules.unlocksSpeed(true, 1000, 8), "an unlocked Speed III does not unlock again");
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

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestException(message);
        }
    }
}
