package dev.caecorthus.sparkdlc.voice;

import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightMapComponent;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightService;
import net.minecraft.server.network.ServerPlayerEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The team voice channels of the modes built on the team fight that ask for them (owner 2026-12-06: the demolition
 * mode, not the team fight itself): one Simple Voice Chat group per team, which {@link TeamFightService} puts every
 * member of a running round of such a mode into and keeps them in, dead or alive, so a fallen Operator stays with the
 * team instead of going to Wathe's spectators' group.
 *
 * <p>A group is {@code NORMAL}: its members hear each other anywhere and nobody outside it hears them, so a team's
 * talk is its own. It is hidden (nobody joins it from the group list) and persistent (it does not vanish while empty
 * between the build and the first member, as Wathe's own group is). A group is built once and kept here, as Wathe
 * keeps its own: {@code VoicechatServerApi.getGroup(UUID)} cannot be asked whether a group exists (for an unknown id
 * it answers with a wrapper around nothing, which {@code setGroup} then fails on; this crashed the test server on
 * 2026-12-06), while {@code setGroup} registers a kept group again should the voice server have forgotten it.
 * Whatever Simple Voice Chat throws here is logged and goes no further: a voice channel never ends a round.
 * Named only by the optional voice plugin, which installs it ({@link SparkDlcVoiceChatPlugin#initialize}); without
 * Simple Voice Chat this class is never loaded and the round runs without channels.</p>
 *
 * 建立在团队战之上、并要求队伍语音的模式所用的频道（所有者 2026-12-06：爆破模式，团队战本身没有）：每支队伍一个 Simple Voice
 * Chat 分组，{@link TeamFightService} 把这类模式进行中对局的每名成员放进去并让他们一直留在里面，无论生死；阵亡的干员因此留在
 * 队伍里，而不是进入 Wathe 的旁观者分组。
 *
 * <p>分组类型为 {@code NORMAL}：成员之间不限距离互相听见，组外的人听不到他们，因此一支队伍的交谈只属于这支队伍。分组是隐藏的
 * （没有人能从分组列表加入）且持久的（与 Wathe 自己的分组一样，不会在建好到第一名成员加入之间因为没有成员而消失）。分组只建一次
 * 并保存在这里，与 Wathe 保存自己的分组相同：无法用 {@code VoicechatServerApi.getGroup(UUID)} 询问分组是否存在（对未知的 id 它返回
 * 一个内部为空的包装对象，{@code setGroup} 随后会在它上面失败；2026-12-06 这曾让测试服崩溃），而语音服务器若已忘记某个保存的分组，
 * {@code setGroup} 会重新登记它。Simple Voice Chat 在这里抛出的任何异常都只记录日志、不再向外传播：语音频道绝不会终止对局。
 * 只由可选的语音插件点名并安装
 * （{@link SparkDlcVoiceChatPlugin#initialize}）；没有 Simple Voice Chat 时本类从不加载，对局照常进行，只是没有频道。</p>
 */
final class TeamVoiceGroups implements TeamFightService.TeamVoice {
    private static final Set<UUID> IDS = new HashSet<>();

    static {
        for (int team = 1; team <= TeamFightMapComponent.MAX_SPAWN_POINTS; team++) {
            IDS.add(id(team));
        }
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("SparkDLC/TeamVoice");

    private final Supplier<VoicechatApi> api;
    // The groups built so far, by team. Server thread only. / 已建好的分组，按队伍编号。仅服务端线程访问。
    private final Map<Integer, Group> groups = new HashMap<>();
    private boolean failureLogged;

    private TeamVoiceGroups(Supplier<VoicechatApi> api) {
        this.api = api;
    }

    /** Installs the channels; {@code api} is asked on every use. / 安装频道；每次使用时都会询问 {@code api}。 */
    static void install(Supplier<VoicechatApi> api) {
        TeamFightService.installTeamVoice(new TeamVoiceGroups(api));
    }

    private static UUID id(int team) {
        return UUID.nameUUIDFromBytes(("sparkdlc:team_fight_voice/" + team).getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public void join(ServerPlayerEntity player, int team) {
        try {
            if (!(api.get() instanceof VoicechatServerApi server)) {
                return;
            }
            VoicechatConnection connection = server.getConnectionOf(player.getUuid());
            if (connection == null) {
                return;
            }
            UUID id = id(team);
            Group current = connection.getGroup();
            if (current != null && id.equals(current.getId())) {
                return;
            }
            Group group = groups.get(team);
            if (group == null) {
                group = server.groupBuilder()
                        .setId(id)
                        .setName("Team " + team)
                        .setType(Group.Type.NORMAL)
                        .setHidden(true)
                        .setPersistent(true)
                        .build();
                if (group == null) {
                    return;
                }
                groups.put(team, group);
            }
            connection.setGroup(group);
        } catch (RuntimeException e) {
            failed(e);
        }
    }

    @Override
    public void leave(ServerPlayerEntity player) {
        try {
            if (!(api.get() instanceof VoicechatServerApi server)) {
                return;
            }
            VoicechatConnection connection = server.getConnectionOf(player.getUuid());
            if (connection == null) {
                return;
            }
            // Only a team channel is left: any other group is the player's own or Wathe's business.
            // 只离开队伍频道：其他分组是玩家自己或 Wathe 的事。
            Group current = connection.getGroup();
            if (current != null && IDS.contains(current.getId())) {
                connection.setGroup(null);
            }
        } catch (RuntimeException e) {
            failed(e);
        }
    }

    // Said once: the callers ask again every second. / 只说一次：调用方每秒都会再问。
    private void failed(RuntimeException e) {
        if (!failureLogged) {
            failureLogged = true;
            LOGGER.error("Team voice channels failed; rounds go on without them", e);
        }
    }
}
