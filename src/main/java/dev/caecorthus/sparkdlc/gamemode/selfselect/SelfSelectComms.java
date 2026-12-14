package dev.caecorthus.sparkdlc.gamemode.selfselect;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.StringHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Who may talk to whom during the opening of a self-select round (owner 2026-12-14): the killers may not communicate
 * and nobody learns who is picking, so every participant is silent in public chat and voice, while the Witch faction
 * and Team Jiahao each get a private text chat (the opening screen's own chat) and a temporary Simple Voice Chat group
 * nobody else hears. {@link SelfSelectService} opens this when the opening begins and closes it when the opening ends
 * or is abandoned.
 * <p>
 * The whole state is one immutable {@link State} behind a volatile field: the server thread replaces it, and the
 * Simple Voice Chat thread reads it through {@link #isSilenced}, {@link #talkGroupOf} and {@link #mayHear}. Simple
 * Voice Chat is optional, so this class names none of its types: the voice plugin installs a
 * {@link SelfSelectVoiceBackend} at its {@code initialize}, and without the mod the text half works alone.
 * <p>
 * 自选局开局阶段谁能与谁交流（所有者 2026-12-14）：杀手不能交流，且没有人能得知谁在自选，因此所有参与者在公共聊天与语音中都保持
 * 沉默；魔女阵营与嘉豪阵营各有一个私密文字聊天（开局界面自带的聊天）和一个旁人听不到的临时 Simple Voice Chat 群组。
 * {@link SelfSelectService} 在开局阶段开始时打开它，在阶段结束或被放弃时关闭它。
 * 全部状态是 volatile 字段后的一份不可变 {@link State}：服务端线程整体替换它，Simple Voice Chat 线程通过 {@link #isSilenced}、
 * {@link #talkGroupOf} 与 {@link #mayHear} 读取。Simple Voice Chat 是可选模组，因此本类不引用它的任何类型：语音插件在其
 * {@code initialize} 中安装一个 {@link SelfSelectVoiceBackend}；没有该模组时文字部分独立工作。
 */
public final class SelfSelectComms {
    /** Action-bar line for a participant whose public chat line was refused. / 参与者的公共聊天被拒绝时的动作栏提示。 */
    public static final String SILENT_KEY = "message.sparkdlc.self_select.silent";

    /** Faction chat lines one sender may post within {@link #CHAT_WINDOW_TICKS}. / 单个发送者在 {@link #CHAT_WINDOW_TICKS} 内可发送的阵营聊天行数。 */
    static final int CHAT_LINES_PER_WINDOW = 3;
    /** The length of the rate-limit window, in server ticks (one second). / 限流窗口的长度（服务端刻，一秒）。 */
    static final int CHAT_WINDOW_TICKS = 20;

    /**
     * One opening's communication rules. Immutable, so the voice thread may read it without a lock.
     * 一次开局阶段的交流规则。不可变，因此语音线程无需加锁即可读取。
     */
    private record State(Set<UUID> participants, Map<UUID, SelfSelectComponent.Seat> seatOf,
                         Map<SelfSelectComponent.Seat, Set<UUID>> groups) {
    }

    /** Null while nothing is open. / 未打开时为 null。 */
    private static volatile @Nullable State state;
    /** The private voice channels; null without Simple Voice Chat. / 私密语音频道；没有 Simple Voice Chat 时为 null。 */
    private static volatile @Nullable SelfSelectVoiceGroups voice;
    /** Server thread only: the server ticks of each sender's recent faction chat lines. / 仅服务端线程：每名发送者最近几行阵营聊天所在的服务端刻。 */
    private static final Map<UUID, Deque<Integer>> RECENT_LINES = new HashMap<>();

    private SelfSelectComms() {
    }

    /**
     * Start-up: a stopping server closes the opening, and a player who leaves is forgotten by the rate limit and by
     * the voice half (they stay a member: when they come back, the faction chat reaches them again and the voice
     * plugin puts them back into their channel). Neither listener answers an ordered event.
     * 启动：服务器停止时关闭开局阶段的交流；玩家离开时，限流与语音部分忘掉他（成员身份保留：他回来后阵营聊天重新送达，语音插件
     * 把他放回频道）。两个监听器都不回答任何有序事件。
     */
    public static void register() {
        ServerLifecycleEvents.SERVER_STOPPING.register(SelfSelectComms::close);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID uuid = handler.getPlayer().getUuid();
            RECENT_LINES.remove(uuid);
            SelfSelectVoiceGroups channels = voice;
            if (channels != null) {
                channels.forget(uuid);
            }
        });
    }

    /**
     * Called by the voice plugin at its {@code initialize}; never called without Simple Voice Chat.
     * 由语音插件在其 {@code initialize} 中调用；没有 Simple Voice Chat 时不会被调用。
     */
    public static void installVoiceBackend(SelfSelectVoiceBackend backend) {
        voice = new SelfSelectVoiceGroups(backend);
    }

    /**
     * Server thread, from the voice plugin: this player's voice chat has just connected. A member of a talk group
     * (one who came back, or whose voice chat connected late) is put into the group's channel.
     * 服务端线程，由语音插件调用：该玩家的语音刚刚连上。可交流分组的成员（重新进服的，或语音连接较晚的）会被放进该分组的频道。
     */
    public static void voiceConnected(UUID player) {
        SelfSelectComponent.Seat seat = talkGroupOf(player);
        SelfSelectVoiceGroups channels = voice;
        if (seat != null && channels != null) {
            channels.join(player, seat);
        }
    }

    /**
     * Starts the silence and the private channels. {@code participants} are all players of the held start;
     * {@code talkGroups} maps each seat that {@link SelfSelectComponent.Seat#talks()} to its members. A seat that
     * does not talk is ignored (the killers never get a channel, whatever is passed), a member of a talk group is a
     * participant, and a player listed in two groups stays in the first. An opening still open is closed first.
     * 开始沉默与私密频道。{@code participants} 为被按住那次开局的全部玩家；{@code talkGroups} 把每个可交流分组映射到其成员。
     * 不可交流的分组会被忽略（无论传入什么，杀手都不会得到频道），可交流分组的成员必然是参与者，同时出现在两个分组里的玩家留在
     * 第一个分组。仍处于打开状态的上一次开局会先被关闭。
     */
    static void open(MinecraftServer server, Collection<UUID> participants,
                     Map<SelfSelectComponent.Seat, Set<UUID>> talkGroups) {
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
        State opened = new State(Set.copyOf(everyone), Map.copyOf(seatOf), Map.copyOf(groups));
        state = opened;
        SelfSelectVoiceGroups channels = voice;
        try {
            if (channels != null) {
                channels.open(opened.groups());
            }
        } catch (RuntimeException exception) {
            // The voice mod refused something: the silence and the faction chat stand without the channels.
            // 语音模组拒绝了某个操作：没有语音频道时，沉默与阵营聊天依然成立。
            SparkDLC.LOGGER.warn("Self-select opening: the private voice channels could not be opened", exception);
        }
    }

    /**
     * Ends the silence and removes the private channels; safe to call when nothing is open. The members leave their
     * channels before the silence ends, so no voice of a channel is ever public.
     * 结束沉默并移除私密频道；未打开时调用也安全。成员先离开频道，沉默再结束，因此频道里的声音不会有任何一刻公开。
     */
    static void close(MinecraftServer server) {
        if (state == null) {
            return;
        }
        SelfSelectVoiceGroups channels = voice;
        try {
            if (channels != null) {
                channels.close(onlinePlayers(server));
            }
        } catch (RuntimeException exception) {
            SparkDLC.LOGGER.warn("Self-select opening: the private voice channels could not be closed", exception);
        }
        state = null;
        RECENT_LINES.clear();
    }

    private static List<UUID> onlinePlayers(MinecraftServer server) {
        List<UUID> online = new ArrayList<>();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            online.add(player.getUuid());
        }
        return online;
    }

    /** Any thread: whether an opening's rules are in force. / 任意线程：开局阶段的交流规则是否生效。 */
    public static boolean isOpen() {
        return state != null;
    }

    /** Any thread: whether the opening concerns this player. / 任意线程：该玩家是否为开局阶段的参与者。 */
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
     * Any thread (the voice thread asks it): a participant outside every talk group has no microphone during the
     * opening. A player the opening does not concern is never silenced.
     * 任意线程（语音线程会调用）：不在任何可交流分组中的参与者在开局阶段没有麦克风。与开局阶段无关的玩家从不被静音。
     */
    public static boolean isSilenced(@Nullable UUID player) {
        State current = state;
        return current != null && player != null && current.participants().contains(player)
                && !current.seatOf().containsKey(player);
    }

    /**
     * Any thread (the voice thread asks it for every voice packet on its way to one listener): a participant's voice
     * reaches only the members of the speaker's own talk group, whatever route it takes (the private channel,
     * proximity after the speaker left that channel by hand, or a relay another plugin builds). A speaker the opening
     * does not concern is heard as always.
     * 任意线程（语音线程对每个发往某名听者的语音包调用）：参与者的声音只会到达说话者所在可交流分组的成员，无论走哪条路
     * （私密频道、说话者手动退出频道后的近距离语音，或其他插件构造的转发）。与开局阶段无关的说话者照常被听到。
     */
    public static boolean mayHear(@Nullable UUID speaker, @Nullable UUID listener) {
        State current = state;
        if (current == null || speaker == null || !current.participants().contains(speaker)) {
            return true;
        }
        SelfSelectComponent.Seat group = current.seatOf().get(speaker);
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
     * One line of faction chat from a client; relayed to the sender's group or dropped. Dropped: nothing is open, the
     * sender is in no talk group, the cleaned line is empty, or the sender already posted
     * {@link #CHAT_LINES_PER_WINDOW} lines within {@link #CHAT_WINDOW_TICKS}. A relayed line is written to the server
     * log, since it passes vanilla chat by and moderation needs a trace.
     * 来自客户端的一行阵营聊天；转发给发送者的分组或丢弃。丢弃的情形：未打开、发送者不在任何可交流分组、清理后的内容为空，或发送者
     * 在 {@link #CHAT_WINDOW_TICKS} 内已发送 {@link #CHAT_LINES_PER_WINDOW} 行。被转发的内容会写入服务端日志：它绕过了原版
     * 聊天，管理需要留痕。
     */
    static void onChat(ServerPlayerEntity sender, String text) {
        State current = state;
        MinecraftServer server = sender.getServer();
        if (current == null || server == null) {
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
        while (!recent.isEmpty() && (now - recent.peekFirst() >= CHAT_WINDOW_TICKS || now < recent.peekFirst())) {
            recent.removeFirst();
        }
        if (recent.size() >= CHAT_LINES_PER_WINDOW) {
            return false;
        }
        recent.addLast(now);
        return true;
    }
}
