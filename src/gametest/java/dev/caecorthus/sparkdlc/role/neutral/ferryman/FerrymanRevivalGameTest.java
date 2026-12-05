package dev.caecorthus.sparkdlc.role.neutral.ferryman;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheEntities;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Only a ferried body that is still on the field may be offered to and raised by the Soul Moment (owner 2026-12-06,
 * "设定上应该是存在于场上且被摆渡的尸体才能复活"): the mark records the corpse, a corpse that is gone takes its soul
 * with it, and the mark goes too.
 * 只有「仍在场上且被摆渡的遗体」才能被亡魂时刻邀约与复活（所有者 2026-12-06，「设定上应该是存在于场上且被摆渡的尸体才能
 * 复活」）：标记记下的是那具尸体，尸体不在时灵魂随之而去，标记也一并消失。
 */
public final class FerrymanRevivalGameTest implements FabricGameTest {
    /**
     * A ferried body that was destroyed after the ferry drops out of the candidate list and loses its 怜悯 mark; the
     * body that is still lying there keeps its soul eligible.
     * 摆渡之后被销毁的遗体从候选名单里消失、并丢掉「怜悯」标记；仍躺在那里的遗体所属的灵魂保持可复活。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void onlyABodyOnTheFieldCanRise(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        NbtCompound oldGame = new NbtCompound();
        game.writeToNbt(oldGame, world.getRegistryManager());
        List<FakePlayer> players = new ArrayList<>();
        List<Entity> bodies = new ArrayList<>();
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            FakePlayer charon = add(world, players, "Charon", SparkDlcRoles.ferryman());
            FakePlayer kept = add(world, players, "KeptSoul", WatheRoles.CIVILIAN);
            FakePlayer bagged = add(world, players, "BaggedSoul", WatheRoles.CIVILIAN);
            GameFunctions.killPlayer(kept, false, null, GameConstants.DeathReasons.KNIFE, true);
            GameFunctions.killPlayer(bagged, false, null, GameConstants.DeathReasons.KNIFE, true);
            PlayerBodyEntity keptBody = spawnBody(world, kept.getUuid());
            PlayerBodyEntity baggedBody = spawnBody(world, bagged.getUuid());
            bodies.add(keptBody);
            bodies.add(baggedBody);

            FerrymanPlayerComponent component = FerrymanPlayerComponent.KEY.get(charon);
            test.assertTrue(component.addFerried(kept.getUuid(), keptBody.getUuid()), "the first ferry is recorded");
            test.assertTrue(component.addFerried(bagged.getUuid(), baggedBody.getUuid()), "the second ferry is recorded");
            test.assertEquals(keptBody.getUuid(), component.ferriedBody(kept.getUuid()),
                    "the mark names the body that was ferried");

            baggedBody.discard();

            List<ServerPlayerEntity> eligible = FerrymanMomentService.eligibleSouls(world, game, component);
            test.assertEquals(1, eligible.size(), "only the soul whose body is still here may rise");
            test.assertTrue(eligible.get(0).getUuid().equals(kept.getUuid()), "the kept soul is the survivor");
            test.assertTrue(component.hasFerried(kept.getUuid()), "the kept mark stays");
            test.assertFalse(component.hasFerried(bagged.getUuid()), "the mark of a destroyed body is dropped");
        } finally {
            for (Entity body : bodies) {
                if (!body.isRemoved()) {
                    body.discard();
                }
            }
            removePlayers(world, players);
            game.readFromNbt(oldGame, world.getRegistryManager());
        }
        test.complete();
    }

    /**
     * The coroner's bag destroys a ferried body like Wathe's own bag: the mark goes with the corpse, the Charon is paid
     * the second share and the bagger is marked with 瞥视.
     * 验尸官采尸袋与 Wathe 原生裹尸袋一样会毁掉已摆渡的遗体：标记随尸体而去，卡戎拿到第二份报酬，收尸者被挂上「瞥视」。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCoronerBagDestroysAFerriedBody(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        NbtCompound oldGame = new NbtCompound();
        game.writeToNbt(oldGame, world.getRegistryManager());
        List<FakePlayer> players = new ArrayList<>();
        List<Entity> bodies = new ArrayList<>();
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            FakePlayer charon = add(world, players, "BagCharon", SparkDlcRoles.ferryman());
            FakePlayer bagger = add(world, players, "Bagger", WatheRoles.CIVILIAN);
            FakePlayer soul = add(world, players, "BaggedByCoroner", WatheRoles.CIVILIAN);
            GameFunctions.killPlayer(soul, false, null, GameConstants.DeathReasons.KNIFE, true);
            PlayerBodyEntity body = spawnBody(world, soul.getUuid());
            bodies.add(body);
            FerrymanPlayerComponent component = FerrymanPlayerComponent.KEY.get(charon);
            test.assertTrue(component.addFerried(soul.getUuid(), body.getUuid()), "the ferry is recorded");
            int balance = PlayerShopComponent.KEY.get(charon).getBalance();

            ItemStack bag = new ItemStack(SparkDlcItems.coronerBodyBag());
            ActionResult result = bag.getItem().useOnEntity(bag, bagger, body, Hand.MAIN_HAND);

            test.assertTrue(result.isAccepted(), "the coroner bag takes the ferried body");
            test.assertTrue(body.isRemoved(), "the body is gone");
            test.assertFalse(component.hasFerried(soul.getUuid()), "the mark goes with the body");
            test.assertEquals(balance + FerrymanRules.MERCY_BREAK_GOLD, PlayerShopComponent.KEY.get(charon).getBalance(),
                    "the Charon is paid the second share");
            test.assertTrue(component.hasGaze(bagger.getUuid()), "the bagger is marked");
        } finally {
            for (Entity body : bodies) {
                if (!body.isRemoved()) {
                    body.discard();
                }
            }
            removePlayers(world, players);
            game.readFromNbt(oldGame, world.getRegistryManager());
        }
        test.complete();
    }

    /**
     * The feign heartbeat beats on its own clock: never again on the start tick (the start played that beat), then
     * every full interval after it, whatever the world time.
     * 假死心跳按自己的时钟跳动：开始那一刻不重复（开始时已播），之后每满一个间隔跳一次，与世界时间无关。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theFeignHeartbeatCountsFromItsStart(TestContext test) {
        int interval = FerrymanRules.FEIGN_HEARTBEAT_INTERVAL_TICKS;
        for (long start : new long[]{0L, 7L, 12_345L}) {
            long until = start + FerrymanRules.FEIGN_TICKS;
            test.assertFalse(FerrymanRules.isFeignHeartbeatTick(start, until), "no second beat on the start tick");
            test.assertFalse(FerrymanRules.isFeignHeartbeatTick(start + 1, until), "no beat right after the start");
            test.assertTrue(FerrymanRules.isFeignHeartbeatTick(start + interval, until), "one interval in");
            test.assertFalse(FerrymanRules.isFeignHeartbeatTick(start + interval + 1, until), "between beats");
            test.assertTrue(FerrymanRules.isFeignHeartbeatTick(start + 2L * interval, until), "two intervals in");
        }
        test.complete();
    }

    /**
     * The body test itself fails closed: no id, an unknown id, a body that belongs to somebody else.
     * 遗体判定本身失败关闭：没有 id、未知 id、尸体主人不符。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aMissingOrForeignBodyFailsClosed(TestContext test) {
        ServerWorld world = test.getWorld();
        UUID owner = UUID.randomUUID();
        PlayerBodyEntity body = spawnBody(world, owner);
        try {
            test.assertFalse(FerrymanBodies.isFerriedBodyOnField(world, null, owner), "a mark without a body is not enough");
            test.assertFalse(FerrymanBodies.isFerriedBodyOnField(world, UUID.randomUUID(), owner),
                    "an unknown body is not enough");
            test.assertFalse(FerrymanBodies.isFerriedBodyOnField(world, body.getUuid(), UUID.randomUUID()),
                    "a body of somebody else is not enough");
            test.assertTrue(FerrymanBodies.isFerriedBodyOnField(world, body.getUuid(), owner), "the real body passes");
            body.discard();
            test.assertFalse(FerrymanBodies.isFerriedBodyOnField(world, body.getUuid(), owner),
                    "a destroyed body stops passing");
        } finally {
            if (!body.isRemoved()) {
                body.discard();
            }
        }
        test.complete();
    }

    /** Takes the test players out of the world and out of the online index again. / 把测试玩家移出世界与在线索引。 */
    private static void removePlayers(ServerWorld world, List<FakePlayer> players) {
        Map<UUID, ServerPlayerEntity> online = online(world);
        List<ServerPlayerEntity> list = playerList(world);
        for (FakePlayer player : players) {
            online.remove(player.getUuid(), player);
            list.remove(player);
            world.removePlayer(player, Entity.RemovalReason.DISCARDED);
        }
    }

    private static PlayerBodyEntity spawnBody(ServerWorld world, UUID owner) {
        PlayerBodyEntity body = WatheEntities.PLAYER_BODY.create(world);
        body.setPlayerUuid(owner);
        body.setDeathGameTime(world.getTime());
        body.setDeathReason(GameConstants.DeathReasons.KNIFE);
        world.spawnEntity(body);
        return body;
    }

    private static FakePlayer add(ServerWorld world, List<FakePlayer> players, String name, Role role) {
        FakePlayer player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), name));
        world.onPlayerConnected(player);
        players.add(player);
        online(world).put(player.getUuid(), player);
        // FerrymanMercyService walks the online list, not the index. / FerrymanMercyService 遍历的是在线列表而不是索引。
        playerList(world).add(player);
        GameWorldComponent.KEY.get(world).addRole(player, role);
        return player;
    }

    /** The server's online list, which getPlayerList() returns live. / 服务端在线列表，getPlayerList() 直接返回它。 */
    @SuppressWarnings("unchecked")
    private static List<ServerPlayerEntity> playerList(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("players");
            field.setAccessible(true);
            return (List<ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("PlayerManager#players is not reachable", e);
        }
    }

    /** The server's online index, so the connectionless test players answer the lookup production uses. */
    /** 服务端的在线索引：让无连接的测试玩家能被生产代码使用的同一在线查找找到。 */
    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> online(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("PlayerManager#playerMap is not reachable", e);
        }
    }
}
