package dev.caecorthus.sparkdlc.mapedit;

import dev.caecorthus.sparkdlc.mapedit.net.MapEnvironmentS2CPayload;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

/**
 * Server-side owner of the map-environment synchronization. One payload per player per world state:
 * when a player joins or crosses into a world they receive the current environment snapshot of exactly
 * the world they stand in — a live editing copy carries its draft environment and the {@code editor}
 * flag, a match copy carries the environment of the template revision it was created from, and any
 * other world answers with the clearing payload so no environment state outlives its world. A
 * configuration write re-broadcasts to the players of that one copy only. The revision counts per
 * world instance: a physical runtime key embeds its random session id and can never be reused, so a
 * rebuilt copy always starts at one without any client-side collision. The service reads state and
 * sends packets only — it never touches the train, the game mode or any round state for preview or
 * rendering purposes. / 地图环境同步的服务端所有者。每个玩家每个世界状态一个负载：玩家加入或跨入
 * 一个世界时，收到的恰好是其所处世界的当前环境快照——活动编辑副本携带其草稿环境与 {@code editor}
 * 标记，比赛副本携带其创建时模板修订的环境，其余任何世界应答清除负载，环境状态绝不比其世界活得
 * 更久。一次配置写入只向该副本内的玩家重播。修订号按世界实例计数：物理运行键内嵌随机会话 id、
 * 绝不复用，因此重建的副本总是从 1 开始而不存在客户端冲突。本服务只读取状态与发送数据包——它
 * 绝不为预览或渲染目的触碰列车、游戏模式或任何对局状态。
 */
public final class MapEnvironmentService {
    /** Revision counters per live world key; removed with the world, a pure memory cleanup since keys never repeat. / 按活动世界键的修订计数；随世界移除——键绝不重复，这只是内存清理。 */
    private static final Map<Identifier, AtomicLong> REVISIONS = new ConcurrentHashMap<>();
    private static boolean registered;

    private MapEnvironmentService() {
    }

    /** Registers the payload type and the join/switch/unload listeners exactly once. / 一次性注册负载类型与加入/换世界/卸载监听器。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        PayloadTypeRegistry.playS2C().register(MapEnvironmentS2CPayload.ID, MapEnvironmentS2CPayload.CODEC);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sendSnapshot(handler.player));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) ->
                sendSnapshot(player));
        ServerWorldEvents.UNLOAD.register((server, world) -> REVISIONS.remove(world.getRegistryKey().getValue()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> REVISIONS.clear());
    }

    /**
     * The next revision of one world's environment state. Configuration writes call this exactly once
     * per accepted write, so two writes of the same instance can never share a number. / 一个世界环境
     * 状态的下一个修订号。配置写入每次被接受恰好调用一次，同一实例的两次写入绝不共用号码。
     */
    public static long nextRevision(Identifier worldId) {
        return REVISIONS.computeIfAbsent(worldId, ignored -> new AtomicLong()).incrementAndGet();
    }

    /**
     * The current revision of one world — zero before its first environment write. Reading must never
     * advance the counter: a snapshot built for a player entering the world describes the state as it
     * is, not a new one. / 一个世界的当前修订号——首次环境写入前为零。读取绝不能推进计数：为进入世界
     * 的玩家构建的快照描述的是现状，而非新状态。
     */
    public static long currentRevision(Identifier worldId) {
        AtomicLong counter = REVISIONS.get(worldId);
        return counter == null ? 0 : counter.get();
    }

    /**
     * Sends the environment snapshot of the world the player currently stands in. Players in a slime
     * runtime copy receive its configuration document; everyone else receives the clearing payload.
     * The packet goes to this one player only. / 发送玩家当前所处世界的环境快照。身处 slime 运行副本
     * 的玩家收到其配置文档；其余所有人收到清除负载。数据包只发给这一个玩家。
     */
    public static void sendSnapshot(ServerPlayerEntity player) {
        if (player == null) {
            return;
        }
        ServerPlayNetworking.send(player, snapshotFor(player.getServerWorld()));
    }

    /**
     * Re-broadcasts the environment of one copy to exactly the players inside it after a configuration
     * write. Players elsewhere keep their own world's state. / 配置写入后把一个副本的环境重播给恰好身处
     * 其中的玩家。其他地方的玩家保留自己世界的状。
     */
    public static void broadcastSnapshot(ServerWorld world) {
        MapEnvironmentS2CPayload payload = snapshotFor(world);
        for (ServerPlayerEntity player : world.getPlayers()) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    /**
     * The bounded snapshot one world answers with: for a slime runtime copy, the root-shaped environment
     * snapshot of its live configuration document plus the {@code editor} flag; for every other world
     * the clearing form. This is the one construction boundary both the listeners and the broadcast
     * share, so what a joining player receives and what a configuration write pushes can never diverge.
     * 一个世界应答的有界快照：slime 运行副本取其活动配置文档的根形状环境快照加 {@code editor} 标记；
     * 其余一切世界取清除形态。这是监听器与广播共用的唯一构造边界，因此玩家加入时收到的与配置写入
     * 推送的绝不发散。
     */
    public static MapEnvironmentS2CPayload snapshotFor(ServerWorld world) {
        Identifier worldId = world.getRegistryKey().getValue();
        long revision = currentRevision(worldId);
        NativeSlimeWorld instance = NativeSlimeWorld.find(world);
        if (instance == null) {
            return MapEnvironmentS2CPayload.clearing(worldId, revision);
        }
        NbtCompound snapshot = MapEditEnvironment.snapshot(instance.configDocument());
        // Send the resolved match rule, never the draft or a later publication. Older clients ignore this leaf.
        // 只发送本局确定的规则，不读取草稿或后来发布的版本。旧客户端会忽略此字段。
        if (instance.fallDamageDisabled()) {
            MapRules.set(snapshot, MapRules.Field.DISABLE_FALL_DAMAGE, 1);
        }
        return new MapEnvironmentS2CPayload(worldId, revision, snapshot, instance.editor());
    }
}
