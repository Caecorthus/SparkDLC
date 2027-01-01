package dev.caecorthus.sparkdlc.client.lonewalker;

import dev.caecorthus.sparkdlc.role.neutral.lonewalker.RefugeeComponent;
import dev.doctor4t.wathe.api.event.CanTargetBody;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The client half of a Lone Walker Moment's watchers (owner 2026-12-11): a player killed during the Moment watches
 * through the Lone Walker's eyes until the rewind brings them back (the server holds the camera,
 * {@code LoneWalkerMomentManager#tickWatchers}), and until then sees nothing a ghost could carry back: no instinct at
 * all ({@code LoneWalkerWatcherInstinctMixin}) and no vanilla spectator outlines
 * ({@code LoneWalkerWatcherOutlineMixin}). Other players look like Steve and their bodies are hidden.
 * Vanilla Glowing stays: the Lone Walker's own glow is no scouting.
 * <p>Read from the synced {@link RefugeeComponent} alone, and asked from the client thread and from others (the
 * outline check also runs on Entity Culling's thread): the component keeps its watchers as one immutable set swapped
 * in whole.
 * 孤行者时刻观看者的客户端部分（所有者 2026-12-11）：在时刻中被杀的玩家在回溯把他们带回来之前，只能通过孤行者的眼睛观看（镜头由服务端
 * 固定，{@code LoneWalkerMomentManager#tickWatchers}），并且在此之前看不到任何灵魂可以带回去的东西：完全没有本能
 * （{@code LoneWalkerWatcherInstinctMixin}），也没有原版的旁观者高亮（{@code LoneWalkerWatcherOutlineMixin}）。
 * 其他玩家统一显示为史蒂夫，他们的尸体不可见。原版发光保留：
 * 孤行者自身的发光不算侦察。
 * 只读取同步的 {@link RefugeeComponent}，会被客户端线程和其他线程询问（描边判定也在 Entity Culling 的线程上运行）：组件把观看者保存为
 * 一个整体替换的不可变集合。
 */
public final class LoneWalkerWatcherClient {
    private LoneWalkerWatcherClient() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (blocksChat(client.currentScreen)) {
                client.setScreen(null);
            }
        });
        // Wathe and the trait HUD raycast separately from rendering. Leave the integrated server's checks alone.
        // Wathe 和词条 HUD 会单独投射射线检查尸体。内置服务端的判定不变。
        CanTargetBody.EVENT.register((viewer, body) ->
                !body.getWorld().isClient || !hidesSkinAndBody(body.getPlayerUuid()));
    }

    public static boolean blocksChat(@Nullable Screen screen) {
        if (!(screen instanceof ChatScreen)) {
            return false;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        return client.world != null && (isLocalWatcher() || RefugeeComponent.get(client.world).blocksLocalChat());
    }

    /** Whether the local player is a watcher of a running Moment. / 本地玩家是否是当前时刻的观看者。 */
    public static boolean isLocalWatcher() {
        return RefugeeComponent.isWatcher(MinecraftClient.getInstance().player);
    }

    /** The viewer is the local player even when the camera follows the Lone Walker. / 镜头跟随孤行者时，观察者仍是本地玩家。 */
    public static boolean hidesSkinAndBody(@Nullable UUID owner) {
        return RefugeeComponent.hidesSkinAndBody(MinecraftClient.getInstance().player, owner);
    }
}
