package dev.caecorthus.sparkdlc.role.neutral.pathogen;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetDeathCauseGroup;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;

import java.util.List;
import java.util.UUID;

/**
 * The pure rules of the Pathogen Moment (病原时刻, owner 2026-12-13): the quota (roster / 6, rounded down), the infection
 * goal, the two-condition start, the fixed 6 s cooldown, the buffs' numbers, the ability's nearest-target pick and the
 * detonation's death reason. Pure functions only: no player, no world.
 * 病原时刻（所有者 2026-12-13）的纯规则：名额（本局人数 / 6，向下取整）、感染目标、两个条件同时满足才开始、固定 6 秒冷却、增益数值、
 * 技能的最近目标选取以及引爆的死因。只测纯函数：没有玩家，也没有世界。
 */
public final class PathogenMomentRulesGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void quotaIsTheRosterOverSix(TestContext context) {
        check(PathogenRules.momentQuota(0) == 0, "no roster, no quota");
        check(PathogenRules.momentQuota(5) == 0, "5 players: 5/6 rounds down to 0");
        check(PathogenRules.momentQuota(6) == 1, "6 players: 1");
        check(PathogenRules.momentQuota(11) == 1, "11 players: 1");
        check(PathogenRules.momentQuota(12) == 2, "12 players: 2");
        check(PathogenRules.momentQuota(18) == 3, "18 players: 3");
        check(PathogenRules.momentQuota(-3) == 0, "a negative roster gives no quota");
        check(PathogenRules.momentInfectionGoal(9, 2) == 7, "9 alive, quota 2: 7 must be infected");
        check(PathogenRules.momentInfectionGoal(1, 2) == 0, "the goal never drops below 0");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void momentNeedsBothConditions(TestContext context) {
        // 12 players, quota 2, 9 living non-Pathogens. / 12 人，名额 2，9 名存活非病原体。
        check(PathogenRules.momentStarts(9, 7, 2, 2), "7 of 9 infected and 2 carriers start it");
        check(PathogenRules.momentStarts(9, 9, 3, 2), "more than enough of both starts it");
        check(!PathogenRules.momentStarts(9, 6, 2, 2), "6 infected is one short");
        check(!PathogenRules.momentStarts(9, 9, 1, 2), "one carrier is one short");
        // Fewer than 6 players: quota 0, every living non-Pathogen infected. / 不足 6 人：名额 0，存活非病原体须全被感染。
        check(PathogenRules.momentStarts(4, 4, 0, 0), "quota 0: everyone infected starts it");
        check(!PathogenRules.momentStarts(4, 3, 4, 0), "quota 0: one uninfected keeps it off");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void momentNumbers(TestContext context) {
        check(PathogenRules.MOMENT_COOLDOWN_TICKS == 120, "the moment's cooldown is a fixed 6 s");
        check(PathogenRules.abilityCooldownTicks(true, 400) == 120, "in the moment the base cooldown is ignored");
        check(PathogenRules.abilityCooldownTicks(false, 400) == 400, "outside the moment the base cooldown stays");
        check(PathogenRules.MOMENT_SPEED_AMPLIFIER == 1, "permanent Speed II");
        check(PathogenRules.MOMENT_SHIELD_LAYERS == 1, "one shield layer");
        check(PathogenRules.ABILITY_RANGE == 3.0, "the ability keeps NoellesRoles' 3 blocks");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void abilityPicksTheNearestVisibleEligible(TestContext context) {
        UUID far = UUID.randomUUID();
        UUID hidden = UUID.randomUUID();
        UUID near = UUID.randomUUID();
        UUID ineligible = UUID.randomUUID();
        check(near.equals(PathogenRules.pickAbilityTarget(List.of(
                new PathogenRules.SpreadCandidate(far, 4.0, true, true),
                new PathogenRules.SpreadCandidate(hidden, 1.0, true, false),
                new PathogenRules.SpreadCandidate(near, 2.0, true, true),
                new PathogenRules.SpreadCandidate(ineligible, 0.5, false, false)))),
                "the nearest eligible candidate in sight is picked");
        check(PathogenRules.pickAbilityTarget(List.of(
                new PathogenRules.SpreadCandidate(far, 9.0, true, true))) == null,
                "exactly 3 blocks is out of range (strictly less)");
        UUID low = new UUID(0L, 1L);
        UUID high = new UUID(0L, 2L);
        check(low.equals(PathogenRules.pickAbilityTarget(List.of(
                new PathogenRules.SpreadCandidate(high, 1.0, true, true),
                new PathogenRules.SpreadCandidate(low, 1.0, true, true)))),
                "a tie goes to the smaller UUID whatever the order");
        check(low.equals(PathogenRules.pickAbilityTarget(List.of(
                new PathogenRules.SpreadCandidate(low, 1.0, true, true),
                new PathogenRules.SpreadCandidate(high, 1.0, true, true)))),
                "a tie goes to the smaller UUID in either order");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void detonationIsAnOrdinaryDeathReason(TestContext context) {
        check("sparkdlc:pathogen_detonation".equals(SparkDlcDeathReasons.PATHOGEN_DETONATION.toString()),
                "the detonation's death reason id");
        check(!SparkTraitsApi.isTerminalDeathReason(SparkDlcDeathReasons.PATHOGEN_DETONATION),
                "the detonation is no trait-terminal death: protections answer it");
        check(ProphetDeathCauseGroup.classify(SparkDlcDeathReasons.PATHOGEN_DETONATION)
                == ProphetDeathCauseGroup.SUPERNATURAL, "the Prophet groups it as supernatural");
        context.complete();
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
