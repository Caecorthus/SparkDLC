package dev.caecorthus.sparkdlc.role.neutral.taotie;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import org.agmas.noellesroles.Noellesroles;

/**
 * The pure rules of the reworked Taotie (owner request 2026-12-13): the swallow cooldown that shrinks by 7 s per swallow
 * from 45 s down to 5 s, no sanity drain in the stomach, task pay and money visibility, and the 本能透视 window and
 * reach. Pure functions only: no player, no world.
 * 重做后的饕餮的纯规则（所有者 2026-12-13 要求）：从 45 秒起每吞一人减 7 秒、最低 5 秒的吞噬冷却，肚子里不掉理智，任务收入与
 * 金币可见性，以及「本能透视」的时段与范围。只测纯函数：没有玩家，也没有世界。
 */
public final class TaotieRulesGameTest implements FabricGameTest {
    private static final int SECOND = 20;

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void swallowCooldownShrinksPerSwallow(TestContext context) {
        check(TaotieRules.OPENING_SWALLOW_COOLDOWN_TICKS == 60 * SECOND, "the opening cooldown stays 60 s");
        check(TaotieRules.swallowCooldownTicks(0) == 45 * SECOND, "45 s before any swallow");
        check(TaotieRules.swallowCooldownTicks(1) == 38 * SECOND, "38 s after the first");
        check(TaotieRules.swallowCooldownTicks(2) == 31 * SECOND, "31 s after the second");
        check(TaotieRules.swallowCooldownTicks(3) == 24 * SECOND, "24 s after the third");
        check(TaotieRules.swallowCooldownTicks(4) == 17 * SECOND, "17 s after the fourth");
        check(TaotieRules.swallowCooldownTicks(5) == 10 * SECOND, "10 s after the fifth");
        check(TaotieRules.swallowCooldownTicks(6) == 5 * SECOND, "5 s from the sixth on");
        check(TaotieRules.swallowCooldownTicks(40) == 5 * SECOND, "never below 5 s");
        check(TaotieRules.swallowCooldownTicks(Integer.MAX_VALUE) == 5 * SECOND, "no overflow");
        check(TaotieRules.swallowCooldownTicks(-3) == 45 * SECOND, "a negative count reads as zero");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void noDrainInTheStomach(TestContext context) {
        check(TaotieRules.stomachMoodDrain(0.25F, true) == 0.0F, "a swallowed player does not drain");
        check(TaotieRules.stomachMoodDrain(0.25F, false) == 0.25F, "everyone else keeps the drain");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void taskPayNeedsALivingActiveTaotie(TestContext context) {
        check(TaotieRules.TASK_MONEY_REWARD == 50, "50 coins per task");
        check(TaotieRules.earnsTaskMoney(true, true, Noellesroles.TAOTIE, false, false), "a living Taotie is paid");
        check(!TaotieRules.earnsTaskMoney(false, true, Noellesroles.TAOTIE, false, false), "only in an ACTIVE round");
        check(!TaotieRules.earnsTaskMoney(true, false, Noellesroles.TAOTIE, false, false), "not when dead");
        check(!TaotieRules.earnsTaskMoney(true, true, Noellesroles.TAOTIE, true, false), "not as a spectator");
        check(!TaotieRules.earnsTaskMoney(true, true, Noellesroles.TAOTIE, false, true), "not in creative");
        check(!TaotieRules.earnsTaskMoney(true, true, Noellesroles.PATHOGEN, false, false), "only the Taotie");
        check(!TaotieRules.earnsTaskMoney(true, true, null, false, false), "no role, no pay");
        check(Boolean.TRUE.equals(TaotieRules.moneyVisible(Noellesroles.TAOTIE, false)), "a living Taotie sees coins");
        check(Boolean.FALSE.equals(TaotieRules.moneyVisible(Noellesroles.TAOTIE, true)), "a dead one does not");
        check(TaotieRules.moneyVisible(Noellesroles.PATHOGEN, false) == null, "other roles get no answer");
        check(TaotieRules.moneyVisible(null, false) == null, "no role, no answer");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void instinctWindowExtends(TestContext context) {
        check(TaotieRules.INSTINCT_PRICE == 50, "50 coins per purchase");
        check(TaotieRules.INSTINCT_ENTRY_ID.equals("sparkdlc_taotie_instinct"), "stable entry id");
        check(TaotieRules.extendedInstinctEnd(1000L, 0L) == 1200L, "a first purchase opens 10 s");
        check(TaotieRules.extendedInstinctEnd(1000L, 900L) == 1200L, "an expired window restarts from now");
        check(TaotieRules.extendedInstinctEnd(1000L, 1150L) == 1350L, "an open window is extended by 10 s");
        check(TaotieRules.instinctRemainingTicks(1000L, 1350L) == 350L, "remaining ticks");
        check(TaotieRules.instinctRemainingTicks(1400L, 1350L) == 0L, "never negative");
        check(TaotieRules.instinctRemainingSeconds(1000L, 1201L) == 11, "seconds round up");
        check(TaotieRules.instinctRemainingSeconds(1000L, 1200L) == 10, "whole seconds stay");
        check(TaotieRules.inInstinctRange(20.0D * 20.0D), "20 blocks is in reach");
        check(!TaotieRules.inInstinctRange(20.01D * 20.01D), "beyond 20 blocks is not");
        context.complete();
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestException(message);
        }
    }
}
