package dev.caecorthus.sparkdlc.role.killer.specter;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class SpecterBuffGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void shriekSanityBandsAndBounty(TestContext test) throws ReflectiveOperationException {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        NbtCompound oldGame = new NbtCompound();
        game.writeToNbt(oldGame, world.getRegistryManager());
        var manager = world.getServer().getPlayerManager();
        var field = PlayerManager.class.getDeclaredField("playerMap");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<UUID, ServerPlayerEntity> online = (Map<UUID, ServerPlayerEntity>) field.get(manager);
        List<ServerPlayerEntity> players = new ArrayList<>();
        BlockPos anchor = test.getAbsolutePos(new BlockPos(1, 12, 1));
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            var specter = add(world, game, players, SparkDlcRoles.specter(), anchor.add(-2, 0, 0));
            var marked = add(world, game, players, WatheRoles.CIVILIAN, anchor);
            var inside = add(world, game, players, WatheRoles.CIVILIAN, anchor.add(12, 0, 0));
            var outside = add(world, game, players, WatheRoles.CIVILIAN, anchor.add(17, 0, 0));
            var fakeSanity = add(world, game, players, WatheRoles.KILLER, anchor.add(2, 0, 0));
            online.put(marked.getUuid(), marked);
            SpecterPlayerComponent.KEY.get(specter).mark(marked.getUuid());
            SpecterSkillService.use(specter);
            test.assertEquals(2, fear(marked), "marked player gains two fear levels");
            test.assertEquals(1, fear(inside), "listener 12 blocks away gains one fear level");
            test.assertEquals(0, fear(outside), "player beyond the sound range gains no fear");
            test.assertEquals(0, fear(fakeSanity), "fake sanity gains no fear");

            var insideMood = PlayerMoodComponent.KEY.get(inside);
            insideMood.setMood(0.35F);
            test.assertTrue(SpecterRules.isLowSanity(inside), "35 counts as low sanity");
            test.assertEquals(SpecterRules.LOW_SANITY_COLOR, SpecterRules.sanityHighlightColor(35), "35 uses the deep purple outline");
            insideMood.setMood(0.36F);
            test.assertFalse(SpecterRules.isLowSanity(inside), "36 does not count as low sanity");
            test.assertEquals(SpecterRules.MID_SANITY_COLOR, SpecterRules.sanityHighlightColor(36), "36 uses the teal outline");

            var wallet = PlayerShopComponent.KEY.get(specter);
            int before = wallet.getBalance();
            insideMood.setMood(0.49F);
            var shield = PlayerPsychoComponent.KEY.get(inside);
            shield.setPsychoTicks(100);
            shield.setArmour(1);
            GameFunctions.killPlayer(inside, false, specter, GameConstants.DeathReasons.KNIFE);
            test.assertEquals(before, wallet.getBalance(), "a shielded hit pays nothing");
            GameFunctions.killPlayer(inside, false, specter, GameConstants.DeathReasons.KNIFE);
            test.assertEquals(before + GameConstants.MONEY_PER_KILL + 75, wallet.getBalance(), "a kill at 49 pays the bonus");
            before = wallet.getBalance();
            PlayerMoodComponent.KEY.get(outside).setMood(0.50F);
            GameFunctions.killPlayer(outside, false, specter, GameConstants.DeathReasons.KNIFE);
            test.assertEquals(before + GameConstants.MONEY_PER_KILL, wallet.getBalance(), "a kill at 50 pays the normal reward");
        } finally {
            for (var player : players) {
                online.remove(player.getUuid());
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            game.readFromNbt(oldGame, world.getRegistryManager());
        }
        test.complete();
    }

    /** The moodle's time runs to the end of the last level and holds at a moment left until the server decays it. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void fearMoodleTimeCoversEveryLevel(TestContext test) {
        test.assertEquals(3 * 60 * 20, SpecterRules.fearTicksLeft(3, 0), "three fresh levels last three minutes");
        test.assertEquals(70 * 20, SpecterRules.fearTicksLeft(2, 50 * 20), "level two with ten seconds left of it");
        test.assertEquals(1, SpecterRules.fearTicksLeft(1, 61 * 20), "a late decay keeps the badge");
        test.complete();
    }

    private static ServerPlayerEntity add(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players,
                                          Role role, BlockPos position) {
        var player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "specter-test-" + players.size()));
        players.add(player);
        player.setPosition(position.toCenterPos());
        player.changeGameMode(GameMode.SURVIVAL);
        world.onPlayerConnected(player);
        game.addRole(player, role);
        return player;
    }

    private static int fear(ServerPlayerEntity player) {
        NbtCompound tag = new NbtCompound();
        SpecterFearComponent.KEY.get(player).writeToNbt(tag, player.getRegistryManager());
        return tag.getInt("FearLevel");
    }
}
