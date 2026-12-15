package dev.caecorthus.sparkdlc.client.gamemode.selfselect;

import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectChatLog.Group;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComms;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.View;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectEmote;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectEmoteC2SPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * The emotes of the self-select opening as the client keeps them (owner 2026-12-14): data only, no drawing. Each
 * {@link Line} is one emote the server relayed to the local player's seat group (the killers, the Witch faction or
 * Team Jiahao), with the time it arrived, so the screen can list it in the chat box and pop it out and fade it. The
 * log keeps the last {@link #MAX_LINES} and is emptied exactly when the faction chat is ({@link SelfSelectChatLog}):
 * when the opening ends or the screen's player leaves the world, and when the local player's group changes
 * ({@link #enter}). Apart from {@link #send}, nothing here touches a client class, so game tests can run it on the
 * server. Client thread only.
 * <p>
 * 客户端保存的自选开局阶段表情（所有者 2026-12-14）：只有数据，不含绘制。每个 {@link Line} 是服务端转发给本地玩家所在阵营分组
 * （杀手、魔女阵营或嘉豪阵营）的一个表情，并带有到达时间，供界面把它列在聊天框里、弹出并淡出。日志只保留最近 {@link #MAX_LINES}
 * 条，并且恰好在阵营聊天（{@link SelfSelectChatLog}）被清空的时刻清空：开局阶段结束或玩家离开世界时，以及本地玩家的分组变化时
 * （{@link #enter}）。除 {@link #send} 之外，这里不接触任何客户端类，因此游戏测试可以在服务端运行。仅限客户端线程。
 */
public final class SelfSelectEmoteLog {
    /** Emotes kept; older ones are dropped. / 保留的表情条数，更早的被丢弃。 */
    public static final int MAX_LINES = 50;
    /**
     * The client's copy of the server's rate limit ({@link SelfSelectComms#EMOTES_PER_WINDOW} a second): an emote
     * beyond it would be dropped by the server anyway, so {@link #send} does not send it.
     * 服务端限流（每秒 {@link SelfSelectComms#EMOTES_PER_WINDOW} 个）在客户端的副本：超出的表情反正会被服务端丢弃，因此
     * {@link #send} 不发送它。
     */
    public static final int SENDS_PER_WINDOW = SelfSelectComms.EMOTES_PER_WINDOW;
    /** The length of that window, in milliseconds. / 该窗口的长度（毫秒）。 */
    public static final long SEND_WINDOW_MILLIS = 1000L;

    /**
     * One received emote.
     * <ul>
     * <li>{@code sender}, {@code name}, {@code number}: who sent it. A named mate (the Witch faction, Team Jiahao)
     * has the real UUID, the cleaned name and number 0; a killer has the number of the roster
     * ({@link View#mates()}, {@code Mate.number()}), the synthetic id of that number and an empty name.</li>
     * <li>{@code role}: the role the emote names ("请让我选<身份>！"), null when it names none.</li>
     * <li>{@code self}: whether the local player sent it.</li>
     * <li>{@code arrivedMillis}: {@link #now()} when it arrived, for fading.</li>
     * <li>{@code sequence}: counts this log's emotes from its start and is never reused.</li>
     * <li>{@code afterChat}: the {@code number} of the last faction chat message that had arrived before this emote
     * ({@link SelfSelectChatLog.Message#number()}), -1 when there was none: where the emote goes among the chat
     * lines.</li>
     * </ul>
     * 收到的一个表情。{@code sender}、{@code name}、{@code number}：发送者——有名字的队友（魔女阵营、嘉豪阵营）带真实 UUID、
     * 清理过的名字，编号为 0；杀手带名单上的编号、该编号的合成 id，名字为空。{@code role}：表情点名的身份（“请让我选<身份>！”），
     * 不点名时为 null。{@code self}：是否由本地玩家发出。{@code arrivedMillis}：到达时的 {@link #now()}，用于淡出。
     * {@code sequence}：自日志创建起累计编号，从不复用。{@code afterChat}：该表情到达之前最后一条阵营聊天消息的 {@code number}
     * （没有时为 -1），即表情在聊天行之间的位置。
     */
    public record Line(UUID sender, String name, int number, SelfSelectEmote emote, @Nullable Identifier role,
                       boolean self, long arrivedMillis, long sequence, long afterChat) {
        /** Whether the sender is shown as a number (a killer). / 发送者是否以编号显示（杀手）。 */
        public boolean numbered() {
            return number > 0;
        }

        /** The lang key of this line's caption; with a role it takes the role's name as {@code %s}. / 这一行说明文字的语言键；带身份时以身份名作为 {@code %s}。 */
        public String translationKey() {
            String withRole = role == null ? null : emote.roleTranslationKey();
            return withRole == null ? emote.translationKey() : withRole;
        }
    }

    private final List<Line> lines = new ArrayList<>();
    private @Nullable Group group;
    private long nextSequence;
    private int revision;
    private final Deque<Long> sent = new ArrayDeque<>();

    /** The clock of {@link Line#arrivedMillis()}: monotonic milliseconds. / {@link Line#arrivedMillis()} 所用的时钟：单调递增的毫秒数。 */
    public static long now() {
        return Util.getMeasuringTimeMs();
    }

    /**
     * Adds a received emote; false, and nothing is kept, for an emote id outside the vocabulary. A role sent with an
     * emote that names none is not kept.
     * 加入收到的一个表情；表情 id 不在词汇表内时返回 false 且不保存任何内容。随不点名身份的表情发来的身份不予保存。
     */
    public boolean add(UUID sender, String name, int number, int emoteId, Optional<Identifier> role, boolean self,
                       long nowMillis, long afterChat) {
        SelfSelectEmote emote = SelfSelectEmote.byId(emoteId);
        if (emote == null || sender == null) {
            return false;
        }
        String cleanName = number > 0 ? "" : SelfSelectChatLog.clean(name, SelfSelectChatLog.MAX_NAME).strip();
        lines.add(new Line(sender, number > 0 || !cleanName.isEmpty() ? cleanName : "?", Math.max(0, number), emote,
                emote.namesRole() ? role.orElse(null) : null, self, nowMillis, nextSequence++, afterChat));
        while (lines.size() > MAX_LINES) {
            lines.remove(0);
        }
        revision++;
        return true;
    }

    /** Every kept emote, oldest first. / 保留的全部表情，最早的在前。 */
    public List<Line> lines() {
        return List.copyOf(lines);
    }

    /** The kept emotes that arrived less than {@code maxAgeMillis} before {@code nowMillis}, oldest first. / 在 {@code nowMillis} 之前不足 {@code maxAgeMillis} 到达的表情，最早的在前。 */
    public List<Line> recent(long nowMillis, long maxAgeMillis) {
        List<Line> recent = new ArrayList<>();
        for (Line line : lines) {
            if (nowMillis - line.arrivedMillis() < maxAgeMillis) {
                recent.add(line);
            }
        }
        return List.copyOf(recent);
    }

    /** The newest kept emote of {@code sender} (a real or a numbered id), null when there is none. / {@code sender}（真实 id 或编号 id）最新的一个表情；没有时为 null。 */
    public @Nullable Line latestOf(UUID sender) {
        for (int index = lines.size() - 1; index >= 0; index--) {
            if (lines.get(index).sender().equals(sender)) {
                return lines.get(index);
            }
        }
        return null;
    }

    /** Changes whenever the log does. / 日志变化时随之变化。 */
    public int revision() {
        return revision;
    }

    public void clear() {
        group = null;
        sent.clear();
        if (!lines.isEmpty()) {
            lines.clear();
            revision++;
        }
    }

    /**
     * The signal group of {@code view}: the seat and the ids on its roster (real ids for a seat that talks, the
     * numbered ids for the killers); null for a viewer. For a seat that talks it is the group of the faction chat
     * ({@link SelfSelectChatLog#group}), so both logs change group at the same moment.
     * {@code view} 的信号分组：分组与其名单上的 id（可交流分组为真实 id，杀手为编号 id）；观看者为 null。对可交流分组而言它就是
     * 阵营聊天的分组（{@link SelfSelectChatLog#group}），因此两份日志在同一时刻更换分组。
     */
    public static @Nullable Group group(View view) {
        if (!view.concerns() || !view.seat().signals()) {
            return null;
        }
        Set<UUID> members = new TreeSet<>();
        view.mates().forEach(mate -> members.add(mate.id()));
        return new Group(view.seat(), Set.copyOf(members));
    }

    /**
     * Tells the log which group the local player is in now; the emotes of another group are forgotten, as the
     * faction chat's lines are ({@link SelfSelectChatLog#enter}). Returns whether the group changed.
     * 告知日志本地玩家当前所在的分组；与阵营聊天的行一样（{@link SelfSelectChatLog#enter}），其他分组的表情会被清除。返回分组
     * 是否发生了变化。
     */
    public boolean enter(@Nullable Group next) {
        if (Objects.equals(group, next)) {
            return false;
        }
        clear();
        group = next;
        return true;
    }

    /**
     * Whether an emote sent at {@code nowMillis} is inside the rate limit: fewer than {@link #SENDS_PER_WINDOW} were
     * sent in the last {@link #SEND_WINDOW_MILLIS}. For greying the picker out.
     * 在 {@code nowMillis} 发送的表情是否在限流之内：最近 {@link #SEND_WINDOW_MILLIS} 内发出的不足 {@link #SENDS_PER_WINDOW}
     * 个。可用于把表情选择器置灰。
     */
    public boolean maySend(long nowMillis) {
        while (!sent.isEmpty() && (nowMillis - sent.peekFirst() >= SEND_WINDOW_MILLIS || nowMillis < sent.peekFirst())) {
            sent.removeFirst();
        }
        return sent.size() < SENDS_PER_WINDOW;
    }

    /**
     * Records a send at {@code nowMillis} if the rate limit allows one; the pure half of {@link #send}.
     * 限流允许时记录一次在 {@code nowMillis} 的发送；{@link #send} 中不涉及网络的那一半。
     */
    public boolean takeSend(long nowMillis) {
        if (!maySend(nowMillis)) {
            return false;
        }
        sent.addLast(nowMillis);
        return true;
    }

    /**
     * Sends an emote to the server ({@link SelfSelectEmoteC2SPayload}); the line appears in this log when the server
     * relays it back. {@code option} is the role the emote names, an index into the local view's
     * {@link View#options()}, or {@link SelfSelectEmoteC2SPayload#NO_OPTION}; it is sent only with an emote that
     * {@link SelfSelectEmote#namesRole()}. Returns false, sending nothing, when the rate limit is reached or the
     * server does not take the payload.
     * 向服务端发送一个表情（{@link SelfSelectEmoteC2SPayload}）；服务端转发回来后该行才出现在本日志中。{@code option} 是表情点名的
     * 身份，为本地视图 {@link View#options()} 的下标，或 {@link SelfSelectEmoteC2SPayload#NO_OPTION}；只随
     * {@link SelfSelectEmote#namesRole()} 的表情发送。达到限流或服务端不接收该数据包时返回 false 且不发送。
     */
    public boolean send(SelfSelectEmote emote, int option) {
        if (emote == null || !ClientPlayNetworking.canSend(SelfSelectEmoteC2SPayload.ID) || !takeSend(now())) {
            return false;
        }
        ClientPlayNetworking.send(new SelfSelectEmoteC2SPayload(emote.id(),
                emote.namesRole() && option >= 0 ? option : SelfSelectEmoteC2SPayload.NO_OPTION));
        return true;
    }

    /** Sends an emote that names no role. / 发送一个不点名身份的表情。 */
    public boolean send(SelfSelectEmote emote) {
        return send(emote, SelfSelectEmoteC2SPayload.NO_OPTION);
    }
}
