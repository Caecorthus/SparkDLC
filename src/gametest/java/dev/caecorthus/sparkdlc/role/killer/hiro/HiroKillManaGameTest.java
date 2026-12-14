package dev.caecorthus.sparkdlc.role.killer.hiro;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.skill.mana.WitchManaService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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

/**
 * Owner 2026-12-14: 二阶堂希罗's kills give her mana ({@link HiroRules#KILL_MANA}); another killer's kill gives
 * nobody mana.
 * 所有者 2026-12-14：二阶堂希罗的击杀给她魔力（{@link HiroRules#KILL_MANA}）；其他杀手的击杀不给任何人魔力。
 */
public final class HiroKillManaGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void hiroKillGivesMana(TestContext test) throws ReflectiveOperationException {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        NbtCompound oldGame = new NbtCompound();
        game.writeToNbt(oldGame, world.getRegistryManager());
        Map<UUID, ServerPlayerEntity> online = onlinePlayers(world);
        List<ServerPlayerEntity> players = new ArrayList<>();
        BlockPos anchor = test.getAbsolutePos(new BlockPos(1, 2, 1));
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            ServerPlayerEntity hiro = add(world, game, online, players, SparkDlcRoles.nikaidoHiro(), anchor);
            ServerPlayerEntity killer = add(world, game, online, players, WatheRoles.KILLER, anchor.add(1, 0, 0));
            ServerPlayerEntity first = add(world, game, online, players, WatheRoles.CIVILIAN, anchor.add(0, 0, 1));
            ServerPlayerEntity second = add(world, game, online, players, WatheRoles.CIVILIAN, anchor.add(1, 0, 1));
            WitchManaService.assignForRole(hiro, SparkDlcRoles.nikaidoHiro());
            WitchPlayerComponent mana = WitchPlayerComponent.KEY.get(hiro);
            int before = mana.getMana();

            GameFunctions.killPlayer(first, false, hiro, GameConstants.DeathReasons.KNIFE);
            test.assertFalse(GameFunctions.isPlayerPlayingAndAlive(first), "Hiro's stab kills");
            test.assertEquals(before + 50, mana.getMana(), "a kill gives Hiro 50 mana");

            before = mana.getMana();
            WitchPlayerComponent killerMana = WitchPlayerComponent.KEY.get(killer);
            int killerBefore = killerMana.getMana();
            boolean killerHadMana = killerMana.hasManaSystem();
            GameFunctions.killPlayer(second, false, killer, GameConstants.DeathReasons.KNIFE);
            test.assertFalse(GameFunctions.isPlayerPlayingAndAlive(second), "the other killer's stab kills");
            test.assertEquals(before, mana.getMana(), "another killer's kill gives Hiro nothing");
            test.assertEquals(killerBefore, killerMana.getMana(), "an ordinary killer's kill gives them no mana");
            test.assertEquals(killerHadMana, killerMana.hasManaSystem(), "an ordinary killer gains no mana pool");
        } finally {
            for (ServerPlayerEntity player : players) {
                online.remove(player.getUuid());
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            game.readFromNbt(oldGame, world.getRegistryManager());
        }
        test.complete();
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> onlinePlayers(ServerWorld world) throws ReflectiveOperationException {
        var field = PlayerManager.class.getDeclaredField("playerMap");
        field.setAccessible(true);
        return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
    }

    private static ServerPlayerEntity add(ServerWorld world, GameWorldComponent game,
                                          Map<UUID, ServerPlayerEntity> online, List<ServerPlayerEntity> players,
                                          Role role, BlockPos position) {
        var player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "hiro-mana-test-" + players.size()));
        players.add(player);
        player.setPosition(position.toCenterPos());
        player.changeGameMode(GameMode.SURVIVAL);
        world.onPlayerConnected(player);
        online.put(player.getUuid(), player);
        game.addRole(player, role);
        return player;
    }
}
