package dev.caecorthus.sparkdlc.role.killer.partyanimal;

import com.mojang.authlib.GameProfile;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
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
import org.agmas.noellesroles.packet.PartyAnimalBuzzC2SPacket;
import org.agmas.noellesroles.voice.HeliumBuzzPlayerComponent;

/**
 * Owner 2026-12-14: the Party Animal's voice change on herself waits for 是. The native skill press (NoellesRoles'
 * buzz receiver, run with its mixins) is held and leaves one pending prompt; only 是 to a live prompt in an ACTIVE
 * round applies NoellesRoles' self branch (9000 ticks, 1200-tick cooldown). 否, no prompt, an expired prompt or a
 * round that is not ACTIVE change nothing. Own batch: the expiry check waits 30 s with its players still present.
 * 所有者 2026-12-14：派对狂对自己变声需等“是”。原生技能按键（NoellesRoles 的变声接收器，连同其 mixin 一起运行）被拦下并留下
 * 一个待确认请求；只有在 ACTIVE 对局中对有效请求答“是”才执行 NoellesRoles 的自身分支（9000 刻，1200 刻冷却）。“否”、没有请求、
 * 请求过期或对局不是 ACTIVE 都不改变任何东西。单独成批：过期检查要在玩家仍在场时等待 30 秒。
 */
public final class PartyAnimalSelfBuzzGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "sparkdlc_party_animal_self_buzz",
            tickLimit = PartyAnimalSelfBuzz.PENDING_TICKS + 100)
    public void selfBuzzWaitsForConfirm(TestContext test) throws ReflectiveOperationException {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        NbtCompound oldGame = new NbtCompound();
        game.writeToNbt(oldGame, world.getRegistryManager());
        Map<UUID, ServerPlayerEntity> online = onlinePlayers(world);
        List<ServerPlayerEntity> players = new ArrayList<>();
        BlockPos anchor = test.getAbsolutePos(new BlockPos(0, 2, 0));
        boolean waiting = false;
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            ServerPlayerEntity partyAnimal = add(world, game, online, players, Noellesroles.PARTY_ANIMAL, anchor);
            ServerPlayerEntity near = add(world, game, online, players, WatheRoles.CIVILIAN, anchor.add(1, 0, 0));
            ServerPlayerEntity far = add(world, game, online, players, WatheRoles.CIVILIAN, anchor.add(0, 0, 4));
            AbilityPlayerComponent ability = AbilityPlayerComponent.KEY.get(partyAnimal);
            HeliumBuzzPlayerComponent buzz = HeliumBuzzPlayerComponent.KEY.get(partyAnimal);
            ability.setCooldown(0);

            test.assertTrue(PartyAnimalSelfBuzz.wouldBuzzSelf(partyAnimal, far.getUuid()),
                    "a player beyond 3 blocks falls back to herself");
            test.assertFalse(PartyAnimalSelfBuzz.wouldBuzzSelf(partyAnimal, near.getUuid()),
                    "a press at a player within 3 blocks marks them, no prompt");

            // The native press is held: a prompt is pending, nothing is applied or spent.
            // 原生按键被拦下：留下待确认请求，不生效也不消耗。
            press(partyAnimal, null);
            test.assertTrue(PartyAnimalSelfBuzz.hasPending(partyAnimal), "the self press leaves a prompt");
            test.assertFalse(buzz.isActive(), "no voice change before the answer");
            test.assertEquals(0, ability.getCooldown(), "no cooldown before the answer");

            PartyAnimalSelfBuzz.answer(partyAnimal, true);
            test.assertFalse(PartyAnimalSelfBuzz.hasPending(partyAnimal), "是 consumes the prompt");
            test.assertTrue(buzz.isActive(), "是 changes her own voice");
            test.assertEquals(0, buzz.getAmplifier(), "one level up from none");
            test.assertEquals(9000, buzz.getTicksRemaining(), "for 7 min 30 s");
            test.assertEquals(1200, ability.getCooldown(), "the skill cools down 60 s");

            // 是 with no prompt does nothing. / 没有请求时答“是”不产生任何效果。
            ability.setCooldown(0);
            PartyAnimalSelfBuzz.answer(partyAnimal, true);
            test.assertEquals(0, buzz.getAmplifier(), "a confirm without a prompt changes nothing");
            test.assertEquals(0, ability.getCooldown(), "a confirm without a prompt spends nothing");

            // 否 consumes the prompt and does nothing. / “否”消耗请求且不产生任何效果。
            press(partyAnimal, null);
            test.assertTrue(PartyAnimalSelfBuzz.hasPending(partyAnimal), "a second self press leaves a prompt");
            PartyAnimalSelfBuzz.answer(partyAnimal, false);
            test.assertFalse(PartyAnimalSelfBuzz.hasPending(partyAnimal), "否 consumes the prompt");
            PartyAnimalSelfBuzz.answer(partyAnimal, true);
            test.assertEquals(0, buzz.getAmplifier(), "否 changes nothing, nor does a late 是");
            test.assertEquals(0, ability.getCooldown(), "否 spends nothing");

            // Outside an ACTIVE round the press is dropped and no prompt is left. / 非 ACTIVE 对局时按键作废且不留请求。
            game.setGameStatus(GameWorldComponent.GameStatus.STOPPING);
            press(partyAnimal, null);
            test.assertFalse(PartyAnimalSelfBuzz.hasPending(partyAnimal), "no prompt outside an ACTIVE round");
            test.assertEquals(0, buzz.getAmplifier(), "no self change outside an ACTIVE round");
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);

            // A prompt left unanswered expires. / 未答复的请求会过期。
            press(partyAnimal, null);
            test.assertTrue(PartyAnimalSelfBuzz.hasPending(partyAnimal), "a third self press leaves a prompt");
            game.readFromNbt(oldGame, world.getRegistryManager());
            waiting = true;
            test.waitAndRun(PartyAnimalSelfBuzz.PENDING_TICKS + 5, () -> {
                try {
                    game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
                    game.addRole(partyAnimal, Noellesroles.PARTY_ANIMAL);
                    ability.setCooldown(0);
                    test.assertTrue(PartyAnimalSelfBuzz.wouldBuzzSelf(partyAnimal, null),
                            "every gate but the prompt still passes");
                    test.assertFalse(PartyAnimalSelfBuzz.hasPending(partyAnimal), "the prompt expired");
                    PartyAnimalSelfBuzz.answer(partyAnimal, true);
                    test.assertEquals(0, buzz.getAmplifier(), "是 to an expired prompt changes nothing");
                    test.assertEquals(0, ability.getCooldown(), "是 to an expired prompt spends nothing");
                } finally {
                    cleanup(world, game, oldGame, online, players);
                }
                test.complete();
            });
        } finally {
            if (!waiting) {
                cleanup(world, game, oldGame, online, players);
            }
        }
    }

    /**
     * Runs NoellesRoles' own buzz receiver, with every mixin on it, as the network would.
     * 像网络层一样运行 NoellesRoles 自己的变声接收器（连同其上的所有 mixin）。
     */
    private static void press(ServerPlayerEntity player, UUID target) throws ReflectiveOperationException {
        Method receiver = Noellesroles.class.getDeclaredMethod("lambda$registerPackets$13",
                PartyAnimalBuzzC2SPacket.class, ServerPlayNetworking.Context.class);
        receiver.setAccessible(true);
        ServerPlayNetworking.Context context = (ServerPlayNetworking.Context) Proxy.newProxyInstance(
                ServerPlayNetworking.Context.class.getClassLoader(),
                new Class<?>[]{ServerPlayNetworking.Context.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "player" -> player;
                    case "server" -> player.getServer();
                    default -> null;
                });
        receiver.invoke(null, new PartyAnimalBuzzC2SPacket(target), context);
    }

    private static void cleanup(ServerWorld world, GameWorldComponent game, NbtCompound oldGame,
                                Map<UUID, ServerPlayerEntity> online, List<ServerPlayerEntity> players) {
        for (ServerPlayerEntity player : players) {
            HeliumBuzzPlayerComponent.KEY.get(player).clear();
            online.remove(player.getUuid());
            world.removePlayer(player, Entity.RemovalReason.DISCARDED);
        }
        game.readFromNbt(oldGame, world.getRegistryManager());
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
