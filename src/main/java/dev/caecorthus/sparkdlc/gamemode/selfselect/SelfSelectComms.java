package dev.caecorthus.sparkdlc.gamemode.selfselect;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.StringHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Who may talk to whom during the opening of a self-select round (owner 2026-12-14): the killers may not communicate
 * and nobody learns who is picking, so every participant is silent in public chat and voice, while the Witch faction
 * and Team Jiahao each get a private text chat (the opening screen's own chat) and a private voice line: the server
 * relays a member's microphone to the other members of the same group and to nobody else. {@link SelfSelectService}
 * opens this when the opening begins and closes it when the opening ends or is abandoned.
 * <p>
 * No Simple Voice Chat group is used (2026-12-14): Wathe puts every player inside the play area in no group once a
 * second while the game is STARTING, and Simple Voice Chat tells every client who shares a group with whom, which
 * would give the two factions away. A relay leaves nothing on any client but the voice itself.
 * <p>
 * The whole state is one immutable {@link State} behind a volatile field: the server thread replaces it, and the
 * Simple Voice Chat thread reads it through {@link #isParticipant}, {@link #voiceRecipients} and {@link #mayHear}.
 * Simple Voice Chat is optional, so this class names none of its types: the voice plugin only asks these three rules
 * and does the relaying itself, and without the mod the text half works alone.
 * <p>
 * Emotes (owner 2026-12-14, "能不能多来一个沟通的方式？（杀手阵营也可以用）") are the third channel and the only one the
 * killers have: a fixed vocabulary ({@link SelfSelectEmote}), relayed inside the sender's signal group. The signal
 * groups are the two talk groups plus the killers; being a signal group gives the killers no text line and no voice,
 * and they stay as silent in public as everyone else. A killer's emote is relayed under the killer's number, never
 * under the name or UUID.
 * <p>
 * 自选局开局阶段谁能与谁交流（所有者 2026-12-14）：杀手不能交流，且没有人能得知谁在自选，因此所有参与者在公共聊天与语音中都保持
 * 沉默；魔女阵营与嘉豪阵营各有一个私密文字聊天（开局界面自带的聊天）和一条私密语音线路：服务端把成员的麦克风转发给同组的其他
 * 成员，不发给其他任何人。{@link SelfSelectService} 在开局阶段开始时打开它，在阶段结束或被放弃时关闭它。
 * 不使用任何 Simple Voice Chat 群组（2026-12-14）：游戏处于 STARTING 时，Wathe 每秒把游玩区域内的每名玩家移出群组；而 Simple
 * Voice Chat 会把“谁与谁同组”告诉所有客户端，这会暴露两个阵营。转发在任何客户端上都只留下声音本身。
 * 全部状态是 volatile 字段后的一份不可变 {@link State}：服务端线程整体替换它，Simple Voice Chat 线程通过 {@link #isParticipant}、
 * {@link #voiceRecipients} 与 {@link #mayHear} 读取。Simple Voice Chat 是可选模组，因此本类不引用它的任何类型：语音插件只询问这
 * 三条规则并自行转发；没有该模组时文字部分独立工作。
 * 表情（所有者 2026-12-14：“能不能多来一个沟通的方式？（杀手阵营也可以用）”）是第三条通道，也是杀手唯一的通道：固定的词汇表
 * （{@link SelfSelectEmote}），在发送者的信号分组内转发。信号分组即两个可交流分组加上杀手；成为信号分组并不给杀手文字频道或语音，
 * 他们在公共频道里仍与其他人一样沉默。杀手的表情以其编号转发，绝不带名字或 UUID。
 */
public final class SelfSelectComms {
    /** Action-bar line for a participant whose public chat line was refused. / 参与者的公共聊天被拒绝时的动作栏提示。 */
    public static final String SILENT_KEY = "message.sparkdlc.self_select.silent";

    /** Faction chat lines one sender may post within {@link #CHAT_WINDOW_TICKS}. / 单个发送者在 {@link #CHAT_WINDOW_TICKS} 内可发送的阵营聊天行数。 */
    static final int CHAT_LINES_PER_WINDOW = 3;
    /** The length of the rate-limit window, in server ticks (one second). / 限流窗口的长度（服务端刻，一秒）。 */
    static final int CHAT_WINDOW_TICKS = 20;
    /** Emotes one sender may post within {@link #CHAT_WINDOW_TICKS}; counted apart from the chat lines. / 单个发送者在 {@link #CHAT_WINDOW_TICKS} 内可发送的表情数；与聊天行分开计数。 */
    public static final int EMOTES_PER_WINDOW = 2;

    /**
     * One opening's communication rules. Immutable, so the voice thread may read it without a lock.
     * 一次开局阶段的交流规则。不可变，因此语音线程无需加锁即可读取。
     */
    private record State(Set<UUID> participants, Map<UUID, SelfSelectComponent.Seat> seatOf,
                         Map<SelfSelectComponent.Seat, Set<UUID>> groups, Map<UUID, Integer> killerNumbers) {
        /**
         * The signal group of a player: the talk group, or {@link SelfSelectComponent.Seat#KILLER} for a numbered
         * killer; null for everybody else. The talk rules above never ask this: a killer is in no talk group.
         * 某名玩家的信号分组：其可交流分组；有编号的杀手为 {@link SelfSelectComponent.Seat#KILLER}；其他人为 null。上面的交流
         * 规则从不询问本方法：杀手不在任何可交流分组中。
         */
        @Nullable SelfSelectComponent.Seat signalGroupOf(UUID player) {
            SelfSelectComponent.Seat talk = seatOf.get(player);
            return talk != null ? talk : killerNumbers.containsKey(player) ? SelfSelectComponent.Seat.KILLER : null;
        }

        Set<UUID> signalMembers(SelfSelectComponent.Seat group) {
            return group == SelfSelectComponent.Seat.KILLER ? killerNumbers.keySet() : groups.getOrDefault(group, Set.of());
        }
    }

    /** Null while nothing is open. / 未打开时为 null。 */
    private static volatile @Nullable State state;
    /** Server thread only: the server ticks of each sender's recent faction chat lines. / 仅服务端线程：每名发送者最近几行阵营聊天所在的服务端刻。 */
    private static final Map<UUID, Deque<Integer>> RECENT_LINES = new HashMap<>();
    /** Server thread only: the server ticks of each sender's recent emotes. / 仅服务端线程：每名发送者最近几个表情所在的服务端刻。 */
    private static final Map<UUID, Deque<Integer>> RECENT_EMOTES = new HashMap<>();

    private SelfSelectComms() {
    }

    /**
     * Start-up: a stopping server closes the opening. A player who leaves the server is not handled here:
     * {@link SelfSelectService#left} tells {@link #forget}, together with the opening itself. The listener answers no
     * ordered event.
     * 启动：服务器停止时关闭开局阶段的交流。玩家离开服务器不在这里处理：由 {@link SelfSelectService#left} 连同开局阶段本身一起
     * 通知 {@link #forget}。该监听器不回答任何有序事件。
     */
    public static void register() {
        ServerLifecycleEvents.SERVER_STOPPING.register(SelfSelectComms::close);
    }

    /**
     * Starts the silence and the two private lines. {@code participants} are all players of the held start;
     * {@code talkGroups} maps each seat that {@link SelfSelectComponent.Seat#talks()} to its members. A seat that
     * does not talk is ignored (the killers never get a line, whatever is passed), a member of a talk group is a
     * participant, and a player listed in two groups stays in the first. An opening still open is replaced.
     * 开始沉默与两条私密线路。{@code participants} 为被按住那次开局的全部玩家；{@code talkGroups} 把每个可交流分组映射到其成员。
     * 不可交流的分组会被忽略（无论传入什么，杀手都不会得到线路），可交流分组的成员必然是参与者，同时出现在两个分组里的玩家留在
     * 第一个分组。仍处于打开状态的上一次开局会被替换。
     */
    static void open(MinecraftServer server, Collection<UUID> participants,
                     Map<SelfSelectComponent.Seat, Set<UUID>> talkGroups) {
        open(server, participants, talkGroups, Map.of());
    }

    /**
     * As {@link #open(MinecraftServer, Collection, Map)}, with the killers' numbers ({@link
     * SelfSelectOpening#killerNumbers}): the numbered killers are the third signal group, which may only send emotes.
     * A numbered killer is a participant; one who is also listed in a talk group stays in the talk group and is no
     * numbered killer, and a number below 1 is ignored.
     * 同 {@link #open(MinecraftServer, Collection, Map)}，并带上杀手的编号（{@link SelfSelectOpening#killerNumbers}）：有编号的
     * 杀手是第三个信号分组，只能发送表情。有编号的杀手必然是参与者；同时出现在可交流分组里的玩家留在可交流分组、不算有编号的杀手；
     * 小于 1 的编号被忽略。
     */
    static void open(MinecraftServer server, Collection<UUID> participants,
                     Map<SelfSelectComponent.Seat, Set<UUID>> talkGroups, Map<UUID, Integer> killerNumbers) {
        close(server);
        Set<UUID> everyone = new HashSet<>(participants);
        Map<UUID, SelfSelectComponent.Seat> seatOf = new HashMap<>();
        Map<SelfSelectComponent.Seat, Set<UUID>> groups = new EnumMap<>(SelfSelectComponent.Seat.class);
        for (SelfSelectComponent.Seat seat : SelfSelectComponent.Seat.values()) {
            Set<UUID> members = talkGroups.get(seat);
            if (!seat.talks() || members == null) {
                continue;
            }
            Set<UUID> kept = new HashSet<>();
            for (UUID member : members) {
                if (seatOf.putIfAbsent(member, seat) == null) {
                    kept.add(member);
                }
            }
            if (!kept.isEmpty()) {
                everyone.addAll(kept);
                groups.put(seat, Set.copyOf(kept));
            }
        }
        Map<UUID, Integer> numbers = new HashMap<>();
        killerNumbers.forEach((killer, number) -> {
            if (number != null && number > 0 && !seatOf.containsKey(killer)) {
                numbers.put(killer, number);
                everyone.add(killer);
            }
        });
        state = new State(Set.copyOf(everyone), Map.copyOf(seatOf), Map.copyOf(groups), Map.copyOf(numbers));
    }

    /**
     * Ends the silence and the private lines; safe to call when nothing is open. Nothing has to be undone: the
     * opening never changed anybody's voice chat state.
     * 结束沉默与私密线路；未打开时调用也安全。没有任何需要撤销的东西：开局阶段从未改动任何人的语音状态。
     */
    static void close(MinecraftServer server) {
        state = null;
        RECENT_LINES.clear();
        RECENT_EMOTES.clear();
    }

    /**
     * Server thread: a participant left the server, so the opening no longer knows them
     * ({@link SelfSelectOpening#forget}) and neither do these rules. The snapshot is replaced by one without them
     * (participants, seat lookup and group membership at once, so the voice thread never sees half of it): if they
     * come back before the opening ends they are an outsider like any other late joiner, neither silenced nor inside
     * a faction's chat or voice relay. Their rate-limit entry goes too. Safe for a player the opening does not
     * concern and while nothing is open.
     * 服务端线程：一名参与者离开了服务器，开局阶段从此不再认识他（{@link SelfSelectOpening#forget}），这些规则也一样。快照被替换为
     * 不含他的一份（参与者、分组查询与分组成员同时替换，语音线程不会看到只改了一半的状态）：若他在开局阶段结束前回来，就与其他
     * 中途加入的玩家一样是局外人，既不被沉默，也不在任何阵营的聊天或语音转发之内。他的限流记录同样被清除。对与开局阶段无关的
     * 玩家、以及未打开时调用都安全。
     */
    static void forget(UUID player) {
        RECENT_LINES.remove(player);
        RECENT_EMOTES.remove(player);
        State current = state;
        if (current == null || !current.participants().contains(player)) {
            return;
        }
        Set<UUID> participants = new HashSet<>(current.participants());
        participants.remove(player);
        Map<UUID, SelfSelectComponent.Seat> seatOf = new HashMap<>(current.seatOf());
        SelfSelectComponent.Seat seat = seatOf.remove(player);
        Map<SelfSelectComponent.Seat, Set<UUID>> groups = new EnumMap<>(SelfSelectComponent.Seat.class);
        groups.putAll(current.groups());
        if (seat != null) {
            Set<UUID> members = new HashSet<>(groups.get(seat));
            members.remove(player);
            if (members.isEmpty()) {
                groups.remove(seat);
            } else {
                groups.put(seat, Set.copyOf(members));
            }
        }
        // A killer's number goes with them; the others keep theirs. / 杀手的编号随其离开；其他人的编号不变。
        Map<UUID, Integer> numbers = new HashMap<>(current.killerNumbers());
        numbers.remove(player);
        state = new State(Set.copyOf(participants), Map.copyOf(seatOf), Map.copyOf(groups), Map.copyOf(numbers));
    }

    /** Any thread: whether an opening's rules are in force. / 任意线程：开局阶段的交流规则是否生效。 */
    public static boolean isOpen() {
        return state != null;
    }

    /**
     * Any thread (the voice thread asks it for every microphone packet): whether the opening concerns this player.
     * A participant's microphone never takes its ordinary route.
     * 任意线程（语音线程对每个麦克风包调用）：该玩家是否为开局阶段的参与者。参与者的麦克风从不走常规路由。
     */
    public static boolean isParticipant(@Nullable UUID player) {
        State current = state;
        return current != null && player != null && current.participants().contains(player);
    }

    /**
     * Any thread: the talk group of this player, null for everybody else and while nothing is open.
     * 任意线程：该玩家所在的可交流分组；其他人以及未打开时为 null。
     */
    public static @Nullable SelfSelectComponent.Seat talkGroupOf(@Nullable UUID player) {
        State current = state;
        return current == null || player == null ? null : current.seatOf().get(player);
    }

    /**
     * Any thread: the group this player's emotes stay in: the talk group, {@link SelfSelectComponent.Seat#KILLER}
     * for a numbered killer, null for everybody else and while nothing is open.
     * 任意线程：该玩家的表情所在的分组：其可交流分组；有编号的杀手为 {@link SelfSelectComponent.Seat#KILLER}；其他人以及未打开时
     * 为 null。
     */
    public static @Nullable SelfSelectComponent.Seat signalGroupOf(@Nullable UUID player) {
        State current = state;
        return current == null || player == null ? null : current.signalGroupOf(player);
    }

    /**
     * Any thread (the voice thread asks it for every microphone packet of a participant, whose ordinary routing the
     * plugin has cancelled): who the server may relay this speaker's voice to. A member of a talk group reaches the
     * other members of the same group, never themselves; everybody else reaches nobody through the relay (a
     * participant in no group is silent, and a player the opening does not concern is not relayed at all: their
     * microphone is left to its ordinary routing). Whether a recipient's voice chat can take the packet is the
     * plugin's question, asked once per recipient and packet.
     * 任意线程（语音线程对参与者的每个麦克风包调用，其常规路由已被插件取消）：服务端可以把这名说话者的声音转发给谁。可交流分组的
     * 成员只到达同组的其他成员，不含自己；其他任何人都无法通过转发到达任何人（不在分组中的参与者保持沉默；与开局阶段无关的玩家
     * 根本不被转发，其麦克风仍走常规路由）。接收者的语音能否收下这个包由插件判断，每个包对每名接收者只问一次。
     */
    public static Set<UUID> voiceRecipients(@Nullable UUID speaker) {
        State current = state;
        SelfSelectComponent.Seat group = current == null || speaker == null ? null : current.seatOf().get(speaker);
        if (group == null) {
            return Set.of();
        }
        Set<UUID> recipients = new HashSet<>(current.groups().get(group));
        recipients.remove(speaker);
        return recipients;
    }

    /**
     * Any thread (the voice thread asks it for every voice packet on its way to one listener, whoever built it): a
     * participant hears only the members of their own talk group, so one in no group hears nothing, and nobody
     * outside a talk group hears a participant. It is what lets the relay through, and what stops every other route:
     * an outsider's proximity or group voice to a participant, and any relay another plugin builds. Between two
     * players the opening does not concern nothing is decided here.
     * 任意线程（语音线程对每个发往某名听者的语音包调用，无论由谁构造）：参与者只能听到自己所在可交流分组的成员，因此不在分组中的
     * 参与者什么也听不到；分组之外的任何人都听不到参与者。它放行上面的转发，并挡住其他所有途径：局外人发给参与者的近距离或群组
     * 语音，以及其他插件构造的任何转发。两名与开局阶段无关的玩家之间，这里不做任何判定。
     */
    public static boolean mayHear(@Nullable UUID speaker, @Nullable UUID listener) {
        State current = state;
        if (current == null) {
            return true;
        }
        boolean speakerIn = speaker != null && current.participants().contains(speaker);
        boolean listenerIn = listener != null && current.participants().contains(listener);
        if (!speakerIn && !listenerIn) {
            return true;
        }
        SelfSelectComponent.Seat group = speaker == null ? null : current.seatOf().get(speaker);
        return group != null && listener != null && group == current.seatOf().get(listener);
    }

    /**
     * Server thread: true, with an action-bar line, for a participant who tries to write in public while the opening
     * is on (chat, {@code /me}, {@code /say}, {@code /msg}, {@code /tell}, {@code /w}, {@code /teammsg},
     * {@code /tm}). Talk-group members are refused too: their channel is the opening screen's faction chat.
     * 服务端线程：开局阶段进行中，参与者试图公开发言（聊天、{@code /me}、{@code /say}、{@code /msg}、{@code /tell}、
     * {@code /w}、{@code /teammsg}、{@code /tm}）时返回 true 并给出动作栏提示。可交流分组的成员同样被拒绝：他们的频道是开局
     * 界面里的阵营聊天。
     */
    public static boolean refusesPublicText(@Nullable ServerPlayerEntity sender) {
        if (sender == null || !isParticipant(sender.getUuid())) {
            return false;
        }
        sender.sendMessage(Text.translatable(SILENT_KEY), true);
        return true;
    }

    /**
     * One line of faction chat from a client; relayed to the sender's group or dropped. Dropped: nothing is open,
     * the faction is still on display, the sender has no talk group, the cleaned line is empty, or the sender posted
     * {@link #CHAT_LINES_PER_WINDOW} lines within {@link #CHAT_WINDOW_TICKS}. A relayed line is written to the server
     * log, since it passes vanilla chat by and moderation needs a trace.
     * 来自客户端的一行阵营聊天；转发给发送者的分组或丢弃。丢弃的情形：未打开、仍在展示阵营、发送者无可交流分组、清理后为空，或发送者
     * 在 {@link #CHAT_WINDOW_TICKS} 内已发送 {@link #CHAT_LINES_PER_WINDOW} 行。被转发的内容会写入服务端日志：它绕过了原版
     * 聊天，管理需要留痕。
     */
    static void onChat(ServerPlayerEntity sender, String text) {
        State current = state;
        MinecraftServer server = sender.getServer();
        if (current == null || server == null || SelfSelectService.board(server).showingFaction()) {
            return;
        }
        SelfSelectComponent.Seat seat = current.seatOf().get(sender.getUuid());
        if (seat == null) {
            return;
        }
        String line = sanitize(text);
        if (line.isEmpty()
                || !allowsLine(RECENT_LINES.computeIfAbsent(sender.getUuid(), id -> new ArrayDeque<>()),
                server.getTicks())) {
            return;
        }
        String name = sender.getGameProfile().getName();
        SparkDLC.LOGGER.info("[Self-select chat] <{}> ({}) {}", name, seat, line);
        SelfSelectChatS2CPayload payload = new SelfSelectChatS2CPayload(sender.getUuid(), name, line);
        for (UUID member : current.groups().get(seat)) {
            ServerPlayerEntity recipient = server.getPlayerManager().getPlayer(member);
            if (recipient != null && ServerPlayNetworking.canSend(recipient, SelfSelectChatS2CPayload.ID)) {
                ServerPlayNetworking.send(recipient, payload);
            }
        }
    }

    /**
     * One emote from a client; relayed to the sender's signal group, the sender included, or dropped. Dropped: nothing
     * is open, the sender is in no signal group (a viewer, a player the opening does not concern, one who left), the
     * emote is null (an id outside the vocabulary), or the sender already posted {@link #EMOTES_PER_WINDOW} emotes
     * within {@link #CHAT_WINDOW_TICKS}. {@code role} is the role the emote names ("请让我选<身份>！"), resolved by
     * {@link SelfSelectService#emote} from the sender's own offer; it is kept only on an emote that
     * {@link SelfSelectEmote#namesRole()}. A talk-group member's emote carries the sender's UUID and name like a chat
     * line; a killer's carries the number alone ({@link SelfSelectComponent.Mate#numberedId}, an empty name). Like a
     * chat line it is written to the server log.
     * 来自客户端的一个表情；转发给发送者的信号分组（含发送者本人）或丢弃。丢弃的情形：未打开、发送者不在任何信号分组（观看者、与
     * 开局阶段无关的玩家、已离开的玩家）、表情为 null（词汇表之外的 id），或发送者在 {@link #CHAT_WINDOW_TICKS} 内已发送
     * {@link #EMOTES_PER_WINDOW} 个表情。{@code role} 是表情点名的身份（“请让我选<身份>！”），由 {@link SelfSelectService#emote}
     * 从发送者自己的可选名单中解析；只有 {@link SelfSelectEmote#namesRole()} 的表情才保留它。可交流分组成员的表情与聊天行一样带
     * 发送者的 UUID 与名字；杀手的表情只带编号（{@link SelfSelectComponent.Mate#numberedId}，名字为空）。与聊天行一样写入服务端
     * 日志。
     */
    static void onEmote(ServerPlayerEntity sender, @Nullable SelfSelectEmote emote, Optional<Identifier> role) {
        State current = state;
        MinecraftServer server = sender.getServer();
        if (current == null || server == null || emote == null) {
            return;
        }
        UUID uuid = sender.getUuid();
        SelfSelectComponent.Seat group = current.signalGroupOf(uuid);
        if (group == null
                || !allows(RECENT_EMOTES.computeIfAbsent(uuid, id -> new ArrayDeque<>()), server.getTicks(),
                EMOTES_PER_WINDOW)) {
            return;
        }
        Optional<Identifier> named = emote.namesRole() ? role : Optional.empty();
        int number = current.killerNumbers().getOrDefault(uuid, 0);
        String name = sender.getGameProfile().getName();
        SparkDLC.LOGGER.info("[Self-select emote] <{}> ({}) {}{}", name, group, emote,
                named.map(id -> " " + id).orElse(""));
        // The numbered form names nobody: the killers' clients must not learn who a number is.
        // 带编号的形式不点名任何人：杀手的客户端不能得知某个编号是谁。
        SelfSelectEmoteS2CPayload payload = number > 0
                ? new SelfSelectEmoteS2CPayload(SelfSelectComponent.Mate.numberedId(number), "", number, emote.id(), named)
                : new SelfSelectEmoteS2CPayload(uuid, name, 0, emote.id(), named);
        for (UUID member : current.signalMembers(group)) {
            ServerPlayerEntity recipient = server.getPlayerManager().getPlayer(member);
            if (recipient != null && ServerPlayNetworking.canSend(recipient, SelfSelectEmoteS2CPayload.ID)) {
                ServerPlayNetworking.send(recipient, payload);
            }
        }
    }

    /**
     * Plain text of at most {@link SelfSelectChatC2SPayload#MAX_CHARS} characters: line breaks and tabs become
     * spaces, every other character vanilla chat refuses (control characters, the section sign) is dropped, and the
     * ends are trimmed. Empty when nothing is left.
     * 至多 {@link SelfSelectChatC2SPayload#MAX_CHARS} 个字符的纯文本：换行与制表符变为空格，原版聊天拒绝的其他字符（控制字符、
     * 分节符）被丢弃，首尾空白被去掉。什么都不剩时为空串。
     */
    static String sanitize(@Nullable String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder clean = new StringBuilder(Math.min(raw.length(), SelfSelectChatC2SPayload.MAX_CHARS));
        for (int index = 0; index < raw.length(); index++) {
            char c = raw.charAt(index);
            if (c == '\n' || c == '\r' || c == '\t') {
                clean.append(' ');
            } else if (StringHelper.isValidChar(c)) {
                clean.append(c);
            }
        }
        String line = clean.toString().strip();
        if (line.length() > SelfSelectChatC2SPayload.MAX_CHARS) {
            int end = SelfSelectChatC2SPayload.MAX_CHARS;
            // Never cut a surrogate pair in half. / 绝不把一个代理对切成两半。
            if (Character.isHighSurrogate(line.charAt(end - 1))) {
                end--;
            }
            line = line.substring(0, end).strip();
        }
        return line;
    }

    /**
     * The rate limit as a pure rule: {@code recent} holds the ticks of the sender's accepted lines; a line at
     * {@code now} is accepted, and recorded, while fewer than {@link #CHAT_LINES_PER_WINDOW} of them are younger than
     * {@link #CHAT_WINDOW_TICKS}.
     * 限流的纯规则：{@code recent} 保存该发送者已被接受的各行所在的刻；只要其中不足 {@link #CHAT_LINES_PER_WINDOW} 行的年龄
     * 小于 {@link #CHAT_WINDOW_TICKS}，{@code now} 时刻的这一行就被接受并记录。
     */
    static boolean allowsLine(Deque<Integer> recent, int now) {
        return allows(recent, now, CHAT_LINES_PER_WINDOW);
    }

    /**
     * The same rule for any limit: at most {@code limit} accepted entries younger than {@link #CHAT_WINDOW_TICKS}.
     * The emotes use it with {@link #EMOTES_PER_WINDOW} and a record of their own.
     * 同一条规则，适用于任意上限：年龄小于 {@link #CHAT_WINDOW_TICKS} 的已接受条目至多 {@code limit} 条。表情以
     * {@link #EMOTES_PER_WINDOW} 和自己的一份记录使用它。
     */
    static boolean allows(Deque<Integer> recent, int now, int limit) {
        while (!recent.isEmpty() && (now - recent.peekFirst() >= CHAT_WINDOW_TICKS || now < recent.peekFirst())) {
            recent.removeFirst();
        }
        if (recent.size() >= limit) {
            return false;
        }
        recent.addLast(now);
        return true;
    }
}
