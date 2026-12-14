package dev.caecorthus.sparkdlc.tablet;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.civilian.attendant.DoorLog;
import dev.caecorthus.sparkdlc.tablet.TabletChannel;
import dev.caecorthus.sparkdlc.tablet.TabletChannelRules;
import dev.caecorthus.sparkdlc.tablet.TabletLinkRules;
import dev.caecorthus.sparkdlc.tablet.TabletPublicRules;
import dev.caecorthus.sparkdlc.tablet.TabletRules;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;

/**
 * Server-owned tablet network state; clients receive filtered snapshots through custom packets.
 * 服务端持有的平板网络状态；客户端通过专用网络包接收过滤后的快照。
 *
 * <p>NBT: {@code ChatHistory} keeps its legacy entry shape and holds police chat only, so pre-channel saves load as
 * police chat and older builds never read killer/witch chat. {@code ChannelChatHistory} holds the other channels.
 * NBT：ChatHistory 保持旧条目结构且只存义警聊天，旧存档按义警读取，旧版本也读不到杀手/魔女聊天；其余频道存于 ChannelChatHistory。</p>
 *
 * <p>The team channel ({@link TabletChannel#isTeamScoped()}) has no shared log: it keeps one log per team fight team
 * ({@link #teamChatHistory}), in memory only, so nothing of it is ever written to or read from NBT.
 * 团队频道没有共享记录：它按团队战队伍各存一份记录（见 teamChatHistory），仅在内存中，因此不会写入或读出任何 NBT。</p>
 */
public final class TabletWorldComponent implements AutoSyncedComponent {
    public static final ComponentKey<TabletWorldComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("tablet_world"),
            TabletWorldComponent.class
    );

    private final World world;
    private final EnumMap<TabletChannel, ArrayDeque<ChatMessage>> chatHistories = new EnumMap<>(TabletChannel.class);
    // Team channel: one chat log per team fight team, keyed by the team number (from 1), so a team never reads another
    // team's messages. Round-scoped and in-memory only (never NBT), like the team fight round itself.
    // 团队频道：按团队战队伍编号（从 1 起）各存一份聊天记录，任何队伍都读不到其他队伍的消息。仅本局内存状态（绝不写入 NBT），
    // 与团队战对局本身一样。
    private final HashMap<Integer, ArrayDeque<ChatMessage>> teamChatHistories = new HashMap<>();
    private final Map<UUID, ArrayDeque<PrivateNotice>> privateNotices = new HashMap<>();
    private final LinkedHashSet<UUID> suspects = new LinkedHashSet<>();
    private final LinkedHashMap<UUID, LinkedHashSet<UUID>> removalApprovals = new LinkedHashMap<>();
    private final LinkedHashMap<UUID, Integer> meetingCalls = new LinkedHashMap<>();
    private @Nullable Meeting meeting;
    private long meetingCooldownEndTick;
    private int emergencyMeetingChances = TabletRules.DEFAULT_EMERGENCY_MEETING_CHANCES;
    private int meetingDurationTicks = TabletRules.DEFAULT_MEETING_DURATION_TICKS;
    private int chatIntervalTicks = TabletRules.DEFAULT_CHAT_INTERVAL_TICKS;
    // World tick of each holder's last accepted chat message: round-scoped and in-memory only (never NBT).
    // 每名持有者上一条被接受的聊天消息的世界 tick：仅本局内存状态（绝不写入 NBT）。
    private final HashMap<UUID, Long> lastChatTicks = new HashMap<>();
    // Round-scoped and in-memory only (never NBT): a restart simply re-derives channels from live identity.
    // 仅本局内存状态（绝不写入 NBT）：重启后直接按实时身份重新推导频道。
    private final HashMap<UUID, TabletChannel> selectedChannels = new HashMap<>();
    private final HashMap<UUID, Long> channelSwitchTicks = new HashMap<>();
    private final HashMap<UUID, EnumSet<TabletChannel>> frozenAllowedChannels = new HashMap<>();
    // Faction network each holder last viewed, so a detour through the public channel never dodges the switch cooldown.
    // 每名持有者最后查看的阵营网络，使经公共频道绕行无法躲开切换冷却。
    private final HashMap<UUID, TabletChannel> lastFactionChannels = new HashMap<>();
    // Public proximity channel: one inbox per receiver (each got its own copy, garbled by its own distance). Round-scoped
    // and in-memory only (never NBT): a restart simply starts the public channel empty.
    // 公共近距离频道：每名接收者一个收件箱（各自按自己的距离收到一份可能带噪声的副本）。仅本局内存状态（绝不写入 NBT），
    // 重启后公共频道直接清空。
    private final HashMap<UUID, ArrayDeque<PublicMessage>> publicInboxes = new HashMap<>();
    private final HashMap<UUID, Long> snapshotRequestTicks = new HashMap<>();
    // Action rate gate (TabletRules#acceptAction): round-scoped and in-memory only (never NBT).
    // 操作限流闸门（TabletRules#acceptAction）：仅本局内存状态（绝不写入 NBT）。
    private final HashMap<UUID, Long> actionBudgetTicks = new HashMap<>();
    private final LinkedHashSet<UUID> syncedViewers = new LinkedHashSet<>();
    // Identity links and pending requests are round-scoped and never persisted: a restart fails closed to "???".
    // 身份互认与待处理请求仅限本局且绝不持久化：重启后安全回退为“???”。
    private final HashMap<UUID, HashSet<UUID>> identityLinks = new HashMap<>();
    private final LinkedHashMap<LinkKey, LinkRequest> linkRequests = new LinkedHashMap<>();
    private final HashMap<UUID, LastLinkGesture> lastLinkGestures = new HashMap<>();
    // Tasks completed this round per player (police identity unlock): in-memory only, a restart fails closed to locked.
    // 本局每名玩家已完成的任务数（用于解锁义警身份）：仅内存保存，重启后安全回退为未解锁。
    private final HashMap<UUID, Integer> completedTasks = new HashMap<>();
    // Suspect tracking, one record per (tracker, suspect) pair: round-scoped and in-memory only (never NBT); after a
    // restart every pair may simply track again. A record is kept until the round is cleared (its ticks are absolute,
    // so an ended one changes no snapshot) and is replaced by that pair's next track.
    // 嫌疑人追查，每个（追查者，嫌疑人）组合一条记录：仅本局内存状态（绝不写入 NBT）；重启后每个组合都可以重新追查。记录保留到
    // 清局（其 tick 为绝对值，已结束的记录不会改变快照），并被该组合的下一次追查覆盖。
    private final HashMap<TrackKey, SuspectTrack> suspectTracks = new HashMap<>();
    // Players whose free tablet grant is settled this round (granted, or already holding one): round-scoped and
    // in-memory only (never NBT); a restart only re-checks alive eligible players, who are granted one if they hold none.
    // 本局已结算免费平板发放的玩家（已发放或本就持有）：仅本局内存状态（绝不写入 NBT）；重启后只会重新检查存活且有资格的玩家，
    // 身上没有平板者才补发。
    private final HashSet<UUID> tabletGrantSettled = new HashSet<>();
    // Grant chat lines each player has already been shown this round, so a mid-round faction or feature change
    // explains only what is new. Round-scoped and in-memory only (never NBT).
    // 本局每名玩家已看过的平板发放提示，局中阵营或功能变化时只解释新增的部分。仅本局内存状态（绝不写入 NBT）。
    private final HashMap<UUID, HashSet<String>> tabletGrantLinesShown = new HashMap<>();
    // Attendant door log: round-scoped and in-memory only (never NBT), shared by every door-log viewer of this world.
    // 乘务员房门记录：仅本局内存状态（绝不写入 NBT），由本世界所有房门监控查看者共享。
    private final DoorLog doorLog = new DoorLog();

    public TabletWorldComponent(World world) {
        this.world = world;
    }

    public List<ChatMessage> chatHistory(@Nullable TabletChannel channel) {
        ArrayDeque<ChatMessage> history = channel == null ? null : chatHistories.get(channel);
        return history == null ? List.of() : List.copyOf(history);
    }

    public void addChatMessage(TabletChannel channel, UUID senderUuid, String senderName, String message, long timeMillis) {
        if (channel.isTeamScoped()) {
            // No shared log for the team channel: a message there belongs to one team (addTeamChatMessage).
            // 团队频道没有共享记录：其消息只属于某一支队伍（见 addTeamChatMessage）。
            return;
        }
        appendCapped(
                chatHistories.computeIfAbsent(channel, ignored -> new ArrayDeque<>()),
                new ChatMessage(senderUuid, senderName, message, timeMillis)
        );
    }

    /**
     * The team channel's log of one team fight team; empty for team 0 (no team), so a holder without a team reads
     * nothing.
     * 团队频道中某支团队战队伍的记录；队伍 0（无队伍）为空，因此没有队伍的持有者读不到任何内容。
     */
    public List<ChatMessage> teamChatHistory(int team) {
        ArrayDeque<ChatMessage> history = team <= 0 ? null : teamChatHistories.get(team);
        return history == null ? List.of() : List.copyOf(history);
    }

    /** Appends to the log of {@code team} only; ignored for team 0. / 只追加到该队伍的记录；队伍 0 时忽略。 */
    public void addTeamChatMessage(int team, UUID senderUuid, String senderName, String message, long timeMillis) {
        if (team <= 0) {
            return;
        }
        appendCapped(
                teamChatHistories.computeIfAbsent(team, ignored -> new ArrayDeque<>()),
                new ChatMessage(senderUuid, senderName, message, timeMillis)
        );
    }

    List<PrivateNotice> privateNotices(UUID recipient, TabletChannel channel) {
        var inbox = privateNotices.get(recipient);
        return inbox == null ? List.of() : inbox.stream().filter(notice -> notice.channel() == channel).toList();
    }

    void addPrivateNotice(UUID recipient, PrivateNotice notice) {
        var inbox = privateNotices.computeIfAbsent(recipient, ignored -> new ArrayDeque<>());
        inbox.addLast(notice);
        while (inbox.size() > TabletChannelRules.CHAT_HISTORY_LIMIT) {
            inbox.removeFirst();
        }
    }

    record PrivateNotice(TabletChannel channel, net.minecraft.text.Text message, long timeMillis) {}

    public List<PublicMessage> publicInbox(UUID receiverUuid) {
        ArrayDeque<PublicMessage> inbox = publicInboxes.get(receiverUuid);
        return inbox == null ? List.of() : List.copyOf(inbox);
    }

    public void deliverPublicMessage(UUID receiverUuid, PublicMessage message) {
        ArrayDeque<PublicMessage> inbox = publicInboxes.computeIfAbsent(receiverUuid, ignored -> new ArrayDeque<>());
        inbox.addLast(message);
        while (inbox.size() > TabletChannelRules.CHAT_HISTORY_LIMIT) {
            inbox.removeFirst();
        }
    }

    public @Nullable TabletChannel lastFactionChannel(UUID playerUuid) {
        return lastFactionChannels.get(playerUuid);
    }

    public void setLastFactionChannel(UUID playerUuid, @Nullable TabletChannel channel) {
        if (channel == null || !channel.isFaction()) {
            return;
        }
        lastFactionChannels.put(playerUuid, channel);
    }

    public @Nullable TabletChannel selectedChannel(UUID playerUuid) {
        return selectedChannels.get(playerUuid);
    }

    public void setSelectedChannel(UUID playerUuid, @Nullable TabletChannel channel) {
        if (channel == null) {
            selectedChannels.remove(playerUuid);
        } else {
            selectedChannels.put(playerUuid, channel);
        }
    }

    public int channelSwitchCooldownTicks(UUID playerUuid, long currentTick) {
        Long lastSwitch = channelSwitchTicks.get(playerUuid);
        if (lastSwitch == null) {
            return 0;
        }
        long remaining = lastSwitch + TabletChannelRules.SWITCH_COOLDOWN_TICKS - currentTick;
        return (int) Math.max(0, Math.min(TabletChannelRules.SWITCH_COOLDOWN_TICKS, remaining));
    }

    public void recordChannelSwitch(UUID playerUuid, long currentTick) {
        channelSwitchTicks.put(playerUuid, currentTick);
    }

    /**
     * Last allowed set seen while the holder was alive. Traits are cleared at death, so dead holders must
     * read this instead of re-deriving (a dead Impostor would otherwise lose both networks).
     * 持有者存活时最后一次的允许频道。天赋会在死亡时被清除，死亡持有者必须读取此值而非重新推导。
     */
    public @Nullable EnumSet<TabletChannel> frozenAllowedChannels(UUID playerUuid) {
        EnumSet<TabletChannel> frozen = frozenAllowedChannels.get(playerUuid);
        return frozen == null ? null : EnumSet.copyOf(frozen);
    }

    public void freezeAllowedChannels(UUID playerUuid, EnumSet<TabletChannel> allowed) {
        frozenAllowedChannels.put(playerUuid, EnumSet.copyOf(allowed));
    }

    /** Accepts at most one snapshot reply per interval per player. / 每名玩家每个间隔最多响应一次快照请求。 */
    public boolean tryAcceptSnapshotRequest(UUID playerUuid, long currentTick, int intervalTicks) {
        Long last = snapshotRequestTicks.get(playerUuid);
        if (last != null && currentTick >= last && currentTick - last < intervalTicks) {
            return false;
        }
        snapshotRequestTicks.put(playerUuid, currentTick);
        return true;
    }

    /** Spends one state-changing action from the player's budget; false when it is overdrawn. / 从玩家预算中扣除一次改变状态的操作；预算透支时返回 false。 */
    public boolean tryAcceptAction(UUID playerUuid, long currentTick) {
        OptionalLong next = TabletRules.acceptAction(actionBudgetTicks.getOrDefault(playerUuid, Long.MIN_VALUE), currentTick);
        if (next.isEmpty()) {
            return false;
        }
        actionBudgetTicks.put(playerUuid, next.getAsLong());
        return true;
    }

    /**
     * Players that currently hold a non-empty client snapshot; the sync pass sends them an empty one on revoke.
     * 当前持有非空客户端快照的玩家；同步轮次会在其失去访问时发送空快照。
     */
    public Set<UUID> syncedViewers() {
        return Set.copyOf(syncedViewers);
    }

    public void markSyncedViewer(UUID playerUuid) {
        syncedViewers.add(playerUuid);
    }

    public void forgetSyncedViewer(UUID playerUuid) {
        syncedViewers.remove(playerUuid);
    }

    public Set<UUID> identityLinks(UUID player) {
        HashSet<UUID> links = identityLinks.get(player);
        return links == null ? Set.of() : Set.copyOf(links);
    }

    public boolean isLinked(UUID a, UUID b) {
        HashSet<UUID> links = identityLinks.get(a);
        return links != null && links.contains(b);
    }

    /** Symmetric and pairwise only; never transitive. / 仅成对且对称，绝不传递。 */
    public void link(UUID a, UUID b) {
        if (a == null || b == null || a.equals(b)) {
            return;
        }
        identityLinks.computeIfAbsent(a, ignored -> new HashSet<>()).add(b);
        identityLinks.computeIfAbsent(b, ignored -> new HashSet<>()).add(a);
    }

    public @Nullable LinkRequest linkRequest(UUID from, UUID to) {
        return linkRequests.get(new LinkKey(from, to));
    }

    public void putLinkRequest(LinkRequest request) {
        if (request != null) {
            linkRequests.put(new LinkKey(request.from(), request.to()), request);
        }
    }

    public void removeLinkRequest(UUID from, UUID to) {
        linkRequests.remove(new LinkKey(from, to));
    }

    public boolean hasLinkRequests() {
        return !linkRequests.isEmpty();
    }

    /** All stored requests, expired ones included; the caller prunes. / 所有已存请求（含已过期），由调用方清理。 */
    public List<LinkRequest> linkRequests() {
        return List.copyOf(linkRequests.values());
    }

    /**
     * Stores the actor's latest link gesture and reports whether it repeats the previous one (held use key).
     * 记录发起者最近一次互认操作，并返回其是否为上一次操作的重复触发（按住使用键）。
     */
    public boolean recordLinkGesture(UUID actor, UUID target, long now) {
        LastLinkGesture previous = lastLinkGestures.put(actor, new LastLinkGesture(target, now));
        return previous != null && TabletLinkRules.isHeldRepeat(previous.target(), previous.tick(), target, now);
    }

    public int completedTasks(UUID playerUuid) {
        return completedTasks.getOrDefault(playerUuid, 0);
    }

    /** Counts one completed task and returns the new round total. / 计入一次完成的任务并返回本局新的总数。 */
    public int recordCompletedTask(UUID playerUuid) {
        return completedTasks.merge(playerUuid, 1, Integer::sum);
    }

    public Set<UUID> suspects() {
        return Collections.unmodifiableSet(suspects);
    }

    public boolean isSuspect(UUID uuid) {
        return suspects.contains(uuid);
    }

    public boolean addSuspect(UUID uuid) {
        if (uuid == null) {
            return false;
        }
        return suspects.add(uuid);
    }

    public boolean removeSuspect(UUID uuid) {
        boolean removed = suspects.remove(uuid);
        removalApprovals.remove(uuid);
        return removed;
    }

    public Set<UUID> removalApprovals(UUID suspectUuid) {
        return Collections.unmodifiableSet(removalApprovals.getOrDefault(suspectUuid, new LinkedHashSet<>()));
    }

    public void setRemovalApproval(UUID suspectUuid, UUID voterUuid, boolean approved) {
        if (!suspects.contains(suspectUuid)) {
            return;
        }
        LinkedHashSet<UUID> approvals = removalApprovals.computeIfAbsent(suspectUuid, ignored -> new LinkedHashSet<>());
        if (approved) {
            approvals.add(voterUuid);
        } else {
            approvals.remove(voterUuid);
        }
        if (approvals.isEmpty()) {
            removalApprovals.remove(suspectUuid);
        }
    }

    /**
     * This tracker's latest track of that suspect this round, {@link SuspectTrack#NONE} when there is none. Other
     * trackers and other suspects never show through it.
     * 该追查者本局对该嫌疑人最近一次追查，没有时为 SuspectTrack.NONE。其他追查者与其他嫌疑人的记录不会由此读出。
     */
    public SuspectTrack suspectTrack(UUID trackerUuid, UUID suspectUuid) {
        return suspectTracks.getOrDefault(new TrackKey(trackerUuid, suspectUuid), SuspectTrack.NONE);
    }

    /** Ticks until this pair may track again; 0 when it may now. / 该组合距离可再次追查的 tick 数；可追查时为 0。 */
    public int suspectTrackCooldownTicks(UUID trackerUuid, UUID suspectUuid, long currentTick) {
        long remaining = suspectTrack(trackerUuid, suspectUuid).cooldownEndTick() - currentTick;
        return (int) Math.max(0, Math.min(TabletRules.SUSPECT_TRACK_COOLDOWN_TICKS, remaining));
    }

    /**
     * Starts this pair's track at {@code currentTick} (the click): reveal window and cooldown both count from it.
     * 在 currentTick（点击时刻）开始该组合的追查：显示窗口与冷却都从这一刻起算。
     */
    public SuspectTrack startSuspectTrack(UUID trackerUuid, UUID suspectUuid, long currentTick) {
        SuspectTrack track = SuspectTrack.startedAt(currentTick);
        suspectTracks.put(new TrackKey(trackerUuid, suspectUuid), track);
        return track;
    }

    public void pruneRemovalApprovals(Set<UUID> electorate) {
        removalApprovals.values().forEach(approvals -> approvals.removeIf(voter -> !electorate.contains(voter)));
        removalApprovals.entrySet().removeIf(entry -> entry.getValue().isEmpty() || !suspects.contains(entry.getKey()));
    }

    public boolean hasActiveMeeting() {
        return meeting != null;
    }

    public @Nullable Meeting meeting() {
        return meeting;
    }

    public int emergencyMeetingChances() {
        return emergencyMeetingChances;
    }

    public void setEmergencyMeetingChances(int chances) {
        emergencyMeetingChances = Math.max(0, chances);
    }

    public int meetingDurationTicks() {
        return meetingDurationTicks;
    }

    public void setMeetingDurationTicks(int ticks) {
        meetingDurationTicks = Math.max(1, ticks);
    }

    public int chatIntervalTicks() {
        return chatIntervalTicks;
    }

    public void setChatIntervalTicks(int ticks) {
        chatIntervalTicks = Math.max(0, ticks);
    }

    /**
     * Takes the three admin settings (meeting chances, vote time, chat interval) of {@code lobby}: they are
     * server-wide, and a match copy would otherwise start with the values of its map's template.
     * 取用 {@code lobby} 的三项管理员设置（会议次数、投票时间、聊天间隔）：它们全服生效，否则对局副本开局时用的是其地图模板里的值。
     */
    public void copyAdminSettingsFrom(TabletWorldComponent lobby) {
        emergencyMeetingChances = lobby.emergencyMeetingChances;
        meetingDurationTicks = lobby.meetingDurationTicks;
        chatIntervalTicks = lobby.chatIntervalTicks;
    }

    /** See {@link TabletRules#chatCooldownTicks}. / 见 TabletRules#chatCooldownTicks。 */
    public int chatCooldownTicks(UUID playerUuid, long currentTick) {
        return TabletRules.chatCooldownTicks(lastChatTicks.getOrDefault(playerUuid, Long.MIN_VALUE), chatIntervalTicks,
                currentTick);
    }

    public void recordChatSent(UUID playerUuid, long currentTick) {
        lastChatTicks.put(playerUuid, currentTick);
    }

    public int usedMeetingCalls(UUID playerUuid) {
        return meetingCalls.getOrDefault(playerUuid, 0);
    }

    public int remainingMeetingCalls(UUID playerUuid) {
        return Math.max(0, emergencyMeetingChances - usedMeetingCalls(playerUuid));
    }

    public boolean canCallMeeting(UUID playerUuid) {
        return remainingMeetingCalls(playerUuid) > 0;
    }

    public void recordMeetingCall(UUID playerUuid) {
        meetingCalls.merge(playerUuid, 1, Integer::sum);
    }

    public void startMeeting(UUID caller) {
        meeting = new Meeting(meetingDurationTicks, caller);
    }

    public void clearMeeting() {
        meeting = null;
    }

    public void startMeetingCooldown(long currentTick) {
        meetingCooldownEndTick = currentTick + TabletRules.MEETING_COOLDOWN_TICKS;
    }

    public int meetingCooldownTicks(long currentTick) {
        return (int) Math.max(0, meetingCooldownEndTick - currentTick);
    }

    /** See {@code TabletShopService#tick}. / 见 TabletShopService#tick。 */
    public boolean isTabletGrantSettled(UUID playerUuid) {
        return tabletGrantSettled.contains(playerUuid);
    }

    public void markTabletGrantSettled(UUID playerUuid) {
        if (playerUuid != null) {
            tabletGrantSettled.add(playerUuid);
        }
    }

    /**
     * Records {@code keys} as shown and returns those that were not, in order.
     * 把 keys 记为已显示，并按顺序返回其中此前未显示过的条目。
     */
    public List<String> markGrantLinesShown(UUID playerUuid, List<String> keys) {
        HashSet<String> shown = tabletGrantLinesShown.computeIfAbsent(playerUuid, ignored -> new HashSet<>());
        List<String> fresh = new ArrayList<>(keys.size());
        for (String key : keys) {
            if (shown.add(key)) {
                fresh.add(key);
            }
        }
        return fresh;
    }

    public DoorLog doorLog() {
        return doorLog;
    }

    public void clearRoundState() {
        chatHistories.clear();
        teamChatHistories.clear();
        privateNotices.clear();
        suspects.clear();
        removalApprovals.clear();
        meetingCalls.clear();
        meeting = null;
        meetingCooldownEndTick = 0;
        selectedChannels.clear();
        channelSwitchTicks.clear();
        frozenAllowedChannels.clear();
        lastFactionChannels.clear();
        publicInboxes.clear();
        snapshotRequestTicks.clear();
        actionBudgetTicks.clear();
        lastChatTicks.clear();
        identityLinks.clear();
        linkRequests.clear();
        lastLinkGestures.clear();
        completedTasks.clear();
        suspectTracks.clear();
        tabletGrantSettled.clear();
        tabletGrantLinesShown.clear();
        doorLog.clear();
        // syncedViewers is kept on purpose: the sync pass after a round clear must still revoke stale snapshots.
        // 有意保留 syncedViewers：清局后的同步轮次仍需向其撤销过期快照。
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity player) {
        return false;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        ArrayDeque<ChatMessage> policeChat = chatHistories.get(TabletChannel.POLICE);
        if (policeChat != null && !policeChat.isEmpty()) {
            tag.put("ChatHistory", chatMessagesToNbt(policeChat));
        }
        NbtList channelChats = new NbtList();
        for (Map.Entry<TabletChannel, ArrayDeque<ChatMessage>> entry : chatHistories.entrySet()) {
            if (entry.getKey() == TabletChannel.POLICE || entry.getValue().isEmpty()) {
                continue;
            }
            NbtCompound channelTag = new NbtCompound();
            channelTag.putString("Channel", entry.getKey().id());
            channelTag.put("Messages", chatMessagesToNbt(entry.getValue()));
            channelChats.add(channelTag);
        }
        if (!channelChats.isEmpty()) {
            tag.put("ChannelChatHistory", channelChats);
        }

        if (!suspects.isEmpty()) {
            NbtList suspectTags = new NbtList();
            for (UUID suspect : suspects) {
                NbtCompound suspectTag = new NbtCompound();
                suspectTag.putUuid("Uuid", suspect);
                suspectTags.add(suspectTag);
            }
            tag.put("Suspects", suspectTags);
        }

        if (!removalApprovals.isEmpty()) {
            NbtList approvalsTags = new NbtList();
            for (Map.Entry<UUID, LinkedHashSet<UUID>> entry : removalApprovals.entrySet()) {
                NbtCompound approvalTag = new NbtCompound();
                approvalTag.putUuid("Suspect", entry.getKey());
                NbtList voters = new NbtList();
                for (UUID voter : entry.getValue()) {
                    NbtCompound voterTag = new NbtCompound();
                    voterTag.putUuid("Uuid", voter);
                    voters.add(voterTag);
                }
                approvalTag.put("Voters", voters);
                approvalsTags.add(approvalTag);
            }
            tag.put("RemovalApprovals", approvalsTags);
        }

        if (meeting != null) {
            tag.put("Meeting", meeting.toNbt());
        }
        if (meetingCooldownEndTick > 0) {
            tag.putLong("MeetingCooldownEndTick", meetingCooldownEndTick);
        }
        tag.putInt("EmergencyMeetingChances", emergencyMeetingChances);
        tag.putInt("MeetingDurationTicks", meetingDurationTicks);
        tag.putInt("ChatIntervalTicks", chatIntervalTicks);

        if (!meetingCalls.isEmpty()) {
            NbtList callTags = new NbtList();
            for (Map.Entry<UUID, Integer> entry : meetingCalls.entrySet()) {
                NbtCompound callTag = new NbtCompound();
                callTag.putUuid("Uuid", entry.getKey());
                callTag.putInt("Count", entry.getValue());
                callTags.add(callTag);
            }
            tag.put("MeetingCalls", callTags);
        }
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        chatHistories.clear();
        // Legacy and current police chat share this key. / 旧版与当前的义警聊天共用此键。
        readChatMessages(tag.getList("ChatHistory", NbtElement.COMPOUND_TYPE), TabletChannel.POLICE);
        NbtList channelChats = tag.getList("ChannelChatHistory", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < channelChats.size(); i++) {
            NbtCompound channelTag = channelChats.getCompound(i);
            TabletChannel channel = TabletChannel.fromId(channelTag.getString("Channel"));
            // Police chat only ever comes from ChatHistory; unknown or missing channels are dropped. The team channel is
            // never saved, so an entry naming it is dropped too.
            // 义警聊天只从 ChatHistory 读取；未知或缺失的频道直接丢弃。团队频道从不存盘，因此指向它的条目同样丢弃。
            if (channel == null || channel == TabletChannel.POLICE || channel.isTeamScoped()) {
                continue;
            }
            readChatMessages(channelTag.getList("Messages", NbtElement.COMPOUND_TYPE), channel);
        }

        suspects.clear();
        NbtList suspectTags = tag.getList("Suspects", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < suspectTags.size(); i++) {
            NbtCompound suspectTag = suspectTags.getCompound(i);
            if (suspectTag.containsUuid("Uuid")) {
                suspects.add(suspectTag.getUuid("Uuid"));
            }
        }

        removalApprovals.clear();
        NbtList approvalsTags = tag.getList("RemovalApprovals", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < approvalsTags.size(); i++) {
            NbtCompound approvalTag = approvalsTags.getCompound(i);
            if (!approvalTag.containsUuid("Suspect")) {
                continue;
            }
            LinkedHashSet<UUID> voters = new LinkedHashSet<>();
            NbtList voterTags = approvalTag.getList("Voters", NbtElement.COMPOUND_TYPE);
            for (int voterIndex = 0; voterIndex < voterTags.size(); voterIndex++) {
                NbtCompound voterTag = voterTags.getCompound(voterIndex);
                if (voterTag.containsUuid("Uuid")) {
                    voters.add(voterTag.getUuid("Uuid"));
                }
            }
            if (!voters.isEmpty()) {
                removalApprovals.put(approvalTag.getUuid("Suspect"), voters);
            }
        }

        meeting = tag.contains("Meeting", NbtElement.COMPOUND_TYPE)
                ? Meeting.fromNbt(tag.getCompound("Meeting"))
                : null;
        meetingCooldownEndTick = tag.contains("MeetingCooldownEndTick", NbtElement.NUMBER_TYPE)
                ? tag.getLong("MeetingCooldownEndTick")
                : 0;
        emergencyMeetingChances = tag.contains("EmergencyMeetingChances", NbtElement.NUMBER_TYPE)
                ? Math.max(0, tag.getInt("EmergencyMeetingChances"))
                : TabletRules.DEFAULT_EMERGENCY_MEETING_CHANCES;
        meetingDurationTicks = tag.contains("MeetingDurationTicks", NbtElement.NUMBER_TYPE)
                ? Math.max(1, tag.getInt("MeetingDurationTicks"))
                : TabletRules.DEFAULT_MEETING_DURATION_TICKS;
        chatIntervalTicks = tag.contains("ChatIntervalTicks", NbtElement.NUMBER_TYPE)
                ? Math.max(0, tag.getInt("ChatIntervalTicks"))
                : TabletRules.DEFAULT_CHAT_INTERVAL_TICKS;

        meetingCalls.clear();
        NbtList callTags = tag.getList("MeetingCalls", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < callTags.size(); i++) {
            NbtCompound callTag = callTags.getCompound(i);
            if (callTag.containsUuid("Uuid")) {
                meetingCalls.put(callTag.getUuid("Uuid"), Math.max(0, callTag.getInt("Count")));
            }
        }
    }

    private void readChatMessages(NbtList messages, TabletChannel channel) {
        for (int i = 0; i < messages.size(); i++) {
            NbtCompound messageTag = messages.getCompound(i);
            if (messageTag.containsUuid("Sender")) {
                addChatMessage(
                        channel,
                        messageTag.getUuid("Sender"),
                        messageTag.getString("SenderName"),
                        messageTag.getString("Message"),
                        messageTag.getLong("Time")
                );
            }
        }
    }

    private static NbtList chatMessagesToNbt(Collection<ChatMessage> history) {
        NbtList messages = new NbtList();
        for (ChatMessage message : history) {
            NbtCompound messageTag = new NbtCompound();
            messageTag.putUuid("Sender", message.senderUuid());
            messageTag.putString("SenderName", message.senderName());
            messageTag.putString("Message", message.message());
            messageTag.putLong("Time", message.timeMillis());
            messages.add(messageTag);
        }
        return messages;
    }

    private static void appendCapped(ArrayDeque<ChatMessage> history, ChatMessage message) {
        history.addLast(message);
        while (history.size() > TabletChannelRules.CHAT_HISTORY_LIMIT) {
            history.removeFirst();
        }
    }

    public record ChatMessage(UUID senderUuid, String senderName, String message, long timeMillis) {
    }

    /**
     * One receiver's copy of a public-channel message.
     * 公共频道消息在某名接收者处的副本。
     *
     * @param message already garbled for this receiver ({@code TabletPublicRules#garble}) / 已按该接收者的距离加噪
     * @param signal  {@code TabletPublicRules#signal} at send time; the sender shows only at full signal / 发送时的信号格数；只有满格才显示发送者
     */
    public record PublicMessage(UUID senderUuid, String senderName, String message, int signal, long timeMillis) {
        public boolean revealsSender() {
            return signal >= TabletPublicRules.SIGNAL_FULL;
        }
    }

    /**
     * Pending one-way link request, keyed by (from, to).
     * 待处理的单向互认请求，按 (from, to) 存储。
     *
     * @param notifyTarget whether the target is shown the countdown prompt (only eligible targets are) / 是否向目标显示倒计时提示（仅合格目标）
     * @param fromName     requester name captured for that prompt / 为该提示记录的请求者名字
     */
    public record LinkRequest(UUID from, UUID to, long expiryTick, boolean notifyTarget, String fromName) {
    }

    private record LinkKey(UUID from, UUID to) {
    }

    private record LastLinkGesture(UUID target, long tick) {
    }

    /**
     * One tracker's track of one suspect, as absolute world ticks (0 = never tracked): the suspect is outlined through
     * walls for the tracker during [{@code revealStartTick}, {@code revealEndTick}), and the pair may track again from
     * {@code cooldownEndTick}.
     * 某名追查者对某名嫌疑人的一次追查，均为绝对世界 tick（0 表示从未追查）：在 [revealStartTick, revealEndTick) 期间该嫌疑人
     * 对追查者穿墙描边，自 cooldownEndTick 起该组合可以再次追查。
     */
    public record SuspectTrack(long revealStartTick, long revealEndTick, long cooldownEndTick) {
        public static final SuspectTrack NONE = new SuspectTrack(0L, 0L, 0L);

        /** The track started by a click at {@code clickTick}. / 在 clickTick 点击所开始的追查。 */
        public static SuspectTrack startedAt(long clickTick) {
            long revealStart = clickTick + TabletRules.SUSPECT_TRACK_DELAY_TICKS;
            return new SuspectTrack(
                    revealStart,
                    revealStart + TabletRules.SUSPECT_TRACK_REVEAL_TICKS,
                    clickTick + TabletRules.SUSPECT_TRACK_COOLDOWN_TICKS
            );
        }
    }

    private record TrackKey(UUID tracker, UUID suspect) {
    }

    public static final class Meeting {
        private int ticksRemaining;
        /** Who called it, for the achievement record (S12); null in saves from before the field. 召开者，供成就记录（S12）；旧存档为 null。 */
        private final @Nullable UUID caller;
        private final LinkedHashMap<UUID, UUID> votes = new LinkedHashMap<>();
        private final LinkedHashSet<UUID> abstentions = new LinkedHashSet<>();
        private final LinkedHashSet<UUID> confirmed = new LinkedHashSet<>();

        private Meeting(int ticksRemaining, @Nullable UUID caller) {
            this.ticksRemaining = Math.max(0, ticksRemaining);
            this.caller = caller;
        }

        public @Nullable UUID caller() {
            return caller;
        }

        public int ticksRemaining() {
            return ticksRemaining;
        }

        public void tick() {
            if (ticksRemaining > 0) {
                ticksRemaining--;
            }
        }

        public boolean isExpired() {
            return ticksRemaining <= 0;
        }

        public Map<UUID, UUID> votes() {
            return Collections.unmodifiableMap(votes);
        }

        public Set<UUID> abstentions() {
            return Collections.unmodifiableSet(abstentions);
        }

        public Set<UUID> confirmed() {
            return Collections.unmodifiableSet(confirmed);
        }

        public boolean isConfirmed(UUID voterUuid) {
            return confirmed.contains(voterUuid);
        }

        public boolean isAbstaining(UUID voterUuid) {
            return abstentions.contains(voterUuid);
        }

        public Optional<UUID> voteFor(UUID voterUuid) {
            return Optional.ofNullable(votes.get(voterUuid));
        }

        /**
         * Whether {@link #castVote} with {@code targetUuid} (null = abstain) would leave this voter's ballot unchanged.
         * 以 targetUuid（null 表示弃权）调用 castVote 是否不会改变该投票者的选票。
         */
        public boolean hasBallot(UUID voterUuid, @Nullable UUID targetUuid) {
            return targetUuid == null
                    ? abstentions.contains(voterUuid) && !votes.containsKey(voterUuid)
                    : targetUuid.equals(votes.get(voterUuid)) && !abstentions.contains(voterUuid);
        }

        public void castVote(UUID voterUuid, @Nullable UUID targetUuid) {
            if (confirmed.contains(voterUuid)) {
                return;
            }
            votes.remove(voterUuid);
            abstentions.remove(voterUuid);
            if (targetUuid == null) {
                abstentions.add(voterUuid);
            } else {
                votes.put(voterUuid, targetUuid);
            }
        }

        public void confirm(UUID voterUuid) {
            confirmed.add(voterUuid);
        }

        public boolean allConfirmed(Set<UUID> currentParticipants) {
            return !currentParticipants.isEmpty() && confirmed.containsAll(currentParticipants);
        }

        public void pruneVotes(Set<UUID> currentParticipants) {
            votes.entrySet().removeIf(entry -> !currentParticipants.contains(entry.getKey()));
            abstentions.removeIf(voter -> !currentParticipants.contains(voter));
            confirmed.removeIf(voter -> !currentParticipants.contains(voter));
        }

        private NbtCompound toNbt() {
            NbtCompound tag = new NbtCompound();
            tag.putInt("TicksRemaining", ticksRemaining);
            if (caller != null) {
                tag.putUuid("Caller", caller);
            }

            NbtList voteTags = new NbtList();
            for (Map.Entry<UUID, UUID> entry : votes.entrySet()) {
                NbtCompound voteTag = new NbtCompound();
                voteTag.putUuid("Voter", entry.getKey());
                voteTag.putUuid("Target", entry.getValue());
                voteTags.add(voteTag);
            }
            tag.put("Votes", voteTags);

            tag.put("Abstentions", uuidList(abstentions));
            tag.put("Confirmed", uuidList(confirmed));
            return tag;
        }

        private static Meeting fromNbt(NbtCompound tag) {
            Meeting meeting = new Meeting(tag.getInt("TicksRemaining"),
                    tag.containsUuid("Caller") ? tag.getUuid("Caller") : null);

            NbtList voteTags = tag.getList("Votes", NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < voteTags.size(); i++) {
                NbtCompound voteTag = voteTags.getCompound(i);
                if (voteTag.containsUuid("Voter") && voteTag.containsUuid("Target")) {
                    meeting.votes.put(voteTag.getUuid("Voter"), voteTag.getUuid("Target"));
                }
            }

            readUuidList(tag.getList("Abstentions", NbtElement.COMPOUND_TYPE), meeting.abstentions);
            readUuidList(tag.getList("Confirmed", NbtElement.COMPOUND_TYPE), meeting.confirmed);
            return meeting;
        }

        private static NbtList uuidList(Set<UUID> uuids) {
            NbtList list = new NbtList();
            for (UUID uuid : uuids) {
                NbtCompound tag = new NbtCompound();
                tag.putUuid("Uuid", uuid);
                list.add(tag);
            }
            return list;
        }

        private static void readUuidList(NbtList tags, Set<UUID> uuids) {
            for (int i = 0; i < tags.size(); i++) {
                NbtCompound tag = tags.getCompound(i);
                if (tag.containsUuid("Uuid")) {
                    uuids.add(tag.getUuid("Uuid"));
                }
            }
        }
    }
}
