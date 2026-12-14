package dev.caecorthus.sparkdlc.role.killer.partyanimal;

import com.mojang.authlib.GameProfile;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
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
import org.agmas.noellesroles.AbilityPlayerComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.voice.HeliumBuzzPlayerComponent;

/**
 * Owner 2026-12-14: the Party Animal's voice change on herself waits for 是. A press with no mark and no valid other
 * player in reach is held for the confirm; the confirm applies the self branch with NoellesRoles' numbers and its
 * cooldown, and a confirm that the gates refuse (cooling down, another role) changes nothing.
 * 所有者 2026-12-14：派对狂对自己变声需等“是”。没有标记、可及范围内也没有有效其他玩家的按键会等待确认；确认后按 NoellesRoles
 * 的数值与冷却执行自身分支；被门槛拒绝的确认（冷却中、其他职业）不改变任何东西。
 */
public final class PartyAnimalSelfBuzzGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void selfBuzzWaitsForConfirm(TestContext test) throws ReflectiveOperationException {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        NbtCompound oldGame = new NbtCompound();
        game.writeToNbt(oldGame, world.getRegistryManager());
        Map<UUID, ServerPlayerEntity> online = onlinePlayers(world);
        List<ServerPlayerEntity> players = new ArrayList<>();
        BlockPos anchor = test.getAbsolutePos(new BlockPos(0, 2, 0));
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            ServerPlayerEntity partyAnimal = add(world, game, online, players, Noellesroles.PARTY_ANIMAL, anchor);
            ServerPlayerEntity near = add(world, game, online, players, WatheRoles.CIVILIAN, anchor.add(1, 0, 0));
            ServerPlayerEntity far = add(world, game, online, players, WatheRoles.CIVILIAN, anchor.add(0, 0, 4));
            AbilityPlayerComponent ability = AbilityPlayerComponent.KEY.get(partyAnimal);
            ability.setCooldown(0);

            test.assertTrue(PartyAnimalSelfBuzz.wouldBuzzSelf(partyAnimal, null),
                    "a press at no one is a self press");
            test.assertTrue(PartyAnimalSelfBuzz.wouldBuzzSelf(partyAnimal, partyAnimal.getUuid()),
                    "a press naming herself is a self press");
            test.assertTrue(PartyAnimalSelfBuzz.wouldBuzzSelf(partyAnimal, far.getUuid()),
                    "a player beyond 3 blocks falls back to herself");
            test.assertFalse(PartyAnimalSelfBuzz.wouldBuzzSelf(partyAnimal, near.getUuid()),
                    "a press at a player within 3 blocks marks them, no confirm");

            HeliumBuzzPlayerComponent buzz = HeliumBuzzPlayerComponent.KEY.get(partyAnimal);
            test.assertFalse(buzz.isActive(), "no voice change before the confirm");
            PartyAnimalSelfBuzz.confirm(partyAnimal);
            test.assertTrue(buzz.isActive(), "是 changes her own voice");
            test.assertEquals(0, buzz.getAmplifier(), "one level up from none");
            test.assertEquals(PartyAnimalSelfBuzz.DURATION_TICKS, buzz.getTicksRemaining(), "for 7 min 30 s");
            test.assertEquals(PartyAnimalSelfBuzz.COOLDOWN_TICKS, ability.getCooldown(), "the skill cools down 60 s");

            PartyAnimalSelfBuzz.confirm(partyAnimal);
            test.assertEquals(0, buzz.getAmplifier(), "a confirm while cooling down changes nothing");
            test.assertFalse(PartyAnimalSelfBuzz.wouldBuzzSelf(partyAnimal, null),
                    "a press while cooling down opens no confirm");

            HeliumBuzzPlayerComponent nearBuzz = HeliumBuzzPlayerComponent.KEY.get(near);
            PartyAnimalSelfBuzz.confirm(near);
            test.assertFalse(nearBuzz.isActive(), "another role's confirm does nothing");
        } finally {
            for (ServerPlayerEntity player : players) {
                HeliumBuzzPlayerComponent.KEY.get(player).clear();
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
        var player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "party-self-test-" + players.size()));
        players.add(player);
        player.setPosition(position.toCenterPos());
        player.changeGameMode(GameMode.SURVIVAL);
        world.onPlayerConnected(player);
        online.put(player.getUuid(), player);
        game.addRole(player, role);
        return player;
    }
}
