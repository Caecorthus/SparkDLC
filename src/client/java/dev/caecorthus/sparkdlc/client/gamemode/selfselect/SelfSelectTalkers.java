package dev.caecorthus.sparkdlc.client.gamemode.selfselect;

import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Which members of the local player's talking faction (the Witch faction, Team Jiahao) have their microphone open
 * right now, during a self-select opening (owner 2026-12-14: "谁开麦谁的头像就显示"): data only, no drawing.
 * <p>
 * The opening's voice is a server relay with no Simple Voice Chat group ({@code SelfSelectComms}), so Simple Voice
 * Chat's own group heads never list the faction. The relayed packet still names its speaker, so the client learns it
 * from the audio it receives, and learns its own open microphone from the audio it sends
 * ({@link SelfSelectTalkReceiver}, the only class of this feature that names a Simple Voice Chat type). Without that
 * mod nothing is ever written here and {@link #talking} is empty.
 * <p>
 * Threads: {@link #heard} runs on Simple Voice Chat's audio threads and {@link #speaking} on its microphone thread;
 * {@link #enter}, {@link #clear} and {@link #talking} on the client thread. The roster is one immutable list behind a
 * volatile field and the times live in a concurrent map, so no call blocks another. Only a member of the roster the
 * client thread last entered is ever recorded or reported, so a voice that is not the faction's (or arrives after
 * the opening) shows nobody.
 * <p>
 * 自选开局阶段中，本地玩家所在的可交流阵营（魔女阵营、嘉豪阵营）里此刻有哪些成员开着麦克风（所有者 2026-12-14：“谁开麦谁的头像
 * 就显示”）：只有数据，不含绘制。开局阶段的语音是服务端转发，不使用任何 Simple Voice Chat 群组（{@code SelfSelectComms}），因此
 * Simple Voice Chat 自带的群组头像永远不会列出本阵营。但转发的语音包仍带有说话者，客户端因此可以从收到的音频得知说话者，并从自己
 * 发出的音频得知自己的麦克风是否开着（{@link SelfSelectTalkReceiver}，本功能中唯一引用 Simple Voice Chat 类型的类）。未安装该
 * 模组时这里永远不会被写入，{@link #talking} 为空。
 * 线程：{@link #heard} 运行在 Simple Voice Chat 的音频线程上，{@link #speaking} 运行在其麦克风线程上；{@link #enter}、
 * {@link #clear} 与 {@link #talking} 运行在客户端线程上。名单是 volatile 字段后的一份不可变列表，时间存放在并发映射中，因此任何
 * 调用都不会阻塞其他调用。只有客户端线程最近一次登记的名单中的成员才会被记录或报告，因此不属于本阵营的声音（或在开局阶段之后才
 * 到达的声音）不会显示任何人。
 */
public final class SelfSelectTalkers {
    /**
     * How long a speaker stays "talking" after their last audio frame, in milliseconds. Simple Voice Chat sends one
     * frame every 20 ms while a microphone is open, so this bridges lost packets without a head lingering.
     * 说话者在最后一帧音频之后仍算“正在说话”的时长（毫秒）。麦克风打开时 Simple Voice Chat 每 20 毫秒发送一帧，因此这段时间足以
     * 跨过丢包，又不会让头像滞留。
     */
    public static final long HOLD_MILLIS = 300L;

    /** One opening's roster as the voice threads read it. Immutable. / 语音线程读取的一次开局阶段的名单。不可变。 */
    private record Roster(@Nullable UUID self, List<UUID> mates) {
        static final Roster NONE = new Roster(null, List.of());

        boolean lists(@Nullable UUID player) {
            return player != null && mates.contains(player);
        }
    }

    private volatile Roster roster = Roster.NONE;
    /** The time of each speaker's last audio frame. / 每名说话者最后一帧音频的时间。 */
    private final Map<UUID, Long> lastFrame = new ConcurrentHashMap<>();

    /** The clock every time of this class is read from: monotonic milliseconds. / 本类所有时间所用的时钟：单调递增的毫秒数。 */
    public static long now() {
        return Util.getMeasuringTimeMs();
    }

    /**
     * Client thread: the local player and the members of their talking faction, in the order of the roster (the
     * local player included). An empty roster (a killer, a viewer, no opening) is {@link #clear}. A member who is no
     * longer listed stops being reported at once.
     * 客户端线程：本地玩家及其可交流阵营的成员，按名单顺序排列（含本地玩家）。名单为空（杀手、观看者、没有开局阶段）等同于
     * {@link #clear}。不再在名单上的成员立即不再被报告。
     */
    public void enter(@Nullable UUID self, Collection<UUID> mates) {
        Roster current = roster;
        if (mates.isEmpty()) {
            if (current != Roster.NONE) {
                clear();
            }
            return;
        }
        List<UUID> listed = List.copyOf(new LinkedHashSet<>(mates));
        if (Objects.equals(current.self(), self) && current.mates().equals(listed)) {
            return;
        }
        roster = new Roster(self, listed);
        lastFrame.keySet().retainAll(listed);
    }

    /** Client thread: the opening is over (or the group is one that does not talk); nobody is talking. / 客户端线程：开局阶段结束（或分组不可交流）；没有人在说话。 */
    public void clear() {
        roster = Roster.NONE;
        lastFrame.clear();
    }

    /**
     * Any thread: the voice chat (re)connected, so nobody is talking; the roster stays.
     * 任意线程：语音（重新）连接，因此没有人在说话；名单保留。
     */
    public void silence() {
        lastFrame.clear();
    }

    /**
     * Any thread (Simple Voice Chat's audio thread): an audio frame of {@code speaker} arrived at {@code nowMillis}.
     * Ignored unless the speaker is another member of the roster.
     * 任意线程（Simple Voice Chat 的音频线程）：{@code speaker} 的一帧音频在 {@code nowMillis} 到达。说话者不是名单上的其他成员时
     * 忽略。
     */
    public void heard(@Nullable UUID speaker, long nowMillis) {
        Roster current = roster;
        if (current.lists(speaker) && !speaker.equals(current.self())) {
            lastFrame.put(speaker, nowMillis);
        }
    }

    /**
     * Any thread (Simple Voice Chat's microphone thread): the local microphone transmitted a frame at
     * {@code nowMillis}. Ignored unless the local player is on the roster.
     * 任意线程（Simple Voice Chat 的麦克风线程）：本地麦克风在 {@code nowMillis} 发出了一帧。本地玩家不在名单上时忽略。
     */
    public void speaking(long nowMillis) {
        Roster current = roster;
        if (current.lists(current.self())) {
            lastFrame.put(current.self(), nowMillis);
        }
    }

    /**
     * Who is talking at {@code nowMillis} ({@link #now()}): the members of the roster whose last frame is less than
     * {@link #HOLD_MILLIS} old, the local player included while the own microphone transmits, in the order of the
     * roster. An unmodifiable snapshot.
     * 在 {@code nowMillis}（{@link #now()}）有谁在说话：名单中最后一帧距今不足 {@link #HOLD_MILLIS} 的成员，本地麦克风发送期间
     * 包含本地玩家，按名单顺序排列。返回不可修改的快照。
     */
    public Set<UUID> talking(long nowMillis) {
        Roster current = roster;
        if (current.mates().isEmpty() || lastFrame.isEmpty()) {
            return Set.of();
        }
        Set<UUID> talking = new LinkedHashSet<>();
        for (UUID mate : current.mates()) {
            if (isRecent(lastFrame.get(mate), nowMillis)) {
                talking.add(mate);
            }
        }
        return Collections.unmodifiableSet(talking);
    }

    /** Whether this member is talking at {@code nowMillis}. / 该成员在 {@code nowMillis} 是否正在说话。 */
    public boolean isTalking(@Nullable UUID player, long nowMillis) {
        return roster.lists(player) && isRecent(lastFrame.get(player), nowMillis);
    }

    private static boolean isRecent(@Nullable Long frame, long nowMillis) {
        return frame != null && nowMillis - frame < HOLD_MILLIS && nowMillis >= frame;
    }
}
