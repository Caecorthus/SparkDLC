package dev.caecorthus.sparkdlc.trait.global;

import dev.caecorthus.sparkdlc.SparkDlcFactions;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.jiahao.insider.InsiderRules;
import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawayRules;
import dev.caecorthus.sparkdlc.trait.api.Trait;
import dev.caecorthus.sparkdlc.trait.api.TraitRegistry;
import dev.caecorthus.sparkdlc.trait.api.TraitSelectionContext;
import dev.doctor4t.wathe.api.Faction;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;

import java.util.Optional;
import java.util.Set;

/**
 * 立场坚定 is never rolled by a neutral role (owner 2026-12-04), read on the real registered roles, whose factions
 * only resolve in game: the witch and Jiahao factions are native Wathe factions of their own and keep it, as do the
 * civilian and killer sides, and another universal trait is untouched.
 * 立场坚定不会抽给中立身份（所有者 2026-12-04）。用游戏内真实注册的身份检验，因为阵营只在游戏内才能解析：魔女与家豪
 * 是各自独立的原生 Wathe 阵营，仍可抽到；好人与杀手同样可以；其他通用词条不受影响。
 */
public final class StandsFirmSelectionGameTest implements FabricGameTest {

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void neutralRolesNeverRollStandsFirm(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        Trait standsFirm = TraitRegistry.get(StandsFirmTrait.ID);
        Trait preparefull = TraitRegistry.get(PreparefullTrait.ID);
        test.assertTrue(standsFirm != null && preparefull != null, "both traits are registered");

        Role stowaway = WatheRoles.getRole(StowawayRules.ROLE_ID);
        test.assertEquals(stowaway.getFaction(), Faction.NEUTRAL, "fixture: the Stowaway is neutral");
        test.assertFalse(standsFirm.canApply(context(world, game, stowaway)), "a neutral role never rolls it");
        test.assertTrue(preparefull.canApply(context(world, game, stowaway)),
                "another universal trait still goes to a neutral role");

        // The Murderous Witch has a faction id of her own but is a Wathe NEUTRAL role, the neutral lone wolf.
        // 杀意魔女有自己的阵营 id，但属于 Wathe NEUTRAL，即中立独狼。
        Role murderousWitch = WatheRoles.getRole(SparkDlcRoles.MURDEROUS_WITCH_ID);
        test.assertEquals(murderousWitch.getFaction(), Faction.NEUTRAL, "fixture: the Murderous Witch is neutral");
        test.assertFalse(standsFirm.canApply(context(world, game, murderousWitch)), "the Murderous Witch never rolls it");

        test.assertTrue(standsFirm.canApply(context(world, game, WatheRoles.CIVILIAN)), "civilians roll it");
        test.assertTrue(standsFirm.canApply(context(world, game, WatheRoles.KILLER)), "killers roll it");

        Role witch = WatheRoles.getRole(SparkDlcRoles.GRAND_WITCH_ID);
        test.assertEquals(SparkFactionApi.factionIdOf(witch.getFaction()), Optional.of(SparkDlcFactions.WITCH),
                "fixture: the Grand Witch plays for the witch faction");
        test.assertTrue(standsFirm.canApply(context(world, game, witch)), "the witch faction is not neutral");

        Role insider = WatheRoles.getRole(InsiderRules.ROLE_ID);
        test.assertEquals(SparkFactionApi.factionIdOf(insider.getFaction()), Optional.of(SparkDlcFactions.JIAHAO),
                "fixture: the Insider plays for Team Jiahao");
        test.assertTrue(standsFirm.canApply(context(world, game, insider)), "the Jiahao faction is not neutral");

        // Every registered role: exactly the Wathe NEUTRAL ones are left out.
        // 所有已注册身份：恰好只排除 Wathe NEUTRAL 阵营的身份。
        int neutrals = 0;
        for (Role role : WatheRoles.ROLES) {
            boolean neutral = role.getFaction() == Faction.NEUTRAL;
            neutrals += neutral ? 1 : 0;
            Identifier id = role.identifier();
            test.assertEquals(standsFirm.canApply(context(world, game, role)), !neutral, "role " + id);
        }
        test.assertTrue(neutrals > 1, "fixture: more than one neutral role is registered");
        test.complete();
    }

    private static TraitSelectionContext context(ServerWorld world, GameWorldComponent game, Role role) {
        return new TraitSelectionContext(world, game, null, role, Set.of());
    }
}
