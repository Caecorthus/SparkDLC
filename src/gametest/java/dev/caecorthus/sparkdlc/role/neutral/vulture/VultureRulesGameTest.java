package dev.caecorthus.sparkdlc.role.neutral.vulture;

import dev.caecorthus.sparkdlc.role.neutral.vulture.revolver.StandardRevolverRules;
import dev.doctor4t.wathe.api.WatheRoles;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import org.agmas.noellesroles.Noellesroles;

import java.util.List;

/**
 * The pure rules of the reworked Vulture (owner spec 2026-12-13): the eat channel's start and keep verdicts and its
 * numbers, the every-third-body bonus, money visibility, the shop's prices and the shield's duration, and the Standard
 * Revolver's rounds. Pure functions only: no player, no world.
 * 重做后秃鹫的纯规则（所有者规格 2026-12-13）：进食引导的开始与保持判定及其数值、每吃三具的奖励、金币可见性、商店价格与
 * 护盾时长，以及制式左轮的子弹。只测纯函数：没有玩家，也没有世界。
 */
public final class VultureRulesGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void eatChannelNumbers(TestContext context) {
        check(VultureEatRules.EAT_TICKS == 60, "the meal lasts 3 s, as Dio's feed");
        check(VultureEatRules.START_RANGE == 3.0D, "a meal starts within 3 blocks");
        check(VultureEatRules.KEEP_RANGE == 5.0D, "a meal drops beyond 5 blocks");
        check(VultureEatRules.ROOT_SPEED == -1.0D, "the eater is rooted");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void startVerdicts(TestContext context) {
        check(VultureEatRules.startVerdict(true, true, true, false, false, false, true, 2.0D)
                == VultureEatRules.StartVerdict.START, "a ready Vulture next to a body starts");
        check(VultureEatRules.startVerdict(true, true, true, false, false, false, true, 3.0D)
                == VultureEatRules.StartVerdict.START, "3 blocks is still in reach");
        check(VultureEatRules.startVerdict(true, true, true, false, false, false, true, 3.01D)
                == VultureEatRules.StartVerdict.OUT_OF_REACH, "beyond 3 blocks is out of reach");
        check(VultureEatRules.startVerdict(true, true, true, false, false, false, false, 1.0D)
                == VultureEatRules.StartVerdict.OUT_OF_REACH, "no body, no meal");
        check(VultureEatRules.startVerdict(true, true, true, false, false, true, true, 1.0D)
                == VultureEatRules.StartVerdict.COOLING, "the ability cooldown refuses");
        check(VultureEatRules.startVerdict(true, true, true, false, true, false, true, 1.0D)
                == VultureEatRules.StartVerdict.BUSY, "one meal at a time");
        check(VultureEatRules.startVerdict(false, true, true, false, false, false, true, 1.0D)
                == VultureEatRules.StartVerdict.NOT_ELIGIBLE, "only the Vulture eats");
        check(VultureEatRules.startVerdict(true, false, true, false, false, false, true, 1.0D)
                == VultureEatRules.StartVerdict.NOT_ELIGIBLE, "only in an ACTIVE round");
        check(VultureEatRules.startVerdict(true, true, false, false, false, false, true, 1.0D)
                == VultureEatRules.StartVerdict.NOT_ELIGIBLE, "the dead do not eat");
        check(VultureEatRules.startVerdict(true, true, true, true, false, false, true, 1.0D)
                == VultureEatRules.StartVerdict.NOT_ELIGIBLE, "a swallowed Vulture does not eat");
        check(VultureEatRules.startVerdict(true, true, true, false, false, false, true, Double.NaN)
                == VultureEatRules.StartVerdict.OUT_OF_REACH, "an unknown distance is out of reach");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void keepVerdicts(TestContext context) {
        check(VultureEatRules.keepsEating(true, true, true, false, true, 5.0D), "5 blocks keeps the meal");
        check(!VultureEatRules.keepsEating(true, true, true, false, true, 5.01D), "beyond 5 blocks drops it");
        check(!VultureEatRules.keepsEating(true, true, true, false, false, 0.0D), "a vanished body drops it");
        check(!VultureEatRules.keepsEating(false, true, true, false, true, 1.0D), "a role change drops it");
        check(!VultureEatRules.keepsEating(true, false, true, false, true, 1.0D), "a round end drops it");
        check(!VultureEatRules.keepsEating(true, true, false, false, true, 1.0D), "death drops it");
        check(!VultureEatRules.keepsEating(true, true, true, true, true, 1.0D), "being swallowed drops it");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void everyThirdBodyPays(TestContext context) {
        check(VultureEatRules.bonusesDue(0) == 0 && VultureEatRules.bonusesDue(2) == 0, "nothing below 3 bodies");
        check(VultureEatRules.bonusesDue(3) == 1 && VultureEatRules.bonusesDue(5) == 1, "one bonus from 3 to 5");
        check(VultureEatRules.bonusesDue(6) == 2 && VultureEatRules.bonusesDue(9) == 3, "one more at 6 and 9");
        check(VultureEatRules.bonusesDue(-4) == 0, "a negative count earns nothing");
        check(VultureEatRules.coinsOwed(3, 0) == 100, "the third body pays 100 coins");
        check(VultureEatRules.coinsOwed(4, 1) == 0, "a paid threshold pays once");
        check(VultureEatRules.coinsOwed(6, 1) == 100, "the sixth body pays again");
        check(VultureEatRules.coinsOwed(9, 1) == 200, "two missed thresholds pay both");
        check(VultureEatRules.coinsOwed(1, 3) == 0, "a reset count owes nothing");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void moneyAndShop(TestContext context) {
        check(Boolean.TRUE.equals(VultureShopRules.moneyVisible(Noellesroles.VULTURE, false)),
                "a living Vulture sees money");
        check(Boolean.FALSE.equals(VultureShopRules.moneyVisible(Noellesroles.VULTURE, true)),
                "a dead Vulture does not");
        check(VultureShopRules.moneyVisible(WatheRoles.CIVILIAN, false) == null, "no answer for other roles");
        check(VultureShopRules.moneyVisible(null, false) == null, "no answer without a role");
        check(VultureShopRules.ROUND_PRICE == 75 && VultureShopRules.SHIELD_PRICE == 75, "both entries cost 75");
        check(VultureShopRules.SHIELD_COOLDOWN_TICKS == 600, "the shield has a 30 s purchase cooldown");
        check(VultureShopRules.shopEntryIds().equals(List.of(VultureShopRules.ROUND_ENTRY_ID,
                VultureShopRules.SHIELD_ENTRY_ID)), "the round, then the shield");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void shieldDuration(TestContext context) {
        check(VultureShopRules.shieldDuration(false, 0) == 1200, "a first layer lasts 60 s");
        check(VultureShopRules.shieldDuration(true, 300) == 1200, "a short stack is raised to 60 s");
        check(VultureShopRules.shieldDuration(true, 2400) == 2400, "a longer stack keeps its time");
        check(VultureShopRules.shieldDuration(true, StatusEffectInstance.INFINITE) == StatusEffectInstance.INFINITE,
                "an infinite stack stays infinite");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void standardRevolverRounds(TestContext context) {
        check(!StandardRevolverRules.fires(0), "an empty gun does not fire");
        check(StandardRevolverRules.fires(1), "one round fires");
        check(StandardRevolverRules.afterShot(1) == 0 && StandardRevolverRules.afterShot(0) == 0,
                "a shot spends one round, never below 0");
        check(StandardRevolverRules.MAX_ROUNDS == 6, "the cylinder holds 6 rounds");
        check(StandardRevolverRules.afterLoad(0) == 1 && StandardRevolverRules.afterLoad(5) == 6,
                "a purchase loads one round");
        check(StandardRevolverRules.canLoad(5) && !StandardRevolverRules.canLoad(6), "a full gun takes no more");
        check(StandardRevolverRules.afterLoad(6) == 6 && StandardRevolverRules.afterLoad(Integer.MAX_VALUE) == 6,
                "loading never passes 6");
        check(StandardRevolverRules.clamp(-3) == 0, "a negative count reads as empty");
        check(StandardRevolverRules.clamp(9) == 6, "an over-full count reads as 6");
        check(StandardRevolverRules.FALLBACK_COOLDOWN_TICKS == 200, "the revolver's 10 s cooldown");
        context.complete();
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestException(message);
        }
    }
}
