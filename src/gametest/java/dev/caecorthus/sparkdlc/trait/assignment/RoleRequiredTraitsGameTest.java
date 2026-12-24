package dev.caecorthus.sparkdlc.trait.assignment;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.role.killer.commander.CommanderRole;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.Trait;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.trait.api.TraitRegistry;
import dev.caecorthus.sparkdlc.trait.civilian.CivilianTraits;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.caecorthus.sparkdlc.trait.effective.EffectiveTraitEligibility;
import dev.caecorthus.sparkdlc.trait.killer.KillerTraitService;
import dev.caecorthus.sparkdlc.trait.killer.KillerTraits;
import dev.caecorthus.sparkdlc.trait.selection.TraitRoleEligibility;
import dev.caecorthus.sparkdlc.trait.selection.TraitSelector;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.Noellesroles;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * The role → trait hook ({@code SparkTraitsApi.registerRoleRequiredTrait}) as 夏目安安 uses it for Close Quarters: it
 * replaces a random trait when the slots are full, never removes an admin-locked trait (skips instead), skips when
 * the trait is disabled, and leaves other roles alone. The world's roles and trait switches are restored afterwards.
 * “职业 → 天赋”钩子（{@code SparkTraitsApi.registerRoleRequiredTrait}），以夏目安安的狭路相逢为例：槽位满时替换随机天赋，
 * 绝不移除管理员锁定的天赋（改为跳过），天赋被禁用时跳过，且不影响其他职业。结束后恢复世界的身份与天赋开关。
 */
public final class RoleRequiredTraitsGameTest implements FabricGameTest {
    private static final Identifier CQ = KillerTraits.CLOSE_QUARTERS;
    private static final List<Identifier> THREE = List.of(
            KillerTraits.BLOODTHIRSTY, KillerTraits.THE_SHOWMAN, KillerTraits.PLUNDERER);

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void natsumeCloseQuartersRespectsLocksAndSwitch(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        TraitWorldComponent traits = TraitWorldComponent.KEY.get(world);
        NbtCompound savedGame = new NbtCompound();
        game.writeToNbt(savedGame, world.getRegistryManager());
        boolean wasEnabled = traits.isTraitEnabled(CQ);
        try {
            Role natsume = WatheRoles.getRole(NatsumeRules.ROLE_ID);
            var fullRandom = new TraitAssignmentService.PlayerPlan(player(world, game, natsume), List.of(), THREE);
            var fullLocked = new TraitAssignmentService.PlayerPlan(player(world, game, natsume), THREE, List.of());
            var incompatibleLock = new TraitAssignmentService.PlayerPlan(
                    player(world, game, natsume), List.of(KillerTraits.SEASONED), List.of());
            var civilian = new TraitAssignmentService.PlayerPlan(
                    player(world, game, WatheRoles.CIVILIAN), List.of(), List.of());
            List<TraitAssignmentService.PlayerPlan> plans =
                    new ArrayList<>(List.of(fullRandom, fullLocked, incompatibleLock, civilian));

            traits.setTraitEnabled(CQ, true);
            TraitAssignmentService.forceRoleRequiredTraits(game, traits, plans);
            test.assertTrue(fullRandom.traits().contains(CQ), "full random slots: Close Quarters replaces one");
            test.assertEquals(3, fullRandom.traits().size(), "full random slots: still three traits");
            test.assertEquals(THREE, fullLocked.lockedTraits(), "locked traits are never removed");
            test.assertFalse(fullLocked.traits().contains(CQ), "no room beside locked traits: skipped");
            test.assertEquals(List.of(KillerTraits.SEASONED), incompatibleLock.traits(),
                    "a locked incompatible trait: skipped");
            test.assertTrue(civilian.traits().isEmpty(), "other roles are untouched");

            var disabled = new TraitAssignmentService.PlayerPlan(player(world, game, natsume), List.of(), List.of());
            traits.setTraitEnabled(CQ, false);
            TraitAssignmentService.forceRoleRequiredTraits(game, traits, List.of(disabled));
            test.assertTrue(disabled.traits().isEmpty(), "a disabled trait is not forced");
            test.complete();
        } finally {
            traits.setTraitEnabled(CQ, wasEnabled);
            game.readFromNbt(savedGame, world.getRegistryManager());
        }
    }

    /**
     * The Commander through the same hooks: Master Saboteur is his required trait (same rules as above: replaces a
     * random trait, skipped beside full locks or when disabled), and Conscience and Paranoid are excluded traits that
     * candidate filtering, the Conscience gate and the Paranoid pool all refuse, while a plain killer keeps them.
     * 指挥官经由同样的钩子：破坏大师是其必带天赋（规则同上：替换随机天赋，锁定占满或被禁用时跳过）；善良与偏执是排除天赋，
     * 候选过滤、善良闸门与偏执抽取池都会拒绝，而普通杀手仍可获得。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void commanderRequiredAndExcludedTraits(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        TraitWorldComponent traits = TraitWorldComponent.KEY.get(world);
        NbtCompound savedGame = new NbtCompound();
        game.writeToNbt(savedGame, world.getRegistryManager());
        Identifier saboteur = TraitIds.MASTER_SABOTEUR;
        boolean wasEnabled = traits.isTraitEnabled(saboteur);
        try {
            Role commander = WatheRoles.getRole(CommanderRole.ID);
            var fullRandom = new TraitAssignmentService.PlayerPlan(player(world, game, commander), List.of(), THREE);
            var fullLocked = new TraitAssignmentService.PlayerPlan(player(world, game, commander), THREE, List.of());
            var killer = new TraitAssignmentService.PlayerPlan(
                    player(world, game, WatheRoles.KILLER), List.of(), List.of());
            traits.setTraitEnabled(saboteur, true);
            TraitAssignmentService.forceRoleRequiredTraits(game, traits, List.of(fullRandom, fullLocked, killer));
            test.assertTrue(fullRandom.traits().contains(saboteur), "the Commander gets Master Saboteur");
            test.assertEquals(3, fullRandom.traits().size(), "it replaces a random trait");
            test.assertEquals(THREE, fullLocked.traits(), "full locks are kept and the required trait is skipped");
            test.assertTrue(killer.traits().isEmpty(), "a plain killer is untouched");
            var disabled = new TraitAssignmentService.PlayerPlan(player(world, game, commander), List.of(), List.of());
            traits.setTraitEnabled(saboteur, false);
            TraitAssignmentService.forceRoleRequiredTraits(game, traits, List.of(disabled));
            test.assertTrue(disabled.traits().isEmpty(), "a disabled Master Saboteur is not forced");

            var conscience = TraitRegistry.get(TraitIds.CONSCIENCE);
            var paranoid = TraitRegistry.get(TraitIds.PARANOID);
            var plunderer = TraitRegistry.get(KillerTraits.PLUNDERER);
            test.assertFalse(TraitRoleEligibility.canReceiveTrait(commander, conscience), "no Conscience candidate");
            test.assertFalse(TraitRoleEligibility.canReceiveTrait(commander, paranoid), "no Paranoid candidate");
            test.assertTrue(TraitRoleEligibility.canReceiveTrait(commander, plunderer), "other killer traits stay");
            test.assertTrue(TraitRoleEligibility.canReceiveTrait(WatheRoles.KILLER, conscience), "a killer keeps Conscience");
            test.assertTrue(TraitRoleEligibility.canReceiveTrait(WatheRoles.KILLER, paranoid), "a killer keeps Paranoid");
            test.assertTrue(EffectiveTraitEligibility.isConscienceBlockedRole(commander), "Conscience gate refuses him");
            test.assertFalse(EffectiveTraitEligibility.isConscienceBlockedRole(WatheRoles.KILLER), "not a plain killer");
            test.assertFalse(EffectiveTraitEligibility.canSelectConscience(commander, 2, List.of()),
                    "the Commander cannot roll Conscience");
            test.assertTrue(EffectiveTraitEligibility.canSelectConscience(WatheRoles.KILLER, 2, List.of()),
                    "a plain killer can roll Conscience");
            test.assertFalse(KillerTraitService.canSelectParanoid(commander, List.of(), true), "no Paranoid pool");
            test.assertTrue(KillerTraitService.canSelectParanoid(WatheRoles.KILLER, List.of(), true),
                    "a plain killer keeps the Paranoid pool");
            test.complete();
        } finally {
            traits.setTraitEnabled(saboteur, wasEnabled);
            game.readFromNbt(savedGame, world.getRegistryManager());
        }
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void engineerCannotRollOrLockImpostor(TestContext test) {
        Role engineer = Noellesroles.ENGINEER;
        test.assertFalse(EffectiveTraitEligibility.canSelectImpostor(engineer, 2, List.of()),
                "the Engineer cannot roll Impostor");
        test.assertTrue(EffectiveTraitEligibility.canSelectImpostor(WatheRoles.CIVILIAN, 2, List.of()),
                "a plain civilian can still roll Impostor");
        test.assertFalse(SparkTraitsApi.canLockTraitForRole(TraitRegistry.get(TraitIds.IMPOSTOR), engineer),
                "an Impostor lock conflicts with the Engineer");
        test.assertTrue(SparkTraitsApi.canLockTraitForRole(TraitRegistry.get(CivilianTraits.EXTROVERTED), engineer),
                "the Engineer can still lock another civilian trait");
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void extrovertedAndIntrovertedCanEachBeDealtOnce(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        NbtCompound savedGame = new NbtCompound();
        game.writeToNbt(savedGame, world.getRegistryManager());
        try {
            TraitWorldComponent pool = new TraitWorldComponent(world);
            pool.setTraitSlotRollChance(1.0F);
            Set<Identifier> social = Set.of(CivilianTraits.EXTROVERTED, CivilianTraits.INTROVERTED);
            List<Identifier> others = TraitRegistry.values().stream().map(Trait::id)
                    .filter(id -> !social.contains(id)).toList();
            List<Identifier> reserved = new ArrayList<>();
            Random random = new Random(1);
            for (int i = 0; i < 3; i++) {
                FakePlayer civilian = player(world, game, WatheRoles.CIVILIAN);
                List<Identifier> draw = TraitSelector.selectRandomTraits(world, game, pool, civilian, random, 3,
                        reserved, others);
                test.assertEquals(i < 2 ? 1 : 0, draw.size(), "social traits left for civilian " + (i + 1));
                TraitAssignmentService.reserveUniqueTraits(reserved, draw);
            }
            test.assertEquals(social, Set.copyOf(reserved), "one civilian gets each trait in the same round");
            test.complete();
        } finally {
            game.readFromNbt(savedGame, world.getRegistryManager());
        }
    }

    private static FakePlayer player(ServerWorld world, GameWorldComponent game, Role role) {
        FakePlayer player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "required-trait"));
        game.addRole(player, role);
        return player;
    }
}
