package dev.caecorthus.sparkdlc.voice;

import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectVoiceBackend;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Simple Voice Chat behind {@link SelfSelectVoiceBackend}: each method is one call of its server API (2.6.0). The
 * rules are in {@code gamemode.selfselect.SelfSelectVoiceGroups}; nothing is decided here. Server thread only. A
 * connection object is fetched for every call, since it only shows the state it was fetched in.
 * <p>
 * A channel is an ISOLATED group: Simple Voice Chat sends a member's microphone to the group's members only, and plays
 * no proximity voice to a member. It is hidden, which keeps it out of the group list, yet the mod still tells every
 * client which group each player is in, and a relay another plugin sends goes past groups altogether; what keeps the
 * channel private whatever happens is the per-listener rule in {@code SparkDlcVoiceChatPlugin}
 * ({@code SelfSelectComms.mayHear}).
 * <p>
 * {@link SelfSelectVoiceBackend} 背后的 Simple Voice Chat：每个方法对应其服务端 API（2.6.0）的一次调用。规则在
 * {@code gamemode.selfselect.SelfSelectVoiceGroups}，这里不做任何判断。仅服务端线程。每次调用都重新获取连接对象，因为它只反映
 * 获取那一刻的状态。
 * 频道是一个 ISOLATED 群组：Simple Voice Chat 只把成员的麦克风发给群组成员，也不向成员播放近距离语音。它是隐藏的，因此不出现在
 * 群组列表里；但该模组仍会把每名玩家所在的群组告知所有客户端，其他插件发出的转发更是完全绕过群组；无论发生什么都让频道保持私密的，
 * 是 {@code SparkDlcVoiceChatPlugin} 中逐听者的规则（{@code SelfSelectComms.mayHear}）。
 */
final class SelfSelectVoiceAdapter implements SelfSelectVoiceBackend {
    /** Says nothing about the round; Simple Voice Chat sends group names to every client. / 不透露任何对局信息；Simple Voice Chat 会把群组名发给所有客户端。 */
    private static final String CHANNEL_NAME = "Opening";

    /** Answers null while there is no server API. / 没有服务端 API 时返回 null。 */
    private final Supplier<VoicechatServerApi> api;
    /** The groups {@link #createChannel} built: joining through the object re-creates a group that was dropped while empty. / {@link #createChannel} 创建的群组：通过该对象加入时，会重建因清空而被丢弃的群组。 */
    private final Map<UUID, Group> channels = new HashMap<>();

    SelfSelectVoiceAdapter(Supplier<VoicechatServerApi> api) {
        this.api = api;
    }

    @Override
    public boolean hasVoice(UUID player) {
        VoicechatConnection connection = connection(player);
        return connection != null && connection.isInstalled();
    }

    @Override
    public @Nullable UUID groupOf(UUID player) {
        VoicechatConnection connection = connection(player);
        Group group = connection == null ? null : connection.getGroup();
        return group == null ? null : group.getId();
    }

    @Override
    public @Nullable UUID createChannel() {
        VoicechatServerApi server = api.get();
        if (server == null) {
            return null;
        }
        Group group = server.groupBuilder()
                .setName(CHANNEL_NAME)
                .setHidden(true)
                .setPersistent(false)
                .setType(Group.Type.ISOLATED)
                .build();
        channels.put(group.getId(), group);
        return group.getId();
    }

    @Override
    public boolean groupExists(UUID group) {
        VoicechatServerApi server = api.get();
        return server != null && server.getGroup(group) != null;
    }

    @Override
    public void move(UUID player, @Nullable UUID group) {
        VoicechatServerApi server = api.get();
        VoicechatConnection connection = connection(player);
        if (server == null || connection == null) {
            return;
        }
        if (group == null) {
            connection.setGroup(null);
            return;
        }
        Group target = channels.get(group);
        if (target == null) {
            target = server.getGroup(group);
        }
        if (target != null) {
            connection.setGroup(target);
        }
    }

    @Override
    public void removeChannel(UUID channel) {
        channels.remove(channel);
        VoicechatServerApi server = api.get();
        if (server != null) {
            // False when the group is already gone: an emptied temporary group is dropped by the mod itself.
            // 群组已不存在时返回 false：清空的临时群组会被该模组自行丢弃。
            server.removeGroup(channel);
        }
    }

    private @Nullable VoicechatConnection connection(UUID player) {
        VoicechatServerApi server = api.get();
        return server == null ? null : server.getConnectionOf(player);
    }
}
