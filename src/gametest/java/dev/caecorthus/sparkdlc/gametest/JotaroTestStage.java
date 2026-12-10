package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.timestop.TimeStopService;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * One faked running round and its cast, shared by the Jotaro, Ora Fist and Ripple game tests (the
 * {@code MaidSakuyaGameTest} stage with the health-mode switch of {@code BarbarianBerserkGameTest}). Everything it
 * changes is put back in {@link #close}.
 * 一场伪造的进行中对局及其参与者，供承太郎、欧拉一拳与波纹之力的游戏测试共用（{@code MaidSakuyaGameTest} 的舞台，加上
 * {@code BarbarianBerserkGameTest} 的健康模式开关）。它改动的一切都在 {@link #close} 中恢复。
 */
final class JotaroTestStage implements AutoCloseable {
    final ServerWorld world;
    final GameWorldComponent game;
    private final TestContext context;
    private final String name;
    private final HealthModeComponent mode;
    private final Map<UUID, ServerPlayerEntity> online;
    private final List<ServerPlayerEntity> playerList;
    private final List<ServerPlayerEntity> cast = new ArrayList<>();
    private final Map<BlockPos, BlockState> floorBefore = new LinkedHashMap<>();
    private final GameWorldComponent.GameStatus statusBefore;
    private final boolean modeBefore;
    private final boolean tickFrozenBefore;
    private final int clockBefore;

    JotaroTestStage(TestContext context, String name, boolean healthMode) {
        this.context = context;
        this.name = name;
        world = context.getWorld();
        game = GameWorldComponent.KEY.get(world);
        mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
        tickFrozenBefore = world.getServer().getTickManager().isFrozen();
        clockBefore = GameTimeComponent.KEY.get(world).time;
        online = field(world, "playerMap");
        playerList = field(world, "players");
        statusBefore = game.getGameStatus();
        modeBefore = mode.isEnabled();
        // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
        // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
        if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
            game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
        }
        check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
        mode.setEnabled(healthMode);
        game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
    }

    /**
     * A new online survival player with {@code role}, its feet at ({@code x}, 2, {@code z}) of the test structure,
     * looking along {@code yaw}; {@code heard} collects the translation keys of what it is told.
     * 一名身份为 {@code role} 的新在线生存模式玩家，脚位于测试结构的（{@code x}，2，{@code z}），朝向 {@code yaw}；
     * {@code heard} 收集其收到的文本的翻译键。
     */
    ServerPlayerEntity join(String who, Role role, double x, double z, float yaw, @Nullable List<String> heard) {
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-jotaro-" + name + "-" + who)
                .getBytes(StandardCharsets.UTF_8));
        String shown = name + "_" + who;
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world,
                new GameProfile(uuid, shown.substring(0, Math.min(16, shown.length()))),
                SyncedClientOptions.createDefault());
        new ListeningNetworkHandler(player, heard);
        player.changeGameMode(GameMode.SURVIVAL);
        player.setPosition(at(x, z));
        look(player, yaw);
        world.onPlayerConnected(player);
        online.put(uuid, player);
        // The time stop walks this list to find its movers and the frozen. / 时停遍历此列表找出可行动者与被冻结者。
        playerList.add(player);
        game.addRole(player, role);
        cast.add(player);
        check(GameFunctions.isPlayerPlayingAndAlive(player), "the faked round counts " + who + " as alive");
        return player;
    }

    /** Feet position at ({@code x}, 2, {@code z}) of the test structure. / 测试结构中（x，2，z）处的脚部位置。 */
    Vec3d at(double x, double z) {
        return Vec3d.of(context.getAbsolutePos(new BlockPos(0, 2, 0))).add(x, 0.0, z);
    }

    static void look(ServerPlayerEntity player, float yaw) {
        player.setYaw(yaw);
        player.setHeadYaw(yaw);
        player.bodyYaw = yaw;
        player.setPitch(0.0F);
        player.prevYaw = yaw;
        player.prevPitch = 0.0F;
        player.prevHeadYaw = yaw;
    }

    /**
     * Lays a stone floor under the cast's feet, the layer y 1 of the test structure, from ({@code x0}, {@code z0}) to
     * ({@code x1}, {@code z1}) inclusive; {@link #close} puts back what was there. The empty structure has none: the
     * cast stands in the air, which only matters to what looks for ground.
     * 在演员脚下（测试结构的 y 1 层）铺一层石头地面，范围从（{@code x0}，{@code z0}）到（{@code x1}，{@code z1}）含端点；
     * {@link #close} 会恢复原状。空结构没有地面：演员悬在空中，这只对查找地面的逻辑有影响。
     */
    void floor(int x0, int z0, int x1, int z1) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                BlockPos pos = context.getAbsolutePos(new BlockPos(x, 1, z));
                floorBefore.putIfAbsent(pos, world.getBlockState(pos));
                world.setBlockState(pos, Blocks.STONE.getDefaultState());
            }
        }
    }

    @Override
    public void close() {
        floorBefore.forEach(world::setBlockState);
        floorBefore.clear();
        // A test that started a time stop must not leave the server's tick manager frozen for the next one.
        // 开始过时停的测试不得让服务器的 tick 管理器在下一个测试时仍处于冻结。
        TimeStopService.endOn(world.getServer());
        world.getServer().getTickManager().setFrozen(tickFrozenBefore);
        GameTimeComponent.KEY.get(world).time = clockBefore;
        for (ServerPlayerEntity player : cast) {
            ResetPlayer.EVENT.invoker().onReset(player);
        }
        if (game.getGameStatus() != statusBefore) {
            game.setGameStatus(statusBefore);
        }
        for (ServerPlayerEntity player : cast) {
            UUID uuid = player.getUuid();
            game.getRoles().remove(uuid);
            game.getGameProfiles().remove(uuid);
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
            BodyHealthComponent.KEY.get(player).restoreAll();
            PlayerShopComponent.KEY.get(player).setBalance(0);
            online.remove(uuid, player);
            playerList.remove(player);
            world.removePlayer(player, Entity.RemovalReason.DISCARDED);
        }
        Vec3d origin = Vec3d.of(context.getAbsolutePos(BlockPos.ORIGIN));
        world.getEntitiesByClass(PlayerBodyEntity.class, new Box(origin, origin).expand(48.0),
                corpse -> true).forEach(Entity::discard);
        world.getEntitiesByClass(ItemEntity.class, new Box(origin, origin).expand(48.0),
                item -> true).forEach(Entity::discard);
        mode.setEnabled(modeBefore);
    }

    // ---- Helpers / 辅助 ----

    static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }

    static int count(ServerPlayerEntity player, Item item) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isOf(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    /**
     * A package-private or private method of a production class; reflection, since production keeps it closed and the
     * rules forbid a test-only accessor.
     * 生产类的包私有或私有方法；生产代码保持其封闭，规则又禁止只为测试添加访问器，因此通过反射调用。
     */
    static Object invokeStatic(Class<?> owner, String method, Class<?>[] types, Object... args) {
        try {
            Method found = owner.getDeclaredMethod(method, types);
            found.setAccessible(true);
            return found.invoke(null, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(owner.getSimpleName() + "." + method + " is gone; update this test", e);
        }
    }

    /** Ticks left of {@code item}'s vanilla cooldown for {@code player}, 0 without one. / 原版物品冷却的剩余刻。 */
    static int cooldownTicks(ServerPlayerEntity player, Item item) {
        return ExactItemCooldowns.remainingTicks(player, item);
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(ServerWorld world, String name) {
        try {
            Field field = PlayerManager.class.getDeclaredField(name);
            field.setAccessible(true);
            return (T) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("the player manager has no " + name + ": " + e);
        }
    }

    /** Sends nothing; keeps the translation key of every chat or action-bar line. / 不发送；记下每条文本的翻译键。 */
    private static final class ListeningNetworkHandler extends ServerPlayNetworkHandler {
        private final @Nullable List<String> heard;

        ListeningNetworkHandler(ServerPlayerEntity player, @Nullable List<String> heard) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
            this.heard = heard;
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (heard != null && packet instanceof GameMessageS2CPacket message
                    && message.content().getContent() instanceof TranslatableTextContent text) {
                heard.add(text.getKey());
            }
        }
    }
}
