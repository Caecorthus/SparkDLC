package dev.caecorthus.sparkdlc.gamemode.selfselect;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Seat;
import dev.caecorthus.sparkdlc.voice.SelfSelectVoiceRelayProbe;
import dev.caecorthus.sparkdlc.voice.SelfSelectVoiceRelayProbe.Line;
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

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The communication rules of a self-select opening (owner 2026-12-14): who is silent, who may talk to whom in text
 * and in voice, and that nobody the opening does not concern is touched. The voice half is tested as rules: the
 * three decisions the voice plugin asks on its own thread ({@code isParticipant}: the microphone leaves its ordinary
 * route; {@code voiceRecipients}: who the server relays it to; {@code mayHear}: which packets reach a listener), and
 * the plugin's relay handler once against a stand-in voice server. No test here talks to a real Simple Voice Chat
 * server.
 * <p>
 * The class sits in the feature's package so it reaches the package-private {@code open} / {@code close} /
 * {@code onChat} (one runtime package under Knot). The rules are one static state on a shared game-test server, so
 * every test closes what it opened.
 * <p>
 * 自选局开局阶段的交流规则（所有者 2026-12-14）：谁保持沉默、谁能以文字和语音与谁交流，以及与开局阶段无关的人不受任何影响。
 * 语音部分按规则测试：语音插件在其线程上询问的三项判定（{@code isParticipant}：麦克风离开常规路由；{@code voiceRecipients}：
 * 服务端把它转发给谁；{@code mayHear}：哪些语音包能到达某名听者），另有一次针对替身语音服务端运行插件的转发处理器。这里没有任何
 * 测试与真实的 Simple Voice Chat 服务端通信。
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
                    && SelfSelectComms.voiceRecipients(killer).isEmpty(),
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
     * The relay: speaker to exact recipient set. A member of a talk group reaches the other members of the same
     * group, never themselves and never the other group; a participant in no group reaches nobody; a player the
     * opening does not concern is not relayed at all. Before the opening and after it nothing is relayed.
     * 转发：说话者对应的精确接收者集合。可交流分组的成员到达同组的其他成员，不含自己，也绝不到达另一个分组；不在分组中的参与者
     * 到达不了任何人；与开局阶段无关的玩家根本不被转发。开局阶段之前与之后都不转发任何东西。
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
        try {
            for (UUID speaker : everyone) {
                check(SelfSelectComms.voiceRecipients(speaker).isEmpty(), "nothing is relayed before the opening");
            }
            SelfSelectComms.open(server, List.of(witchA, witchB, witchC, jiahaoA, jiahaoB, killer, viewer), Map.of(
                    Seat.WITCH, Set.of(witchA, witchB, witchC), Seat.JIAHAO, Set.of(jiahaoA, jiahaoB),
                    Seat.KILLER, Set.of(killer, viewer)));

            Map<UUID, Set<UUID>> expected = Map.of(
                    witchA, Set.of(witchB, witchC), witchB, Set.of(witchA, witchC), witchC, Set.of(witchA, witchB),
                    jiahaoA, Set.of(jiahaoB), jiahaoB, Set.of(jiahaoA),
                    killer, Set.of(), viewer, Set.of(), outsider, Set.of());
            for (UUID speaker : everyone) {
                Set<UUID> recipients = SelfSelectComms.voiceRecipients(speaker);
                check(recipients.equals(expected.get(speaker)), name(speaker, everyone) + " is relayed to exactly "
                        + names(expected.get(speaker), everyone) + ", not " + names(recipients, everyone));
            }
            check(SelfSelectComms.voiceRecipients(null).isEmpty(), "a speaker nobody can name is relayed to nobody");

            SelfSelectComms.close(server);
            for (UUID speaker : everyone) {
                check(SelfSelectComms.voiceRecipients(speaker).isEmpty(), "nothing is relayed after the opening");
            }
        } finally {
            SelfSelectComms.close(server);
        }
        context.complete();
    }

    /**
     * The voice plugin's relay handler itself, on one microphone packet against a stand-in voice server
     * ({@link SelfSelectVoiceRelayProbe}). A participant's packet is always cancelled; a member's is handed over for
     * exactly the other members whose voice chat is connected and not switched off. The voice server also gives a
     * connection object for a player whose voice chat never connected, and for one who switched it off: neither is
     * handed a packet. Each connection is looked up once per packet, nobody outside the speaker's group is looked up,
     * and a player the opening does not concern is left alone.
     * 语音插件的转发处理器本身，针对替身语音服务端处理单个麦克风包（{@link SelfSelectVoiceRelayProbe}）。参与者的语音包总是被
     * 取消；成员的语音包恰好交给语音已连接且未关闭的其他成员。语音服务端对语音从未连上的玩家、以及关闭了语音的玩家同样会给出
     * 连接对象：两者都不会收到语音包。每个包对每条连接只查询一次，说话者分组之外的人不会被查询，与开局阶段无关的玩家不受影响。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRelayHandsAPacketOnlyToMembersWhoseVoiceChatCanTakeIt(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        UUID speaker = id("line-witch-speaker");
        UUID listening = id("line-witch-listening");
        UUID notConnected = id("line-witch-not-connected");
        UUID switchedOff = id("line-witch-switched-off");
        UUID unknown = id("line-witch-unknown");
        UUID jiahao = id("line-jiahao");
        UUID killer = id("line-killer");
        UUID outsider = id("line-outsider");
        List<UUID> everyone = List.of(speaker, listening, notConnected, switchedOff, unknown, jiahao, killer, outsider);
        Map<UUID, Line> lines = Map.of(speaker, Line.LISTENING, listening, Line.LISTENING,
                notConnected, Line.NOT_CONNECTED, switchedOff, Line.SWITCHED_OFF,
                jiahao, Line.LISTENING, killer, Line.LISTENING, outsider, Line.LISTENING);
        try {
            SelfSelectVoiceRelayProbe.Relay before = SelfSelectVoiceRelayProbe.speak(speaker, lines);
            check(!before.cancelled() && before.sentTo().isEmpty() && before.lookups().isEmpty(),
                    "before the opening the handler leaves a microphone packet alone");

            SelfSelectComms.open(server, List.of(speaker, listening, notConnected, switchedOff, unknown, jiahao, killer),
                    Map.of(Seat.WITCH, Set.of(speaker, listening, notConnected, switchedOff, unknown),
                            Seat.JIAHAO, Set.of(jiahao)));

            SelfSelectVoiceRelayProbe.Relay relay = SelfSelectVoiceRelayProbe.speak(speaker, lines);
            check(relay.cancelled(), "a member's microphone leaves its ordinary route");
            check(relay.sentTo().equals(List.of(listening)),
                    "the packet is handed over for the one member who can take it, once: " + names(relay.sentTo(), everyone));
            check(relay.lookups().equals(Map.of(listening, 1, notConnected, 1, switchedOff, 1, unknown, 1)),
                    "each other member's connection is looked up once per packet, and nobody else's: "
                            + lookups(relay, everyone));

            SelfSelectVoiceRelayProbe.Relay alone = SelfSelectVoiceRelayProbe.speak(jiahao, lines);
            check(alone.cancelled() && alone.sentTo().isEmpty() && alone.lookups().isEmpty(),
                    "a group of one is cancelled and relayed to nobody");
            SelfSelectVoiceRelayProbe.Relay silent = SelfSelectVoiceRelayProbe.speak(killer, lines);
            check(silent.cancelled() && silent.sentTo().isEmpty() && silent.lookups().isEmpty(),
                    "a participant in no group is cancelled and relayed to nobody");
            SelfSelectVoiceRelayProbe.Relay apart = SelfSelectVoiceRelayProbe.speak(outsider, lines);
            check(!apart.cancelled() && apart.sentTo().isEmpty() && apart.lookups().isEmpty(),
                    "a player the opening does not concern keeps the ordinary route");

            // A member who left the server is no recipient and is not even looked up. / 离开服务器的成员不是接收者，甚至不会被查询。
            SelfSelectComms.forget(listening);
            SelfSelectVoiceRelayProbe.Relay afterLeave = SelfSelectVoiceRelayProbe.speak(speaker, lines);
            check(afterLeave.cancelled() && afterLeave.sentTo().isEmpty() && !afterLeave.lookups().containsKey(listening),
                    "a member who left is handed nothing: " + names(afterLeave.sentTo(), everyone));
        } finally {
            SelfSelectComms.close(server);
        }
        context.complete();
    }

    /**
     * A participant who leaves the server is forgotten by every rule at once: no participant any more (their public
     * text and their microphone are their own again), in no talk group (no faction chat in or out, no relay in or
     * out), while the others keep their group. The last member to leave takes the group with them. Forgetting a
     * player the opening does not concern, or one already forgotten, changes nothing, and so does forgetting while
     * nothing is open.
     * 离开服务器的参与者会被所有规则同时忘掉：不再是参与者（公共文字与麦克风重新归他自己），不在任何可交流分组中（阵营聊天收发
     * 皆无，转发收发皆无），而其他人保留自己的分组。最后一名成员离开时分组随之消失。忘掉一名与开局阶段无关的玩家、或已被忘掉的
     * 玩家，不会改变任何东西；未打开时调用同样如此。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aParticipantWhoLeftIsForgottenByEveryRule(TestContext context) {
        ServerWorld world = context.getWorld();
        MinecraftServer server = world.getServer();
        Map<UUID, ServerPlayerEntity> online = onlinePlayers(server);
        ServerPlayerEntity witchStays = newPlayer(world, "left_witch_a");
        ServerPlayerEntity witchLeaves = newPlayer(world, "left_witch_b");
        ServerPlayerEntity jiahaoLeaves = newPlayer(world, "left_jiahao");
        ServerPlayerEntity killerLeaves = newPlayer(world, "left_killer");
        ServerPlayerEntity killerStays = newPlayer(world, "left_killer_b");
        ServerPlayerEntity outsider = newPlayer(world, "left_outsider");
        List<ServerPlayerEntity> cast = List.of(witchStays, witchLeaves, jiahaoLeaves, killerLeaves, killerStays, outsider);
        UUID stays = witchStays.getUuid();
        UUID leaves = witchLeaves.getUuid();
        try {
            SelfSelectComms.forget(leaves);
            check(!SelfSelectComms.isOpen(), "forgetting while nothing is open opens nothing");
            for (ServerPlayerEntity player : cast) {
                check(online.putIfAbsent(player.getUuid(), player) == null, "a fresh player joins the online map");
                announceChatChannel(player);
            }
            SelfSelectComms.open(server,
                    List.of(stays, leaves, jiahaoLeaves.getUuid(), killerLeaves.getUuid(), killerStays.getUuid()),
                    Map.of(Seat.WITCH, Set.of(stays, leaves), Seat.JIAHAO, Set.of(jiahaoLeaves.getUuid())));
            check(SelfSelectComms.voiceRecipients(stays).equals(Set.of(leaves)) && SelfSelectComms.mayHear(leaves, stays)
                    && !chat(witchLeaves) && !chat(killerLeaves), "while they are there the rules hold them");
            heard(witchLeaves).clear();
            heard(killerLeaves).clear();

            SelfSelectComms.forget(leaves);
            SelfSelectComms.forget(killerLeaves.getUuid());
            SelfSelectComms.forget(outsider.getUuid());
            SelfSelectComms.forget(leaves);
            check(SelfSelectComms.isOpen(), "the opening goes on for the others");
            for (ServerPlayerEntity gone : List.of(witchLeaves, killerLeaves)) {
                String who = gone.getGameProfile().getName();
                check(!SelfSelectComms.isParticipant(gone.getUuid()) && SelfSelectComms.talkGroupOf(gone.getUuid()) == null,
                        who + " is no participant and in no group any more");
                check(chat(gone) && command(gone) && heard(gone).isEmpty(),
                        who + " may write in public again and is told nothing: " + heard(gone));
                check(SelfSelectComms.voiceRecipients(gone.getUuid()).isEmpty(), who + " is relayed to nobody");
                // Now an outsider beside participants: they hear each other no more than any outsider would.
                // 现在是参与者身边的局外人：与任何局外人一样，彼此听不到。
                check(!SelfSelectComms.mayHear(gone.getUuid(), stays) && !SelfSelectComms.mayHear(stays, gone.getUuid())
                        && SelfSelectComms.mayHear(gone.getUuid(), outsider.getUuid())
                        && SelfSelectComms.mayHear(outsider.getUuid(), gone.getUuid()),
                        who + " hears and is heard like an outsider");
            }
            check(SelfSelectComms.isParticipant(stays) && SelfSelectComms.talkGroupOf(stays) == Seat.WITCH
                    && SelfSelectComms.voiceRecipients(stays).isEmpty() && SelfSelectComms.mayHear(stays, stays),
                    "the witch who stays keeps her group, now alone in it");
            check(SelfSelectComms.isParticipant(killerStays.getUuid()) && !chat(killerStays),
                    "the killer who stays is still silent");
            heard(killerStays).clear();

            SelfSelectComms.onChat(witchLeaves, "still here?");
            check(noLines(cast), "a line from the witch who left is relayed to nobody");
            SelfSelectComms.onChat(witchStays, "anyone?");
            check(lines(witchStays).size() == 1 && lines(witchLeaves).isEmpty(),
                    "and the faction's lines no longer reach her: " + lines(witchLeaves));
            clearLines(cast);

            // The last member takes the group with them. / 最后一名成员离开时分组随之消失。
            SelfSelectComms.forget(jiahaoLeaves.getUuid());
            check(SelfSelectComms.talkGroupOf(jiahaoLeaves.getUuid()) == null
                    && !SelfSelectComms.isParticipant(jiahaoLeaves.getUuid())
                    && SelfSelectComms.voiceRecipients(jiahaoLeaves.getUuid()).isEmpty(), "a group of one is gone with its member");
            SelfSelectComms.onChat(jiahaoLeaves, "alone");
            check(noLines(cast), "and nothing is relayed from it");
            check(SelfSelectComms.isParticipant(stays) && SelfSelectComms.isParticipant(killerStays.getUuid()),
                    "the others are still held");
        } finally {
            SelfSelectComms.close(server);
            for (ServerPlayerEntity player : cast) {
                online.remove(player.getUuid(), player);
            }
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
                for (UUID recipient : SelfSelectComms.voiceRecipients(speaker)) {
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

    // ---- Emotes / 表情 ----

    /**
     * An emote reaches every online member of the sender's signal group whose client knows the channel, the sender
     * included, and nobody else. The signal groups are the two talk groups and the numbered killers: a killer's emote
     * goes out under the number, with no UUID and no name of the sender, a talk-group member's under the UUID and
     * name. The emotes have a rate limit of their own, counted apart from the chat lines. Being a signal group makes
     * the killers no talk group: no chat line, no voice, no public text. A killer who left is forgotten and the
     * others keep their numbers.
     * 一个表情会到达发送者所在信号分组中每一名在线且客户端认识该频道的成员（含发送者本人），不会到达其他任何人。信号分组即两个
     * 可交流分组加上有编号的杀手：杀手的表情以编号发出，不带发送者的 UUID 与名字；可交流分组成员的表情带 UUID 与名字。表情有
     * 自己的限流，与聊天行分开计数。成为信号分组并不使杀手成为可交流分组：没有聊天行、没有语音、不能公开发言。离开的杀手被忘掉，
     * 其他人的编号不变。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void emotesReachExactlyTheSendersSignalGroup(TestContext context) {
        ServerWorld world = context.getWorld();
        MinecraftServer server = world.getServer();
        Map<UUID, ServerPlayerEntity> online = onlinePlayers(server);
        ServerPlayerEntity witchA = newPlayer(world, "emote_witch_a");
        ServerPlayerEntity witchB = newPlayer(world, "emote_witch_b");
        ServerPlayerEntity witchNoChannel = newPlayer(world, "emote_witch_c");
        ServerPlayerEntity jiahao = newPlayer(world, "emote_jiahao");
        ServerPlayerEntity killerA = newPlayer(world, "emote_killer_a");
        ServerPlayerEntity killerB = newPlayer(world, "emote_killer_b");
        ServerPlayerEntity viewer = newPlayer(world, "emote_viewer");
        ServerPlayerEntity outsider = newPlayer(world, "emote_outsider");
        UUID killerOffline = id("emote-killer-offline");
        List<ServerPlayerEntity> cast = List.of(witchA, witchB, witchNoChannel, jiahao, killerA, killerB, viewer, outsider);
        Identifier role = Identifier.of("sparkdlc", "some_role");
        int thanks = SelfSelectEmote.THANKS.id();
        try {
            for (ServerPlayerEntity player : cast) {
                check(online.putIfAbsent(player.getUuid(), player) == null, "a fresh player joins the online map");
                announceChatChannel(player);
                if (player != witchNoChannel) {
                    announceChannel(player, SelfSelectEmoteS2CPayload.ID.id());
                }
            }
            check(!ServerPlayNetworking.canSend(witchNoChannel, SelfSelectEmoteS2CPayload.ID),
                    "one witch's client does not know the emote channel");

            SelfSelectComms.onEmote(killerA, SelfSelectEmote.THANKS, Optional.empty());
            check(noEmotes(cast), "nothing is relayed before the opening");

            SelfSelectComms.open(server,
                    List.of(witchA.getUuid(), witchB.getUuid(), witchNoChannel.getUuid(), jiahao.getUuid(),
                            killerA.getUuid(), killerB.getUuid(), viewer.getUuid()),
                    Map.of(Seat.WITCH, Set.of(witchA.getUuid(), witchB.getUuid(), witchNoChannel.getUuid()),
                            Seat.JIAHAO, Set.of(jiahao.getUuid())),
                    Map.of(killerA.getUuid(), 2, killerB.getUuid(), 1, killerOffline, 3));
            check(SelfSelectComms.signalGroupOf(killerA.getUuid()) == Seat.KILLER
                            && SelfSelectComms.signalGroupOf(killerOffline) == Seat.KILLER
                            && SelfSelectComms.signalGroupOf(witchA.getUuid()) == Seat.WITCH
                            && SelfSelectComms.signalGroupOf(jiahao.getUuid()) == Seat.JIAHAO
                            && SelfSelectComms.signalGroupOf(viewer.getUuid()) == null
                            && SelfSelectComms.signalGroupOf(outsider.getUuid()) == null,
                    "the signal groups are the talk groups and the numbered killers");
            check(SelfSelectComms.isParticipant(killerOffline), "a numbered killer is a participant");

            // A numbered killer is in no talk group. / 有编号的杀手不在任何可交流分组中。
            for (ServerPlayerEntity killer : List.of(killerA, killerB)) {
                UUID uuid = killer.getUuid();
                check(SelfSelectComms.talkGroupOf(uuid) == null && SelfSelectComms.voiceRecipients(uuid).isEmpty()
                                && !SelfSelectComms.mayHear(uuid, killerA.getUuid())
                                && !SelfSelectComms.mayHear(uuid, killerB.getUuid())
                                && !SelfSelectComms.mayHear(witchA.getUuid(), uuid),
                        "a numbered killer has no voice line, to the other killers either");
                check(!chat(killer), "and writes nothing in public");
                SelfSelectComms.onChat(killer, "psst");
            }
            check(noLines(cast), "and has no faction chat");

            SelfSelectComms.onEmote(killerA, SelfSelectEmote.THANKS, Optional.empty());
            SelfSelectEmoteS2CPayload numbered = new SelfSelectEmoteS2CPayload(
                    SelfSelectComponent.Mate.numberedId(2), "", 2, thanks, Optional.empty());
            check(emotes(killerA).equals(List.of(numbered)) && emotes(killerB).equals(List.of(numbered)),
                    "a killer's emote reaches the killers under the number, without a name or a player's id: "
                            + emotes(killerB));
            check(cast.stream().filter(player -> player != killerA && player != killerB)
                    .allMatch(player -> emotes(player).isEmpty()), "and nobody else");
            clearEmotes(cast);

            SelfSelectComms.onEmote(witchA, SelfSelectEmote.LET_ME_PICK, Optional.of(role));
            SelfSelectEmoteS2CPayload named = new SelfSelectEmoteS2CPayload(witchA.getUuid(), "emote_witch_a", 0,
                    SelfSelectEmote.LET_ME_PICK.id(), Optional.of(role));
            check(emotes(witchA).equals(List.of(named)) && emotes(witchB).equals(List.of(named)),
                    "a witch's emote reaches the witches under her name, with the role it names: " + emotes(witchB));
            check(emotes(witchNoChannel).isEmpty(), "a client that does not know the channel is sent nothing");
            check(cast.stream().filter(player -> player != witchA && player != witchB)
                    .allMatch(player -> emotes(player).isEmpty()), "and nobody outside the faction");
            clearEmotes(cast);

            SelfSelectComms.onEmote(witchB, SelfSelectEmote.THANKS, Optional.of(role));
            check(emotes(witchA).equals(List.of(new SelfSelectEmoteS2CPayload(witchB.getUuid(), "emote_witch_b", 0,
                    thanks, Optional.empty()))), "an emote that names no role carries none: " + emotes(witchA));
            clearEmotes(cast);

            SelfSelectComms.onEmote(jiahao, SelfSelectEmote.PIGGY, Optional.empty());
            check(emotes(jiahao).size() == 1 && cast.stream().filter(player -> player != jiahao)
                    .allMatch(player -> emotes(player).isEmpty()), "a group of one signals to itself");
            clearEmotes(cast);

            SelfSelectComms.onEmote(viewer, SelfSelectEmote.THANKS, Optional.empty());
            SelfSelectComms.onEmote(outsider, SelfSelectEmote.THANKS, Optional.empty());
            SelfSelectComms.onEmote(killerB, null, Optional.empty());
            check(noEmotes(cast), "a viewer, an outsider and an emote outside the vocabulary relay nothing");
            // The service's entry needs a running opening, which these rules opened by hand are not.
            // 服务的入口需要一次进行中的开局阶段，而这里手工打开的交流规则并不是。
            SelfSelectService.emote(killerB, thanks, -1);
            check(noEmotes(cast), "an emote is taken only from a participant of the running opening");

            // The rate limit, through the real entry (the server tick does not advance inside one test call): two
            // emotes a second, counted apart from the three chat lines. / 经由真实入口的限流（一次测试调用内服务端刻
            // 不前进）：每秒两个表情，与三行聊天分开计数。
            check(SelfSelectComms.EMOTES_PER_WINDOW == 2, "two emotes a second");
            SelfSelectComms.onEmote(witchA, SelfSelectEmote.AGREE, Optional.empty());
            SelfSelectComms.onEmote(witchA, SelfSelectEmote.REFUSE, Optional.empty());
            check(emotes(witchB).stream().map(SelfSelectEmoteS2CPayload::emote).toList()
                    .equals(List.of(SelfSelectEmote.AGREE.id())), "the third emote of a second is dropped: " + emotes(witchB));
            clearEmotes(cast);
            for (String line : List.of("one", "two", "three", "four")) {
                SelfSelectComms.onChat(witchA, line);
            }
            check(lines(witchB).size() == 3, "the emotes took nothing from the chat's limit: " + lines(witchB).size());
            clearLines(cast);
            SelfSelectComms.onEmote(killerB, SelfSelectEmote.AGREE, Optional.empty());
            SelfSelectComms.onEmote(killerB, SelfSelectEmote.AGREE, Optional.empty());
            SelfSelectComms.onEmote(killerB, SelfSelectEmote.AGREE, Optional.empty());
            check(emotes(killerA).size() == 2 && emotes(killerA).stream().allMatch(line -> line.number() == 1),
                    "the limit is per sender: " + emotes(killerA));
            clearEmotes(cast);

            // A killer leaves: forgotten, and the other keeps the number. / 一名杀手离开：被忘掉，另一人的编号不变。
            SelfSelectComms.forget(killerB.getUuid());
            check(SelfSelectComms.signalGroupOf(killerB.getUuid()) == null && !SelfSelectComms.isParticipant(killerB.getUuid()),
                    "the killer who left is in no signal group");
            SelfSelectComms.onEmote(killerB, SelfSelectEmote.THANKS, Optional.empty());
            check(noEmotes(cast), "and relays nothing, also once the limit forgot them");
            SelfSelectComms.forget(witchB.getUuid());
            SelfSelectComms.onEmote(witchB, SelfSelectEmote.THANKS, Optional.empty());
            check(noEmotes(cast), "a witch who left neither");
            SelfSelectComms.forget(killerOffline);
            check(SelfSelectComms.signalGroupOf(killerA.getUuid()) == Seat.KILLER, "the last killer is still one");

            SelfSelectComms.close(server);
            SelfSelectComms.onEmote(jiahao, SelfSelectEmote.THANKS, Optional.empty());
            check(noEmotes(cast) && SelfSelectComms.signalGroupOf(killerA.getUuid()) == null,
                    "nothing is relayed after the close");
        } finally {
            SelfSelectComms.close(server);
            for (ServerPlayerEntity player : cast) {
                online.remove(player.getUuid(), player);
            }
        }
        context.complete();
    }

    /**
     * The vocabulary is the owner's twelve, in his order, with the wire numbers 0..11 and his exact captions in both
     * languages; only the first names a role and has the caption for it. The emotes' limit is the chat's rule with a
     * limit of two.
     * 词汇表就是所有者给出的十二个，按他的顺序排列，传输编号为 0..11，两种语言的说明文字与他给出的完全一致；只有第一个可以点名身份，
     * 并有相应的说明文字。表情的限流是聊天的那条规则，上限为两个。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theEmotesAreTheOwnersTwelve(TestContext context) {
        List<String> zh = List.of("请让我选！", "你们先选！", "谢谢！", "同意", "拒绝", "我来主 C", "我来辅助", "我去混人群",
                "我来当区", "我是小猪", "我是新手", "我是老资历");
        List<String> en = List.of("Let me pick!", "You pick first!", "Thanks!", "Agree", "No", "I'll carry",
                "I'll support", "I'll blend in", "I'll be the dead weight", "I'm a piggy", "I'm new", "I'm a veteran");
        JsonObject zhLang = lang("zh_cn");
        JsonObject enLang = lang("en_us");
        SelfSelectEmote[] emotes = SelfSelectEmote.values();
        check(emotes.length == 12, "twelve emotes: " + emotes.length);
        for (int id = 0; id < emotes.length; id++) {
            SelfSelectEmote emote = emotes[id];
            check(emote.id() == id && SelfSelectEmote.byId(id) == emote, emote + " has the wire number " + id);
            check(emote.translationKey().equals("screen.sparkdlc.self_select.emote." + emote.key()),
                    emote + " has its caption key: " + emote.translationKey());
            check(zhLang.has(emote.translationKey()) && zhLang.get(emote.translationKey()).getAsString().equals(zh.get(id)),
                    emote + " reads " + zh.get(id) + " in Chinese: " + zhLang.get(emote.translationKey()));
            check(enLang.has(emote.translationKey()) && enLang.get(emote.translationKey()).getAsString().equals(en.get(id)),
                    emote + " reads " + en.get(id) + " in English: " + enLang.get(emote.translationKey()));
            check(emote.namesRole() == (id == 0) && (emote.roleTranslationKey() != null) == (id == 0),
                    "only the first emote names a role: " + emote);
        }
        check(SelfSelectEmote.LET_ME_PICK.id() == 0 && SelfSelectEmote.byId(-1) == null && SelfSelectEmote.byId(12) == null,
                "a number outside the vocabulary is no emote");
        String roleKey = SelfSelectEmote.LET_ME_PICK.roleTranslationKey();
        check("screen.sparkdlc.self_select.emote.let_me_pick.role".equals(roleKey)
                        && zhLang.get(roleKey).getAsString().equals("请让我选%s！")
                        && enLang.get(roleKey).getAsString().equals("Let me pick %s!"),
                "\"let me pick\" has the caption that names the role, in both languages");

        Deque<Integer> recent = new ArrayDeque<>();
        int window = SelfSelectComms.CHAT_WINDOW_TICKS;
        int limit = SelfSelectComms.EMOTES_PER_WINDOW;
        check(SelfSelectComms.allows(recent, 100, limit) && SelfSelectComms.allows(recent, 110, limit), "two emotes pass");
        check(!SelfSelectComms.allows(recent, 110, limit) && !SelfSelectComms.allows(recent, 100 + window - 1, limit),
                "a third within the window does not, and is not counted");
        check(SelfSelectComms.allows(recent, 100 + window, limit) && !SelfSelectComms.allows(recent, 100 + window, limit),
                "the oldest has left the window, the other has not");
        check(SelfSelectComms.allows(recent, 110 + window, limit), "until it leaves too");
        context.complete();
    }

    private static JsonObject lang(String code) {
        String path = "/assets/sparkdlc/lang/" + code + ".json";
        try (InputStream in = SelfSelectEmote.class.getResourceAsStream(path)) {
            check(in != null, "the mod ships " + path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new GameTestException(path + " cannot be read: " + e);
        }
    }

    // ---- Helpers / 辅助 ----

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(("sparkdlc-gametest-self-select-comms-" + name).getBytes(StandardCharsets.UTF_8));
    }

    private static String name(UUID player, List<UUID> everyone) {
        return "#" + everyone.indexOf(player);
    }

    private static List<String> names(Collection<UUID> players, List<UUID> everyone) {
        return players.stream().map(player -> name(player, everyone)).sorted().toList();
    }

    private static String lookups(SelfSelectVoiceRelayProbe.Relay relay, List<UUID> everyone) {
        List<String> counts = new ArrayList<>();
        relay.lookups().forEach((player, count) -> counts.add(name(player, everyone) + " x" + count));
        return counts.stream().sorted().toList().toString();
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
        announceChannel(player, SelfSelectChatS2CPayload.ID.id());
        check(ServerPlayNetworking.canSend(player, SelfSelectChatS2CPayload.ID),
                player.getGameProfile().getName() + " can receive the faction chat");
    }

    /** One more channel the mock client says it can receive. / 假客户端声明自己还能接收的一个频道。 */
    private static void announceChannel(ServerPlayerEntity player, Identifier channel) {
        PacketByteBuf wire = new PacketByteBuf(Unpooled.buffer());
        wire.writeIdentifier(Identifier.ofVanilla("register"));
        wire.writeBytes(channel.toString().getBytes(StandardCharsets.US_ASCII));
        player.networkHandler.onCustomPayload(CustomPayloadC2SPacket.CODEC.decode(wire));
        check(ServerPlayNetworking.canSend(player, channel),
                player.getGameProfile().getName() + " can receive " + channel);
    }

    private static List<SelfSelectEmoteS2CPayload> emotes(ServerPlayerEntity player) {
        return ((ListeningNetworkHandler) player.networkHandler).emotes;
    }

    private static boolean noEmotes(List<ServerPlayerEntity> cast) {
        return cast.stream().allMatch(player -> emotes(player).isEmpty());
    }

    private static void clearEmotes(List<ServerPlayerEntity> cast) {
        cast.forEach(player -> emotes(player).clear());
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
        final List<SelfSelectEmoteS2CPayload> emotes = new ArrayList<>();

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
            if (packet instanceof CustomPayloadS2CPacket custom
                    && custom.payload() instanceof SelfSelectEmoteS2CPayload emote) {
                emotes.add(emote);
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
