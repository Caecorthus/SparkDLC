package dev.caecorthus.sparkdlc.role.neutral.fiend;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.doctor4t.wathe.game.GameConstants;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;

import java.util.UUID;

/**
 * The pure rules of the Fiend rework (owner request 2026-12-13): the 100-gold moment, the 50 gold of every real death,
 * and the push immunity's verdict (who a train fall is credited to, and when a credited fall sends the Fiend back to
 * its room instead of killing it), plus the match-bound set that turns the immunity off after a moment. Pure
 * functions only: no player, no world.
 * 魔人重做的纯规则（所有者 2026-12-13 需求）：100 金币的时刻、每一次真正死亡的 50 金币，以及推车免疫的判定（坠车记在谁名下，
 * 以及记功的坠车何时改为把魔人送回房间而不是杀死它），外加开启时刻后关闭该免疫的绑定对局集合。只测纯函数：没有玩家，也没有世界。
 */
public final class FiendRulesGameTest implements FabricGameTest {
    private static final UUID FIEND = UUID.fromString("00000000-0000-0000-0000-00000000f1e0");
    private static final UUID PUSHER = UUID.fromString("00000000-0000-0000-0000-0000000000b1");
    private static final UUID SWAPPER = UUID.fromString("00000000-0000-0000-0000-0000000000b2");

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void pricesAndRewards(TestContext context) {
        check(FiendRules.MOMENT_PRICE == 100, "the Fiend Moment costs 100 gold");
        check(FiendRules.DEATH_GOLD == 50, "every real death pays 50 gold");
        check(FiendRules.PUSH_RESCUE_GOLD == 50, "a push rescue pays 50 gold");
        check(FiendShopService.momentEntry().price() == FiendRules.MOMENT_PRICE, "the shop sells it at that price");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void deathGoldForEveryRealDeath(TestContext context) {
        check(FiendRules.paysForDeath(true, true, false), "a Fiend's death in an ACTIVE round pays");
        check(!FiendRules.paysForDeath(true, true, true), "a Last Stand interception is no real death");
        check(!FiendRules.paysForDeath(true, false, false), "nothing outside an ACTIVE round");
        check(!FiendRules.paysForDeath(false, true, false), "only a Fiend is paid");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void fallCreditFollowsTheWraithConversion(TestContext context) {
        check(PUSHER.equals(FiendRules.fallCreditor(FIEND, PUSHER, null)), "the kill's killer is credited");
        check(PUSHER.equals(FiendRules.fallCreditor(FIEND, PUSHER, SWAPPER)), "the killer comes before the Swapper");
        check(SWAPPER.equals(FiendRules.fallCreditor(FIEND, null, SWAPPER)), "else the Swapper is credited");
        check(SWAPPER.equals(FiendRules.fallCreditor(FIEND, FIEND, SWAPPER)), "a self-credited killer falls to the Swapper");
        check(FiendRules.fallCreditor(FIEND, FIEND, null) == null, "a self-push credits nobody");
        check(FiendRules.fallCreditor(FIEND, FIEND, FIEND) == null, "a self-swap credits nobody");
        check(FiendRules.fallCreditor(FIEND, null, null) == null, "a fall of its own credits nobody");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void pushImmunityVerdict(TestContext context) {
        var fell = GameConstants.DeathReasons.FELL_OUT_OF_TRAIN;
        check(FiendRules.rescuesPushedFall(true, false, fell, PUSHER, true),
                "a dormant Fiend pushed off before any moment goes back to its room");
        check(!FiendRules.rescuesPushedFall(true, true, fell, PUSHER, true),
                "once a moment has started the mechanism is off for the round");
        check(!FiendRules.rescuesPushedFall(false, false, fell, PUSHER, true), "only a dormant Fiend");
        check(!FiendRules.rescuesPushedFall(true, false, fell, null, true), "an uncredited fall kills");
        check(!FiendRules.rescuesPushedFall(true, false, fell, PUSHER, false), "no room spawn (legacy map) kills");
        check(!FiendRules.rescuesPushedFall(true, false, GameConstants.DeathReasons.ESCAPED, PUSHER, true),
                "a disconnect is no fall");
        check(!FiendRules.rescuesPushedFall(true, false, GameConstants.DeathReasons.VANILLA_DEATH, PUSHER, true),
                "/kill is no fall");
        check(!FiendRules.rescuesPushedFall(true, false, SparkDlcDeathReasons.FIEND_DEVOURED, PUSHER, true),
                "being devoured is no fall");
        check(!FiendRules.rescuesPushedFall(true, false, null, PUSHER, true), "an unknown reason is no fall");
        check(FiendRules.mayDie(fell), "the dormant immunity still lets a fall through to the rescue");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void momentHoldersAreBoundToTheMatch(TestContext context) {
        UUID match = UUID.fromString("00000000-0000-0000-0000-00000000aa01");
        UUID next = UUID.fromString("00000000-0000-0000-0000-00000000aa02");
        FiendSpentLedger holders = new FiendSpentLedger();
        check(!holders.isSpent(FIEND, match), "nobody has had a moment yet");
        holders.mark(FIEND, null);
        check(holders.isEmpty(), "a moment outside a match marks nothing");
        holders.mark(FIEND, match);
        check(holders.isSpent(FIEND, match), "a moment start is remembered for the match");
        check(!holders.isSpent(PUSHER, match), "only for that Fiend");
        check(!holders.isSpent(FIEND, next) && !holders.isSpent(FIEND, null), "and only in that match");
        holders.mark(PUSHER, next);
        check(!holders.isSpent(FIEND, next), "a mark for the next match drops the old one");
        holders.clear();
        check(holders.isEmpty(), "the round boundary forgets everyone");
        context.complete();
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestException(message);
        }
    }
}
