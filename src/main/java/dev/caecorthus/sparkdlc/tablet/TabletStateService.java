package dev.caecorthus.sparkdlc.tablet;

import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightRoundComponent;
import dev.caecorthus.sparkdlc.item.noose.NooseService;
import dev.caecorthus.sparkdlc.tablet.TabletWorldComponent;
import dev.caecorthus.sparkdlc.tablet.net.OpenTabletScreenS2CPacket;
import dev.caecorthus.sparkdlc.tablet.net.SyncTabletSnapshotS2CPacket;
import dev.caecorthus.sparkdlc.tablet.net.TabletChatNotifyS2CPacket;
import dev.caecorthus.sparkdlc.tablet.net.TabletSnapshot;
import dev.caecorthus.sparkdlc.record.AchievementRecords;
import dev.caecorthus.sparkdlc.round.mapreset.api.LobbySettings;
import dev.caecorthus.sparkdlc.role.civilian.attendant.DoorLogTabletSnapshots;
import dev.caecorthus.sparkdlc.sabotage.PowerMonitorTabletSnapshots;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerSharedCameras;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneTabletSnapshots;
import dev.caecorthus.sparkdlc.role.neutral.jester.JesterMomentService;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenVisibility;
import dev.caecorthus.sparkdlc.sabotage.SabotageAccess;
import dev.caecorthus.sparkdlc.sabotage.SabotageTabletSnapshots;
import com.mojang.authlib.GameProfile;
import dev.doctor4t.wathe.api.event.TaskComplete;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Authoritative server actions for the tablet network.
 * 平板网络的服务端权威操作入口。
 *
 * <p>Every snapshot is redacted to the viewer's selected channel: connections and chat come from that channel only,
 * and meeting/suspect data (fields, action-bar broadcasts, meeting-driven syncs) reach police members only.
 * 每份快照都按观看者所选频道裁剪：成员与聊天只来自该频道，会议/嫌疑人数据（字段、动作栏广播、会议同步）只发给义警成员。</p>
 *
 * <p>Identities are additionally redacted per viewer by {@link TabletIdentityRules}: anonymous channels
 * ({@link TabletChannel#anonymousSenders()}, killer) by link state, task-gated channels
 * ({@link TabletChannel#revealsAfterTasks()}, police) by the viewer's completed tasks this round. A hidden sender's chat
 * row carries no UUID or name, and hidden members never enter the member list (tablets draw no member outlines, see
 * TabletClientHighlights). Membership and push fan-out stay identity-based.
 * 身份还会经 TabletIdentityRules 按观看者逐人裁剪：匿名频道（杀手）按互认状态，任务解锁频道（义警）按查看者本局已完成的
 * 任务数。被隐藏发送者的聊天行不含 UUID 与名字，被隐藏成员不会进入成员列表（平板不描边成员，见 TabletClientHighlights）。
 * 成员资格与推送范围仍由身份决定。</p>
 *
 * <p>The team channel ({@link TabletChannel#isTeamScoped()}) is one channel value for every team fight team, so this
 * class splits it per team wherever a message is stored, read or delivered: {@code sendTeamChat} writes the sender's
 * team's own log and pushes and notifies that team's holders only, {@code chatRows} reads the viewer's team's log, and
 * {@code connectionRows} lists the viewer's team. A holder without a team reads and receives nothing there.
 * 团队频道对所有团队战队伍只有一个频道取值，因此本类在消息存储、读取与送达的每一处都按队伍拆分：sendTeamChat 写入发送者队伍
 * 自己的记录，并且只向该队伍的持有者推送与提示；chatRows 读取查看者队伍的记录；connectionRows 只列出查看者的队伍。
 * 没有队伍的持有者在该频道读不到也收不到任何内容。</p>
 *
 * <p>Role-granted features ({@link TabletFeature}) ride the same snapshot: the door log is filled only for viewers
 * holding {@link TabletFeature#DOOR_LOG} and is delivered by the periodic sync and on tablet open.
 * 身份授予的功能随同一快照下发：房门记录只为拥有房门监控的观看者填充，并通过周期同步与打开平板时下发。</p>
 *
 * <p>Drone rows are filled only for viewers holding {@link TabletFeature#DRONE} and list only the viewer's own drones;
 * besides the periodic sync, {@code DronePilotService} pushes a snapshot when a pilot session starts or ends.
 * 无人机行只为拥有无人机功能的观看者填充，且只列出查看者自己的无人机；除周期同步外，DronePilotService 在驾驶会话开始或结束时推送快照。</p>
 *
 * <p>Camera rows are filled only for viewers holding {@link TabletFeature#CAMERAS} (living police-network members while
 * a camera of the channel stands) and list the wall cameras of every owner on the police channel; an owner's name is
 * sent only under the police
 * channel's own identity rule. Besides the periodic sync, the Seeker's device service calls
 * {@link #syncPoliceMembers} when a camera is placed or destroyed.
 * 摄像头行只为拥有摄像头功能的观看者填充（有该频道的摄像头存在时的存活义警网络成员），并列出身处义警频道的每名拥有者的摄像头；
 * 拥有者的名字只按
 * 义警频道自身的身份规则下发。除周期同步外，搜寻者的设备服务在摄像头被放置或损坏时调用 syncPoliceMembers。</p>
 *
 * <p>The server remembers the last snapshot each client holds: periodic and fan-out syncs skip a viewer whose
 * snapshot is unchanged, while direct single-player syncs ({@link #syncTo}, {@link #syncPair}, a client request) always
 * send. The memory is dropped on join, disconnect, world change, server stop, round clear and client request, so a
 * client that may have discarded its copy is always answered.
 * 服务端记住每个客户端当前持有的最近一份快照：周期同步与群发同步跳过快照未变化的观看者，而直接的单人同步（syncTo、syncPair、
 * 客户端请求）总会发送。加入、断线、切换世界、服务器停止、清局与客户端请求时清除该记录，因此可能已丢弃副本的客户端总能得到回应。</p>
 */
public final class TabletStateService {
    // What each client currently holds (server thread only). / 每个客户端当前持有的快照（仅服务端线程）。
    private static final Map<UUID, TabletSnapshot> SENT_SNAPSHOTS = new HashMap<>();
    private static boolean registered;

    private TabletStateService() {
    }

    /** Delivers a system message to one live recipient's faction inbox. / 向单个存活接收者的阵营收件箱发送系统消息。 */
    public static void sendPrivateNotice(ServerPlayerEntity recipient, TabletChannel channel, Text message) {
        if (!channel.isFaction() || !TabletChannelResolver.identityChannels(recipient).contains(channel)) return;
        TabletWorldComponent.KEY.get(recipient.getServerWorld()).addPrivateNotice(recipient.getUuid(),
                new TabletWorldComponent.PrivateNotice(channel, message.copy(), Instant.now().toEpochMilli()));
        if (recipient.networkHandler != null && TabletAccess.carriesTablet(recipient)) {
            syncTo(recipient);
            notifyMessage(recipient, channel);
        }
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        TaskComplete.EVENT.register((player, taskType) -> onTaskComplete(player));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> forgetSentSnapshot(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> forgetSentSnapshot(handler.player));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register(
                (player, origin, destination) -> forgetSentSnapshot(player));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> SENT_SNAPSHOTS.clear());
        // /sparkdlc emergencyMeetingChances, voteTime and tabletChatInterval are the lobby's: a round takes them when
        // it starts. / 这三条指令的设置以大厅为准：对局开始时取用。
        LobbySettings.carriedIntoMatch((lobby, match) -> TabletWorldComponent.KEY.get(match)
                .copyAdminSettingsFrom(TabletWorldComponent.KEY.get(lobby)));
    }

    /**
     * Wathe server-side task hook (REAL and FAKE mood roles alike): counts the task for any player with a round role.
     * The completion that crosses {@link TabletIdentityRules#POLICE_REVEAL_TASKS} tells a police-network player that
     * member identities are unlocked and resyncs their tablet; nobody else learns anything.
     * Wathe 服务端任务钩子（真实与虚假心情身份都会触发）：为任何拥有局内身份的玩家计数。跨过解锁门槛的那一次完成会通知
     * 义警网络玩家成员身份已解锁并重新同步其平板；其他人不会得到任何信息。
     */
    public static void onTaskComplete(ServerPlayerEntity player) {
        if (player == null) {
            return;
        }
        ServerWorld world = player.getServerWorld();
        if (!GameWorldComponent.KEY.get(world).hasAnyRole(player.getUuid())) {
            return;
        }
        TabletWorldComponent tablet = TabletWorldComponent.KEY.get(world);
        int previous = tablet.completedTasks(player.getUuid());
        int done = tablet.recordCompletedTask(player.getUuid());
        // Identity channels, not the viewed one: an Impostor viewing the killer channel still unlocks police identities.
        // 按身份频道而非当前查看的频道判断：正在查看杀手频道的内鬼同样会解锁义警身份。
        if (!TabletIdentityRules.crossesRevealThreshold(previous, done)
                || !TabletChannelResolver.identityChannels(player).contains(TabletChannel.POLICE)) {
            return;
        }
        player.sendMessage(Text.translatable(
                "message.sparkdlc.tablet.police_identities_unlocked",
                TabletIdentityRules.POLICE_REVEAL_TASKS
        ), false);
        if (TabletAccess.carriesTablet(player)) {
            syncTo(player);
        }
    }

    public static void openTablet(ServerPlayerEntity player) {
        if (!TabletAccess.carriesTablet(player)) {
            player.sendMessage(Text.translatable("message.sparkdlc.tablet.no_tablet"), true);
            return;
        }
        // Snapshot first so the screen never opens on stale (possibly other-channel) data.
        // 先发快照，避免界面以过期（可能属于其他频道）的数据打开。
        syncTo(player);
        ServerPlayNetworking.send(player, new OpenTabletScreenS2CPacket());
    }

    /**
     * Sends this player's current view; a player without a tablet receives an empty snapshot instead.
     * 发送该玩家的当前视图；未持有平板的玩家收到空快照。
     */
    public static void syncTo(ServerPlayerEntity player) {
        if (player == null) {
            return;
        }
        if (!TabletAccess.carriesTablet(player)) {
            revoke(player);
            return;
        }
        SyncPass pass = prepare(player.getServerWorld());
        sendSnapshot(player, buildSnapshot(player, pass.roster()));
    }

    /**
     * Syncs both sides of a link change from one roster pass so each sees the other's name at once.
     * 在同一名册轮次中同步互认双方，使双方立即看到彼此的名字。
     */
    public static void syncPair(@Nullable ServerPlayerEntity a, @Nullable ServerPlayerEntity b) {
        if (a == null || b == null || a == b || a.getServerWorld() != b.getServerWorld()) {
            // A roster only covers its own world; never build one player's view from another world's pass.
            // 名册只覆盖本世界；绝不能用其他世界的轮次构建某名玩家的视图。
            syncTo(a);
            if (b != a) {
                syncTo(b);
            }
            return;
        }
        SyncPass pass = prepare(a.getServerWorld());
        for (ServerPlayerEntity player : List.of(a, b)) {
            if (TabletAccess.carriesTablet(player)) {
                sendSnapshot(player, buildSnapshot(player, pass.roster()));
            } else {
                revoke(player);
            }
        }
    }

    /**
     * Full sync pass: resolve every holder once, send each a changed snapshot, then revoke viewers that lost the tablet.
     * 完整同步轮次：每个持有者只解析一次，快照有变化才发送，随后撤销已失去平板的观看者。
     */
    public static void syncToTabletHolders(ServerWorld world) {
        syncAll(prepare(world));
    }

    /**
     * Client request (the tablet screen opened); throttled per player. A throttled request is still answered by the
     * next periodic sync, because the remembered snapshot is dropped either way.
     * 客户端请求（打开平板界面）；按玩家限流。被限流的请求仍会由下一次周期同步回应，因为无论如何都会清除已记录的快照。
     */
    public static void requestSnapshot(ServerPlayerEntity player) {
        if (player == null) {
            return;
        }
        forgetSentSnapshot(player);
        if (acceptSnapshotRequest(player)) {
            syncTo(player);
        }
    }

    public static void sendChat(ServerPlayerEntity sender, int expectedChannelWire, String rawMessage) {
        // 禁止发言 (Decree Mage): a player bound by it posts in no tablet channel; reading is untouched.
        // “禁止发言”（律令法师）：被其约束的玩家无法在任何平板频道发言；阅读不受影响。
        if (dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeHands.refusesText(sender)) {
            return;
        }
        if (!TabletAccess.carriesTablet(sender)) {
            sender.sendMessage(Text.translatable("message.sparkdlc.tablet.no_tablet"), true);
            return;
        }
        TabletChannelResolver.Access access = TabletChannelResolver.access(sender);
        TabletChannel channel = access.selected();
        if (channel == null) {
            sender.sendMessage(Text.translatable("message.sparkdlc.tablet.no_channel"), true);
            return;
        }
        if (!access.canSend()) {
            sender.sendMessage(Text.translatable("message.sparkdlc.tablet.chat_read_only"), true);
            return;
        }
        // The server selection is authoritative; a stale client view must never post into another network.
        // 以服务端选择为准；过期的客户端视图绝不能把消息发进其他网络。
        if (expectedChannelWire != channel.wire()) {
            sender.sendMessage(Text.translatable("message.sparkdlc.tablet.channel_changed"), true);
            // Throttled: the snapshot carrying the new channel is already on its way, so a looping client must not
            // turn each stale packet into a full snapshot reply.
            // 限流：携带新频道的快照已在途中，循环发包的客户端不能把每个过期包都换成一份完整快照回复。
            resyncThrottled(sender);
            return;
        }
        String message = TabletRules.sanitizeChatMessage(rawMessage);
        if (message.isEmpty()) {
            sender.sendMessage(Text.translatable("message.sparkdlc.tablet.chat_empty"), true);
            return;
        }
        ServerWorld world = sender.getServerWorld();
        TabletWorldComponent tablet = TabletWorldComponent.KEY.get(world);
        // The admin-set send interval (/sparkdlc tabletChatInterval). The client already waits it out, so this only
        // stops a client that does not; the resync hands it the deadline.
        // 管理员设置的发送间隔（/sparkdlc tabletChatInterval）。客户端本身会等待，因此这里只拦下不等待的客户端；重新同步把截止
        // 时间交给它。
        int waitTicks = tablet.chatCooldownTicks(sender.getUuid(), world.getTime());
        if (TabletRules.chatSendTooEarly(waitTicks, tablet.chatIntervalTicks())) {
            sender.sendMessage(Text.translatable("message.sparkdlc.tablet.chat_cooldown",
                    TabletRules.secondsCeil(waitTicks)), true);
            resyncThrottled(sender);
            return;
        }
        // Each message re-snapshots the whole channel (or every holder in range); see TabletRules#acceptAction.
        // 每条消息都会为整个频道（或范围内的每名持有者）重建快照；见 TabletRules#acceptAction。
        if (!acceptAction(sender)) {
            return;
        }
        if (channel.isProximity()) {
            sendPublicChat(sender, world, message);
            return;
        }
        if (channel.isTeamScoped()) {
            sendTeamChat(sender, world, message);
            return;
        }
        // Recorded before the sync so the sender's snapshot already carries its next allowed send.
        // 在同步之前记录，使发送者的快照已带上其下一次可发送的时间。
        tablet.recordChatSent(sender.getUuid(), world.getTime());
        tablet.addChatMessage(
                channel,
                sender.getUuid(),
                sender.getName().getString(),
                message,
                Instant.now().toEpochMilli()
        );
        SyncPass pass = prepare(world);
        syncChannelMembers(pass, channel);
        for (ServerPlayerEntity member : TabletAccess.channelMembers(pass.holders(), pass.roster(), channel)) {
            if (member != sender) {
                notifyMessage(member, channel);
            }
        }
    }

    /**
     * Public proximity chat: speaking out loud, so voice mutes apply (a T-Virus Pathogen, a Jester in its moment, a
     * player hanged by the Noose). Each holder in range of the sender ({@link TabletPublicRules}) gets its own copy in
     * its own inbox, with the sender and the static decided by its distance right now; holders out of range never get
     * it, not even later.
     * 公共近距离聊天：等同于开口说话，因此语音禁言同样适用（T病毒病原体、小丑时刻中的小丑、被套绳吊住的玩家）。发送者范围内的每名持有者
     * 各自收到一份副本存入自己的收件箱，发送者是否可见与噪声都由此刻的距离决定；范围外的持有者永远收不到。
     */
    private static void sendPublicChat(ServerPlayerEntity sender, ServerWorld world, String message) {
        // A player hanged by the Noose cannot speak either (owner 2026-12-04). / 被套绳吊住的玩家同样无法说话（所有者 2026-12-04）。
        // A living Cat Killer cannot speak either (owner 2026-12-12). / 存活的猫娘杀手同样不能说话（所有者 2026-12-12）。
        if (PathogenVisibility.isMuted(sender) || JesterMomentService.isVoiceBlocked(sender)
                || NooseService.isHanged(sender)
                || dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerSpeech.isMuted(sender)) {
            sender.sendMessage(Text.translatable("message.sparkdlc.tablet.public_muted"), true);
            return;
        }
        TabletWorldComponent tablet = TabletWorldComponent.KEY.get(world);
        tablet.recordChatSent(sender.getUuid(), world.getTime());
        SyncPass pass = prepare(world);
        long now = Instant.now().toEpochMilli();
        String senderName = sender.getName().getString();
        List<ServerPlayerEntity> receivers = new ArrayList<>();
        for (ServerPlayerEntity holder : pass.holders()) {
            TabletChannelResolver.Access access = pass.roster().get(holder.getUuid());
            if (access == null || !access.isMember(TabletChannel.PUBLIC)) {
                continue;
            }
            double distance = holder == sender ? 0.0 : sender.getPos().distanceTo(holder.getPos());
            if (!TabletPublicRules.receives(distance)) {
                continue;
            }
            tablet.deliverPublicMessage(holder.getUuid(), new TabletWorldComponent.PublicMessage(
                    sender.getUuid(),
                    senderName,
                    TabletPublicRules.garble(message, distance, ThreadLocalRandom.current()),
                    TabletPublicRules.signal(distance),
                    now
            ));
            receivers.add(holder);
        }
        for (ServerPlayerEntity receiver : receivers) {
            pushSnapshot(receiver, buildSnapshot(receiver, pass.roster()));
            if (receiver != sender) {
                notifyMessage(receiver, TabletChannel.PUBLIC);
            }
        }
    }

    /**
     * Team channel chat (owner 2026-12-05): a plain faction-channel message, except that it belongs to the sender's team
     * fight team only. It is stored in that team's own log, and only holders of that team (alive or dead, like any
     * faction channel's members) get the snapshot push and the unread mark; no other team is told anything.
     * 团队频道聊天（所有者 2026-12-05）：与普通阵营频道消息相同，只是它仅属于发送者所在的团队战队伍。消息存入该队伍自己的记录，
     * 只有该队伍的持有者（无论存活与否，与任何阵营频道的成员一样）会收到快照推送与未读标记；其他队伍不会得到任何信息。
     */
    private static void sendTeamChat(ServerPlayerEntity sender, ServerWorld world, String message) {
        int team = TeamFightRoundComponent.KEY.get(world).teamOf(sender);
        if (team == 0) {
            // A living member always has a team (membership is the team number); fail closed if the round just ended.
            // 存活成员必有队伍（成员资格即队伍编号）；若对局恰好结束则安全拒绝。
            sender.sendMessage(Text.translatable("message.sparkdlc.tablet.no_channel"), true);
            return;
        }
        TabletWorldComponent tablet = TabletWorldComponent.KEY.get(world);
        // Recorded before the sync so the sender's snapshot already carries its next allowed send.
        // 在同步之前记录，使发送者的快照已带上其下一次可发送的时间。
        tablet.recordChatSent(sender.getUuid(), world.getTime());
        tablet.addTeamChatMessage(
                team,
                sender.getUuid(),
                sender.getName().getString(),
                message,
                Instant.now().toEpochMilli()
        );
        SyncPass pass = prepare(world);
        for (ServerPlayerEntity member : teamChannelMembers(pass, team)) {
            pushSnapshot(member, buildSnapshot(member, pass.roster()));
            if (member != sender) {
                notifyMessage(member, TabletChannel.TEAM);
            }
        }
    }

    /**
     * Holders on the team channel whose team fight team is {@code team}: the fan-out of one team's messages.
     * 团队频道中属于该团队战队伍的持有者：某支队伍消息的推送范围。
     */
    private static List<ServerPlayerEntity> teamChannelMembers(SyncPass pass, int team) {
        TeamFightRoundComponent round = TeamFightRoundComponent.KEY.get(pass.world());
        return TabletAccess.channelMembers(pass.holders(), pass.roster(), TabletChannel.TEAM).stream()
                .filter(member -> round.teamOf(member) == team)
                .toList();
    }

    /**
     * Whether {@code member} is on the viewer's side of {@code channel}: always on a shared channel, only the viewer's
     * own team fight team on the team channel (never for a viewer without a team).
     * member 是否与查看者处于该频道的同一侧：共享频道恒为真，团队频道只限查看者自己的团队战队伍（没有队伍的查看者恒为假）。
     */
    private static boolean sharesChannelGroup(ServerWorld world, TabletChannel channel, UUID viewer, UUID member) {
        if (!channel.isTeamScoped()) {
            return true;
        }
        TeamFightRoundComponent round = TeamFightRoundComponent.KEY.get(world);
        int team = round.teamOf(viewer);
        return team != 0 && team == round.teamOf(member);
    }

    /** Unread mark for one receiver; old clients without the payload are skipped. / 单个接收者的本地未读提示。 */
    private static void notifyMessage(ServerPlayerEntity receiver, TabletChannel channel) {
        if (ServerPlayNetworking.canSend(receiver, TabletChatNotifyS2CPacket.ID)) {
            ServerPlayNetworking.send(receiver, new TabletChatNotifyS2CPacket(channel.wire()));
        }
    }

    public static void selectChannel(ServerPlayerEntity player, int channelWire) {
        if (!TabletAccess.carriesTablet(player)) {
            player.sendMessage(Text.translatable("message.sparkdlc.tablet.no_tablet"), true);
            return;
        }
        ServerWorld world = player.getServerWorld();
        TabletWorldComponent tablet = TabletWorldComponent.KEY.get(world);
        TabletChannelResolver.Access access = TabletChannelResolver.access(player);
        TabletChannel target = TabletChannel.fromWire(channelWire);
        int cooldownTicks = tablet.channelSwitchCooldownTicks(player.getUuid(), world.getTime());
        TabletChannel lastFaction = tablet.lastFactionChannel(player.getUuid());
        TabletChannelRules.SwitchResult result = TabletChannelRules.canSwitch(
                access.allowed(),
                access.selected(),
                target,
                tablet.hasActiveMeeting(),
                cooldownTicks,
                lastFaction
        );
        switch (result) {
            case OK -> {
                // Public <-> faction toggles have no cooldown and each answers with a full snapshot: rate-gated.
                // 公共与阵营频道之间来回切换没有冷却，且每次都回复一份完整快照：受限流闸门约束。
                if (!acceptAction(player)) {
                    return;
                }
                TabletChannel selected = Objects.requireNonNull(target);
                // Only a hop to another faction network starts the cooldown; the public channel is free to enter/leave.
                // 只有换到另一个阵营网络才开始冷却；进出公共频道不受限制。
                boolean factionHop = TabletChannelRules.isFactionHop(access.selected(), selected, lastFaction);
                tablet.setLastFactionChannel(player.getUuid(), access.selected());
                tablet.setLastFactionChannel(player.getUuid(), selected);
                tablet.setSelectedChannel(player.getUuid(), selected);
                if (factionHop) {
                    tablet.recordChannelSwitch(player.getUuid(), world.getTime());
                }
                player.sendMessage(Text.translatable(
                        "message.sparkdlc.tablet.channel_switched",
                        Text.translatable(selected.translationKey())
                ), true);
                syncTo(player);
            }
            case UNCHANGED -> resyncThrottled(player);
            case DENIED -> {
                player.sendMessage(Text.translatable("message.sparkdlc.tablet.channel_denied"), true);
                resyncThrottled(player);
            }
            case COOLDOWN -> {
                player.sendMessage(Text.translatable(
                        "message.sparkdlc.tablet.channel_cooldown",
                        TabletRules.secondsCeil(cooldownTicks)
                ), true);
                resyncThrottled(player);
            }
            case MEETING_LOCKED -> {
                player.sendMessage(Text.translatable("message.sparkdlc.tablet.channel_meeting_locked"), true);
                resyncThrottled(player);
            }
        }
    }

    public static void callMeeting(ServerPlayerEntity caller) {
        TabletChannelResolver.Access access = meetingFeatureAccess(caller);
        if (access == null) {
            return;
        }
        ServerWorld world = caller.getServerWorld();
        TabletWorldComponent tablet = TabletWorldComponent.KEY.get(world);
        if (!access.isPoliceElector()) {
            caller.sendMessage(Text.translatable("message.sparkdlc.tablet.meeting_denied"), true);
            return;
        }
        if (tablet.hasActiveMeeting()) {
            caller.sendMessage(Text.translatable("message.sparkdlc.tablet.meeting_active"), true);
            return;
        }
        int cooldownTicks = tablet.meetingCooldownTicks(world.getTime());
        if (cooldownTicks > 0) {
            caller.sendMessage(Text.translatable(
                    "message.sparkdlc.tablet.meeting_cooldown",
                    TabletRules.secondsCeil(cooldownTicks)
            ), true);
            return;
        }
        if (!tablet.canCallMeeting(caller.getUuid())) {
            caller.sendMessage(Text.translatable("message.sparkdlc.tablet.meeting_chances_empty"), true);
            return;
        }

        tablet.recordMeetingCall(caller.getUuid());
        tablet.startMeeting(caller.getUuid());
        // Police members chatting on the public channel (with police underneath) are pulled back for the meeting, as
        // before the public channel existed; an Impostor tuned to the killer network stays where it is.
        // 正在公共频道聊天（其下为义警视图）的义警成员会被拉回义警频道参加会议，与公共频道出现前一致；接入杀手网络的内鬼保持不动。
        for (Map.Entry<UUID, TabletChannelResolver.Access> entry : prepare(world).roster().entrySet()) {
            TabletChannelResolver.Access holder = entry.getValue();
            if (holder.isPoliceElector()
                    && holder.selected() == TabletChannel.PUBLIC
                    && factionViewUnderPublic(holder, tablet.lastFactionChannel(entry.getKey())) == TabletChannel.POLICE) {
                tablet.setSelectedChannel(entry.getKey(), TabletChannel.POLICE);
            }
        }
        SyncPass pass = prepare(world);
        broadcastToChannelMembers(pass, TabletChannel.POLICE, Text.translatable("message.sparkdlc.tablet.meeting_started"));
        syncChannelMembers(pass, TabletChannel.POLICE);
        AchievementRecords.tabletMeeting(caller);
    }

    public static void castVote(ServerPlayerEntity voter, @Nullable UUID targetUuid) {
        TabletChannelResolver.Access access = meetingFeatureAccess(voter);
        if (access == null) {
            return;
        }
        ServerWorld world = voter.getServerWorld();
        TabletWorldComponent tablet = TabletWorldComponent.KEY.get(world);
        TabletWorldComponent.Meeting meeting = tablet.meeting();
        if (!access.isPoliceElector() || meeting == null) {
            voter.sendMessage(Text.translatable("message.sparkdlc.tablet.meeting_denied"), true);
            return;
        }
        if (meeting.isConfirmed(voter.getUuid())) {
            voter.sendMessage(Text.translatable("message.sparkdlc.tablet.vote_locked"), true);
            return;
        }
        if (targetUuid != null && !isSelectableMeetingTarget(world, tablet, targetUuid)) {
            return;
        }
        if (meeting.hasBallot(voter.getUuid(), targetUuid)) {
            // Same ballot again (a double click): same reply, but nothing changed, so no police-wide rebuild.
            // 重复同一选票（双击）：照常回复，但没有任何变化，因此不重建全体义警的快照。
            voter.sendMessage(Text.translatable("message.sparkdlc.tablet.vote_recorded"), true);
            return;
        }
        if (!acceptAction(voter)) {
            return;
        }

        meeting.castVote(voter.getUuid(), targetUuid);
        voter.sendMessage(Text.translatable("message.sparkdlc.tablet.vote_recorded"), true);
        syncChannelMembers(prepare(world), TabletChannel.POLICE);
    }

    public static void confirmVote(ServerPlayerEntity voter) {
        TabletChannelResolver.Access access = meetingFeatureAccess(voter);
        if (access == null) {
            return;
        }
        ServerWorld world = voter.getServerWorld();
        TabletWorldComponent tablet = TabletWorldComponent.KEY.get(world);
        TabletWorldComponent.Meeting meeting = tablet.meeting();
        if (!access.isPoliceElector() || meeting == null) {
            voter.sendMessage(Text.translatable("message.sparkdlc.tablet.meeting_denied"), true);
            return;
        }
        if (meeting.isConfirmed(voter.getUuid())) {
            // Already confirmed (a double click): same reply, nothing changed, no rebuild; tick() still ends the
            // meeting once every elector has confirmed.
            // 已确认过（双击）：照常回复，没有任何变化，不重建；所有选民确认后 tick() 仍会结束会议。
            voter.sendMessage(Text.translatable("message.sparkdlc.tablet.vote_confirmed"), true);
            return;
        }
        if (!acceptAction(voter)) {
            return;
        }

        meeting.confirm(voter.getUuid());
        voter.sendMessage(Text.translatable("message.sparkdlc.tablet.vote_confirmed"), true);
        SyncPass pass = prepare(world);
        if (meeting.allConfirmed(pass.electorate())) {
            finishMeeting(pass);
        } else {
            syncChannelMembers(pass, TabletChannel.POLICE);
        }
    }

    public static void setSuspectRemovalApproval(ServerPlayerEntity voter, UUID suspectUuid, boolean approved) {
        TabletChannelResolver.Access access = meetingFeatureAccess(voter);
        if (access == null) {
            return;
        }
        ServerWorld world = voter.getServerWorld();
        TabletWorldComponent tablet = TabletWorldComponent.KEY.get(world);
        if (!access.isPoliceElector()) {
            voter.sendMessage(Text.translatable("message.sparkdlc.tablet.meeting_denied"), true);
            return;
        }
        if (!tablet.isSuspect(suspectUuid)) {
            // Stale view (the suspect was just removed and that push is on its way): throttled resync.
            // 过期视图（嫌疑人刚被移除，推送已在途中）：限流重新同步。
            resyncThrottled(voter);
            return;
        }
        // Not skipped when the approval is unchanged: a shrunken electorate can let a repeat reach two thirds.
        // 赞成状态未变也不跳过：选民减少后，重复提交也可能达到三分之二。
        if (!acceptAction(voter)) {
            return;
        }

        tablet.setRemovalApproval(suspectUuid, voter.getUuid(), approved);
        SyncPass pass = prepare(world);
        int approvals = tablet.removalApprovals(suspectUuid).size();
        if (TabletRules.meetsTwoThirds(approvals, pass.electorate().size())) {
            String suspectName = playerName(world, suspectUuid);
            tablet.removeSuspect(suspectUuid);
            broadcastToChannelMembers(pass, TabletChannel.POLICE,
                    Text.translatable("message.sparkdlc.tablet.suspect_removed", suspectName));
        }
        syncChannelMembers(pass, TabletChannel.POLICE);
    }

    /**
     * The Track button of a suspect row (owner 2026-11-28; it replaced the passive through-wall reveal). The tracker
     * must hold the tablet, view the police channel and be an alive member of it (so an Impostor viewing the police
     * channel may track, exactly the holders the passive reveal used to serve); the target must be a current suspect
     * other than the tracker (alive or not: the tablet never reports a death). The (tracker, suspect) pair's cooldown starts at the click, whatever happens to
     * the suspect afterwards; other pairs are untouched. Only the tracker is synced: the reveal is theirs alone and
     * nobody else, the suspect included, is told.
     * 嫌疑人行上的“追查”按钮（所有者 2026-11-28；取代原先的被动穿墙显示）。追查者必须持有平板、正在查看义警频道且是其存活成员
     * （因此查看义警频道的内鬼也能追查，正是原先被动显示所服务的那些持有者）；目标必须是当前嫌疑人且不是追查者本人（无论是否存活：平板从不通报死讯）。
     * （追查者，嫌疑人）组合的冷却从点击时开始，与此后嫌疑人的状态无关；其他组合不受影响。只同步追查者：显示只属于他一人，
     * 包括嫌疑人在内的其他人都不会得到通知。
     */
    public static void trackSuspect(ServerPlayerEntity tracker, UUID suspectUuid) {
        TabletChannelResolver.Access access = meetingFeatureAccess(tracker);
        if (access == null) {
            return;
        }
        ServerWorld world = tracker.getServerWorld();
        TabletWorldComponent tablet = TabletWorldComponent.KEY.get(world);
        if (!access.isPoliceElector()) {
            tracker.sendMessage(Text.translatable("message.sparkdlc.tablet.track_denied"), true);
            return;
        }
        if (!tablet.isSuspect(suspectUuid)) {
            // Stale view (the suspect was just removed and that push is on its way): throttled resync.
            // 过期视图（嫌疑人刚被移除，推送已在途中）：限流重新同步。
            resyncThrottled(tracker);
            return;
        }
        if (suspectUuid.equals(tracker.getUuid())) {
            // The client disables the button on the tracker's own row. A dead or offline suspect is tracked like any
            // other (the cooldown runs, the client simply has nobody to outline): refusing would report the death.
            // 客户端会禁用追查者本人那一行的按钮。已死亡或离线的嫌疑人与其他嫌疑人一样可以追查（冷却照常开始，客户端只是没有
            // 可描边的人）：拒绝就等于通报了死讯。
            tracker.sendMessage(Text.translatable("message.sparkdlc.tablet.track_unavailable"), true);
            resyncThrottled(tracker);
            return;
        }
        long now = world.getTime();
        int cooldownTicks = tablet.suspectTrackCooldownTicks(tracker.getUuid(), suspectUuid, now);
        if (TabletRules.suspectTrackTooEarly(cooldownTicks)) {
            tracker.sendMessage(Text.translatable(
                    "message.sparkdlc.tablet.track_cooldown",
                    TabletRules.secondsCeil(cooldownTicks)
            ), true);
            resyncThrottled(tracker);
            return;
        }
        if (!acceptAction(tracker)) {
            return;
        }

        tablet.startSuspectTrack(tracker.getUuid(), suspectUuid, now);
        tracker.sendMessage(Text.translatable(
                "message.sparkdlc.tablet.track_started",
                playerName(world, suspectUuid),
                TabletRules.secondsCeil(TabletRules.SUSPECT_TRACK_DELAY_TICKS)
        ), true);
        syncTo(tracker);
    }

    /**
     * Seam for other features: puts {@code suspect} on the suspect list of their world without a meeting. When the
     * player is newly added, {@code policeNotice} goes to the action bar of every police-channel member and their
     * tablets are resynced; an existing suspect changes nothing and nobody is told. No meeting achievement event is
     * recorded (that one belongs to a vote, see {@code finishMeeting}).
     * 供其他功能调用的接口：不经会议直接把 suspect 列入其所在世界的嫌疑人名单。新加入时，policeNotice 会显示在每名义警频道成员的
     * 动作栏，并重新同步他们的平板；已是嫌疑人时不做任何改动，也不通知任何人。不记录会议成就事件（那只属于投票，见 finishMeeting）。
     *
     * @return true only when the player was not a suspect before / 仅当该玩家此前不是嫌疑人时返回 true
     */
    public static boolean markSuspect(ServerPlayerEntity suspect, Text policeNotice) {
        if (suspect == null) {
            return false;
        }
        ServerWorld world = suspect.getServerWorld();
        if (!TabletWorldComponent.KEY.get(world).addSuspect(suspect.getUuid())) {
            return false;
        }
        SyncPass pass = prepare(world);
        if (policeNotice != null) {
            broadcastToChannelMembers(pass, TabletChannel.POLICE, policeNotice);
        }
        syncChannelMembers(pass, TabletChannel.POLICE);
        return true;
    }

    /**
     * Pushes a changed snapshot to every holder on the police network, without a notice: the Seeker's device service
     * calls it when a wall camera is placed or destroyed, so the camera section follows at once instead of waiting
     * for the periodic sync.
     * 向义警网络的每名持有者推送有变化的快照，不带提示：搜寻者的设备服务在摄像头被放置或损坏时调用，使摄像头分区立即更新，
     * 而不必等待周期同步。
     */
    public static void syncPoliceMembers(ServerWorld world) {
        if (world != null) {
            syncChannelMembers(prepare(world), TabletChannel.POLICE);
        }
    }

    public static void tick(ServerWorld world) {
        TabletLinkService.tick(world);
        boolean periodic = world.getTime() % TabletRules.SYNC_INTERVAL_TICKS == 0;
        TabletWorldComponent.Meeting meeting = TabletWorldComponent.KEY.get(world).meeting();
        if (meeting == null) {
            if (periodic) {
                syncToTabletHolders(world);
            }
            return;
        }

        // One roster per tick while a meeting runs: the electorate drives vote pruning and auto-finish.
        // 会议期间每 tick 只构建一次名册：选民集合决定投票清理与提前结束。
        SyncPass pass = prepare(world);
        if (periodic) {
            syncAll(pass);
        }
        Set<UUID> participants = pass.electorate();
        meeting.pruneVotes(participants);
        meeting.tick();
        if (meeting.isExpired() || meeting.allConfirmed(participants)) {
            finishMeeting(pass);
        } else if (meeting.ticksRemaining() % 20 == 0) {
            syncChannelMembers(pass, TabletChannel.POLICE);
        }
    }

    public static void clearRoundState(ServerWorld world) {
        TabletWorldComponent.KEY.get(world).clearRoundState();
        SENT_SNAPSHOTS.clear();
        syncToTabletHolders(world);
    }

    /**
     * Pure per-viewer read of the redacted snapshot; {@code roster} must come from the same sync pass.
     * 纯读取：按观看者生成裁剪后的快照；roster 必须来自同一同步轮次。
     */
    public static TabletSnapshot buildSnapshot(ServerPlayerEntity viewer, Map<UUID, TabletChannelResolver.Access> roster) {
        TabletChannelResolver.Access access = roster.get(viewer.getUuid());
        if (access == null) {
            return TabletSnapshot.empty();
        }
        ServerWorld world = viewer.getServerWorld();
        TabletWorldComponent tablet = TabletWorldComponent.KEY.get(world);
        UUID viewerUuid = viewer.getUuid();
        long now = world.getTime();
        TabletChannel channel = access.selected();
        // Underneath the public channel the holder stays tuned to its faction network: member rows and police
        // meeting/suspect data keep coming (the client shows none of those pages there), so suspect outlines do not
        // switch off while chatting nearby. Meeting and suspect ACTIONS still need the police view itself.
        // 在公共频道之下，持有者仍保持接入其阵营网络：成员行与义警会议/嫌疑人数据照常下发（客户端在公共频道不显示这些页面），
        // 因此在附近聊天时嫌疑人描边不会关闭。会议与嫌疑人操作仍需真正处于义警视图。
        TabletChannel factionView = channel != null && channel.isProximity()
                ? factionViewUnderPublic(access, tablet.lastFactionChannel(viewerUuid))
                : channel;
        boolean meetingFeatures = factionView != null && factionView.hasMeetingFeatures();
        Set<UUID> electorate = meetingFeatures ? TabletAccess.policeElectorate(roster) : Set.of();
        Set<UUID> links = tablet.identityLinks(viewerUuid);
        // Dead viewers keep the count they reached while alive. / 死亡查看者沿用存活时达到的任务数。
        int tasksDone = tablet.completedTasks(viewerUuid);

        // Countdowns travel as end ticks (v10), so a running one no longer defeats the unchanged-snapshot skip.
        // 倒计时以结束 tick 下发（v10），进行中的倒计时不再让“快照未变则跳过”失效。
        return new TabletSnapshot(
                true,
                TabletChannel.wireOf(channel),
                access.allowedMask(),
                access.canSend(),
                TabletRules.deadlineTick(now, tablet.channelSwitchCooldownTicks(viewerUuid, now)),
                tablet.hasActiveMeeting() && channel == TabletChannel.POLICE && access.canSwitchChannels(),
                meetingFeatures && electorate.contains(viewerUuid),
                meetingFeatures ? TabletRules.deadlineTick(now, tablet.meetingCooldownTicks(now)) : 0,
                meetingFeatures ? tablet.remainingMeetingCalls(viewerUuid) : 0,
                connectionRows(world, roster, factionView, viewerUuid, links, tasksDone),
                chatRows(viewer, tablet, channel, links, tasksDone),
                meetingFeatures ? meetingSnapshot(world, tablet, viewer, electorate) : TabletSnapshot.Meeting.inactive(),
                meetingFeatures ? suspectRows(world, tablet, viewerUuid, electorate) : List.of(),
                access.featureMask(),
                access.hasFeature(TabletFeature.DOOR_LOG) ? DoorLogTabletSnapshots.rows(viewer, tablet) : List.of(),
                TabletIdentityRules.tasksRemaining(channel, tasksDone),
                access.hasFeature(TabletFeature.DRONE) ? DroneTabletSnapshots.rows(viewer) : List.of(),
                access.hasFeature(TabletFeature.SABOTAGE)
                        ? SabotageTabletSnapshots.rows(world, SabotageAccess.trackOf(viewer)) : List.of(),
                access.hasFeature(TabletFeature.SABOTAGE) ? SabotageTabletSnapshots.log(world, viewerUuid, links, factionView) : List.of(),
                TabletChannel.mask(TabletChannelRules.cooldownBlocked(
                        access.allowed(),
                        channel,
                        tablet.lastFactionChannel(viewerUuid),
                        tablet.channelSwitchCooldownTicks(viewerUuid, now)
                )),
                TabletRules.deadlineTick(now, tablet.chatCooldownTicks(viewerUuid, now)),
                tablet.chatIntervalTicks(),
                // The police network's own identity rule decides whose camera is named, whatever channel is viewed.
                // 由义警网络自身的身份规则决定显示谁的摄像头归属，与当前查看的频道无关。
                access.hasFeature(TabletFeature.CAMERAS)
                        ? SeekerSharedCameras.tabletRows(viewer, owner -> TabletIdentityRules.revealsIdentity(
                                TabletChannel.POLICE, viewerUuid, owner, links, tasksDone))
                        : List.of(),
                access.hasFeature(TabletFeature.POWER_MONITOR) ? PowerMonitorTabletSnapshots.rows(world) : List.of()
        );
    }

    /**
     * The faction network a public-channel viewer stays tuned to: the one it last viewed, else its first faction
     * network; null for a holder with none (a civilian).
     * 公共频道查看者保持接入的阵营网络：上次查看的那个，否则为其第一个阵营网络；没有阵营网络的持有者（平民）为 null。
     */
    private static @Nullable TabletChannel factionViewUnderPublic(
            TabletChannelResolver.Access access,
            @Nullable TabletChannel lastFaction
    ) {
        if (lastFaction != null && access.isMember(lastFaction)) {
            return lastFaction;
        }
        for (TabletChannel candidate : TabletChannel.values()) {
            if (candidate.isFaction() && access.isMember(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private static List<TabletSnapshot.ChatRow> chatRows(
            ServerPlayerEntity viewer,
            TabletWorldComponent tablet,
            @Nullable TabletChannel channel,
            Set<UUID> links,
            int tasksDone
    ) {
        if (channel == null) {
            return List.of();
        }
        UUID viewerUuid = viewer.getUuid();
        if (channel.isProximity()) {
            // The viewer's own inbox: each copy already carries its sender visibility and static.
            // 查看者自己的收件箱：每份副本已带有发送者可见性与噪声。
            return tablet.publicInbox(viewerUuid).stream()
                    .map(message -> message.revealsSender()
                            ? new TabletSnapshot.ChatRow(message.senderUuid(), message.senderName(), message.message(),
                                    message.signal())
                            : TabletSnapshot.ChatRow.hidden(message.message(), message.signal()))
                    .toList();
        }
        // Stored history keeps real senders, so earlier messages reveal once a link forms or tasks unlock.
        // 存储的历史保留真实发送者，因此互认或任务解锁后之前的消息也会显示名字。
        GameWorldComponent game = GameWorldComponent.KEY.get(viewer.getWorld());
        record TimedRow(long timeMillis, TabletSnapshot.ChatRow row) {}
        List<TimedRow> rows = new ArrayList<>();
        // The team channel reads the log of the viewer's own team only (empty without a team); every other channel
        // reads its one shared log.
        // 团队频道只读取查看者自己队伍的记录（没有队伍时为空）；其他频道读取各自唯一的共享记录。
        List<TabletWorldComponent.ChatMessage> history = channel.isTeamScoped()
                ? tablet.teamChatHistory(TeamFightRoundComponent.KEY.get(viewer.getWorld()).teamOf(viewer))
                : tablet.chatHistory(channel);
        for (var message : history) {
            var row = TabletIdentityRules.revealsIdentity(channel, viewerUuid, message.senderUuid(), links, tasksDone)
                    ? new TabletSnapshot.ChatRow(message.senderUuid(), message.senderName(), message.message())
                    : hiddenChatRow(game, channel, message.senderUuid(), message.message());
            rows.add(new TimedRow(message.timeMillis(), row));
        }
        for (var notice : tablet.privateNotices(viewerUuid, channel)) {
            rows.add(new TimedRow(notice.timeMillis(),
                    TabletSnapshot.ChatRow.systemNotice(notice.message(), viewer.getWorld().getRegistryManager())));
        }
        rows.sort(Comparator.comparingLong(TimedRow::timeMillis));
        return rows.stream().map(TimedRow::row).toList();
    }

    /** A hidden sender reads as its tablet alias, if any, else as "???". / 被隐藏的发送者若有平板别名则显示别名，否则显示「???」。 */
    private static TabletSnapshot.ChatRow hiddenChatRow(GameWorldComponent game, TabletChannel channel,
                                                        @Nullable UUID sender, String message) {
        String alias = TabletAnonymousAliases.aliasFor(game, channel, sender);
        return alias == null ? TabletSnapshot.ChatRow.hidden(message) : new TabletSnapshot.ChatRow(null, alias, message);
    }

    private static List<TabletSnapshot.PlayerRow> connectionRows(
            ServerWorld world,
            Map<UUID, TabletChannelResolver.Access> roster,
            @Nullable TabletChannel channel,
            UUID viewerUuid,
            Set<UUID> links,
            int tasksDone
    ) {
        if (channel == null || channel.isProximity()) {
            // No member list on the public channel: listing nearby holders would be a radar through walls.
            // 公共频道没有成员列表：列出附近的持有者等同于穿墙雷达。
            return List.of();
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        Comparator<ServerPlayerEntity> byName =
                Comparator.comparing(player -> player.getName().getString(), String.CASE_INSENSITIVE_ORDER);
        Comparator<ServerPlayerEntity> order = channel.anonymousSenders()
                ? Comparator.<ServerPlayerEntity, Boolean>comparing(player -> !player.getUuid().equals(viewerUuid))
                        .thenComparing(byName)
                : byName;
        List<TabletSnapshot.PlayerRow> visible = roster.entrySet().stream()
                .filter(entry -> entry.getValue().isMember(channel))
                // The team channel lists the viewer's own team only. / 团队频道只列出查看者自己的队伍。
                .filter(entry -> sharesChannelGroup(world, channel, viewerUuid, entry.getKey()))
                // Hidden members (unlinked, or police before the task unlock) are dropped before any player lookup,
                // so their UUID/name never reach the row; a locked police viewer is left with only their own row.
                // 被隐藏的成员（未互认，或任务解锁前的义警）在查找玩家之前就被剔除，其 UUID/名字不会进入行数据；
                // 未解锁的义警查看者只剩自己这一行。
                .filter(entry -> TabletIdentityRules.revealsIdentity(channel, viewerUuid, entry.getKey(), links, tasksDone))
                .map(entry -> world.getServer().getPlayerManager().getPlayer(entry.getKey()))
                .filter(Objects::nonNull)
                .sorted(order)
                .map(player -> new TabletSnapshot.PlayerRow(
                        player.getUuid(), player.getName().getString(), game.hasAnyRole(player.getUuid())))
                .toList();
        // Hidden members with a tablet alias (the Commander in the killer channel) appear once per alias, without
        // their UUID or name. / 带平板别名的被隐藏成员（杀手频道中的指挥官）每个别名出现一次，不含其 UUID 或名字。
        Set<String> aliases = new LinkedHashSet<>();
        for (var entry : roster.entrySet()) {
            if (entry.getValue().isMember(channel)
                    && !TabletIdentityRules.revealsIdentity(channel, viewerUuid, entry.getKey(), links, tasksDone)) {
                String alias = TabletAnonymousAliases.aliasFor(game, channel, entry.getKey());
                if (alias != null) aliases.add(alias);
            }
        }
        if (aliases.isEmpty()) {
            return visible;
        }
        List<TabletSnapshot.PlayerRow> withAliases = new ArrayList<>(visible);
        aliases.forEach(alias -> withAliases.add(TabletSnapshot.PlayerRow.anonymousAlias(alias)));
        return withAliases;
    }

    private static List<TabletSnapshot.SuspectRow> suspectRows(
            ServerWorld world,
            TabletWorldComponent tablet,
            UUID viewerUuid,
            Set<UUID> electorate
    ) {
        int required = TabletRules.requiredTwoThirds(electorate.size());
        return tablet.suspects().stream()
                .sorted(Comparator.comparing(uuid -> playerName(world, uuid), String.CASE_INSENSITIVE_ORDER))
                .map(uuid -> {
                    // The viewer's own track of this suspect only (v12); absolute ticks, so a running one leaves the
                    // snapshot unchanged. 只含查看者自己对该嫌疑人的追查（v12）；为绝对 tick，进行中的追查不会改变快照。
                    TabletWorldComponent.SuspectTrack track = tablet.suspectTrack(viewerUuid, uuid);
                    return new TabletSnapshot.SuspectRow(
                            uuid,
                            playerName(world, uuid),
                            tablet.removalApprovals(uuid).size(),
                            required,
                            tablet.removalApprovals(uuid).contains(viewerUuid),
                            track.revealStartTick(),
                            track.revealEndTick(),
                            track.cooldownEndTick()
                    );
                })
                .toList();
    }

    private static TabletSnapshot.Meeting meetingSnapshot(
            ServerWorld world,
            TabletWorldComponent tablet,
            ServerPlayerEntity viewer,
            Set<UUID> electorate
    ) {
        TabletWorldComponent.Meeting meeting = tablet.meeting();
        if (meeting == null) {
            return TabletSnapshot.Meeting.inactive();
        }

        Map<UUID, Integer> voteCounts = validVoteCounts(world, tablet, meeting, electorate);
        return new TabletSnapshot.Meeting(
                true,
                TabletRules.deadlineTick(world.getTime(), meeting.ticksRemaining()),
                meeting.isConfirmed(viewer.getUuid()),
                meeting.isAbstaining(viewer.getUuid()),
                meeting.voteFor(viewer.getUuid()).orElse(null),
                GameWorldComponent.KEY.get(world).getAllPlayers().stream()
                        .sorted(Comparator.comparing(uuid -> playerName(world, uuid), String.CASE_INSENSITIVE_ORDER))
                        .map(uuid -> new TabletSnapshot.VoteTarget(
                                uuid,
                                playerName(world, uuid),
                                isSelectableMeetingTarget(world, tablet, uuid),
                                voteCounts.getOrDefault(uuid, 0)
                        ))
                        .toList()
        );
    }

    private static void finishMeeting(SyncPass pass) {
        ServerWorld world = pass.world();
        TabletWorldComponent tablet = TabletWorldComponent.KEY.get(world);
        TabletWorldComponent.Meeting meeting = tablet.meeting();
        if (meeting == null) {
            return;
        }

        Optional<UUID> winner = TabletRules.uniqueHighestVote(validVoteCounts(world, tablet, meeting, pass.electorate()));
        UUID caller = meeting.caller();
        tablet.clearMeeting();
        tablet.startMeetingCooldown(world.getTime());
        if (winner.isPresent()) {
            boolean added = tablet.addSuspect(winner.get());
            broadcastToChannelMembers(pass, TabletChannel.POLICE, Text.translatable(
                    "message.sparkdlc.tablet.suspect_added",
                    playerName(world, winner.get())
            ));
            if (added) {
                AchievementRecords.tabletSuspect(world, winner.get(), caller);
            }
        } else {
            broadcastToChannelMembers(pass, TabletChannel.POLICE,
                    Text.translatable("message.sparkdlc.tablet.suspect_tie"));
        }
        syncChannelMembers(pass, TabletChannel.POLICE);
    }

    private static Map<UUID, Integer> validVoteCounts(
            ServerWorld world,
            TabletWorldComponent tablet,
            TabletWorldComponent.Meeting meeting,
            Set<UUID> electorate
    ) {
        LinkedHashMap<UUID, Integer> voteCounts = new LinkedHashMap<>();
        for (Map.Entry<UUID, UUID> entry : meeting.votes().entrySet()) {
            if (!electorate.contains(entry.getKey()) || !isSelectableMeetingTarget(world, tablet, entry.getValue())) {
                continue;
            }
            voteCounts.merge(entry.getValue(), 1, Integer::sum);
        }
        return voteCounts;
    }

    private static boolean isSelectableMeetingTarget(ServerWorld world, TabletWorldComponent tablet, UUID targetUuid) {
        return GameWorldComponent.KEY.get(world).hasAnyRole(targetUuid) && !tablet.isSuspect(targetUuid);
    }

    /**
     * Gate shared by every meeting/suspect action: tablet first, then the police view, before any meeting state is read.
     * 所有会议/嫌疑人操作的共同闸门：先校验平板，再校验义警视图，之后才读取任何会议状态。
     */
    private static @Nullable TabletChannelResolver.Access meetingFeatureAccess(ServerPlayerEntity player) {
        if (!TabletAccess.carriesTablet(player)) {
            player.sendMessage(Text.translatable("message.sparkdlc.tablet.meeting_denied"), true);
            return null;
        }
        TabletChannelResolver.Access access = TabletChannelResolver.access(player);
        if (!access.viewsMeetingFeatures()) {
            player.sendMessage(Text.translatable("message.sparkdlc.tablet.feature_unavailable"), true);
            return null;
        }
        return access;
    }

    /** Resolves the roster once and prunes approvals against the police electorate. / 解析一次名册并按义警选民清理赞成票。 */
    private static SyncPass prepare(ServerWorld world) {
        List<ServerPlayerEntity> holders = TabletAccess.tabletHolders(world);
        Map<UUID, TabletChannelResolver.Access> roster = TabletChannelResolver.roster(holders);
        Set<UUID> electorate = TabletAccess.policeElectorate(roster);
        TabletWorldComponent.KEY.get(world).pruneRemovalApprovals(electorate);
        return new SyncPass(world, holders, roster, electorate);
    }

    private static void syncAll(SyncPass pass) {
        for (ServerPlayerEntity holder : pass.holders()) {
            pushSnapshot(holder, buildSnapshot(holder, pass.roster()));
        }
        revokeStaleViewers(pass);
    }

    private static void syncChannelMembers(SyncPass pass, TabletChannel channel) {
        for (ServerPlayerEntity member : TabletAccess.channelMembers(pass.holders(), pass.roster(), channel)) {
            pushSnapshot(member, buildSnapshot(member, pass.roster()));
        }
    }

    private static void broadcastToChannelMembers(SyncPass pass, TabletChannel channel, Text message) {
        for (ServerPlayerEntity member : TabletAccess.channelMembers(pass.holders(), pass.roster(), channel)) {
            member.sendMessage(message, true);
        }
    }

    private static void resyncThrottled(ServerPlayerEntity player) {
        if (acceptSnapshotRequest(player)) {
            syncTo(player);
        }
    }

    /**
     * Security guard: per-player rate gate ({@link TabletRules#acceptAction}) for C2S packets that change tablet state
     * and fan snapshots out. Charged only once every validation (and, for votes and confirms, the repeat check) has
     * passed, so refused packets and repeated ballots cost nothing; an overdrawn packet is dropped silently (nothing
     * changed, so the client's view is still current).
     * 安全闸门：对改变平板状态并群发快照的 C2S 数据包按玩家限流（TabletRules#acceptAction）。只在所有校验（投票与确认还包括
     * 重复检查）通过后才扣除，被拒绝的数据包与重复的选票不消耗预算；预算透支的数据包被静默丢弃（状态未变，客户端视图仍是最新的）。
     */
    private static boolean acceptAction(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        return TabletWorldComponent.KEY.get(world).tryAcceptAction(player.getUuid(), world.getTime());
    }

    private static boolean acceptSnapshotRequest(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        return TabletWorldComponent.KEY.get(world).tryAcceptSnapshotRequest(
                player.getUuid(),
                world.getTime(),
                TabletRules.SNAPSHOT_REQUEST_INTERVAL_TICKS
        );
    }

    /**
     * Sends an empty snapshot to tracked viewers that no longer hold a tablet here; runs after the holder loop so a
     * round clear (which keeps the tracked set) still revokes every stale client view.
     * 向已不在此处持有平板的已跟踪观看者发送空快照；在持有者循环之后执行，确保清局（保留跟踪集合）后仍能撤销所有过期视图。
     */
    private static void revokeStaleViewers(SyncPass pass) {
        TabletWorldComponent tablet = TabletWorldComponent.KEY.get(pass.world());
        for (UUID uuid : tablet.syncedViewers()) {
            if (pass.roster().containsKey(uuid)) {
                continue;
            }
            tablet.forgetSyncedViewer(uuid);
            ServerPlayerEntity player = pass.world().getServer().getPlayerManager().getPlayer(uuid);
            // A holder in another world is synced by that world's pass. / 在其他世界持有平板的玩家由该世界的轮次同步。
            if (player != null && !TabletAccess.carriesTablet(player)) {
                sendPacket(player, TabletSnapshot.empty());
            }
        }
    }

    private static void revoke(ServerPlayerEntity player) {
        TabletWorldComponent.KEY.get(player.getServerWorld()).forgetSyncedViewer(player.getUuid());
        sendPacket(player, TabletSnapshot.empty());
    }

    private static void sendSnapshot(ServerPlayerEntity player, TabletSnapshot snapshot) {
        if (sendPacket(player, snapshot)) {
            TabletWorldComponent.KEY.get(player.getServerWorld()).markSyncedViewer(player.getUuid());
        }
    }

    /**
     * Fan-out send: skipped when the client already holds an equal snapshot (records compare deeply).
     * 群发：客户端已持有相同快照时跳过（record 逐层比较）。
     */
    private static void pushSnapshot(ServerPlayerEntity player, TabletSnapshot snapshot) {
        if (snapshot.equals(SENT_SNAPSHOTS.get(player.getUuid()))) {
            TabletWorldComponent.KEY.get(player.getServerWorld()).markSyncedViewer(player.getUuid());
            return;
        }
        sendSnapshot(player, snapshot);
    }

    private static void forgetSentSnapshot(@Nullable ServerPlayerEntity player) {
        if (player != null) {
            SENT_SNAPSHOTS.remove(player.getUuid());
        }
    }

    /**
     * Clients without the current (v13) payload are skipped instead of being disconnected by unknown bytes. Every
     * snapshot that goes out, empty ones included, becomes what that client holds.
     * 未注册当前（v13）负载的客户端直接跳过，避免因未知字节断线。每份发出的快照（包括空快照）都记为该客户端当前持有的快照。
     */
    private static boolean sendPacket(ServerPlayerEntity player, TabletSnapshot snapshot) {
        if (!ServerPlayNetworking.canSend(player, SyncTabletSnapshotS2CPacket.ID)) {
            return false;
        }
        ServerPlayNetworking.send(player, new SyncTabletSnapshotS2CPacket(snapshot));
        SENT_SNAPSHOTS.put(player.getUuid(), snapshot);
        return true;
    }

    private static String playerName(ServerWorld world, UUID uuid) {
        ServerPlayerEntity online = world.getServer().getPlayerManager().getPlayer(uuid);
        if (online != null) {
            return online.getName().getString();
        }
        GameProfile profile = GameWorldComponent.KEY.get(world).getGameProfiles().get(uuid);
        return profile == null ? uuid.toString() : profile.getName();
    }

    private record SyncPass(
            ServerWorld world,
            List<ServerPlayerEntity> holders,
            Map<UUID, TabletChannelResolver.Access> roster,
            Set<UUID> electorate
    ) {
    }
}
