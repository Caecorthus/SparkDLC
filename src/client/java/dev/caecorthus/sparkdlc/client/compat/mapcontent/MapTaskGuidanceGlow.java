package dev.caecorthus.sparkdlc.client.compat.mapcontent;

import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.client.navigation.TaskNavigationOutlines;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskGuidanceS2CPacket;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/**
 * The client half of the scene-task glow: keeps exactly the newest server-adjudicated target and answers it to the
 * outline pass through the generic provider seam. The client never decides whether a target exists — it mirrors the
 * server's answer, and only the server's — so the lifecycle is small: JOIN, DISCONNECT and a dimension change wipe
 * everything (a fresh connection re-earns its answer from the first update), and inside one connection a strictly
 * increasing sequence drops stale or duplicated packets. A packet for a world the player is not in is dropped as
 * well: the server scopes every answer to the owner's current world, so a mismatch can only be a late packet.
 * 场景任务 glow 的客户端一半：恰好保存服务端裁决的最新目标，并经通用 provider 接缝回答给描边渲染。客户端绝不
 * 决定目标是否存在——它只镜像服务端的答案——因此生命周期很小：JOIN、DISCONNECT 与切换维度清空一切（新连接从
 * 第一个更新包重新获得答案），连接内严格递增的序号丢弃过期或重复的包。玩家不在其中的世界的包同样被丢弃：
 * 服务端把每个答案都限定在拥有者当前的世界，因此不匹配的只可能是迟到的包。
 *
 * <p>There is no client-side staleness timer: the server re-evaluates the answer on its own bounded schedule and
 * sends a clear the tick after the switch closes, the task ends or the point can no longer be proven, so holding the
 * last answer while the connection lives is correct. If the connection dies the session reset wipes the answer with
 * it. / 客户端没有过期计时器：服务端按自己的有界节奏重新评估答案，并在开关关闭、任务结束或点位无法再证实的
 * 下一刻发出清除，因此在连接存续期间持有最后一个答案是正确的。连接中断时，会话重置会把答案一并清除。</p>
 */
public final class MapTaskGuidanceGlow {
    /** The provider id the outline pass knows this source by. / 描边渲染识别此来源的 provider id。 */
    public static final String PROVIDER_ID = "map_task_guidance";
    /** Wathe's lobby gold, the same colour the navigation's own bed silhouette wears. / Wathe 大厅金色。 */
    public static final int GOLD = 0xC5A244;

    private static boolean acceptedAny;
    private static int sequence;
    private static boolean present;
    private static BlockPos pos = BlockPos.ORIGIN;
    private static String kind = "";
    private static Identifier world;
    /** The world object the module last saw; a change means a dimension switch the edges did not cover. / 上次见到的世界对象。 */
    private static ClientWorld seenWorld;
    private static boolean registered;

    /** Immutable view of the latest accepted answer, for tests and audits. / 最新接受答案的不可变视图，供测试与审计。 */
    public record State(boolean accepted, int sequence, boolean present, String kind, BlockPos pos, Identifier world) {
    }

    private MapTaskGuidanceGlow() {
    }

    /**
     * Registers the receiver, the connection edges, the tick watcher and the gold outline provider. Called once from
     * {@link MapContentClient#register()}; the provider registration is idempotent because this method is.
     * 注册接收器、连接节点、tick 守望与金色描边 provider。由 {@link MapContentClient#register()} 调用一次；
     * 该方法幂等，因此 provider 注册也幂等。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientPlayNetworking.registerGlobalReceiver(MapTaskGuidanceS2CPacket.ID,
                (packet, context) -> {
                    var handler = context.player().networkHandler;
                    context.client().execute(() -> accept(context.client(), packet, handler));
                });
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> reset());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                SparkDLCClient.runSessionCleanup(client, handler, MapTaskGuidanceGlow::reset));
        ClientTickEvents.END_CLIENT_TICK.register(MapTaskGuidanceGlow::tick);
        TaskNavigationOutlines.registerExtraTargets(PROVIDER_ID, MapTaskGuidanceGlow::targets, GOLD);
    }

    /**
     * A guidance packet on the client thread, behind the same two guards the navigation snapshot obeys: the callback
     * must still belong to its play session, and the world edge runs first so a late packet of the old dimension
     * lands in an already-cleared store. / 客户端线程上的引导包，在与导航快照相同的两道闸之后：回调必须仍属于其
     * play 会话；世界边缘先执行，使旧维度迟到的包落在已经清空的存储上。
     */
    private static void accept(MinecraftClient client, MapTaskGuidanceS2CPacket packet, Object handler) {
        if (client.player == null || client.world == null || client.getNetworkHandler() != handler) {
            return;
        }
        syncWorldEdge(client);
        if (acceptedAny && packet.sequence() <= sequence) {
            return;
        }
        if (!packet.world().equals(client.world.getRegistryKey().getValue())) {
            return;
        }
        acceptedAny = true;
        sequence = packet.sequence();
        present = packet.present();
        kind = packet.kind();
        pos = packet.pos();
        world = packet.world();
    }

    /** The per-session drop shared by every edge: the answer, the sequence and the world bookkeeping. / 各节点共用的会话级清理。 */
    private static void reset() {
        acceptedAny = false;
        sequence = 0;
        present = false;
        pos = BlockPos.ORIGIN;
        kind = "";
        world = null;
        seenWorld = null;
    }

    /** The world edge no packet event covers: a dimension change replaces the world object without firing JOIN. / 数据包事件覆盖不到的世界边缘。 */
    private static void syncWorldEdge(MinecraftClient client) {
        if (client.world == seenWorld) {
            return;
        }
        if (seenWorld != null) {
            reset();
        }
        seenWorld = client.world;
    }

    private static void tick(MinecraftClient client) {
        syncWorldEdge(client);
    }

    /**
     * What the outline pass draws this frame: the one server-adjudicated target, or nothing. The world identity is
     * re-checked here even though the edges clear it, because the render thread deserves an answer that cannot race
     * a half-applied reset; an unloaded chunk hides the target instead of loading it. / 描边渲染本帧绘制的内容：
     * 唯一的服务端裁决目标，或没有。世界身份在这里再次校验，尽管各边缘会清理它，因为渲染线程应得到一个绝不与
     * 执行到一半的重置竞争的答案；区块未加载时隐藏目标而不是加载它。
     */
    public static List<BlockPos> targets() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!present || client.world == null || world == null
                || !world.equals(client.world.getRegistryKey().getValue()) || !client.world.isChunkLoaded(pos)) {
            return List.of();
        }
        return List.of(pos);
    }

    /** The newest accepted answer as an immutable snapshot; {@code accepted} is false before the first packet. / 最新接受的答案。 */
    public static State state() {
        return new State(acceptedAny, sequence, present, kind, pos, world);
    }
}
