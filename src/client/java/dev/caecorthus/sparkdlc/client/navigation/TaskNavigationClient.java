package dev.caecorthus.sparkdlc.client.navigation;

import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.navigation.TaskNavigationPackets;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

/**
 * Client entry of the task navigation: one key binding, the {@code Snapshot} receiver, the end-of-tick driver and the
 * HUD layer, all owned by this module. The protocol records live on the common side; this module only consumes them.
 * Registered as one line at the end of the client start-up, after every earlier listener.
 * 任务导航的客户端入口：一个按键绑定、{@code Snapshot} 接收器、tick 末尾驱动器与 HUD 层，全部由本模块自己持有。
 * 协议记录定义在通用端，本模块只消费它们。以一行注册在客户端启动流程末尾，位于所有更早的监听器之后。
 *
 * <p>Lifecycle, in short: every connection edge (JOIN, also a bare JOIN through a proxy backend switch; DISCONNECT,
 * also when the user never joined) clears the round token, the local toggle and the remembered route on the client
 * thread, and a cleanup task arriving after a newer play session has started is dropped instead of wiping the new
 * session. A dimension change fires none of the connection edges, so both the tick and the snapshot receiver watch the
 * world object itself: the receiver applies the world edge before it applies the snapshot, so a route that belongs to
 * the world that just loaded is never wiped by the edge that noticed the same change one tick later. Round edges are
 * cheaper still: the server restarts its {@code round} token on a new game or world and answers every JOIN with an OFF
 * handshake, so a stale toggle can never survive into another round even without any packet event.
 * 生命周期简言之：每个连接节点（JOIN，包括代理切换后端时单独的 JOIN；DISCONNECT，包括从未加入成功的情况）都在客户端
 * 线程上清空 round 令牌、本地开关与已记住的路线；迟到于新 play 会话开始之后的清理任务被丢弃，而不会误清新会话。
 * 切换维度不触发任何连接节点，因此 tick 与快照接收器都盯着世界对象本身：接收器先应用世界边缘再应用快照，属于
 * 刚加载世界的路线绝不会被晚一刻发现同一变化的边缘误清。回合边缘更省事：服务端在新对局或新世界重置 {@code round}
 * 令牌，并在每次 JOIN 时以 OFF 握手应答，因此过期的开关即使没有数据包事件也不可能跨局存活。</p>
 */
public final class TaskNavigationClient {
    private static final String KEY_ID = "key.sparkdlc.task_navigation";

    private static KeyBinding toggleKey;
    /** The world object the module last saw; a change means a dimension switch (or a join) the edges did not cover. / 上次见到的世界对象。 */
    private static ClientWorld tickedWorld;

    private TaskNavigationClient() {
    }

    /**
     * Registers the key, the receiver, the connection edges, the tick and the HUD. Called once from the client entry
     * point; receivers are kept per payload id, so nothing here depends on registration order.
     * 注册按键、接收器、连接节点、tick 与 HUD。由客户端入口调用一次；接收器按数据包 id 保存，因此此处不依赖注册顺序。
     */
    public static void register() {
        // Listed under Wathe's own key category (" SPARK 谋杀之谜"), beside the other match keys, not a category of
        // its own. / 放在 Wathe 自己的按键分类（“ SPARK 谋杀之谜”）里，与其他对局按键在一起，不另立分类。
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                KEY_ID,
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_B,
                "category.wathe.keybinds"
        ));
        ClientPlayNetworking.registerGlobalReceiver(TaskNavigationPackets.Snapshot.ID,
                (payload, context) -> {
                    var handler = context.player().networkHandler;
                    context.client().execute(() -> onSnapshot(context.client(), payload, handler));
                });
        // JOIN runs on the client thread before the new world's first tick; a proxy backend switch fires only JOIN,
        // never DISCONNECT, so both edges clear the same way. / JOIN 在客户端线程、新世界第一个 tick 前触发；代理切换
        // 后端只触发 JOIN 而不触发 DISCONNECT，因此两个节点按同样方式清理。
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> resetSession());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                SparkDLCClient.runSessionCleanup(client, handler, TaskNavigationClient::resetSession));
        ClientTickEvents.END_CLIENT_TICK.register(TaskNavigationClient::tick);
        HudRenderCallback.EVENT.register(TaskNavigationHud::render);
        TaskNavigationGoalMarker.register();
    }

    /**
     * A snapshot on the client thread. Two guards before anything is applied: the callback must still belong to the
     * play session it was queued for (a delayed task of an old connection carries its network handler, so a different
     * or missing current handler means the answer is not for this session), and the world edge runs first, so the
     * dimension of the snapshot decides the cleanup order instead of racing the tick's own edge.
     * 客户端线程上的快照。应用之前先过两道闸：该回调必须仍属于它被排队时的 play 会话（旧连接的延迟任务携带其网络
     * 处理器，当前处理器不同或缺失即意味着这份应答不属于本会话）；并且世界边缘先执行，使快照所属维度决定清理顺序，
     * 而不是与 tick 自己的边缘竞争。
     */
    private static void onSnapshot(MinecraftClient client, TaskNavigationPackets.Snapshot payload, Object handler) {
        if (client.player == null || client.world == null || client.getNetworkHandler() != handler) {
            return;
        }
        syncWorldEdge(client);
        Identifier dimension = client.world.getRegistryKey().getValue();
        NavigationSession.accept(payload, dimension);
    }

    /** The per-session drop shared by every edge: toggle, round token, snapshot, projection, particles and HUD caches. / 各节点共用的会话级清理。 */
    private static void resetSession() {
        NavigationSession.resetConnection();
        TaskNavigationParticles.reset();
        TaskNavigationHud.reset();
        TaskNavigationOutlines.reset();
        TaskNavigationGoalMarker.reset();
        tickedWorld = null;
        if (toggleKey != null) {
            toggleKey.setPressed(false);
            while (toggleKey.wasPressed()) {
                // Drain presses queued on the old session so they cannot toggle the new one.
                // 排空旧会话中排队的按键，使其无法切换新会话。
            }
        }
    }

    /**
     * The world edge no packet event covers: a dimension change replaces the world object without firing JOIN. Shared
     * by the tick and the snapshot receiver, so whichever runs first performs the reset and the other finds the edge
     * already taken.
     * 数据包事件覆盖不到的世界边缘：切换维度会替换世界对象而不触发 JOIN。tick 与快照接收器共用此方法，先运行的一方
     * 执行重置，另一方随即发现该边缘已被处理。
     */
    private static void syncWorldEdge(MinecraftClient client) {
        if (client.world == tickedWorld) {
            return;
        }
        boolean hadSession = tickedWorld != null;
        if (hadSession) {
            // A new dimension replaces every entity and invalidates the old route; treat it like a fresh connection.
            // 新维度会替换所有实体并使旧路线失效；按新连接处理。
            resetSession();
        }
        tickedWorld = client.world;
    }

    /**
     * End of every client tick: the world edge first, then the round-end check, then the toggle key, then the
     * projection cache, then the particle emission that reads it.
     * 每个客户端刻末尾：先处理世界边缘，然后检查回合结束，再处理开关按键，再刷新投影缓存，最后由读取它的粒子
     * 生成收尾。
     */
    private static void tick(MinecraftClient client) {
        syncWorldEdge(client);
        watchRoundEnd(client);
        tickToggleKey(client);
        if (client.player != null && client.world != null && NavigationSession.hasSnapshot
                && !NavigationSession.snapshotPath.isEmpty()
                && NavigationSession.snapshotWorld != null
                && NavigationSession.snapshotWorld.equals(client.world.getRegistryKey().getValue())) {
            NavigationSession.refreshProjection(client.player.getPos());
        } else {
            NavigationSession.projectionFresh = false;
        }
        TaskNavigationParticles.tick(client);
    }

    /**
     * The round end as the client sees it: navigation is per round and off by default, so the toggle and the routed
     * view drop when the round leaves ACTIVE — the round token and the request counter stay, because the connection
     * and its handshake do.
     * 客户端视角下的回合结束：导航按回合计算且默认关闭，因此开关与路线表现在回合离开 ACTIVE 时丢弃——round 令牌与
     * 请求计数保留，因为连接及其握手仍然有效。
     */
    private static void watchRoundEnd(MinecraftClient client) {
        if (client.world == null || client.player == null || !NavigationSession.roundKnown) {
            return;
        }
        boolean active = GameWorldComponent.KEY.get(client.world).getGameStatus()
                == GameWorldComponent.GameStatus.ACTIVE;
        if (!active && (NavigationSession.toggleOn || NavigationSession.hasSnapshot)) {
            NavigationSession.clearRouteView();
            NavigationSession.toggleOn = false;
            TaskNavigationParticles.reset();
        }
    }

    /**
     * One press, one explicit toggle packet: the key sends the opposite of the last known state with the next request
     * number, never an implicit "flip" that a doubled press could invert twice. Enabling only happens during ACTIVE
     * and only once the server's handshake supplied the round token; switching off is always possible. Both presses
     * clear the routed view at once — a stale answer can no longer restore it, since the echoed request of anything
     * older is smaller than the press counter this packet just advanced.
     * 一次按下一次显式开关包：按键携下一个请求号发送最近已知状态的取反，绝非隐式的“翻转”——重复按下不会把同一个开关
     * 翻转两次。开启仅在 ACTIVE 期间、且服务端握手已给出 round 令牌后才会发生；关闭随时可行。两种按下都立即清理路线
     * 表现——过期应答再也无法恢复它，因为任何更早应答回显的请求号都小于这次按键刚刚推进的计数。
     */
    private static void tickToggleKey(MinecraftClient client) {
        if (toggleKey == null) {
            return;
        }
        boolean pressed = false;
        while (toggleKey.wasPressed()) {
            pressed = true;
        }
        if (!pressed) {
            return;
        }
        ClientPlayerEntity player = client.player;
        // Keybinds fire only with no screen open; the rest of the gate keeps the feature dark off a confirmed server.
        // 按键只在没有打开界面时触发；其余门槛使此功能在未确认服务端上保持静默。
        if (client.currentScreen != null || player == null || client.world == null || client.getNetworkHandler() == null
                || !SparkDlcServerConnection.isConfirmedServer() || !NavigationSession.roundKnown) {
            return;
        }
        if (!ClientPlayNetworking.canSend(TaskNavigationPackets.Toggle.ID)) {
            return;
        }
        boolean target = !NavigationSession.toggleOn;
        if (target && GameWorldComponent.KEY.get(client.world).getGameStatus()
                != GameWorldComponent.GameStatus.ACTIVE) {
            // Enabling is a per-round feature: outside ACTIVE the press does nothing at all.
            // 开启是按回合的功能：ACTIVE 之外的按下完全不生效。
            return;
        }
        NavigationSession.lastRequest++;
        int request = NavigationSession.lastRequest;
        NavigationSession.toggleOn = target;
        NavigationSession.clearRouteView();
        TaskNavigationParticles.reset();
        ClientPlayNetworking.send(new TaskNavigationPackets.Toggle(target, NavigationSession.round, request));
    }
}
