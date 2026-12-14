package dev.caecorthus.sparkdlc.gamemode.selfselect;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Seat;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.message.MessageType;
import net.minecraft.network.message.SignedMessage;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.CustomPayloadC2SPacket;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.common.CustomPayloadS2CPacket;
import net.minecraft.network.packet.s2c.play.ChatMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.ProfilelessChatMessageS2CPacket;
import net.minecraft.scoreboard.Team;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.command.MessageCommand;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.command.TeamMsgCommand;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The communication rules of a self-select opening (owner 2026-12-14): who is silent, who may talk to whom in text
 * and in voice, and that nobody the opening does not concern is touched. The voice half is tested as rules: the
 * three decisions the voice plugin asks on its own thread ({@code isParticipant}: the microphone leaves its ordinary
 * route; {@code voiceRecipients}: who the server relays it to; {@code mayHear}: which packets reach a listener). No
 * test here talks to a real Simple Voice Chat server.
 * <p>
 * The class sits in the feature's package so it reaches the package-private {@code open} / {@code close} /
 * {@code onChat} (one runtime package under Knot). The rules are one static state on a shared game-test server, so
 * every test closes what it opened.
 * <p>
 * 自选局开局阶段的交流规则（所有者 2026-12-14）：谁保持沉默、谁能以文字和语音与谁交流，以及与开局阶段无关的人不受任何影响。
 * 语音部分按规则测试：语音插件在其线程上询问的三项判定（{@code isParticipant}：麦克风离开常规路由；{@code voiceRecipients}：
 * 服务端把它转发给谁；{@code mayHear}：哪些语音包能到达某名听者）。这里没有任何测试与真实的 Simple Voice Chat 服务端通信。
 * 本类放在功能所在的包中，以便访问包内可见的 {@code open} / {@code close} / {@code onChat}（Knot 下属于同一运行时包）。规则是
 * 共享游戏测试服务器上的一份静态状态，因此每个测试都会关闭自己打开的内容。
 */
public final class SelfSelectCommsGameTest implements FabricGameTest {
    /** What {@link ListeningNetworkHandler} keeps for a player chat line. / 监听网络处理器为玩家聊天消息记下的内容。 */
    private static final String CHAT_LINE = "<player chat>";

    // ---- State / 状态 ----

    /**
     * Open records the participants and the two talk groups, a seat that does not talk gets no group whatever is
     * passed, opening again replaces everything, and close forgets it all (twice is safe).
     * 打开时记录参与者与两个可交流分组；不可交流的分组无论传入什么都得不到频道；再次打开会整体替换；关闭后全部忘掉（关闭两次也安全）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void openRecordsTheGroupsAndCloseForgetsThem(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        UUID witchA = id("state-witch-a");
        UUID witchB = id("state-witch-b");
        UUID jiahao = id("state-jiahao");
        UUID killer = id("state-killer");
        UUID viewer = id("state-viewer");
        UUID outsider = id("state-outsider");
        try {
            check(!SelfSelectComms.isOpen(), "nothing is open when the test starts");
            SelfSelectComms.open(server, List.of(witchA, witchB, jiahao, killer, viewer), Map.of(
                    Seat.WITCH, Set.of(witchA, witchB),
                    Seat.JIAHAO, Set.of(jiahao),
                    Seat.KILLER, Set.of(killer)));
            check(SelfSelectComms.isOpen(), "open");
            check(SelfSelectComms.talkGroupOf(witchA) == Seat.WITCH && SelfSelectComms.talkGroupOf(witchB) == Seat.WITCH
                    && SelfSelectComms.talkGroupOf(jiahao) == Seat.JIAHAO, "the two talk groups are recorded");
            check(SelfSelectComms.talkGroupOf(killer) == null
                    && SelfSelectComms.voiceRecipients(killer, anyone -> true).isEmpty(),
                    "the killers get no group, even when one is passed, and reach nobody");
            check(SelfSelectComms.talkGroupOf(viewer) == null && SelfSelectComms.talkGroupOf(outsider) == null
                    && SelfSelectComms.talkGroupOf(null) == null, "nobody else is in a group");
            check(SelfSelectComms.isParticipant(viewer) && SelfSelectComms.isParticipant(witchA)
                    && !SelfSelectComms.isParticipant(outsider) && !SelfSelectComms.isParticipant(null),
                    "the participants are exactly the players of the held start");

            // A member of a talk group is a participant even if the list forgot them. / 可交流分组的成员即使未列入名单也是参与者。
            SelfSelectComms.open(server, List.of(killer), Map.of(Seat.JIAHAO, Set.of(witchA)));
            check(SelfSelectComms.talkGroupOf(witchA) == Seat.JIAHAO && SelfSelectComms.isParticipant(witchA),
                    "opening again replaces the groups");
            check(SelfSelectComms.talkGroupOf(witchB) == null && !SelfSelectComms.isParticipant(witchB)
                    && !SelfSelectComms.isParticipant(viewer) && SelfSelectComms.isParticipant(killer),
                    "and the participants");

            SelfSelectComms.close(server);
            check(!SelfSelectComms.isOpen() && !SelfSelectComms.isParticipant(killer)
                    && SelfSelectComms.talkGroupOf(witchA) == null,
                    "close forgets everything");
            SelfSelectComms.close(server);
            check(!SelfSelectComms.isOpen(), "closing twice is safe");
        } finally {
            SelfSelectComms.close(server);
        }
        context.complete();
    }

    // ---- Voice decisions / 语音判定 ----

    /**
     * The relay: speaker to exact recipient set. A member of a talk group reaches the other members of the same group
     * who are connected, never themselves and never the other group; a participant in no group reaches nobody; a
     * player the opening does not concern is not relayed at all. Before the opening and after it nothing is relayed.
     * 转发：说话者对应的精确接收者集合。可交流分组的成员到达同组中已连接的其他成员，不含自己，也绝不到达另一个分组；不在分组中的
     * 参与者到达不了任何人；与开局阶段无关的玩家根本不被转发。开局阶段之前与之后都不转发任何东西。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aMembersVoiceIsRelayedToTheRestOfTheirGroupOnly(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        UUID witchA = id("relay-witch-a");
        UUID witchB = id("relay-witch-b");
        UUID witchC = id("relay-witch-c");
        UUID jiahaoA = id("relay-jiahao-a");
        UUID jiahaoB = id("relay-jiahao-b");
        UUID killer = id("relay-killer");
        UUID viewer = id("relay-viewer");
        UUID outsider = id("relay-outsider");
        List<UUID> everyone = List.of(witchA, witchB, witchC, jiahaoA, jiahaoB, killer, viewer, outsider);
        Predicate<UUID> all = anyone -> true;
        try {
            for (UUID speaker : everyone) {
                check(SelfSelectComms.voiceRecipients(speaker, all).isEmpty(), "nothing is relayed before the opening");
            }
            SelfSelectComms.open(server, List.of(witchA, witchB, witchC, jiahaoA, jiahaoB, killer, viewer), Map.of(
                    Seat.WITCH, Set.of(witchA, witchB, witchC), Seat.JIAHAO, Set.of(jiahaoA, jiahaoB),
                    Seat.KILLER, Set.of(killer, viewer)));

            Map<UUID, Set<UUID>> expected = Map.of(
                    witchA, Set.of(witchB, witchC), witchB, Set.of(witchA, witchC), witchC, Set.of(witchA, witchB),
                    jiahaoA, Set.of(jiahaoB), jiahaoB, Set.of(jiahaoA),
                    killer, Set.of(), viewer, Set.of(), outsider, Set.of());
            for (UUID speaker : everyone) {
                Set<UUID> recipients = SelfSelectComms.voiceRecipients(speaker, all);
                check(recipients.equals(expected.get(speaker)), name(speaker, everyone) + " is relayed to exactly "
                        + names(expected.get(speaker), everyone) + ", not " + names(recipients, everyone));
            }
            check(SelfSelectComms.voiceRecipients(null, all).isEmpty(), "a speaker nobody can name is relayed to nobody");

            // A member who left the server, or whose voice chat is not connected, is no recipient; the others are.
            // 离开服务器或语音未连接的成员不是接收者；其余成员仍是。
            Predicate<UUID> withoutB = member -> !member.equals(witchB);
            check(SelfSelectComms.voiceRecipients(witchA, withoutB).equals(Set.of(witchC)),
                    "a disconnected member is not a recipient: "
                            + names(SelfSelectComms.voiceRecipients(witchA, withoutB), everyone));
            check(SelfSelectComms.voiceRecipients(witchC, withoutB).equals(Set.of(witchA)),
                    "for any speaker of the group");
            check(SelfSelectComms.voiceRecipients(jiahaoA, member -> false).isEmpty(),
                    "a member whose whole group is away is relayed to nobody");
            // Only members of the speaker's own group are ever asked about. / 只会询问说话者本组的成员。
            Set<UUID> asked = new HashSet<>();
            SelfSelectComms.voiceRecipients(witchA, member -> asked.add(member));
            check(asked.equals(Set.of(witchB, witchC)), "nobody outside the group is looked up: " + names(asked, everyone));

            SelfSelectComms.close(server);
            for (UUID speaker : everyone) {
                check(SelfSelectComms.voiceRecipients(speaker, all).isEmpty(), "nothing is relayed after the opening");
            }
        } finally {
            SelfSelectComms.close(server);
        }
        context.complete();
    }

    /**
     * The two rules beside the relay. Every participant's microphone leaves its ordinary route, a talk-group member's
     * too (the relay is their only route); a player the opening does not concern keeps theirs. Of every voice packet
     * on its way to one listener, a participant is played only those of a member of their own talk group, so one in
     * no group hears nothing, not even an outsider standing beside them; an outsider is played no participant's voice
     * and every outsider's. Once closed, nothing is decided here.
     * 转发之外的两条规则。每一名参与者的麦克风都离开常规路由，可交流分组的成员也一样（转发是他们唯一的途径）；与开局阶段无关的玩家
     * 保留常规路由。在每个发往某名听者的语音包中，参与者只会被播放同组成员的声音，因此不在分组中的参与者什么也听不到，连站在身边的
     * 局外人也听不到；局外人听不到任何参与者，但能听到每一名局外人。关闭之后这里不再做任何判定。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aParticipantHearsOnlyTheirOwnTalkGroup(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        UUID witchA = id("voice-witch-a");
        UUID witchB = id("voice-witch-b");
        UUID jiahaoA = id("voice-jiahao-a");
        UUID jiahaoB = id("voice-jiahao-b");
        UUID killer = id("voice-killer");
        UUID viewer = id("voice-viewer");
        UUID outsiderA = id("voice-outsider-a");
        UUID outsiderB = id("voice-outsider-b");
        List<UUID> participants = List.of(witchA, witchB, jiahaoA, jiahaoB, killer, viewer);
        List<UUID> everyone = List.of(witchA, witchB, jiahaoA, jiahaoB, killer, viewer, outsiderA, outsiderB);
        try {
            for (UUID player : everyone) {
                check(!SelfSelectComms.isParticipant(player), "no microphone is rerouted before the opening");
            }
            SelfSelectComms.open(server, participants, Map.of(
                    Seat.WITCH, Set.of(witchA, witchB), Seat.JIAHAO, Set.of(jiahaoA, jiahaoB)));
            for (UUID player : everyone) {
                check(SelfSelectComms.isParticipant(player) == participants.contains(player),
                        "exactly the participants' microphones leave the ordinary route: " + name(player, everyone));
            }

            // Who is played whose voice. / 谁能被播放谁的声音。
            Map<UUID, Set<UUID>> heardBy = Map.of(
                    witchA, Set.of(witchA, witchB), witchB, Set.of(witchA, witchB),
                    jiahaoA, Set.of(jiahaoA, jiahaoB), jiahaoB, Set.of(jiahaoA, jiahaoB),
                    killer, Set.of(), viewer, Set.of(),
                    outsiderA, Set.of(outsiderA, outsiderB), outsiderB, Set.of(outsiderA, outsiderB));
            for (UUID speaker : everyone) {
                for (UUID listener : everyone) {
                    boolean expected = heardBy.get(speaker).contains(listener);
                    check(SelfSelectComms.mayHear(speaker, listener) == expected,
                            name(speaker, everyone) + " -> " + name(listener, everyone) + " should be " + expected);
                }
                // The relay only ever sends what the listener rule lets through. / 转发只会发送逐听者规则放行的内容。
                for (UUID recipient : SelfSelectComms.voiceRecipients(speaker, anyone -> true)) {
                    check(SelfSelectComms.mayHear(speaker, recipient), "a relayed voice is let through");
                }
            }
            // A packet whose speaker or listener cannot be named: a sound of no player reaches no participant, and a
            // participant's voice reaches no unnamed listener. / 无法确定说话者或听者的语音包：不属于任何玩家的声音到达不了
            // 参与者，参与者的声音也到达不了无法确定的听者。
            for (UUID participant : participants) {
                check(!SelfSelectComms.mayHear(null, participant) && !SelfSelectComms.mayHear(participant, null),
                        "nothing unnamed passes a participant: " + name(participant, everyone));
            }
            check(SelfSelectComms.mayHear(null, outsiderA) && SelfSelectComms.mayHear(outsiderA, null)
                    && SelfSelectComms.mayHear(null, null), "outside the opening nothing is decided");

            SelfSelectComms.close(server);
            for (UUID speaker : everyone) {
                check(!SelfSelectComms.isParticipant(speaker), "every microphone is back on its ordinary route");
                for (UUID listener : everyone) {
                    check(SelfSelectComms.mayHear(speaker, listener), "everybody hears everybody after the opening");
                }
            }
        } finally {
            SelfSelectComms.close(server);
        }
        context.complete();
    }

    // ---- Public text / 公共文字 ----

    /**
     * While the opening is on a participant writes nothing in public: chat, {@code /me} and {@code /say} (Fabric's
     * two events), {@code /msg} and {@code /teammsg} (vanilla's direct deliveries), each refused with one action-bar
     * line per attempt; a talk-group member is refused like the others. A player the opening does not concern keeps
     * every channel, and after the close so does everybody.
     * 开局阶段进行期间，参与者不能公开发任何文字：聊天、{@code /me} 与 {@code /say}（Fabric 的两个事件）、{@code /msg} 与
     * {@code /teammsg}（原版的直接投递），每次尝试都被拒绝并收到一条动作栏提示；可交流分组的成员与其他人一样被拒绝。与开局阶段
     * 无关的玩家保留所有渠道，关闭之后所有人都恢复。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aParticipantWritesNothingInPublicWhileTheOpeningIsOn(TestContext context) {
        ServerWorld world = context.getWorld();
        MinecraftServer server = world.getServer();
        ServerPlayerEntity killer = newPlayer(world, "text_killer");
        ServerPlayerEntity witch = newPlayer(world, "text_witch");
        ServerPlayerEntity outsider = newPlayer(world, "text_outsider");
        ServerPlayerEntity target = newPlayer(world, "text_target");
        try {
            check(chat(killer) && command(killer) && heard(killer).isEmpty(), "before the opening everybody may write");

            SelfSelectComms.open(server, List.of(killer.getUuid(), witch.getUuid()),
                    Map.of(Seat.WITCH, Set.of(witch.getUuid())));
            for (ServerPlayerEntity participant : List.of(killer, witch)) {
                String who = participant.getGameProfile().getName();
                check(!chat(participant) && heard(participant).equals(List.of(SelfSelectComms.SILENT_KEY)),
                        who + "'s chat line is refused and they are told once: " + heard(participant));
                heard(participant).clear();
                check(!command(participant) && heard(participant).equals(List.of(SelfSelectComms.SILENT_KEY)),
                        who + "'s /me is refused and they are told once: " + heard(participant));
                heard(participant).clear();
                whisper(participant, target);
                check(heard(target).isEmpty() && heard(participant).equals(List.of(SelfSelectComms.SILENT_KEY)),
                        who + "'s whisper never arrives: " + heard(target) + " / " + heard(participant));
                heard(participant).clear();
                teamMessage(participant, target);
                check(heard(target).isEmpty() && heard(participant).equals(List.of(SelfSelectComms.SILENT_KEY)),
                        who + "'s team message never arrives: " + heard(target) + " / " + heard(participant));
                heard(participant).clear();
            }

            check(chat(outsider) && command(outsider), "a player the opening does not concern may write");
            whisper(outsider, target);
            check(heard(target).contains(CHAT_LINE), "and their whisper arrives: " + heard(target));
            heard(target).clear();
            teamMessage(outsider, target);
            check(heard(target).contains(CHAT_LINE), "and their team message: " + heard(target));
            check(!heard(outsider).contains(SelfSelectComms.SILENT_KEY), "and they are told nothing: " + heard(outsider));
            heard(target).clear();

            SelfSelectComms.close(server);
            check(chat(killer) && command(killer) && chat(witch), "after the opening everybody may write again");
            whisper(killer, target);
            check(heard(target).contains(CHAT_LINE) && !heard(killer).contains(SelfSelectComms.SILENT_KEY),
                    "and whisper: " + heard(target) + " / " + heard(killer));
        } finally {
            SelfSelectComms.close(server);
        }
        context.complete();
    }

    // ---- Faction chat / 阵营聊天 ----

    /**
     * A line of faction chat reaches every online member of the sender's group whose client knows the channel, the
     * sender included, and nobody else: not the other group, not a silent participant, not an outsider. Nothing is
     * relayed from a player in no group or once the opening is closed. The line is cleaned and capped first, and an
     * empty one is dropped.
     * 一行阵营聊天会到达发送者所在分组中每一名在线且客户端认识该频道的成员（含发送者本人），不会到达其他任何人：另一个分组、
     * 沉默的参与者、无关的玩家都收不到。不在任何分组中的玩家发出的内容、以及关闭之后的内容都不会被转发。内容先被清理并截断，
     * 空内容被丢弃。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void factionChatReachesExactlyTheSendersGroup(TestContext context) {
        ServerWorld world = context.getWorld();
        MinecraftServer server = world.getServer();
        Map<UUID, ServerPlayerEntity> online = onlinePlayers(server);
        ServerPlayerEntity witchA = newPlayer(world, "chat_witch_a");
        ServerPlayerEntity witchB = newPlayer(world, "chat_witch_b");
        ServerPlayerEntity witchNoChannel = newPlayer(world, "chat_witch_c");
        ServerPlayerEntity jiahao = newPlayer(world, "chat_jiahao");
        ServerPlayerEntity killer = newPlayer(world, "chat_killer");
        ServerPlayerEntity outsider = newPlayer(world, "chat_outsider");
        UUID witchOffline = id("chat-witch-offline");
        List<ServerPlayerEntity> cast = List.of(witchA, witchB, witchNoChannel, jiahao, killer, outsider);
        try {
            for (ServerPlayerEntity player : cast) {
                check(online.putIfAbsent(player.getUuid(), player) == null, "a fresh player joins the online map");
                if (player != witchNoChannel) {
                    announceChatChannel(player);
                }
            }
            check(!ServerPlayNetworking.canSend(witchNoChannel, SelfSelectChatS2CPayload.ID),
                    "one witch's client does not know the channel");

            SelfSelectComms.onChat(witchA, "too early");
            check(noLines(cast), "nothing is relayed before the opening");

            SelfSelectComms.open(server,
                    List.of(witchA.getUuid(), witchB.getUuid(), witchNoChannel.getUuid(), witchOffline,
                            jiahao.getUuid(), killer.getUuid()),
                    Map.of(Seat.WITCH, Set.of(witchA.getUuid(), witchB.getUuid(), witchNoChannel.getUuid(), witchOffline),
                            Seat.JIAHAO, Set.of(jiahao.getUuid())));

            SelfSelectComms.onChat(witchA, "hello");
            SelfSelectChatS2CPayload expected = new SelfSelectChatS2CPayload(witchA.getUuid(), "chat_witch_a", "hello");
            check(lines(witchA).equals(List.of(expected)) && lines(witchB).equals(List.of(expected)),
                    "the sender and the other witch get the line: " + lines(witchA) + " / " + lines(witchB));
            check(lines(witchNoChannel).isEmpty(), "a client that does not know the channel is sent nothing");
            check(lines(jiahao).isEmpty() && lines(killer).isEmpty() && lines(outsider).isEmpty(),
                    "the other group, a silent participant and an outsider get nothing");
            clearLines(cast);

            SelfSelectComms.onChat(jiahao, "alone");
            check(lines(jiahao).equals(List.of(new SelfSelectChatS2CPayload(jiahao.getUuid(), "chat_jiahao", "alone"))),
                    "a group of one talks to itself: " + lines(jiahao));
            check(lines(witchA).isEmpty() && lines(witchB).isEmpty() && lines(killer).isEmpty()
                    && lines(outsider).isEmpty(), "and to nobody else");
            clearLines(cast);

            SelfSelectComms.onChat(killer, "psst");
            SelfSelectComms.onChat(outsider, "psst");
            check(noLines(cast), "a player in no talk group relays nothing");

            // Cleaning, through the real entry: breaks and tabs become spaces, control characters and the section sign
            // go, the ends are trimmed. / 经由真实入口的清理：换行与制表符变为空格，控制字符与分节符被去掉，首尾被修剪。
            SelfSelectComms.onChat(witchB, "  a\nb§c\u0007\td\u007f  ");
            check(lines(witchA).size() == 1 && lines(witchA).get(0).text().equals("a bc d"),
                    "the line is cleaned: " + lines(witchA));
            clearLines(cast);
            SelfSelectComms.onChat(witchB, " \n\t\u0007 ");
            check(noLines(cast), "a line with nothing left is dropped");

            // The rate limit, through the real entry (the server tick does not advance inside one test call): witch B
            // has posted one line this tick, two more pass and the next is dropped. / 经由真实入口的限流（一次测试调用内
            // 服务端刻不前进）：魔女 B 本刻已发一行，再发两行可以通过，下一行被丢弃。
            check(SelfSelectComms.CHAT_LINES_PER_WINDOW == 3, "three lines a second");
            SelfSelectComms.onChat(witchB, "two");
            SelfSelectComms.onChat(witchB, "three");
            SelfSelectComms.onChat(witchB, "four");
            check(lines(witchA).stream().map(SelfSelectChatS2CPayload::text).toList().equals(List.of("two", "three")),
                    "the fourth line of a second is dropped: " + lines(witchA));
            clearLines(cast);
            SelfSelectComms.onChat(witchA, "another sender is not held back");
            check(lines(witchB).size() == 1, "the limit is per sender");
            clearLines(cast);

            SelfSelectComms.close(server);
            SelfSelectComms.onChat(jiahao, "too late");
            check(noLines(cast), "nothing is relayed after the close");
        } finally {
            SelfSelectComms.close(server);
            for (ServerPlayerEntity player : cast) {
                online.remove(player.getUuid(), player);
            }
        }
        context.complete();
    }

    /** The cleaning and the rate limit as pure rules. / 清理与限流的纯规则。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void chatLinesAreCleanedCappedAndRateLimited(TestContext context) {
        int max = SelfSelectChatC2SPayload.MAX_CHARS;
        check(SelfSelectComms.sanitize(null).isEmpty() && SelfSelectComms.sanitize("").isEmpty()
                && SelfSelectComms.sanitize("   ").isEmpty() && SelfSelectComms.sanitize("\u0000\u001f\u007f§").isEmpty(),
                "nothing, blanks and characters chat refuses leave an empty line");
        check(SelfSelectComms.sanitize("  hi there  ").equals("hi there"), "the ends are trimmed, the inside kept");
        check(SelfSelectComms.sanitize("你好，魔女").equals("你好，魔女"),
                "Chinese text is kept as it is");
        check(SelfSelectComms.sanitize("a\r\nb").equals("a  b"), "a line break is a space, never a new line");
        check(SelfSelectComms.sanitize("§cred§r").equals("credr"), "formatting codes lose their sign");
        check(SelfSelectComms.sanitize("x".repeat(max)).length() == max, "a line of the maximum length is kept whole");
        check(SelfSelectComms.sanitize("x".repeat(max + 44)).equals("x".repeat(max)), "a longer line is cut to the cap");
        String astral = "x".repeat(max - 1) + "😀";
        check(SelfSelectComms.sanitize(astral).equals("x".repeat(max - 1)),
                "the cut never leaves half a surrogate pair: " + SelfSelectComms.sanitize(astral).length());
        check(SelfSelectComms.sanitize(" ".repeat(10) + "y".repeat(max)).equals("y".repeat(max)),
                "the cap counts what is left after trimming");

        Deque<Integer> recent = new ArrayDeque<>();
        int window = SelfSelectComms.CHAT_WINDOW_TICKS;
        check(SelfSelectComms.allowsLine(recent, 100) && SelfSelectComms.allowsLine(recent, 100)
                && SelfSelectComms.allowsLine(recent, 105), "three lines pass");
        check(!SelfSelectComms.allowsLine(recent, 105) && !SelfSelectComms.allowsLine(recent, 100 + window - 1),
                "a fourth within the window does not, and is not counted");
        check(SelfSelectComms.allowsLine(recent, 100 + window) && SelfSelectComms.allowsLine(recent, 100 + window),
                "the two oldest lines have left the window");
        check(!SelfSelectComms.allowsLine(recent, 100 + window), "the third of the window is still inside it");
        check(SelfSelectComms.allowsLine(recent, 105 + window), "until it leaves too");
        check(SelfSelectComms.allowsLine(new ArrayDeque<>(List.of(900, 900, 900)), 5),
                "a clock that went back (a new server) forgets the old lines");
        context.complete();
    }

    // ---- Helpers / 辅助 ----

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(("sparkdlc-gametest-self-select-comms-" + name).getBytes(StandardCharsets.UTF_8));
    }

    private static String name(UUID player, List<UUID> everyone) {
        return "#" + everyone.indexOf(player);
    }

    private static List<String> names(Set<UUID> players, List<UUID> everyone) {
        return players.stream().map(player -> name(player, everyone)).sorted().toList();
    }

    private static boolean chat(ServerPlayerEntity sender) {
        return ServerMessageEvents.ALLOW_CHAT_MESSAGE.invoker().allowChatMessage(
                SignedMessage.ofUnsigned(sender.getUuid(), "hello"), sender,
                MessageType.params(MessageType.CHAT, sender));
    }

    /** {@code /me} and {@code /say} ask this event. / {@code /me} 与 {@code /say} 询问该事件。 */
    private static boolean command(ServerPlayerEntity sender) {
        return ServerMessageEvents.ALLOW_COMMAND_MESSAGE.invoker().allowCommandMessage(
                SignedMessage.ofUnsigned(sender.getUuid(), "hello"), sender.getCommandSource(),
                MessageType.params(MessageType.EMOTE_COMMAND, sender));
    }

    /** Vanilla's {@code /msg} body (private, so by reflection). / 原版 {@code /msg} 的方法体（私有，因此通过反射）。 */
    private static void whisper(ServerPlayerEntity sender, ServerPlayerEntity target) {
        invokeStatic(MessageCommand.class, "execute",
                new Class<?>[]{ServerCommandSource.class, Collection.class, SignedMessage.class},
                sender.getCommandSource(), List.of(target), SignedMessage.ofUnsigned(sender.getUuid(), "hello"));
    }

    /**
     * Vanilla's {@code /teammsg} body, to an unregistered team of the one recipient (private, so by reflection).
     * 原版 {@code /teammsg} 的方法体，发往只含该接收者的未注册队伍（私有，因此通过反射）。
     */
    private static void teamMessage(ServerPlayerEntity sender, ServerPlayerEntity recipient) {
        Team team = new Team(sender.getServerWorld().getScoreboard(), "sparkdlc_ss_team");
        invokeStatic(TeamMsgCommand.class, "execute",
                new Class<?>[]{ServerCommandSource.class, Entity.class, Team.class, List.class, SignedMessage.class},
                sender.getCommandSource(), sender, team, List.of(recipient),
                SignedMessage.ofUnsigned(sender.getUuid(), "hello"));
    }

    private static void invokeStatic(Class<?> owner, String name, Class<?>[] types, Object... args) {
        try {
            Method method = owner.getDeclaredMethod(name, types);
            method.setAccessible(true);
            method.invoke(null, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(owner.getSimpleName() + "." + name + " is gone; update this test", e);
        }
    }

    /** Vanilla's map of online players ({@code PlayerManager#getPlayer}). / 原版在线玩家表。 */
    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> onlinePlayers(MinecraftServer server) {
        try {
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayerEntity>) field.get(server.getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("the player manager has no player map: " + e);
        }
    }

    /**
     * The mock client says it can receive the faction chat line, as a real client does with
     * {@code minecraft:register}; the server reads it through the same handler.
     * 假客户端声明自己能接收阵营聊天行，与真实客户端通过 {@code minecraft:register} 所做的相同；服务端通过同一个处理器读取。
     */
    private static void announceChatChannel(ServerPlayerEntity player) {
        Identifier channel = SelfSelectChatS2CPayload.ID.id();
        PacketByteBuf wire = new PacketByteBuf(Unpooled.buffer());
        wire.writeIdentifier(Identifier.ofVanilla("register"));
        wire.writeBytes(channel.toString().getBytes(StandardCharsets.US_ASCII));
        player.networkHandler.onCustomPayload(CustomPayloadC2SPacket.CODEC.decode(wire));
        check(ServerPlayNetworking.canSend(player, SelfSelectChatS2CPayload.ID),
                player.getGameProfile().getName() + " can receive the faction chat");
    }

    private static List<String> heard(ServerPlayerEntity player) {
        return ((ListeningNetworkHandler) player.networkHandler).heard;
    }

    private static List<SelfSelectChatS2CPayload> lines(ServerPlayerEntity player) {
        return ((ListeningNetworkHandler) player.networkHandler).lines;
    }

    private static boolean noLines(List<ServerPlayerEntity> cast) {
        return cast.stream().allMatch(player -> lines(player).isEmpty());
    }

    private static void clearLines(List<ServerPlayerEntity> cast) {
        cast.forEach(player -> lines(player).clear());
    }

    private static ServerPlayerEntity newPlayer(ServerWorld world, String name) {
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(id(name), name),
                SyncedClientOptions.createDefault());
        new ListeningNetworkHandler(player);
        check(player.networkHandler instanceof ListeningNetworkHandler, "a new server player is connected");
        return player;
    }

    /**
     * Sends nothing; keeps the translation key of every game or action-bar line, {@link #CHAT_LINE} for every player
     * chat line, and every faction chat line of the opening.
     * 不发送；记下每条游戏或动作栏文本的翻译键、每条玩家聊天消息（记为 {@link #CHAT_LINE}），以及开局阶段的每一行阵营聊天。
     */
    private static final class ListeningNetworkHandler extends ServerPlayNetworkHandler {
        final List<String> heard = new ArrayList<>();
        final List<SelfSelectChatS2CPayload> lines = new ArrayList<>();

        ListeningNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (packet instanceof CustomPayloadS2CPacket custom
                    && custom.payload() instanceof SelfSelectChatS2CPayload line) {
                lines.add(line);
            }
            if (packet instanceof GameMessageS2CPacket message
                    && message.content().getContent() instanceof TranslatableTextContent text) {
                heard.add(text.getKey());
            }
            if (packet instanceof ChatMessageS2CPacket || packet instanceof ProfilelessChatMessageS2CPacket) {
                heard.add(CHAT_LINE);
            }
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
