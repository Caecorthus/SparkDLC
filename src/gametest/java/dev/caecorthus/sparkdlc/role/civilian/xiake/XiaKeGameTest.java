package dev.caecorthus.sparkdlc.role.civilian.xiake;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.gametest.parity.JudgeSentenceParityFixture;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.vitality.VitalityService;
import dev.caecorthus.sparkdlc.role.civilian.judge.PoliceSlotAssignmentService;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerBreakSource;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecRifleFireService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.civilian.police.PoliceTraits;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.global.FastHandsTrait;
import dev.caecorthus.sparkdlc.trait.global.StandsFirmTrait;
import dev.caecorthus.sparkdlc.trait.killer.KillerTraits;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.cca.RoleHistoryComponent;
import dev.doctor4t.wathe.cca.ScoreboardRoleSelectorComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.game.rotation.RoleCategory;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.index.tag.WatheItemTags;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.util.GunShootPayload;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.level.ServerWorldProperties;
import org.agmas.noellesroles.professor.IronManPlayerComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class XiaKeGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void replacesOneVeteranWithoutAddingPoliceSeats(TestContext test) {
        try (var game = new Round(test)) {
            var selector = ScoreboardRoleSelectorComponent.KEY.get(game.world.getScoreboard());
            // These are separate fictitious rounds; Emma's real round claim must not cross their shared fixture.
            WatheRoles.ROLES.stream().filter(PoliceSlotAssignmentService::isVariant)
                    .forEach(role -> game.state.setRoleEnabled(role, false));
            for (int count : List.of(17, 18, 36, 54, 72)) {
                List<ServerPlayerEntity> roster = new ArrayList<>();
                for (int i = 0; i < count; i++) roster.add(fake(game.world));
                selector.assignVigilantes(game.world, game.state, roster, count / 6);
                long veteran = roster.stream().filter(player -> game.state.getRole(player) == WatheRoles.VETERAN).count();
                long xiaKe = roster.stream().filter(player -> XiaKe.isRole(game.state.getRole(player))).count();
                long assigned = roster.stream().filter(game.state::hasAnyRole).count();
                test.assertEquals((long) count / 6, assigned, "police seats at " + count);
                test.assertEquals((long) count / 18, veteran + xiaKe, "veteran share at " + count);
                if (count >= 36) test.assertEquals(1L, xiaKe, "one Xia Ke at " + count);
                for (ServerPlayerEntity player : roster) game.state.getRoles().remove(player.getUuid());
            }
            test.assertEquals(RoleCategory.VIGILANTE, RoleHistoryComponent.categoryOf(role()), "uses police rotation");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void swordNeedsTheSameTargetAndRestartsAfterShield(TestContext test) {
        try (var game = new Round(test)) {
            FakePlayer actor = game.add(role(), 0, 0);
            FakePlayer first = game.add(WatheRoles.KILLER, 1, 1);
            FakePlayer second = game.add(WatheRoles.KILLER, -1, 1);
            first.getInventory().setStack(0, WatheItems.KNIFE.getDefaultStack());
            XiaKe.grantLoadout(actor);
            test.assertEquals(1200, ExactItemCooldowns.remainingTicks(actor, SparkDlcItems.gunOfBenevolence()), "60 s opening gun cooldown");
            test.assertEquals(900, ExactItemCooldowns.remainingTicks(actor, SparkDlcItems.bladeOfJustice()), "45 s opening sword cooldown");
            attack(actor, first);
            test.assertFalse(first.hasStatusEffect(StatusEffects.SLOWNESS), "the blade does not strike during its opening cooldown");
            actor.getItemCooldownManager().remove(SparkDlcItems.bladeOfJustice());
            actor.setStackInHand(Hand.MAIN_HAND, SparkDlcItems.bladeOfJustice().getDefaultStack());
            actor.resetLastAttackedTicks();
            AttackEntityCallback.EVENT.invoker().interact(actor, actor.getWorld(), Hand.MAIN_HAND, first, null);
            test.assertFalse(first.hasStatusEffect(StatusEffects.SLOWNESS), "an uncharged swing does not apply the combo");
            attack(actor, first);
            test.assertEquals(60, first.getStatusEffect(StatusEffects.SLOWNESS).getDuration(), "first hit slows for 3 s");
            test.assertEquals(40, ExactItemCooldowns.remainingTicks(first, WatheItems.KNIFE), "first hit locks items for 2 s");
            attack(actor, second);
            attack(actor, first);
            test.assertFalse(game.state.isPlayerDead(first.getUuid()), "different victims do not form a combo");
            var shield = PlayerPsychoComponent.KEY.get(first);
            shield.setPsychoTicks(100);
            shield.setArmour(1);
            attack(actor, first);
            test.assertEquals(0, shield.getArmour(), "second hit reaches the shield");
            test.assertEquals(0, ExactItemCooldowns.remainingTicks(actor, SparkDlcItems.bladeOfJustice()), "shielded kill has no cooldown");
            attack(actor, first);
            test.assertFalse(game.state.isPlayerDead(first.getUuid()), "next hit is the new first hit");
            game.clock.setTime(game.start + 101);
            attack(actor, first);
            test.assertFalse(game.state.isPlayerDead(first.getUuid()), "a hit outside five seconds restarts the combo");
            attack(actor, first);
            test.assertTrue(game.state.isPlayerDead(first.getUuid()), "matching second hit kills");
            test.assertEquals(600, ExactItemCooldowns.remainingTicks(actor, SparkDlcItems.bladeOfJustice()), "kill starts 30 s cooldown");
        }
        test.complete();
    }

    /**
     * The first hit kills a victim whose life is one number when it takes the last of it: that life is read, not the
     * nine parts, which stay whole. / 生命是单一数值的受害者被第一击打掉最后的血量时会死亡：读取的是那条生命，而不是始终完好的九个部位。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theFirstHitKillsALifeOfOneNumberItUsesUp(TestContext test) {
        HealthModeComponent mode = HealthModeComponent.KEY.get(test.getWorld().getServer().getScoreboard());
        boolean modeBefore = mode.isEnabled();
        mode.setEnabled(true);
        try (var game = new Round(test)) {
            FakePlayer actor = game.add(role(), 0, 0);
            FakePlayer target = game.add(WatheRoles.KILLER, 1, 1);
            actor.setStackInHand(Hand.MAIN_HAND, SparkDlcItems.bladeOfJustice().getDefaultStack());
            VitalityService.start(target, 1, 0);
            attack(actor, target);
            test.assertTrue(game.state.isPlayerDead(target.getUuid()), "the last HP is gone, so the hit kills");
            test.assertFalse(VitalityService.active(target), "the death ends the life");
        } finally {
            mode.setEnabled(modeBefore);
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void fastHandsShortensBothOpeningCooldownsButFastReloadOnlyTheGun(TestContext test) {
        try (var game = new Round(test)) {
            FakePlayer actor = game.add(role(), 0, 0);
            TraitPlayerComponent.KEY.get(actor).setActiveTraits(List.of(FastHandsTrait.ID, PoliceTraits.FAST_RELOAD),
                    TraitAssignmentReason.INTERNAL);
            XiaKe.grantLoadout(actor);
            test.assertEquals(810, ExactItemCooldowns.remainingTicks(actor, SparkDlcItems.bladeOfJustice()),
                    "Fast Hands shortens the 45 s opening sword cooldown to 40.5 s");
            test.assertEquals(756, ExactItemCooldowns.remainingTicks(actor, SparkDlcItems.gunOfBenevolence()),
                    "Fast Hands and Fast Reload shorten the 60 s opening gun cooldown to 37.8 s");
        }
        test.complete();
    }

    /**
     * "侠客打立场坚定不会小脑" (owner 2026-12-12): Stands Firm voids the Xia Ke's killing blow on a civilian, and the Xia
     * Ke still pays the innocent-kill punishment; a Stands Firm killer is no shield against him and costs him nothing.
     * “侠客打立场坚定不会小脑”（所有者 2026-12-12）：立场坚定使侠客对平民的致命一击无效，侠客仍受误杀惩罚；持有立场坚定的杀手
     * 挡不住他，也不会让他受罚。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void standsFirmVoidsTheBladeButTheXiaKeStillPaysForAnInnocent(TestContext test) {
        try (var game = new Round(test)) {
            FakePlayer actor = game.add(role(), 0, 0);
            FakePlayer civilian = game.add(WatheRoles.CIVILIAN, 1, 1);
            FakePlayer killer = game.add(WatheRoles.KILLER, -1, 1);
            TraitPlayerComponent.KEY.get(civilian).setActiveTraits(List.of(StandsFirmTrait.ID),
                    TraitAssignmentReason.COMMAND);
            TraitPlayerComponent.KEY.get(killer).setActiveTraits(List.of(StandsFirmTrait.ID),
                    TraitAssignmentReason.COMMAND);
            actor.setStackInHand(Hand.MAIN_HAND, SparkDlcItems.bladeOfJustice().getDefaultStack());

            attack(actor, killer);
            attack(actor, killer);
            test.assertTrue(game.state.isPlayerDead(killer.getUuid()), "Stands Firm does not protect a killer from the Xia Ke");
            test.assertFalse(game.state.isPlayerDead(actor.getUuid()), "killing a killer costs the Xia Ke nothing");

            actor.getItemCooldownManager().remove(SparkDlcItems.bladeOfJustice());
            attack(actor, civilian);
            test.assertFalse(game.state.isPlayerDead(actor.getUuid()), "the marking hit is no kill attempt");
            attack(actor, civilian);
            test.assertFalse(game.state.isPlayerDead(civilian.getUuid()), "Stands Firm voids the same-side killing blow");
            test.assertTrue(game.state.isPlayerDead(actor.getUuid()),
                    "the voided killing blow on an innocent still costs the Xia Ke his life");
        }
        test.complete();
    }

    /**
     * Only Stands Firm's own void costs the Xia Ke (review 2026-12-12): under a Judge's kill ban his killing blow on a
     * Stands Firm civilian is voided by the sentence, an immunity asked before Stands Firm, and costs him nothing, in
     * both damage modes; once the ban is lifted the same blow is voided by Stands Firm and costs him his life.
     * 只有立场坚定自身的判无效才让侠客受罚（2026-12-12 审查）：侠客身负法官的禁杀判决时，他对持有立场坚定的平民的致命一击被
     * 判决（先于立场坚定询问的免疫）判为无效，两种伤害模式下都不受罚；判决解除后，同一击由立场坚定判为无效，侠客为此丧命。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aBladeAnEarlierImmunityVoidsCostsTheXiaKeNothing(TestContext test) {
        HealthModeComponent mode = HealthModeComponent.KEY.get(test.getWorld().getServer().getScoreboard());
        boolean modeBefore = mode.isEnabled();
        try {
            for (boolean healthMode : new boolean[]{false, true}) {
                mode.setEnabled(healthMode);
                String in = healthMode ? " (health mode)" : " (classic mode)";
                try (var game = new Round(test); var sentence = new JudgeSentenceParityFixture()) {
                    FakePlayer actor = game.add(role(), 0, 0);
                    FakePlayer civilian = game.add(WatheRoles.CIVILIAN, 1, 1);
                    TraitPlayerComponent.KEY.get(civilian).setActiveTraits(List.of(StandsFirmTrait.ID),
                            TraitAssignmentReason.COMMAND);
                    actor.setStackInHand(Hand.MAIN_HAND, SparkDlcItems.bladeOfJustice().getDefaultStack());
                    sentence.arm(test, civilian, actor);

                    attack(actor, civilian);
                    attack(actor, civilian);
                    test.assertFalse(game.state.isPlayerDead(civilian.getUuid()), "the sentence voids the blade" + in);
                    test.assertFalse(game.state.isPlayerDead(actor.getUuid()),
                            "a blow the Judge's ban voided costs the Xia Ke nothing" + in);
                    test.assertTrue(sentence.standing(civilian), "the ban stands" + in);

                    sentence.close();
                    attack(actor, civilian);
                    attack(actor, civilian);
                    test.assertFalse(game.state.isPlayerDead(civilian.getUuid()),
                            "Stands Firm voids the blow once the ban is lifted" + in);
                    test.assertTrue(game.state.isPlayerDead(actor.getUuid()),
                            "and Stands Firm's own void costs the Xia Ke his life" + in);
                }
            }
        } finally {
            mode.setEnabled(modeBefore);
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void gunPiercesThreeBlocksAndAppliesTheThreeEffects(TestContext test) {
        try (var game = new Round(test)) {
            FakePlayer actor = game.add(role(), 0, 0);
            FakePlayer victim = game.add(WatheRoles.KILLER, 0, 9);
            game.loadGunRay(30);
            victim.setStackInHand(Hand.MAIN_HAND, WatheItems.KNIFE.getDefaultStack());
            actor.setStackInHand(Hand.MAIN_HAND, SparkDlcItems.gunOfBenevolence().getDefaultStack());
            actor.setYaw(0);
            actor.setPitch(0);
            actor.setHeadYaw(20);
            test.assertEquals(victim, UsecRifleFireService.fireStraightShot(actor, 30, 3,
                    SeekerBreakSource.BENEVOLENCE_GUN),
                    "the unobstructed ray hits");
            for (int offset = 2; offset <= 4; offset++) {
                game.world.setBlockState(game.anchor.add(0, 1, offset), Blocks.STONE.getDefaultState());
            }
            BlockPos fourth = game.anchor.add(0, 1, 5);
            game.world.setBlockState(fourth, Blocks.STONE.getDefaultState());
            test.assertTrue(SparkDlcItems.gunOfBenevolence().use(game.world, actor, Hand.MAIN_HAND).getResult().isAccepted(),
                    "the blocked shot still fires");
            test.assertFalse(victim.hasStatusEffect(StatusEffects.GLOWING), "fourth wall blocks the shot");
            actor.getItemCooldownManager().remove(SparkDlcItems.gunOfBenevolence());
            game.world.setBlockState(fourth, Blocks.AIR.getDefaultState());
            test.assertTrue(SparkDlcItems.gunOfBenevolence().use(game.world, actor, Hand.MAIN_HAND).getResult().isAccepted(),
                    "the next shot fires once its cooldown is removed");
            test.assertTrue(victim.hasStatusEffect(StatusEffects.GLOWING),
                    "the shot reaches the victim past three walls");
            test.assertEquals(100, victim.getStatusEffect(StatusEffects.GLOWING).getDuration(), "three walls still allow a 5 s outline");
            test.assertEquals(2, victim.getStatusEffect(StatusEffects.SLOWNESS).getAmplifier(), "slow III");
            test.assertEquals(100, ExactItemCooldowns.remainingTicks(victim, WatheItems.KNIFE), "5 s item lock");
            test.assertEquals(200, ExactItemCooldowns.remainingTicks(actor, SparkDlcItems.gunOfBenevolence()), "10 s shot cooldown");
            test.assertFalse(game.state.isPlayerDead(victim.getUuid()), "gun is nonlethal");
            actor.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            var dropped = new ItemEntity(game.world, actor.getX(), actor.getY(), actor.getZ(), WatheItems.REVOLVER.getDefaultStack());
            dropped.onPlayerCollision(actor);
            test.assertFalse(actor.getInventory().contains(stack -> stack.isOf(WatheItems.REVOLVER)), "Xia Ke cannot pick up guns");
            GameFunctions.killPlayer(actor, false, victim, GameConstants.DeathReasons.GUN);
            test.assertTrue(!game.world.getEntitiesByClass(ItemEntity.class, actor.getBoundingBox().expand(3),
                    item -> item.getStack().isOf(WatheItems.REVOLVER)).isEmpty(), "Xia Ke drops a plain revolver upon death");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anotherHolderCanFireTheGunAndMarksmanExtendsItsRange(TestContext test) {
        try (var game = new Round(test)) {
            FakePlayer holder = game.add(WatheRoles.VIGILANTE, 0, 0);
            FakePlayer victim = game.add(WatheRoles.KILLER, 0, 38);
            game.loadGunRay(40);
            ItemStack gun = SparkDlcItems.gunOfBenevolence().getDefaultStack();
            holder.setStackInHand(Hand.MAIN_HAND, gun);
            test.assertTrue(gun.use(game.world, holder, Hand.MAIN_HAND).getResult().isAccepted(),
                    "a non-Xia Ke holder can fire");
            test.assertFalse(victim.hasStatusEffect(StatusEffects.GLOWING), "38 blocks is outside normal range");

            holder.getItemCooldownManager().remove(gun.getItem());
            TraitPlayerComponent.KEY.get(holder).setActiveTraits(List.of(PoliceTraits.MARKSMAN),
                    TraitAssignmentReason.INTERNAL);
            gun.use(game.world, holder, Hand.MAIN_HAND);
            test.assertTrue(victim.hasStatusEffect(StatusEffects.GLOWING), "Marksman reaches 39 blocks");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void sneakingNikoOverridesTheGunRangeAndStackedCooldown(TestContext test) {
        try (var game = new Round(test)) {
            FakePlayer actor = game.add(role(), 0, 0);
            FakePlayer victim = game.add(WatheRoles.KILLER, 0, 45);
            game.loadGunRay(45);
            TraitPlayerComponent.KEY.get(actor).setActiveTraits(
                    List.of(PoliceTraits.NIKO, PoliceTraits.FAST_RELOAD, FastHandsTrait.ID), TraitAssignmentReason.INTERNAL);
            ItemStack gun = SparkDlcItems.gunOfBenevolence().getDefaultStack();
            actor.setStackInHand(Hand.MAIN_HAND, gun);
            gun.use(game.world, actor, Hand.MAIN_HAND);
            test.assertFalse(victim.hasStatusEffect(StatusEffects.GLOWING), "standing Niko keeps the normal range");
            test.assertEquals(126, ExactItemCooldowns.remainingTicks(actor, gun.getItem()),
                    "Fast Reload and Fast Hands both apply once on a normal shot");

            actor.getItemCooldownManager().remove(gun.getItem());
            actor.setSneaking(true);
            gun.use(game.world, actor, Hand.MAIN_HAND);
            test.assertTrue(victim.hasStatusEffect(StatusEffects.GLOWING), "sneaking Niko reaches beyond Marksman");
            test.assertFalse(game.state.isPlayerDead(victim.getUuid()), "the long shot stays nonlethal");
            test.assertEquals(1200, ExactItemCooldowns.remainingTicks(actor, gun.getItem()),
                    "sneaking Niko pins the shot cooldown to 60 s");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void benevolenceGunIsNoWatheGun(TestContext test) {
        try (var game = new Round(test)) {
            FakePlayer actor = game.add(role(), 0, 0);
            FakePlayer target = game.add(WatheRoles.KILLER, 0, 2);
            ItemStack gun = SparkDlcItems.gunOfBenevolence().getDefaultStack();
            test.assertFalse(gun.isIn(WatheItemTags.GUNS), "the 仁之枪 stays out of wathe:guns");
            actor.setStackInHand(Hand.MAIN_HAND, gun);
            var context = new ShotContext(game.world.getServer(), actor, ServerPlayNetworking.getSender(actor));
            new GunShootPayload.Receiver().receive(new GunShootPayload(target.getId()), context);
            test.assertFalse(game.state.isPlayerDead(target.getUuid()), "a forged wathe:gunshoot with the 仁之枪 kills no one");
            actor.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            new ItemEntity(game.world, actor.getX(), actor.getY(), actor.getZ(), WatheItems.REVOLVER.getDefaultStack())
                    .onPlayerCollision(actor);
            test.assertFalse(actor.getInventory().contains(stack -> stack.isOf(WatheItems.REVOLVER)),
                    "Xia Ke still cannot pick up guns");
            new ItemEntity(game.world, actor.getX(), actor.getY(), actor.getZ(), gun.copy()).onPlayerCollision(actor);
            test.assertTrue(actor.getInventory().contains(stack -> stack.isOf(SparkDlcItems.gunOfBenevolence())),
                    "Xia Ke can pick his own 仁之枪 up again");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void inquestChargesForGuessesAndOnlyLastEscapeStopsExecution(TestContext test) {
        try (var game = new Round(test)) {
            FakePlayer actor = game.add(role(), 0, 0);
            FakePlayer killer = game.add(WatheRoles.KILLER, 0, 2);
            FakePlayer victim = game.add(WatheRoles.CIVILIAN, 1, 1);
            FakePlayer escapingKiller = game.add(WatheRoles.KILLER, 0, 3);
            FakePlayer secondVictim = game.add(WatheRoles.CIVILIAN, -1, 1);
            GameRecordManager.startMatch(game.world, game.state);
            try {
                var shop = PlayerShopComponent.KEY.get(actor);
                shop.setBalance(450);
                GameFunctions.killPlayer(victim, true, killer, GameConstants.DeathReasons.KNIFE);
                PlayerBodyEntity body = game.body(victim);
                game.state.addRole(killer, WatheRoles.CIVILIAN);
                UUID token = XiaKeInquest.open(actor, body);
                test.assertTrue(token != null, "real corpse can be inspected");
                test.assertFalse(XiaKeInquest.submit(actor, new XiaKePackets.Submit(token, GameConstants.DeathReasons.KNIFE,
                        killer.getUuid(), WatheRoles.CIVILIAN.identifier())), "current role is the wrong answer");
                test.assertEquals(300, shop.getBalance(), "wrong verdict still costs 150");
                // Back on the killer side: only a killer outside the good side is executed.
                game.state.addRole(killer, WatheRoles.KILLER);
                test.assertTrue(XiaKeInquest.submit(actor, answer(actor, body, killer)), "same corpse can be guessed again");
                test.assertEquals(150, shop.getBalance(), "correct verdict costs 150");
                IronManPlayerComponent.KEY.get(killer).applyBuff();
                var psycho = PlayerPsychoComponent.KEY.get(killer);
                psycho.setPsychoTicks(200);
                psycho.setArmour(1);

                GameFunctions.killPlayer(secondVictim, true, escapingKiller, GameConstants.DeathReasons.KNIFE);
                TraitPlayerComponent.KEY.get(escapingKiller).setActiveTraits(List.of(KillerTraits.LAST_ESCAPE),
                        TraitAssignmentReason.COMMAND);
                test.assertTrue(XiaKeInquest.submit(actor, answer(actor, game.body(secondVictim), escapingKiller)), "second verdict queues");
                game.clock.setTime(game.start + 99);
                XiaKeInquest.tick(game.world);
                test.assertFalse(game.state.isPlayerDead(killer.getUuid()), "no execution before 5 s");
                game.clock.setTime(game.start + 100);
                XiaKeInquest.tick(game.world);
                test.assertTrue(game.state.isPlayerDead(killer.getUuid()), "psycho and iron-man shields cannot block execution");
                test.assertFalse(game.state.isPlayerDead(escapingKiller.getUuid()), "Last Escape prevents execution");
                test.assertTrue(SparkTraitsApi.isLastEscapeActive(escapingKiller), "execution triggers the actual Last Escape trait");
            } finally {
                GameRecordManager.endMatch(game.world);
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void inquestSparesTheGoodSideAndChargesNothingForUnavailableSuspects(TestContext test) {
        try (var game = new Round(test)) {
            FakePlayer actor = game.add(role(), 0, 0);
            FakePlayer goodKiller = game.add(WatheRoles.CIVILIAN, 0, 2);
            FakePlayer killer = game.add(WatheRoles.KILLER, 0, 3);
            FakePlayer goodVictim = game.add(WatheRoles.CIVILIAN, 1, 1);
            FakePlayer selfVictim = game.add(WatheRoles.CIVILIAN, -1, 1);
            FakePlayer killerVictim = game.add(WatheRoles.CIVILIAN, 1, -1);
            FakePlayer laterVictim = game.add(WatheRoles.CIVILIAN, -1, -1);
            GameRecordManager.startMatch(game.world, game.state);
            try {
                var shop = PlayerShopComponent.KEY.get(actor);
                shop.setBalance(1000);
                GameFunctions.killPlayer(goodVictim, true, goodKiller, GameConstants.DeathReasons.KNIFE);
                test.assertTrue(XiaKeInquest.submit(actor, new XiaKePackets.Submit(XiaKeInquest.open(actor, game.body(goodVictim)),
                        GameConstants.DeathReasons.KNIFE, goodKiller.getUuid(), WatheRoles.CIVILIAN.identifier())),
                        "a good-side killer can be named correctly");
                test.assertEquals(850, shop.getBalance(), "a correct verdict on the good side still costs 150");
                GameFunctions.killPlayer(selfVictim, true, actor, GameConstants.DeathReasons.KNIFE);
                test.assertTrue(XiaKeInquest.submit(actor, new XiaKePackets.Submit(XiaKeInquest.open(actor, game.body(selfVictim)),
                        GameConstants.DeathReasons.KNIFE, actor.getUuid(), XiaKe.ID)), "the Xia Ke can name himself");
                test.assertEquals(700, shop.getBalance(), "a correct verdict on himself still costs 150");

                GameFunctions.killPlayer(killerVictim, true, killer, GameConstants.DeathReasons.KNIFE);
                UUID token = XiaKeInquest.open(actor, game.body(killerVictim));
                test.assertFalse(XiaKeInquest.submit(actor, new XiaKePackets.Submit(token, GameConstants.DeathReasons.KNIFE,
                        goodVictim.getUuid(), WatheRoles.CIVILIAN.identifier())), "a dead suspect is refused");
                test.assertEquals(700, shop.getBalance(), "a dead suspect costs nothing");
                test.assertTrue(XiaKeInquest.submit(actor, new XiaKePackets.Submit(token, GameConstants.DeathReasons.KNIFE,
                        killer.getUuid(), WatheRoles.KILLER.identifier())), "the session stays open after a refusal");
                test.assertEquals(550, shop.getBalance(), "the real verdict costs 150");
                GameFunctions.killPlayer(laterVictim, true, killer, GameConstants.DeathReasons.KNIFE);
                test.assertFalse(XiaKeInquest.submit(actor, answer(actor, game.body(laterVictim), killer)),
                        "a suspect already awaiting execution is refused");
                test.assertEquals(550, shop.getBalance(), "an already-sentenced suspect costs nothing");

                game.clock.setTime(game.start + 100);
                XiaKeInquest.tick(game.world);
                test.assertTrue(game.state.isPlayerDead(killer.getUuid()), "the killer-side killer is executed");
                test.assertFalse(game.state.isPlayerDead(goodKiller.getUuid()), "a good-side killer is never executed");
                test.assertFalse(game.state.isPlayerDead(actor.getUuid()), "the Xia Ke never executes himself");
            } finally {
                GameRecordManager.endMatch(game.world);
            }
        }
        test.complete();
    }

    private static XiaKePackets.Submit answer(FakePlayer actor, PlayerBodyEntity corpse, FakePlayer killer) {
        return new XiaKePackets.Submit(XiaKeInquest.open(actor, corpse), GameConstants.DeathReasons.KNIFE,
                killer.getUuid(), WatheRoles.KILLER.identifier());
    }

    private record ShotContext(MinecraftServer server, ServerPlayerEntity player,
                               PacketSender responseSender) implements ServerPlayNetworking.Context {}

    private static void attack(FakePlayer actor, FakePlayer target) {
        try {
            var ticks = net.minecraft.entity.LivingEntity.class.getDeclaredField("lastAttackedTicks");
            ticks.setAccessible(true);
            ticks.setInt(actor, (int) Math.ceil(actor.getAttackCooldownProgressPerTick()));
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("could not prepare a fully charged swing", exception);
        }
        AttackEntityCallback.EVENT.invoker().interact(actor, actor.getWorld(), Hand.MAIN_HAND, target, null);
    }

    private static Role role() {
        return WatheRoles.getRole(XiaKe.ID);
    }

    private static FakePlayer fake(ServerWorld world) {
        UUID id = UUID.randomUUID();
        return FakePlayer.get(world, new GameProfile(id, "xiake-" + id.toString().substring(0, 8)));
    }

    private static final class Round implements AutoCloseable {
        final ServerWorld world;
        final GameWorldComponent state;
        final BlockPos anchor;
        final ServerWorldProperties clock;
        final long start;
        final NbtCompound previous = new NbtCompound();
        final List<FakePlayer> players = new ArrayList<>();

        Round(TestContext test) {
            world = test.getWorld();
            state = GameWorldComponent.KEY.get(world);
            anchor = test.getAbsolutePos(new BlockPos(1, 12, 1));
            clock = (ServerWorldProperties) world.getLevelProperties();
            start = clock.getTime();
            state.writeToNbt(previous, world.getRegistryManager());
            state.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        FakePlayer add(Role role, int x, int z) {
            FakePlayer player = fake(world);
            Vec3d at = Vec3d.ofBottomCenter(anchor.add(x, 0, z));
            player.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
            player.changeGameMode(GameMode.SURVIVAL);
            world.onPlayerConnected(player);
            players.add(player);
            state.addRole(player, role);
            return player;
        }

        void loadGunRay(int distance) {
            for (int offset = 0; offset <= distance; offset += 5) {
                world.getChunk(anchor.add(0, 0, offset));
            }
        }

        PlayerBodyEntity body(FakePlayer player) {
            return world.getEntitiesByClass(PlayerBodyEntity.class, player.getBoundingBox().expand(4),
                    body -> body.getPlayerUuid().equals(player.getUuid())).getFirst();
        }

        @Override public void close() {
            clock.setTime(start);
            world.getEntitiesByClass(Entity.class, new Box(anchor).expand(14),
                    entity -> entity instanceof ItemEntity || entity instanceof PlayerBodyEntity).forEach(Entity::discard);
            for (FakePlayer player : players) world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            state.readFromNbt(previous, world.getRegistryManager());
            for (int offset = 2; offset <= 5; offset++) {
                world.setBlockState(anchor.add(0, 1, offset), Blocks.AIR.getDefaultState());
            }
        }
    }
}
