package dev.caecorthus.sparkdlc.client.tablet;

import dev.caecorthus.sparkdlc.client.tablet.screen.TabletClientState;
import dev.caecorthus.sparkdlc.tablet.net.TabletSnapshot;
import dev.caecorthus.sparkdlc.tablet.TabletAccess;
import dev.caecorthus.sparkdlc.tablet.TabletChannel;
import dev.caecorthus.sparkdlc.tablet.TabletShopRules;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * Tablet suspect highlights use Wathe's outline event without requiring the instinct key.
 * 平板嫌疑人高亮使用 Wathe 描边事件，但不要求按下本能键。
 *
 * <p>Tablets never outline channel members: police members identify each other only through the member list of
 * the task-gated police channel ({@link dev.caecorthus.sparkdlc.tablet.TabletChannelRules#joined}), killer and witch
 * viewers fall back to their own
 * instinct/cohort. A killer outline cannot beat NoellesRoles' Undercover masquerade (PRIORITY_HIGH) without also
 * beating every {@code skip()} (also PRIORITY_HIGH), so it would mark exactly the linked partners who are real killers.
 * Only police suspects are highlighted: through walls while this viewer's own track of that suspect is in its reveal
 * window (the Track button of the Suspects page; the suspect row carries the window, so one member's track never
 * outlines anything for another, and there is no passive reveal any more), and in sight when the
 * suspect is also a member row the server sent this viewer (so a viewer who has not joined the police channel never
 * gets that in-sight marker). The snapshot is already redacted server-side, so non-police viewers never receive
 * suspects (a public-channel viewer gets them only while its faction view underneath is police); the channel check here
 * is a second guard. Dead viewers get nothing so Wathe's spectator role colours stay
 * intact.
 * 平板从不描边频道成员：义警成员只能通过做完任务才能进入的义警频道的成员列表互相识别（见 TabletChannelRules.joined），杀手与魔女观看者回到各自的
 * 本能与同伙标记。杀手描边若要压过 NoellesRoles 的卧底伪装（PRIORITY_HIGH）就必然同时压过所有 skip()（同为
 * PRIORITY_HIGH），于是会恰好标出已互认同伴中的真杀手。只高亮义警嫌疑人：此观看者自己对该嫌疑人的追查处于显示窗口内时可穿墙
 * （嫌疑分区的“追查”按钮；窗口随嫌疑人行下发，因此某名成员的追查不会为其他人描边，也不再有被动显示）；在视线内时，仅当该嫌疑人
 * 也是服务端下发给此观看者的成员行（因此尚未进入义警频道的观看者不会得到这种视线内标记）。快照已在服务端裁剪，
 * 非义警观看者收不到嫌疑人（公共频道查看者只有在其下保留的阵营视图为义警时才会收到）；这里的频道判断是第二道防线。死亡观看者不返回结果，以保留 Wathe 旁观者身份颜色。</p>
 */
public final class TabletClientHighlights {
    private static final int SUSPECT_PRIORITY = 80;

    /** Rows of the snapshot below by UUID, rebuilt only when a new snapshot arrives. / 下方快照按 UUID 索引的行，只在收到新快照时重建。 */
    private static TabletSnapshot indexedSnapshot;
    private static Map<UUID, TabletSnapshot.SuspectRow> suspectRows = Map.of();
    private static Set<UUID> connectionIds = Set.of();

    private TabletClientHighlights() {
    }

    public static void register() {
        GetInstinctHighlight.EVENT.register(TabletClientHighlights::highlight);
        // The memo holds plain rows (names, UUIDs); still drop it with the connection. / 备忘只含普通行数据，仍随连接一起丢弃。
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            indexedSnapshot = null;
            suspectRows = Map.of();
            connectionIds = Set.of();
        }));
    }

    private static GetInstinctHighlight.HighlightResult highlight(Entity target) {
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null || !(target instanceof PlayerEntity targetPlayer) || targetPlayer == viewer) {
            return null;
        }
        // Cheapest first: this runs for every rendered entity several times a frame, and only police suspects answer.
        // 最便宜的判断在前：每帧会对每个渲染实体调用多次，而只有义警嫌疑人会作答。
        TabletSnapshot snapshot = TabletClientState.snapshot();
        // The public channel keeps the police view underneath (the server sends suspects only then), so chatting nearby
        // never switches the outlines off. 公共频道之下仍保留义警视图（只有这时服务端才下发嫌疑人），在附近聊天不会关闭描边。
        if (!snapshot.localHasTablet()
                || snapshot.channel() != TabletChannel.POLICE && snapshot.channel() != TabletChannel.PUBLIC) {
            return null;
        }
        index(snapshot);
        UUID targetUuid = targetPlayer.getUuid();
        TabletSnapshot.SuspectRow suspect = suspectRows.get(targetUuid);
        if (suspect == null) {
            return null;
        }
        if (!GameFunctions.isPlayerPlayingAndAlive(viewer) || !TabletAccess.carriesTablet(viewer)) {
            return null;
        }
        if (!GameFunctions.isPlayerPlayingAndAlive(targetPlayer)) {
            return null;
        }
        boolean targetConnected = connectionIds.contains(targetUuid);

        // A tracked suspect is intentional through-wall tablet ESP for the tracker alone: the row holds this viewer's
        // own reveal window, read against the client's world time like every other snapshot countdown.
        // 被追查的嫌疑人只对追查者穿墙显示：该行带有此观看者自己的显示窗口，与其他快照倒计时一样按客户端世界时间读取。
        if (suspect.trackRevealing(TabletClientState.worldTime())) {
            return GetInstinctHighlight.HighlightResult.always(
                    TabletShopRules.SUSPECT_HIGHLIGHT_COLOR,
                    SUSPECT_PRIORITY
            );
        }
        // Member rows exist only for identities this viewer may see, so a locked police viewer never matches here.
        // The line-of-sight raycast runs last, only for a suspect that is also a member row.
        // 成员行只包含此观看者可见的身份，因此身份尚未解锁的义警观看者不会命中此分支。视线射线检测放在最后，
        // 只对同时也是成员行的嫌疑人执行。
        if (targetConnected) {
            return viewer.canSee(targetPlayer)
                    ? GetInstinctHighlight.HighlightResult.always(
                            TabletShopRules.SUSPECT_HIGHLIGHT_COLOR,
                            SUSPECT_PRIORITY
                    )
                    : null;
        }
        return null;
    }

    private static void index(TabletSnapshot snapshot) {
        if (snapshot == indexedSnapshot) {
            return;
        }
        indexedSnapshot = snapshot;
        Map<UUID, TabletSnapshot.SuspectRow> rows = new HashMap<>(snapshot.suspects().size() * 2);
        for (TabletSnapshot.SuspectRow row : snapshot.suspects()) {
            rows.put(row.uuid(), row);
        }
        suspectRows = rows;
        connectionIds = uuids(snapshot.connections().stream().filter(row -> !row.isAnonymousAlias()).toList(),
                TabletSnapshot.PlayerRow::uuid);
    }

    private static <T> Set<UUID> uuids(List<T> rows, Function<T, UUID> uuid) {
        Set<UUID> ids = new HashSet<>(rows.size() * 2);
        for (T row : rows) {
            ids.add(uuid.apply(row));
        }
        return ids;
    }
}
