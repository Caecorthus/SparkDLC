package dev.caecorthus.sparkdlc.client.item.lethalmark;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.item.lethalmark.LethalMarksS2CPayload;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.UUID;

/**
 * Next-hit sight on the client: the players the server lists in {@link LethalMarksS2CPayload} (the local player's next
 * hit with the Blade of Justice or the Dream axe would kill them) are outlined through walls, without the instinct key,
 * in {@link #COLOR}. Nothing is decided here and no role is read: the list is the server's, about the local player
 * alone, and an empty list ends every outline. The outline is hidden, as the Seeker's breaker mark is, while the target
 * is a spectator, invisible to the viewer or swallowed, while a trait hides the target from the viewer's instinct,
 * and while the viewer is not playing and alive or is swallowed; the blackout, smoke and other arbiters wrap
 * {@code WatheClient.getInstinctHighlight} from outside, so they still apply.
 *
 * <p><b>Threads.</b> The receiver runs on the render thread and replaces one immutable set; the highlight listener can
 * also run on Entity Culling's thread, so it only reads that volatile snapshot and synced state.</p>
 *
 * 客户端的下一击透视：服务端在 {@link LethalMarksS2CPayload} 中列出的玩家（本地玩家用义之剑或巨幕铁斧再打一下就会杀死他们）会以
 * {@link #COLOR} 隔墙描边，无需本能键。这里不做任何裁定，也不读取职业：名单来自服务端，只关于本地玩家，空名单结束所有描边。与
 * 搜寻者的损坏者标记相同，目标为旁观者、对观察者隐身或被吞噬、特质对观察者的本能隐藏目标，或观察者不在局存活或被吞噬时不显示；
 * 熄灯、烟雾等裁决从外层包装 {@code WatheClient.getInstinctHighlight}，因此仍然生效。
 *
 * <p><b>线程。</b>接收器在渲染线程上运行，整体替换一个不可变集合；高亮监听器也可能在 Entity Culling 的线程上运行，因此只读取
 * 这个 volatile 快照与已同步的状态。</p>
 */
public final class LethalMarkClient {
    /**
     * Crimson, a "lethal" red: no role colour, since the mark is the weapon's and its holder may have any role.
     * 深红色，表示“致命”：不用职业颜色，因为标记属于武器，持有者可以是任何职业。
     */
    public static final int COLOR = 0xDC143C;
    /**
     * With the Seeker's breaker mark: above the 90-level role outlines, below {@code skip()} (100), the Black Raven
     * (101) and suppression (102). / 与搜寻者的损坏者标记相同：高于 90 级职业描边，低于 {@code skip()}（100）、黑羽鸦（101）
     * 与压制（102）。
     */
    public static final int PRIORITY = 95;
    private static volatile Set<UUID> victims = Set.of();
    private static boolean registered;

    private LethalMarkClient() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientPlayNetworking.registerGlobalReceiver(LethalMarksS2CPayload.ID,
                (payload, context) -> victims = Set.copyOf(payload.victims()));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> victims = Set.of());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> victims = Set.of());
        GetInstinctHighlight.EVENT.register(LethalMarkClient::highlight);
    }

    /**
     * The mark's colour for {@code entity}, or null: for the Conscience branch of the trait instinct hook, which answers
     * before Wathe dispatches {@link GetInstinctHighlight} and would otherwise hide this keyless outline.
     * 该实体的标记颜色，或 null：供词条本能钩子的善良分支使用；该分支在 Wathe 派发 {@link GetInstinctHighlight} 之前就给出
     * 结果，否则会把这道免按键描边一并隐藏。
     */
    @Nullable
    public static Integer keylessColor(Entity entity) {
        return highlight(entity) == null ? null : COLOR;
    }

    @Nullable
    private static GetInstinctHighlight.HighlightResult highlight(Entity entity) {
        Set<UUID> marked = victims;
        if (marked.isEmpty() || !(entity instanceof PlayerEntity target) || !marked.contains(target.getUuid())
                || !SparkDlcServerConnection.isConfirmedServer()) {
            return null;
        }
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null || viewer == target || !WatheClient.isPlayerPlayingAndAlive()
                || GameFunctions.isPlayerSpectatingOrCreative(target)
                || target.isInvisible() || target.isInvisibleTo(viewer)
                || NoellesTaotieSeekerBridge.isSwallowed(target) || NoellesTaotieSeekerBridge.isSwallowed(viewer)
                || SparkTraitsApi.isInstinctHidden(viewer, target)) {
            return null;
        }
        return GetInstinctHighlight.HighlightResult.always(COLOR, PRIORITY);
    }
}
