package dev.caecorthus.sparkdlc.role.neutral.ferryman;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;

import java.util.UUID;

/** The fixed trait of the Charon and a rising Lost Soul. / 卡戎和复活的迷失灵魂的固定词条。 */
public final class FerrymanAskRuleGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void bothFerrymanRolesCarryTheFixedTrait(TestContext test) {
        test.assertTrue(FerrymanTraits.isLostSoul(SparkDlcRoles.lostSoul()), "a Lost Soul is matched by the rule");
        test.assertFalse(FerrymanTraits.isLostSoul(SparkDlcRoles.ferryman()), "the Charon is not a Lost Soul");
        test.assertFalse(FerrymanTraits.isLostSoul(null), "no role matches");
        test.complete();
    }

    /**
     * A rising Lost Soul gets 立场坚定 on top of what it holds (the runtime grant, outside the slot cap), and a second
     * grant changes nothing. / 起身的迷失灵魂在已有词条之外获得立场坚定（局中授予，不占槽位），再次授予不改变任何东西。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRisingSoulGetsStandsFirmAndKeepsItsTraits(TestContext test) {
        var world = test.getWorld();
        test.assertTrue(SparkTraitsApi.isTraitEnabled(world, TraitIds.STANDS_FIRM), "立场坚定 is on by default");
        FakePlayer soul = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "StandsFirmSoul"));
        world.onPlayerConnected(soul);
        try {
            SparkTraitsApi.grantActiveTraitForRuntime(soul, TraitIds.PARANOID);
            FerrymanTraits.ensureStandsFirm(soul);
            FerrymanTraits.ensureStandsFirm(soul);
            test.assertTrue(SparkTraitsApi.hasActiveTrait(soul, TraitIds.STANDS_FIRM), "the soul holds 立场坚定");
            test.assertTrue(SparkTraitsApi.hasActiveTrait(soul, TraitIds.PARANOID), "the soul keeps its own trait");
            test.assertEquals(2, SparkTraitsApi.getActiveTraitIds(soul).size(), "nothing else was added");
        } finally {
            world.removePlayer(soul, Entity.RemovalReason.DISCARDED);
        }
        test.complete();
    }
}
