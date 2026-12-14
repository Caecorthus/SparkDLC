package dev.caecorthus.sparkdlc.role.killer.partyanimal;

import com.mojang.authlib.GameProfile;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import io.netty.buffer.Unpooled;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.CustomPayloadC2SPacket;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.common.CustomPayloadS2CPacket;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.AbilityPlayerComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.packet.PartyAnimalBuzzC2SPacket;
import org.agmas.noellesroles.voice.HeliumBuzzPlayerComponent;
import org.jetbrains.annotations.Nullable;

/**
 * Owner 2026-12-14: the Party Animal's voice change on herself waits for 是. The native skill press (NoellesRoles'
 * buzz receiver, run with its mixins) is held and leaves one pending prompt; only 是 to a live prompt in an ACTIVE
 * round applies NoellesRoles' self branch (9000 ticks, 1200-tick cooldown). 否, no prompt, an expired prompt or a
 * round that is not ACTIVE change nothing; a press while a prompt is open sends no second ask; a client without the
 * prompt's receiver keeps the native self buzz. Own batch: the expiry check waits 30 s with its players present.
 * 所有者 2026-12-14：派对狂对自己变声需等“是”。原生技能按键（NoellesRoles 的变声接收器，连同其 mixin 一起运行）被拦下并留下
 * 一个待确认请求；只有在 ACTIVE 对局中对有效请求答“是”才执行 NoellesRoles 的自身分支（9000 刻，1200 刻冷却）。“否”、没有请求、
 * 请求过期或对局不是 ACTIVE 都不改变任何东西；询问未答复时再按不会再次询问；没有询问接收器的客户端保留原生自身变声。单独成批：过期检查要在玩家仍在场时等待 30 秒。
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
            ServerPlayerEntity partyAnimal = addListening(world, game, online, players, anchor);
            ServerPlayerEntity oldClient = add(world, game, online, players, Noellesroles.PARTY_ANIMAL,
                    anchor.add(0, 0, -8));
            ServerPlayerEntity near = add(world, game, online, players, WatheRoles.CIVILIAN, anchor.add(1, 0, 0));
            ServerPlayerEntity far = add(world, game, online, players, WatheRoles.CIVILIAN, anchor.add(0, 0, 4));
            AbilityPlayerComponent ability = AbilityPlayerComponent.KEY.get(partyAnimal);
            HeliumBuzzPlayerComponent buzz = HeliumBuzzPlayerComponent.KEY.get(partyAnimal);
            ability.setCooldown(0);

            test.assertTrue(PartyAnimalSelfBuzz.wouldBuzzSelf(partyAnimal, far.getUuid()),
                    "a player beyond 3 blocks falls back to herself");
            test.assertFalse(PartyAnimalSelfBuzz.wouldBuzzSelf(partyAnimal, near.getUuid()),
                    "a press at a player within 3 blocks marks them, no prompt");

            // A client that cannot show the prompt keeps NoellesRoles' own self buzz.
            // 无法显示询问的客户端保留 NoellesRoles 原本的自身变声。
            AbilityPlayerComponent oldAbility = AbilityPlayerComponent.KEY.get(oldClient);
            HeliumBuzzPlayerComponent oldBuzz = HeliumBuzzPlayerComponent.KEY.get(oldClient);
            oldAbility.setCooldown(0);
            test.assertFalse(ServerPlayNetworking.canSend(oldClient, PartyAnimalSelfBuzzPackets.Ask.ID),
                    "this client has no prompt receiver");
            press(oldClient, null);
            test.assertFalse(PartyAnimalSelfBuzz.hasPending(oldClient), "no prompt for a client that cannot show it");
            test.assertTrue(oldBuzz.isActive(), "the native self buzz still runs for that client");
            test.assertEquals(9000, oldBuzz.getTicksRemaining(), "native: for 7 min 30 s");
            test.assertEquals(1200, oldAbility.getCooldown(), "native: the skill cools down 60 s");

            // The native press is held: a prompt is pending, nothing is applied or spent.
            // 原生按键被拦下：留下待确认请求，不生效也不消耗。
            announceAskChannel(partyAnimal);
            press(partyAnimal, null);
            test.assertTrue(PartyAnimalSelfBuzz.hasPending(partyAnimal), "the self press leaves a prompt");
            test.assertEquals(1, asksTo(partyAnimal), "the self press asks once");
            test.assertFalse(buzz.isActive(), "no voice change before the answer");
            test.assertEquals(0, ability.getCooldown(), "no cooldown before the answer");

            // A second press while the prompt is open is ignored: no second ask, the first stays the one to answer.
            // 询问未答复时再次按键被忽略：不再询问，仍以第一次询问为准。
            press(partyAnimal, null);
            test.assertEquals(1, asksTo(partyAnimal), "a press while a prompt is open sends no second ask");
            test.assertTrue(PartyAnimalSelfBuzz.hasPending(partyAnimal), "the open prompt is kept");
            test.assertFalse(buzz.isActive(), "the ignored press applies nothing");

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
            test.assertEquals(2, asksTo(partyAnimal), "a press after the answer asks again");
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
            int pressedAt = world.getServer().getTicks();
            game.readFromNbt(oldGame, world.getRegistryManager());
            waiting = true;
            test.waitAndRun(PartyAnimalSelfBuzz.PENDING_TICKS + 5, () -> {
                try {
                    test.assertTrue(world.getServer().getTicks() - pressedAt > PartyAnimalSelfBuzz.PENDING_TICKS,
                            "more than 30 s of server ticks went by");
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

    /**
     * What a real client with SparkDLC does on joining: it announces, over {@code minecraft:register}, that it can
     * receive the ask. Decoded from wire bytes and handed to the player's own handler, as Fabric reads a client's.
     * 装有 SparkDLC 的真实客户端加入时所做的事：通过 {@code minecraft:register} 声明自己能接收询问。由线上字节解码后交给玩家
     * 自己的处理器，与 Fabric 读取客户端的方式相同。
     */
    private static void announceAskChannel(ServerPlayerEntity player) {
        PacketByteBuf wire = new PacketByteBuf(Unpooled.buffer());
        wire.writeIdentifier(Identifier.ofVanilla("register"));
        wire.writeBytes(PartyAnimalSelfBuzzPackets.Ask.ID.id().toString().getBytes(StandardCharsets.US_ASCII));
        player.networkHandler.onCustomPayload(CustomPayloadC2SPacket.CODEC.decode(wire));
        if (!ServerPlayNetworking.canSend(player, PartyAnimalSelfBuzzPackets.Ask.ID)) {
            throw new GameTestException(player.getGameProfile().getName() + " can receive the ask");
        }
    }

    private static int asksTo(ServerPlayerEntity player) {
        return ((ListeningNetworkHandler) player.networkHandler).asks;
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

    /** A Party Animal whose handler counts the asks sent to her. / 处理器会统计发给她的询问的派对狂。 */
    private static ServerPlayerEntity addListening(ServerWorld world, GameWorldComponent game,
                                                   Map<UUID, ServerPlayerEntity> online,
                                                   List<ServerPlayerEntity> players, BlockPos position) {
        var player = new ServerPlayerEntity(world.getServer(), world,
                new GameProfile(UUID.randomUUID(), "party-self-test-" + players.size()),
                SyncedClientOptions.createDefault());
        new ListeningNetworkHandler(player);
        players.add(player);
        player.setPosition(position.toCenterPos());
        player.changeGameMode(GameMode.SURVIVAL);
        world.onPlayerConnected(player);
        online.put(player.getUuid(), player);
        game.addRole(player, Noellesroles.PARTY_ANIMAL);
        return player;
    }

    /** Sends nothing; counts the asks. / 不发送；统计询问。 */
    private static final class ListeningNetworkHandler extends ServerPlayNetworkHandler {
        int asks;

        ListeningNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (packet instanceof CustomPayloadS2CPacket custom
                    && custom.payload() instanceof PartyAnimalSelfBuzzPackets.Ask) {
                asks++;
            }
        }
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
