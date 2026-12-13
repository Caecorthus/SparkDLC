package dev.caecorthus.sparkdlc.role.neutral.ferryman;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;

/**
 * Owner rule 2026-12-13: the Soul Moment asks the souls only when its quota covers every body waiting; a quota smaller
 * than the waiting bodies raises them on the spot, because the shuffle already picks among more souls than it can raise.
 * 所有者规则 2026-12-13：亡魂时刻只在名额覆盖全部等待遗体时询问灵魂；名额少于等待遗体时当场复活，因为洗牌本来就是在多于
 * 名额的灵魂里挑人。
 */
public final class FerrymanAskRuleGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theMomentAsksOnlyWhenItsQuotaCoversEverySoul(TestContext test) {
        test.assertFalse(FerrymanMomentRules.shouldAsk(1, 3), "a quota below the waiting bodies asks nobody");
        test.assertFalse(FerrymanMomentRules.shouldAsk(2, 2), "a quota equal to the waiting bodies asks nobody");
        test.assertTrue(FerrymanMomentRules.shouldAsk(3, 2), "a quota above the waiting bodies asks every soul");
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void bothFerrymanRolesCarryTheFixedTrait(TestContext test) {
        test.assertTrue(FerrymanTraits.isLostSoul(SparkDlcRoles.lostSoul()), "a Lost Soul is matched by the rule");
        test.assertFalse(FerrymanTraits.isLostSoul(SparkDlcRoles.ferryman()), "the Charon is not a Lost Soul");
        test.assertFalse(FerrymanTraits.isLostSoul(null), "no role matches");
        test.complete();
    }
}
