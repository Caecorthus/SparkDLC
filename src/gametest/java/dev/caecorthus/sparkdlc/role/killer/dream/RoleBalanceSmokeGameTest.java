package dev.caecorthus.sparkdlc.role.killer.dream;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.component.WraithPlayerComponent;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveCombat;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveRules;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaRole;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithState;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Item;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class RoleBalanceSmokeGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void shieldedHitsAndDetectiveEligibility(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        NbtCompound oldGame = new NbtCompound();
        game.writeToNbt(oldGame, world.getRegistryManager());
        List<ServerPlayerEntity> players = new ArrayList<>();
        BlockPos anchor = test.getAbsolutePos(new BlockPos(1, 12, 1));
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            var dream = add(world, game, players, WatheRoles.getRole(DreamRole.ID), anchor);
            var axeTarget = add(world, game, players, WatheRoles.CIVILIAN, anchor.east());
            var arrowTarget = add(world, game, players, WatheRoles.CIVILIAN, anchor.north());
            shield(axeTarget);
            shield(arrowTarget);

            test.assertTrue(DreamRole.axeHit(dream, axeTarget), "the first axe strike registers");
            test.assertFalse(game.isPlayerDead(axeTarget.getUuid()), "the first axe strike is nonlethal");
            DreamRole.axeHit(dream, axeTarget);
            test.assertFalse(game.isPlayerDead(axeTarget.getUuid()), "a shield blocks the second axe strike");
            DreamRole.axeHit(dream, axeTarget);
            test.assertFalse(game.isPlayerDead(axeTarget.getUuid()), "the blocked axe combo restarts at one");
            DreamRole.axeHit(dream, axeTarget);
            test.assertTrue(game.isPlayerDead(axeTarget.getUuid()), "the next axe strike commits the kill");

            DreamRole.arrowHit(dream, arrowTarget, arrow(dream, SparkDlcItems.dreamBow()));
            test.assertFalse(game.isPlayerDead(arrowTarget.getUuid()), "the poison arrow respects the shield");
            test.assertTrue(dream.getItemCooldownManager().isCoolingDown(SparkDlcItems.dreamBow()),
                    "the bow cools down even when the hit is blocked");

            var detective = add(world, game, players, WatheRoles.getRole(DetectiveRules.DETECTIVE_ID), anchor.south());
            var recentKiller = add(world, game, players, WatheRoles.KILLER, anchor.west());
            var victim = add(world, game, players, WatheRoles.CIVILIAN, anchor.west(2));
            GameFunctions.killPlayer(victim, false, recentKiller, GameConstants.DeathReasons.KNIFE);
            DetectiveCombat.hit(detective, recentKiller, arrow(detective, SparkDlcItems.detectiveBow()));
            test.assertTrue(game.isPlayerDead(recentKiller.getUuid()), "a confirmed recent killer is an eligible target");
            test.assertFalse(game.isPlayerDead(detective.getUuid()), "a valid shot does not punish the detective");
            DetectiveCombat.hit(detective, arrowTarget, arrow(detective, SparkDlcItems.detectiveBow()));
            test.assertTrue(game.isPlayerDead(detective.getUuid()), "an invalid shot causes the detective's shame death");
            test.assertFalse(game.isPlayerDead(arrowTarget.getUuid()), "the invalid target is not killed");
        } finally {
            for (ServerPlayerEntity player : players) {
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            game.readFromNbt(oldGame, world.getRegistryManager());
        }
        test.complete();
    }

    /**
     * The brew costs 25 coins and its potions show no particles, icon kept (owner 2026-12-12: "制造药水价格下调至25",
     * "巨幕技能制造的药水应该没有粒子效果").
     * 炼药花费 25 金币，药水效果不显示粒子但保留图标（所有者 2026-12-12：「制造药水价格下调至25」「巨幕技能制造的药水应该没有粒子效果」）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void brewCostsTwentyFiveAndItsPotionsHideParticles(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        NbtCompound oldGame = new NbtCompound();
        game.writeToNbt(oldGame, world.getRegistryManager());
        List<ServerPlayerEntity> players = new ArrayList<>();
        BlockPos anchor = test.getAbsolutePos(new BlockPos(1, 12, 1));
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            var dream = add(world, game, players, WatheRoles.getRole(DreamRole.ID), anchor);
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(dream);
            test.assertTrue(DreamRole.BREW_COST == 25, "the brew costs 25 coins");
            shop.setBalance(DreamRole.BREW_COST - 1);
            test.assertFalse(DreamRole.brew(dream), "24 coins brew nothing");
            test.assertTrue(shop.getBalance() == DreamRole.BREW_COST - 1, "a refused brew keeps the coins");
            shop.setBalance(DreamRole.BREW_COST);
            test.assertTrue(DreamRole.brew(dream), "25 coins brew a potion");
            test.assertTrue(shop.getBalance() == 0, "the brew takes exactly 25 coins");

            for (Item potion : new Item[] { SparkDlcItems.dreamSpeedPotion(), SparkDlcItems.dreamInvisibilityPotion(),
                    SparkDlcItems.dreamHastePotion() }) {
                potion.finishUsing(potion.getDefaultStack(), world, dream);
            }
            for (var effect : List.of(StatusEffects.SPEED, StatusEffects.INVISIBILITY, StatusEffects.HASTE)) {
                StatusEffectInstance instance = dream.getStatusEffect(effect);
                test.assertTrue(instance != null, effect.getIdAsString() + " is applied by its potion");
                test.assertTrue(!instance.shouldShowParticles() && instance.shouldShowIcon(),
                        effect.getIdAsString() + " shows no particles but keeps its icon");
            }
        } finally {
            for (ServerPlayerEntity player : players) {
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            game.readFromNbt(oldGame, world.getRegistryManager());
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void onlyBoundKillerCanShootVendettaWithDreamBow(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        NbtCompound oldGame = new NbtCompound();
        game.writeToNbt(oldGame, world.getRegistryManager());
        List<ServerPlayerEntity> players = new ArrayList<>();
        BlockPos anchor = test.getAbsolutePos(new BlockPos(1, 12, 1));
        boolean pvp = world.getServer().isPvpEnabled();
        try {
            world.getServer().setPvpEnabled(true);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            var dream = add(world, game, players, WatheRoles.getRole(DreamRole.ID), anchor);
            var other = add(world, game, players, WatheRoles.KILLER, anchor.east(2).north(2));
            var target = add(world, game, players, WatheRoles.getRole(VendettaRole.ID), anchor.east(2));
            WraithPlayerComponent wraith = WraithPlayerComponent.KEY.get(target);
            wraith.activate(WraithState.Alignment.GOOD);
            wraith.promote();
            VendettaPlayerComponent bond = VendettaPlayerComponent.KEY.get(target);
            bond.stageCreditedKiller(dream.getUuid());
            test.assertTrue(bond.activateForPromotion(), "the Vendetta is bound to Dream");
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().add(target.getUuid());

            for (ServerPlayerEntity shooter : List.of(other, dream)) {
                var shot = arrow(shooter, SparkDlcItems.dreamBow());
                shot.setVelocity(target.getPos().subtract(shooter.getPos()));
                shot.tick();
                test.assertTrue(bond.isActive() == (shooter != dream), shooter == dream
                        ? "the bound killer's poison arrow ends the Vendetta"
                        : "another killer's poison arrow leaves the Vendetta active");
            }
        } finally {
            world.getServer().setPvpEnabled(pvp);
            for (ServerPlayerEntity player : players) {
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            game.readFromNbt(oldGame, world.getRegistryManager());
        }
        test.complete();
    }

    private static ServerPlayerEntity add(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players,
                                          Role role, BlockPos position) {
        var player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "balance-" + players.size()));
        players.add(player);
        player.setPosition(position.toCenterPos());
        player.changeGameMode(GameMode.SURVIVAL);
        world.onPlayerConnected(player);
        game.addRole(player, role);
        return player;
    }

    private static void shield(ServerPlayerEntity player) {
        var shield = PlayerPsychoComponent.KEY.get(player);
        shield.setPsychoTicks(100);
        shield.setArmour(1);
    }

    /** A poison arrow of {@code bow}, as {@code shooter} looses it. / {@code shooter} 用 {@code bow} 射出的一支毒箭。 */
    private static net.minecraft.entity.projectile.PersistentProjectileEntity arrow(
            net.minecraft.server.network.ServerPlayerEntity shooter, net.minecraft.item.Item bow) {
        return new net.minecraft.entity.projectile.ArrowEntity(shooter.getWorld(), shooter,
                new net.minecraft.item.ItemStack(dev.caecorthus.sparkdlc.SparkDlcItems.poisonArrow()),
                new net.minecraft.item.ItemStack(bow));
    }
}
