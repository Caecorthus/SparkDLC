package dev.caecorthus.sparkdlc.role.neutral.dualfaced;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.role.killer.hiro.returning.HiroReturnComponent;
import dev.caecorthus.sparkdlc.role.killer.hiro.returning.HiroVictimFeignService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.agmas.noellesroles.ModEffects;
import org.agmas.noellesroles.professor.IronManPlayerComponent;

public final class DualFacedSettlementGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void finalKillStartsCurtainAndIgnoresOnlyExcludedSurvivors(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        DualFacedRound round = DualFacedRound.KEY.get(world);
        NbtCompound oldGame = new NbtCompound();
        NbtCompound oldRound = new NbtCompound();
        game.writeToNbt(oldGame, world.getRegistryManager());
        round.writeToNbt(oldRound, world.getRegistryManager());
        List<FakePlayer> players = new ArrayList<>();
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            FakePlayer gun = add(world, players, "OathGun", DualFacedRoles.resolve(DualFacedRoles.GUN));
            FakePlayer blade = add(world, players, "OathBlade", DualFacedRoles.resolve(DualFacedRoles.BLADE));
            FakePlayer killer = add(world, players, "LastKiller", WatheRoles.KILLER);
            FakePlayer civilian = add(world, players, "Passenger", WatheRoles.CIVILIAN);
            add(world, players, "Stowaway", SparkDlcRoles.stowaway());
            add(world, players, "BlackRaven", SparkDlcRoles.blackRaven());
            round.reset(18);
            round.phase = DualFacedRound.Phase.OATH;
            round.gun = gun.getUuid();
            round.blade = blade.getUuid();
            round.kills = 3;

            GameFunctions.killPlayer(killer, false, gun, GameConstants.DeathReasons.GUN, true);
            test.assertEquals(DualFacedRound.Phase.CURTAIN, round.phase, "fourth kill beats killer elimination");
            test.assertEquals(SparkDlcSounds.DUAL_FACED_CURTAIN, round.oathMusic(), "curtain selects its own track");
            test.assertTrue(round.hasMomentStamina(gun.getUuid(), false) && round.hasMomentStamina(blade.getUuid(), false),
                    "both partners have unlimited sprint during the curtain");
            test.assertFalse(round.hasMomentStamina(civilian.getUuid(), false), "a passenger keeps ordinary stamina");
            test.assertEquals(4, round.kills, "a committed kill counts exactly once");
            test.assertTrue(blade.getInventory().contains(s -> s.isOf(WatheItems.REVOLVER)), "curtain gives blade the gun");
            test.assertEquals(1, gun.getStatusEffect(StatusEffects.SPEED).getAmplifier(), "curtain gives Speed II");
            test.assertTrue(round.gunShield && round.bladeShield, "each member has its own shield");
            var blocked = DualFacedService.checkWin(world, game, GameFunctions.WinStatus.PASSENGERS);
            test.assertEquals(GameFunctions.WinStatus.NONE, blocked.status(), "living passenger blocks the pair");
            GameFunctions.killPlayer(civilian, false, blade, GameConstants.DeathReasons.KNIFE, true);
            var won = DualFacedService.checkWin(world, game, GameFunctions.WinStatus.KILLERS);
            test.assertEquals(GameFunctions.WinStatus.NEUTRAL, won.status(), "excluded survivors may live");
            test.assertTrue(won.winner() == gun && won.coWinners().contains(blade), "both oath partners win");
        } finally {
            for (FakePlayer player : players) world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            game.readFromNbt(oldGame, world.getRegistryManager());
            round.readFromNbt(oldRound, world.getRegistryManager());
        }
        test.complete();
    }

    private static FakePlayer add(ServerWorld world, List<FakePlayer> players, String name, Role role) {
        FakePlayer player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), name));
        world.onPlayerConnected(player);
        players.add(player);
        GameWorldComponent.KEY.get(world).addRole(player.getUuid(), role);
        return player;
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void outsiderKillThenPersonalRevengePromotesTheSurvivor(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        DualFacedRound round = DualFacedRound.KEY.get(world);
        NbtCompound oldGame = new NbtCompound();
        NbtCompound oldRound = new NbtCompound();
        game.writeToNbt(oldGame, world.getRegistryManager());
        round.writeToNbt(oldRound, world.getRegistryManager());
        List<FakePlayer> players = new ArrayList<>();
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            round.reset(18);
            Role initial = DualFacedRoles.resolve(DualFacedRoles.INITIAL);
            FakePlayer survivor = add(world, players, "Survivor", initial);
            FakePlayer fallen = add(world, players, "Partner", initial);
            FakePlayer killer = add(world, players, "Nemesis", WatheRoles.KILLER);
            DualFacedPair.KEY.get(survivor).reset(fallen.getUuid());
            DualFacedPair.KEY.get(fallen).reset(survivor.getUuid());
            GameFunctions.killPlayer(fallen, false, killer, GameConstants.DeathReasons.KNIFE, true);
            test.assertTrue(DualFacedRoles.is(game.getRole(survivor), DualFacedRoles.AVENGER), "promotion before first tasks");
            test.assertEquals(killer.getUuid(), DualFacedService.revengeTarget(survivor), "actual killer remembered");
            GameFunctions.killPlayer(killer, false, survivor, GameConstants.DeathReasons.KNIFE, true);
            test.assertTrue(DualFacedRoles.is(game.getRole(survivor), DualFacedRoles.DANCER), "personal revenge promotes");
            test.assertFalse(round.dancerMusic(false), "the music waits for the entrance bells");
            test.assertEquals(-1, game.getRole(survivor).getMaxSprintTime(), "the dancer has unlimited sprint");
            test.assertEquals(1, survivor.getStatusEffect(StatusEffects.SPEED).getAmplifier(), "the dancer has Speed II");
            test.assertTrue(IronManPlayerComponent.KEY.get(survivor).hasBuff(), "one iron-man shield");
            test.assertTrue(survivor.hasStatusEffect(ModEffects.WHISKEY_SHIELD), "one bartender shield");
        } finally {
            for (FakePlayer player : players) world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            game.readFromNbt(oldGame, world.getRegistryManager());
            round.readFromNbt(oldRound, world.getRegistryManager());
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void curtainAndHarvestUseOpeningRoster(TestContext test) {
        test.assertEquals(DualFacedRound.Phase.OATH, DualFacedRound.nextPhase(23, 3, true, true), "23 starts at four kills");
        test.assertEquals(DualFacedRound.Phase.CURTAIN, DualFacedRound.nextPhase(23, 4, true, false), "23 ends at four kills");
        test.assertEquals(DualFacedRound.Phase.HARVEST, DualFacedRound.nextPhase(24, 4, false, true), "24 requires five kills");
        test.assertEquals(DualFacedRound.Phase.CURTAIN, DualFacedRound.nextPhase(24, 5, false, true), "fifth beats harvest");
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void terminalDeathsEndHirosFeignImmediately(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        DualFacedRound round = DualFacedRound.KEY.get(world);
        NbtCompound oldGame = new NbtCompound();
        NbtCompound oldRound = new NbtCompound();
        game.writeToNbt(oldGame, world.getRegistryManager());
        round.writeToNbt(oldRound, world.getRegistryManager());
        List<FakePlayer> players = new ArrayList<>();
        List<Entity> fakeBodies = new ArrayList<>();
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            round.reset(18);
            Role initial = DualFacedRoles.resolve(DualFacedRoles.INITIAL);
            FakePlayer hiro = add(world, players, "Hiro", SparkDlcRoles.nikaidoHiro());
            FakePlayer gun = add(world, players, "BoundGun", initial);
            FakePlayer blade = add(world, players, "BoundBlade", initial);
            FakePlayer avenger = add(world, players, "Avenger", initial);
            FakePlayer partner = add(world, players, "FallenPartner", initial);
            FakePlayer target = add(world, players, "RevengeTarget", WatheRoles.KILLER);
            Vec3d at = Vec3d.ofCenter(test.getAbsolutePos(new BlockPos(1, 3, 1)));
            for (FakePlayer player : players) {
                player.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
                player.changeGameMode(GameMode.SURVIVAL);
            }
            HiroReturnComponent.KEY.get(hiro).openWindow(world.getTime() + 300, HiroReturnComponent.RecordPoint.of(hiro));
            DualFacedService.onOath(gun, blade);
            GameFunctions.killPlayer(blade, true, hiro, GameConstants.DeathReasons.GUN);
            test.assertTrue(HiroVictimFeignService.isFeigned(blade), "the shadow blade is fake-dead first");
            Entity bladeBody = blade.getCameraEntity();
            test.assertTrue(bladeBody != blade, "shadow blade is watching the fake body");
            fakeBodies.add(bladeBody);
            GameFunctions.killPlayer(blade, true, null, GameConstants.DeathReasons.GUN, true);
            test.assertFalse(game.isPlayerDead(blade.getUuid()), "unrelated forced death is still blocked");
            GameFunctions.killPlayer(gun, false, target, GameConstants.DeathReasons.GUN, true);
            test.assertTrue(game.isPlayerDead(blade.getUuid()), "oath death commits before Hiro's timer ends");
            test.assertFalse(HiroVictimFeignService.isFeigned(blade), "oath death clears the feign");
            test.assertTrue(bladeBody.isRemoved() && blade.getCameraEntity() == blade, "oath death clears the fake body and camera");

            DualFacedPair.KEY.get(avenger).reset(partner.getUuid());
            DualFacedPair.KEY.get(partner).reset(avenger.getUuid());
            GameFunctions.killPlayer(partner, false, target, GameConstants.DeathReasons.GUN, true);
            test.assertEquals(target.getUuid(), DualFacedService.revengeTarget(avenger), "avenger tracks the real target");
            GameFunctions.killPlayer(avenger, true, hiro, GameConstants.DeathReasons.GUN);
            test.assertTrue(HiroVictimFeignService.isFeigned(avenger), "the avenger is fake-dead first");
            Entity avengerBody = avenger.getCameraEntity();
            test.assertTrue(avengerBody != avenger, "avenger is watching the fake body");
            fakeBodies.add(avengerBody);
            GameFunctions.killPlayer(target, false, null, GameConstants.DeathReasons.GUN, true);
            test.assertTrue(game.isPlayerDead(avenger.getUuid()), "anger spent commits before Hiro's timer ends");
            test.assertFalse(HiroVictimFeignService.isFeigned(avenger), "anger spent clears the feign");
            test.assertTrue(avengerBody.isRemoved() && avenger.getCameraEntity() == avenger,
                    "anger spent clears the fake body and camera");
        } finally {
            fakeBodies.forEach(Entity::discard);
            for (FakePlayer player : players) world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            game.readFromNbt(oldGame, world.getRegistryManager());
            round.readFromNbt(oldRound, world.getRegistryManager());
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void harvestClearsBothPersonalCraftingGridsAndCursors(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        DualFacedRound round = DualFacedRound.KEY.get(world);
        NbtCompound oldGame = new NbtCompound();
        NbtCompound oldRound = new NbtCompound();
        game.writeToNbt(oldGame, world.getRegistryManager());
        round.writeToNbt(oldRound, world.getRegistryManager());
        List<FakePlayer> players = new ArrayList<>();
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            round.reset(18);
            Role initial = DualFacedRoles.resolve(DualFacedRoles.INITIAL);
            FakePlayer gun = add(world, players, "HarvestGun", initial);
            FakePlayer blade = add(world, players, "HarvestBlade", initial);
            FakePlayer killer = add(world, players, "HarvestKiller", WatheRoles.KILLER);
            add(world, players, "HarvestCivilian", WatheRoles.CIVILIAN);
            DualFacedService.onOath(gun, blade);
            for (FakePlayer member : List.of(gun, blade)) {
                member.getInventory().setStack(8, Items.DIAMOND.getDefaultStack());
                member.playerScreenHandler.setCursorStack(Items.GOLD_INGOT.getDefaultStack());
                member.playerScreenHandler.getCraftingInput().setStack(0, Items.OAK_LOG.getDefaultStack());
                member.playerScreenHandler.onContentChanged(member.playerScreenHandler.getCraftingInput());
                test.assertTrue(member.playerScreenHandler.getSlot(0).getStack().isOf(Items.OAK_PLANKS),
                        "the test starts with a real crafting result");
            }
            GameFunctions.killPlayer(killer, false, gun, GameConstants.DeathReasons.GUN, true);
            test.assertEquals(DualFacedRound.Phase.HARVEST, round.phase, "harvest starts before four kills");
            test.assertEquals(SparkDlcSounds.DUAL_FACED_HARVEST, round.oathMusic(), "harvest selects its own track");
            test.assertTrue(round.hasMomentStamina(gun.getUuid(), false) && round.hasMomentStamina(blade.getUuid(), false),
                    "both partners have unlimited sprint during the harvest");
            for (FakePlayer member : List.of(gun, blade)) {
                test.assertTrue(member.getInventory().getStack(8).isEmpty(), "old inventory is cleared");
                test.assertTrue(member.playerScreenHandler.getCursorStack().isEmpty(), "cursor is cleared");
                test.assertTrue(member.playerScreenHandler.getCraftingInput().isEmpty(), "personal crafting input is cleared");
                test.assertTrue(member.playerScreenHandler.getSlot(0).getStack().isEmpty(), "crafting output is cleared");
                test.assertTrue(member.getInventory().contains(stack -> stack.isOf(WatheItems.DERRINGER)),
                        "harvest issued the derringer");
                test.assertTrue(member.getInventory().contains(stack -> stack.isOf(WatheItems.KNIFE)
                        && !DualFacedWeapons.isMarked(stack)), "harvest issued an ordinary knife");
                test.assertTrue(member.getInventory().contains(stack -> stack.isOf(WatheItems.CROWBAR)),
                        "harvest issued the crowbar");
            }
        } finally {
            for (FakePlayer player : players) world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            game.readFromNbt(oldGame, world.getRegistryManager());
            round.readFromNbt(oldRound, world.getRegistryManager());
        }
        test.complete();
    }
}
