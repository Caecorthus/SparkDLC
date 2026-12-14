package dev.caecorthus.sparkdlc.gamemode.selfselect;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The private voice channels of one self-select opening, as rules over a {@link SelfSelectVoiceBackend}: one temporary
 * channel per talk group, made when its first member with voice is moved in; who was in which group before; and the
 * way back when the opening ends. Server thread only. {@link SelfSelectComms} owns the one instance.
 * 一次自选局开局阶段的私密语音频道，写成基于 {@link SelfSelectVoiceBackend} 的规则：每个可交流分组一个临时频道，在第一名有语音的
 * 成员被移入时创建；各人此前所在的群组；以及开局阶段结束时如何送回。仅服务端线程。唯一的实例由 {@link SelfSelectComms} 持有。
 */
final class SelfSelectVoiceGroups {
    private final SelfSelectVoiceBackend backend;
    private final Map<SelfSelectComponent.Seat, UUID> channels = new EnumMap<>(SelfSelectComponent.Seat.class);
    /** The group each moved member was in before the opening; empty for none. / 每名被移动的成员在开局阶段之前所在的群组；没有则为空。 */
    private final Map<UUID, Optional<UUID>> before = new LinkedHashMap<>();

    SelfSelectVoiceGroups(SelfSelectVoiceBackend backend) {
        this.backend = backend;
    }

    /** Moves every member with voice into the channel of their group. / 把每名有语音的成员移入其分组的频道。 */
    void open(Map<SelfSelectComponent.Seat, Set<UUID>> groups) {
        for (Map.Entry<SelfSelectComponent.Seat, Set<UUID>> group : groups.entrySet()) {
            for (UUID member : group.getValue()) {
                join(member, group.getKey());
            }
        }
    }

    /**
     * Moves one member into the channel of their group and remembers where they were. A member without voice is
     * skipped; one already in the channel (their voice chat only reconnected) is left alone, and so is what was
     * remembered for them.
     * 把一名成员移入其分组的频道，并记下他原先所在的群组。没有语音的成员被跳过；已在频道中的成员（只是语音重连）保持原样，
     * 为他记下的内容也不变。
     */
    void join(UUID member, SelfSelectComponent.Seat seat) {
        if (!backend.hasVoice(member)) {
            return;
        }
        UUID current = backend.groupOf(member);
        UUID channel = channels.get(seat);
        if (channel != null && channel.equals(current)) {
            return;
        }
        if (channel == null) {
            channel = backend.createChannel();
            if (channel == null) {
                return;
            }
            channels.put(seat, channel);
        }
        before.putIfAbsent(member, Optional.ofNullable(current));
        backend.move(member, channel);
    }

    /** A player who left the server comes back in no group; nothing is restored for them. / 离开服务器的玩家回来时不在任何群组中；不为其恢复任何群组。 */
    void forget(UUID player) {
        before.remove(player);
    }

    /**
     * Ends the channels. A member still in their channel goes back to the group they were in before when that group
     * still exists, else to no group; a member who left the channel by hand stays where they are. The moves back into
     * an existing group come first: the voice mod drops an emptied temporary group the moment somebody leaves a group,
     * and a group one member is about to return to may be empty until then. Whoever of {@code online} is still inside
     * a channel after that (nobody, unless a client forged its way in) is taken out, since a channel with a player in
     * it cannot be removed.
     * 结束频道。仍在频道中的成员回到此前所在的群组（若该群组仍存在），否则不在任何群组；手动退出频道的成员保持原样。先执行
     * “回到仍存在的群组”的移动：语音模组在任何人离开某个群组的那一刻就会丢弃已清空的临时群组，而某名成员即将返回的群组在那之前
     * 可能是空的。此后 {@code online} 中仍在频道里的玩家（正常情况下没有，除非有客户端伪造数据包混入）会被移出，因为有人在内的
     * 频道无法被移除。
     */
    void close(Collection<UUID> online) {
        Set<UUID> ours = new HashSet<>(channels.values());
        List<UUID> leaving = new ArrayList<>();
        for (Map.Entry<UUID, Optional<UUID>> entry : before.entrySet()) {
            UUID member = entry.getKey();
            if (!isInside(member, ours)) {
                continue;
            }
            @Nullable UUID prior = entry.getValue().orElse(null);
            if (prior != null && backend.groupExists(prior)) {
                backend.move(member, prior);
            } else {
                leaving.add(member);
            }
        }
        for (UUID member : leaving) {
            backend.move(member, null);
        }
        for (UUID player : online) {
            if (isInside(player, ours)) {
                backend.move(player, null);
            }
        }
        for (UUID channel : ours) {
            backend.removeChannel(channel);
        }
        channels.clear();
        before.clear();
    }

    private boolean isInside(UUID player, Set<UUID> ours) {
        UUID current = backend.groupOf(player);
        return current != null && ours.contains(current);
    }
}
