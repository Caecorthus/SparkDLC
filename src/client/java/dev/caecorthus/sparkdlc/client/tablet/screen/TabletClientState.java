package dev.caecorthus.sparkdlc.client.tablet.screen;

import dev.caecorthus.sparkdlc.tablet.net.TabletSnapshot;
import dev.caecorthus.sparkdlc.tablet.TabletChannel;
import dev.caecorthus.sparkdlc.tablet.TabletFeature;
import dev.caecorthus.sparkdlc.tablet.TabletUiSession;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Client mirror of the server-authoritative tablet snapshot plus the local chat draft.
 * 服务端权威平板快照的客户端镜像，以及本地聊天草稿。
 *
 * <p>The draft is bound to the channel it was typed for; a snapshot on a different channel drops it so a police
 * draft can never be sent into the killer or witch network (the server also rejects stale channel wires).
 * 草稿绑定到输入时的频道；收到不同频道的快照即丢弃，避免义警草稿被发进杀手或魔女网络（服务端也会拒绝过期频道）。</p>
 *
 * <p>Door-log unread state is the highest entry id the player has seen in the tablet screen; it drives only the red
 * dot on the Door Monitor tab (no HUD).
 * 房门记录的未读状态是玩家在平板界面中看过的最大条目 id；只用于房门监控标签上的红点（无 HUD 提示）。</p>
 *
 * <p>Unread channels come from the server's per-message notifications ({@code TabletChatNotifyS2CPacket}), so they cover
 * every network the holder belongs to, not just the viewed one; each keeps how many messages arrived unseen. They light
 * the switcher rows, the channel chip, the held-tablet HUD and the held tablet's unread screen, and clear when that
 * channel's chat is on screen (the HUD clears the viewed channel, whose last messages it shows).
 * 未读频道来自服务端的逐条消息通知，因此覆盖持有者所属的每个网络，而不只是当前查看的频道；每个频道记录有多少条消息尚未看到。
 * 它们点亮切换浮层的行、频道胶囊、手持平板 HUD 与手中平板的未读屏幕，并在该频道的聊天显示在屏幕上时清除（HUD 会清除当前频道，
 * 因为它显示了该频道最近的消息）。</p>
 */
public final class TabletClientState {
    private static TabletSnapshot snapshot = TabletSnapshot.empty();
    private static String chatDraft = "";
    private static int chatDraftChannelWire = TabletChannel.NO_CHANNEL_WIRE;
    private static long chatSeenSignature = 0L;
    private static int lastLiveChannelWire = TabletChannel.NO_CHANNEL_WIRE;
    private static int doorLogSeenId;
    // Power-monitor state last seen per row (see powerKey); a row that reads worse than this is unread.
    // 配电监控每一行上次看到的状态（见 powerKey）；比它更糟的行即未读。
    private static final Map<Integer, Integer> powerSeen = new HashMap<>();
    private static long snapshotAppliedAtTick;
    private static @Nullable TabletUiSession.Section resumeSection;
    private static final EnumMap<TabletChannel, Integer> unreadCounts = new EnumMap<>(TabletChannel.class);
    // Client world tick before which this client sends no chat (armed on send, see armChatCooldown).
    // 本客户端在此世界 tick 之前不发送聊天（发送时设置，见 armChatCooldown）。
    private static long localChatCooldownEndTick;

    private TabletClientState() {
    }

    public static TabletSnapshot snapshot() {
        return snapshot;
    }

    /**
     * The client's world time, against which the snapshot's countdown end ticks are read (v10); with no world, every
     * countdown reads as over.
     * 客户端的世界时间，快照中的倒计时结束 tick 以它为准（v10）；没有世界时所有倒计时都视为已结束。
     */
    public static long worldTime() {
        ClientWorld world = MinecraftClient.getInstance().world;
        return world == null ? Long.MAX_VALUE : world.getTime();
    }

    public static void apply(TabletSnapshot nextSnapshot) {
        snapshot = nextSnapshot == null ? TabletSnapshot.empty() : nextSnapshot;
        snapshotAppliedAtTick = clientWorldTime();
        int newestDoorLogId = newestDoorLogId(snapshot);
        // Server entry ids only grow within a session (round resets keep counting), so a smaller newest id means a
        // new server session: start over and treat its entries as unread. Empty/revoked snapshots never reset.
        // 服务端条目 id 在一次会话内只增不减（回合重置也继续计数），newest 变小说明服务端会话已更换：重新开始，
        // 其条目均视为未读。空快照或撤销快照不重置。
        if (newestDoorLogId > 0 && newestDoorLogId < doorLogSeenId) {
            doorLogSeenId = 0;
        }
        // A row that got better lowers its seen state, so getting worse again raises the dot again; rows that are gone
        // (feature lost, new round) are forgotten.
        // 好转的行会降低其已读状态，这样再次变糟时会再次亮起红点；已不存在的行（失去功能、新的一局）被忘掉。
        Map<Integer, Integer> powerNow = powerStates(snapshot);
        powerSeen.keySet().retainAll(powerNow.keySet());
        powerSeen.replaceAll((key, seen) -> Math.min(seen, powerNow.get(key)));
        // Unread marks only survive for networks the holder still belongs to. 未读标记只保留在持有者仍所属的网络上。
        if (!snapshot.localHasTablet()) {
            unreadCounts.clear();
        } else {
            unreadCounts.keySet().retainAll(snapshot.allowedChannels());
        }
        int channelWire = snapshot.channelWire();
        // A different channel's backlog is history, not unread: re-baseline only when a new live channel appears.
        // Revoked (wire 0) snapshots do not re-baseline, so returning to the same channel keeps unseen messages unread.
        // 切换到新的有效频道时，历史消息不算未读，因此重置已读签名；撤销快照（wire 0）不重置，
        // 回到同一频道时未看过的消息仍保持未读。
        if (channelWire != TabletChannel.NO_CHANNEL_WIRE && channelWire != lastLiveChannelWire) {
            chatSeenSignature = chatSignature(snapshot.chat());
            lastLiveChannelWire = channelWire;
        }
        // A revoked/empty snapshot (wire 0) keeps the draft; only a different live channel invalidates it.
        // 撤销或空快照（wire 0）保留草稿；只有切换到另一个有效频道才作废草稿。
        if (channelWire != TabletChannel.NO_CHANNEL_WIRE && channelWire != chatDraftChannelWire) {
            chatDraft = "";
            chatDraftChannelWire = channelWire;
        }
    }

    public static String chatDraft() {
        return chatDraft;
    }

    public static void setChatDraft(String draft) {
        chatDraft = draft == null ? "" : draft;
        if (snapshot.channelWire() != TabletChannel.NO_CHANNEL_WIRE) {
            chatDraftChannelWire = snapshot.channelWire();
        }
    }

    public static void clearChatDraft() {
        chatDraft = "";
    }

    /**
     * Client-only fingerprint of a chat backlog (size + all message texts; sender-agnostic by design); 0 for an
     * empty list. Hashing the whole backlog keeps it changing at the history cap, where the size stays constant.
     * 仅客户端使用的聊天记录指纹（条数 + 全部消息文本；刻意不含发送者）；空列表为 0。
     * 对整个记录取哈希，保证在条数达到上限不再变化时指纹仍会改变。
     * Identity reveals do not count as unread (they change senders, never message texts).
     * 身份揭示不计为未读（只改变发送者，不改变消息文本）。
     */
    public static long chatSignature(List<TabletSnapshot.ChatRow> chat) {
        if (chat == null || chat.isEmpty()) {
            return 0L;
        }
        int h = 1;
        for (TabletSnapshot.ChatRow row : chat) {
            h = 31 * h + Objects.hashCode(row.message());
        }
        return ((long) chat.size() << 32) ^ (h & 0xFFFFFFFFL);
    }

    public static void markChatSeen(long signature) {
        chatSeenSignature = signature;
    }

    public static boolean hasUnreadChat(TabletSnapshot current) {
        if (current == null || current.chat().isEmpty()) {
            return false;
        }
        return chatSignature(current.chat()) != chatSeenSignature;
    }

    /** A message from someone else arrived on {@code channel} while its chat was not on screen. 收到未显示频道的新消息。 */
    public static void markChannelUnread(@Nullable TabletChannel channel) {
        if (channel != null) {
            unreadCounts.merge(channel, 1, (count, one) -> count == Integer.MAX_VALUE ? count : count + one);
        }
    }

    /** That channel's chat is on screen now. 该频道的聊天正显示在屏幕上。 */
    public static void markChannelRead(@Nullable TabletChannel channel) {
        if (channel != null) {
            unreadCounts.remove(channel);
        }
    }

    public static boolean hasUnreadChannel(@Nullable TabletChannel channel) {
        return channel != null && unreadCounts.containsKey(channel);
    }

    /** Messages that arrived on {@code channel} since it was last on screen. 该频道上次显示后收到的消息条数。 */
    public static int unreadCount(@Nullable TabletChannel channel) {
        return channel == null ? 0 : unreadCounts.getOrDefault(channel, 0);
    }

    /** Drives the held tablet's unread screen. 决定手中平板是否显示未读屏幕。 */
    public static boolean hasAnyUnreadChannel() {
        return !unreadCounts.isEmpty();
    }

    /** First unread network other than {@code viewed}, in switcher order (public first). 除当前频道外第一个有未读的网络。 */
    public static @Nullable TabletChannel firstUnreadOtherThan(@Nullable TabletChannel viewed) {
        if (unreadCounts.containsKey(TabletChannel.PUBLIC) && viewed != TabletChannel.PUBLIC) {
            return TabletChannel.PUBLIC;
        }
        for (TabletChannel channel : unreadCounts.keySet()) {
            if (channel != viewed) {
                return channel;
            }
        }
        return null;
    }

    /**
     * World tick before which the local holder may not send chat: the later of the server's deadline (it counts the
     * last message it accepted) and the one this client armed when it last sent, so a second Enter pressed before the
     * server's answer arrives cannot slip through and be dropped.
     * 本地持有者在此世界 tick 之前不能发送聊天：取服务端截止时间（按其最后接受的一条消息计算）与本客户端上次发送时设置的截止时间
     * 中较晚者，使服务端回应到达前的第二次回车不会漏发后被丢弃。
     */
    public static long chatCooldownEndTick() {
        return Math.max(snapshot.chatCooldownEndTick(), localChatCooldownEndTick);
    }

    /** Whole seconds until the local holder may send chat again; 0 when it may now. 距离可再次发送聊天的整秒数；可发送时为 0。 */
    public static int chatCooldownSeconds() {
        return TabletSnapshot.secondsUntil(chatCooldownEndTick(), worldTime());
    }

    /** Called right after this client sent a message. 本客户端刚发送一条消息后调用。 */
    public static void armChatCooldown() {
        int interval = snapshot.chatIntervalTicks();
        localChatCooldownEndTick = interval > 0 ? clientWorldTime() + interval : 0L;
    }

    /**
     * Whole seconds of world time since the current snapshot arrived; extrapolates server countdowns between pushes.
     * World time rather than the wall clock, because an unchanged snapshot is not resent and a frozen world
     * ({@code /tick freeze}) must not keep counting.
     * 当前快照到达后经过的世界时间整秒数，用于在两次推送之间外推服务端倒计时。使用世界时间而不是墙钟，因为未变化的快照
     * 不会重发，而冻结的世界（/tick freeze）不能继续计时。
     */
    public static int secondsSinceSnapshot() {
        return (int) Math.max(0L, (clientWorldTime() - snapshotAppliedAtTick) / 20L);
    }

    private static long clientWorldTime() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client == null ? null : client.world;
        return world == null ? 0L : world.getTime();
    }

    public static int newestDoorLogId(TabletSnapshot current) {
        int newest = 0;
        if (current != null && current.hasFeature(TabletFeature.DOOR_LOG)) {
            for (TabletSnapshot.DoorLogRow row : current.doorLog()) {
                // Rows of a kind this client cannot show never raise the dot. 本客户端无法显示的类型不触发红点。
                if (row.kind() != null) {
                    newest = Math.max(newest, row.id());
                }
            }
        }
        return newest;
    }

    public static boolean hasUnreadDoorLog(TabletSnapshot current) {
        return newestDoorLogId(current) > doorLogSeenId;
    }

    /** Called while the Door Monitor section is on screen. 房门监控分区显示期间调用。 */
    public static void markDoorLogSeen(TabletSnapshot current) {
        doorLogSeenId = Math.max(doorLogSeenId, newestDoorLogId(current));
    }

    /**
     * True when a power-monitor row (a system card or a junction box) reads worse than when the page was last on
     * screen: a box pried open or hacked, the lights out, the engine damaged or further gone.
     * 配电监控的某一行（系统卡片或接线箱）比上次显示该页时更糟时为 true：箱子被撬开或入侵、熄灯、动力受损或进一步恶化。
     */
    public static boolean hasUnreadPower(TabletSnapshot current) {
        for (Map.Entry<Integer, Integer> entry : powerStates(current).entrySet()) {
            if (entry.getValue() > powerSeen.getOrDefault(entry.getKey(), TabletSnapshot.PowerRow.NORMAL)) {
                return true;
            }
        }
        return false;
    }

    /** Called while the power monitor section is on screen. 配电监控分区显示期间调用。 */
    public static void markPowerSeen(TabletSnapshot current) {
        powerSeen.clear();
        powerSeen.putAll(powerStates(current));
    }

    /** State per row, keyed by (card or box, circuit, number); empty without the feature. 每行的状态；无此功能时为空。 */
    private static Map<Integer, Integer> powerStates(TabletSnapshot current) {
        if (current == null || !current.hasFeature(TabletFeature.POWER_MONITOR) || current.power().isEmpty()) {
            return Map.of();
        }
        Map<Integer, Integer> states = new HashMap<>();
        for (TabletSnapshot.PowerRow row : current.power()) {
            states.put((row.index() << 9) | (row.circuitWire() & 0xFF) << 1 | (row.box() ? 1 : 0), row.stateWire());
        }
        return states;
    }

    /**
     * One-shot: the next tablet screen opens on {@code section} (if still visible). Set when a drone link starts, since
     * the pilot client closes the tablet; reopening it after the flight lands back on the drone list.
     * 一次性：下一次打开平板时停在该分区（若仍可见）。在发起无人机连接时设置，因为驾驶客户端会关闭平板；飞行后再打开时回到无人机列表。
     */
    public static void resumeOnNextOpen(TabletUiSession.Section section) {
        resumeSection = section;
    }

    public static @Nullable TabletUiSession.Section consumeResumeSection() {
        TabletUiSession.Section section = resumeSection;
        resumeSection = null;
        return section;
    }

    /**
     * Drops every trace of the previous server/session; called on disconnect.
     * 清除上一个服务器/会话的全部状态；在断开连接时调用。
     */
    public static void reset() {
        snapshot = TabletSnapshot.empty();
        chatDraft = "";
        chatDraftChannelWire = TabletChannel.NO_CHANNEL_WIRE;
        chatSeenSignature = 0L;
        lastLiveChannelWire = TabletChannel.NO_CHANNEL_WIRE;
        doorLogSeenId = 0;
        powerSeen.clear();
        resumeSection = null;
        unreadCounts.clear();
        localChatCooldownEndTick = 0L;
    }
}
