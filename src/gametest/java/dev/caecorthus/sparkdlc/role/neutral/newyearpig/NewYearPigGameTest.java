package dev.caecorthus.sparkdlc.role.neutral.newyearpig;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.gun.PistolShotTarget;
import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawaySettlement;
import dev.caecorthus.sparkdlc.round.end.RoundEndRows;
import dev.caecorthus.sparkdlc.round.settlement.SettlementExclusions;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** A single guest plays through both damage paths, independently of Mojang's profile service.
 *  不依赖外部皮肤服务，让同一只年猪经历两种伤害路径。 */
public final class NewYearPigGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void threeCalendarWeeks(TestContext test) {
        for (LocalDate start : List.of(LocalDate.of(2026, 12, 21), LocalDate.of(2027, 1, 25))) {
            test.assertFalse(NewYearPigRules.spawns(start.minusDays(1), 10), "ordinary Sunday");
            test.assertTrue(NewYearPigRules.spawns(start, 74), "previous Monday included");
            test.assertFalse(NewYearPigRules.spawns(start.plusDays(10), 75), "festival cutoff");
            test.assertTrue(NewYearPigRules.spawns(start.plusDays(20), 74), "following Sunday included");
            test.assertFalse(NewYearPigRules.spawns(start.plusDays(21), 10), "ordinary Monday");
            test.assertTrue(NewYearPigRules.spawns(start.plusDays(21), 9), "ordinary cutoff");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void guestSurvivesTwoLethalHits(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        HealthModeComponent mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
        boolean wasEnabled = mode.isEnabled();
        NbtCompound saved = new NbtCompound();
        game.writeToNbt(saved, world.getRegistryManager());
        FakePlayer host = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "PigHost"));
        try {
            game.clearRoleMap();
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            host.refreshPositionAndAngles(test.getAbsolutePos(new BlockPos(1, 14, 1)).toBottomCenterPos(), 0.0F, 0.0F);
            host.changeGameMode(GameMode.ADVENTURE);
            world.onPlayerConnected(host);
            game.addRole(host, WatheRoles.KILLER);
            Property skin = new Property("textures", "e30=");
            host.getGameProfile().getProperties().put("textures", skin);
            NewYearPigService.invite(world, CompletableFuture.completedFuture(Optional.empty()));
            NewYearPigService.tick(world);
            NewYearPigPlayer pig = (NewYearPigPlayer) world.getPlayers(NewYearPigPlayer.class::isInstance).getFirst();
            pig.tick();
            host.setPosition(pig.getPos().add(2.0D, 0.0D, 0.0D));
            test.assertTrue(SparkTraitsApi.hasPigBody(pig) && SparkTraitsApi.getActiveTraitIds(pig).size() == 1
                    && SparkTraitsApi.hasActiveTrait(pig, TraitIds.PIG), "only the Pig trait");
            test.assertTrue(PlayerStaminaComponent.KEY.get(pig).isInfiniteStamina() && !pig.isPushable(), "free movement");
            test.assertTrue(SettlementExclusions.isExcluded(game, pig.getUuid()), "does not hold the round open");
            test.assertTrue(wins(world, game, pig), "joins a living winner");
            test.assertTrue(target(host, pig) == pig && target(pig, host) == null, "only a listed NPC is a pistol target");
            mode.setEnabled(true);
            BodyHit hit = BodyHit.of(pig, world.getDamageSources().playerAttack(host), host, GameConstants.DeathReasons.GUN)
                    .on(EnumSet.of(BodyPart.CHEST), 40.0F).build();
            Attacks.strike(hit, () -> kill(pig, host));
            test.assertFalse(BodyHealthComponent.KEY.get(pig).isLethal(), "restores a lethal wound");
            mode.setEnabled(false);
            kill(pig, host);
            test.assertTrue(GameFunctions.isPlayerPlayingAndAlive(pig), "two spare lives");
            kill(pig, host);
            NewYearPigService.tick(world);
            test.assertTrue(game.isPlayerDead(pig.getUuid()) && pig.isRemoved() && !wins(world, game, pig), "final death");
            List<? extends NewYearPigGrillEntity> grills = world.getEntitiesByType(SparkDlcEntities.newYearPigGrill(), Entity::isAlive);
            test.assertEquals(1, grills.size(), "one grill replaces the guest");
            var profile = grills.getFirst().headProfile();
            test.assertTrue(profile != null && profile.id().orElseThrow().equals(pig.getUuid())
                    && profile.properties().containsEntry("textures", skin), "grill keeps the guest's borrowed skin");
        } finally {
            NewYearPigService.clear(world);
            world.removePlayer(host, Entity.RemovalReason.DISCARDED);
            game.clearRoleMap();
            game.readFromNbt(saved, world.getRegistryManager());
            mode.setEnabled(wasEnabled);
        }
        test.complete();
    }

    private static boolean wins(ServerWorld world, GameWorldComponent game, NewYearPigPlayer pig) {
        List<GameRoundEndComponent.RoundEndData> rows = RoundEndRows.rows(world, game, (id, role) -> role == WatheRoles.KILLER);
        StowawaySettlement.completeRoundEndRows(rows, GameFunctions.WinStatus.KILLERS);
        return rows.stream().anyMatch(row -> row.player().getId().equals(pig.getUuid()) && row.isWinner());
    }

    private static ServerPlayerEntity target(ServerPlayerEntity shooter, ServerPlayerEntity target) {
        return new PistolShotTarget(shooter, target.getId(), 30.0D)
                .resolve(shooter.getServerWorld(), WatheItems.REVOLVER.getDefaultStack());
    }

    private static void kill(NewYearPigPlayer pig, ServerPlayerEntity host) {
        GameFunctions.killPlayer(pig, true, host, GameConstants.DeathReasons.GUN);
    }
}
