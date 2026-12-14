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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The communication rules of a self-select opening (owner 2026-12-14): who is silent, who may talk to whom in text
 * and in voice, and that nobody the opening does not concern is touched. The voice half is tested as rules: the
 * decisions the voice plugin asks ({@code isSilenced}, {@code mayHear}) and the channel bookkeeping over a fake
 * {@link SelfSelectVoiceBackend}; no test here talks to a real Simple Voice Chat server.
 * <p>
 * The class sits in the feature's package so it reaches the package-private {@code open} / {@code close} /
 * {@code onChat} (one runtime package under Knot). The rules are one static state on a shared game-test server, so
 * every test closes what it opened.
 * <p>
 * 自选局开局阶段的交流规则（所有者 2026-12-14）：谁保持沉默、谁能以文字和语音与谁交流，以及与开局阶段无关的人不受任何影响。
 * 语音部分按规则测试：语音插件询问的判定（{@code isSilenced}、{@code mayHear}），以及基于假的 {@link SelfSelectVoiceBackend} 的
 * 频道记账；这里没有任何测试与真实的 Simple Voice Chat 服务端通信。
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
            check(SelfSelectComms.talkGroupOf(killer) == null && SelfSelectComms.isSilenced(killer),
                    "the killers get no group, even when one is passed, and stay silent");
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
                    && SelfSelectComms.talkGroupOf(witchA) == null && !SelfSelectComms.isSilenced(killer),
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
     * The two rules the voice thread asks. A participant outside the talk groups has no microphone; a member's voice
     * reaches members of the same group and nobody else, a silent participant's reaches nobody; whoever the opening
     * does not concern speaks and is heard as always; once closed, nothing is decided here.
     * 语音线程询问的两条规则。不在可交流分组中的参与者没有麦克风；成员的声音只到达同组成员，沉默参与者的声音到达不了任何人；
     * 与开局阶段无关的人照常说话、照常被听到；关闭之后这里不再做任何判定。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void voiceIsSilentOutsideTheTalkGroupsAndPrivateInside(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        UUID witchA = id("voice-witch-a");
        UUID witchB = id("voice-witch-b");
        UUID jiahaoA = id("voice-jiahao-a");
        UUID jiahaoB = id("voice-jiahao-b");
        UUID killer = id("voice-killer");
        UUID viewer = id("voice-viewer");
        UUID outsider = id("voice-outsider");
        List<UUID> everyone = List.of(witchA, witchB, jiahaoA, jiahaoB, killer, viewer, outsider);
        try {
            for (UUID speaker : everyone) {
                check(!SelfSelectComms.isSilenced(speaker), "nobody is silenced before the opening");
            }
            SelfSelectComms.open(server, List.of(witchA, witchB, jiahaoA, jiahaoB, killer, viewer), Map.of(
                    Seat.WITCH, Set.of(witchA, witchB), Seat.JIAHAO, Set.of(jiahaoA, jiahaoB)));
            check(SelfSelectComms.isSilenced(killer) && SelfSelectComms.isSilenced(viewer),
                    "a participant outside the talk groups is muted");
            check(!SelfSelectComms.isSilenced(witchA) && !SelfSelectComms.isSilenced(witchB)
                    && !SelfSelectComms.isSilenced(jiahaoA) && !SelfSelectComms.isSilenced(jiahaoB),
                    "a talk-group member keeps the microphone");
            check(!SelfSelectComms.isSilenced(outsider) && !SelfSelectComms.isSilenced(null),
                    "a player the opening does not concern is not muted");

            Map<UUID, Set<UUID>> heardBy = Map.of(
                    witchA, Set.of(witchA, witchB), witchB, Set.of(witchA, witchB),
                    jiahaoA, Set.of(jiahaoA, jiahaoB), jiahaoB, Set.of(jiahaoA, jiahaoB),
                    killer, Set.of(), viewer, Set.of(),
                    outsider, new HashSet<>(everyone));
            for (UUID speaker : everyone) {
                for (UUID listener : everyone) {
                    boolean expected = heardBy.get(speaker).contains(listener);
                    check(SelfSelectComms.mayHear(speaker, listener) == expected,
                            name(speaker, everyone) + " -> " + name(listener, everyone) + " should be " + expected);
                }
                check(SelfSelectComms.mayHear(speaker, null) == speaker.equals(outsider),
                        "a listener nobody can name hears only outsiders: " + name(speaker, everyone));
            }
            check(SelfSelectComms.mayHear(null, killer), "a sound without a speaker is not a participant's voice");

            SelfSelectComms.close(server);
            for (UUID speaker : everyone) {
                check(!SelfSelectComms.isSilenced(speaker), "nobody is silenced after the opening");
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

    // ---- Voice channels / 语音频道 ----

    /**
     * The channel bookkeeping over a fake voice mod. Each talk group gets its own channel when its first member with
     * voice is moved in; a member without voice is skipped; at the end a member goes back to the group they were in
     * before if it still exists, else to no group, a member who left by hand stays where they went, an intruder is
     * taken out, and no channel is left behind.
     * 基于假语音模组的频道记账。每个可交流分组在第一名有语音的成员被移入时得到自己的频道；没有语音的成员被跳过；结束时成员回到
     * 此前所在的群组（若仍存在），否则不在任何群组；手动退出的成员留在自己去的地方；混入者被移出；不留下任何频道。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void voiceChannelsMoveMembersInAndBack(TestContext context) {
        FakeVoice voice = new FakeVoice();
        SelfSelectVoiceGroups groups = new SelfSelectVoiceGroups(voice);
        UUID witchInGroup = voice.player("witch-in-group");
        UUID witchFree = voice.player("witch-free");
        UUID witchMute = id("fake-witch-without-voice");
        UUID witchWanderer = voice.player("witch-wanderer");
        UUID jiahaoLostGroup = voice.player("jiahao-lost-group");
        UUID intruder = voice.player("intruder");
        UUID bystander = voice.player("bystander");
        UUID friendOutside = voice.player("friend-outside");
        UUID friends = voice.group(witchInGroup, friendOutside);
        UUID doomed = voice.group(jiahaoLostGroup, bystander);
        UUID elsewhere = voice.group(intruder);

        groups.open(Map.of(Seat.WITCH, Set.of(witchInGroup, witchFree, witchMute, witchWanderer),
                Seat.JIAHAO, Set.of(jiahaoLostGroup)));
        check(voice.created.size() == 2, "one channel per talk group: " + voice.created);
        UUID witchChannel = voice.groupOf(witchInGroup);
        UUID jiahaoChannel = voice.groupOf(jiahaoLostGroup);
        check(witchChannel != null && jiahaoChannel != null && !witchChannel.equals(jiahaoChannel)
                && voice.created.containsAll(List.of(witchChannel, jiahaoChannel)), "each group has its own channel");
        check(witchChannel.equals(voice.groupOf(witchFree)) && witchChannel.equals(voice.groupOf(witchWanderer)),
                "the witches share theirs");
        check(voice.groupOf(witchMute) == null && voice.moved.stream().noneMatch(witchMute::equals),
                "a member without voice is skipped");
        check(doomed.equals(voice.groupOf(bystander)) && elsewhere.equals(voice.groupOf(intruder)),
                "nobody else is moved");

        // A voice chat that only reconnects changes nothing. / 仅仅是语音重连不会改变任何东西。
        int movesBefore = voice.moved.size();
        groups.join(witchInGroup, Seat.WITCH);
        check(voice.moved.size() == movesBefore && witchChannel.equals(voice.groupOf(witchInGroup)),
                "a member already inside is left alone");

        // During the opening: one witch walks out into another group, the group one member came from dies, and a
        // forged join puts a stranger into the witches' channel. / 开局阶段期间：一名魔女自己走进别的群组，一名成员原先所在的
        // 群组消失，一个伪造的加入把陌生人放进魔女的频道。
        voice.move(witchWanderer, elsewhere);
        voice.move(bystander, null);
        check(!voice.groupExists(doomed) && voice.groupExists(friends),
                "the fake drops an emptied group, as the voice mod does");
        voice.move(intruder, witchChannel);

        groups.close(List.of(witchInGroup, witchFree, witchWanderer, jiahaoLostGroup, intruder, bystander));
        check(friends.equals(voice.groupOf(witchInGroup)), "a member goes back to the group they were in: "
                + voice.groupOf(witchInGroup));
        check(voice.groupOf(witchFree) == null, "a member who was in no group ends in none");
        check(voice.groupOf(jiahaoLostGroup) == null, "so does one whose group is gone");
        check(elsewhere.equals(voice.groupOf(witchWanderer)), "a member who left by hand stays where they went");
        check(voice.groupOf(intruder) == null, "an intruder is taken out");
        check(voice.removed.containsAll(voice.created) && !voice.groupExists(witchChannel)
                && !voice.groupExists(jiahaoChannel), "no channel is left behind: " + voice.removed);
        check(!voice.removedWithSomebodyInside, "a channel is removed only once it is empty");

        int movesAfter = voice.moved.size();
        int removedAfter = voice.removed.size();
        groups.close(List.of(witchInGroup, witchFree, intruder));
        check(voice.moved.size() == movesAfter && voice.removed.size() == removedAfter,
                "closing again moves nobody: nothing is remembered");
        check(friends.equals(voice.groupOf(witchInGroup)), "and the returned member stays");
        context.complete();
    }

    /**
     * The order of the way back. A member who sat alone in a temporary group of their own leaves it empty for the
     * whole opening, and the voice mod drops an empty temporary group the moment anybody leaves any group; so the
     * members who return to a group are moved before the members who go to no group, whatever order they joined in.
     * 送回的顺序。独自待在自建临时群组里的成员在整个开局阶段都让该群组空着，而语音模组会在任何人离开任何群组的那一刻丢弃空的临时
     * 群组；因此无论加入顺序如何，要回到某个群组的成员都先于去往“无群组”的成员被移动。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void membersReturnToTheirGroupBeforeAnybodyLeaves(TestContext context) {
        for (boolean loneFirst : new boolean[]{true, false}) {
            FakeVoice voice = new FakeVoice();
            SelfSelectVoiceGroups groups = new SelfSelectVoiceGroups(voice);
            UUID lone = voice.player("order-lone");
            UUID free = voice.player("order-free");
            UUID own = voice.group(lone);
            if (loneFirst) {
                groups.join(lone, Seat.WITCH);
                groups.join(free, Seat.WITCH);
            } else {
                groups.join(free, Seat.WITCH);
                groups.join(lone, Seat.WITCH);
            }
            check(voice.groupExists(own) && voice.created.size() == 1 && voice.groupOf(lone).equals(voice.groupOf(free)),
                    "both sit in the one channel, and the emptied group still exists");
            groups.close(List.of(free, lone));
            check(own.equals(voice.groupOf(lone)) && voice.groupExists(own),
                    "the member is back in their own group (lone joined first: " + loneFirst + "): "
                            + voice.groupOf(lone));
            check(voice.groupOf(free) == null && !voice.groupExists(voice.created.get(0)),
                    "the other is in no group and the channel is gone");
        }
        context.complete();
    }

    /**
     * A member who left the server and came back is in no group and is put back into the channel, and nothing is
     * restored for them at the end; a channel is made only for a group with a member who has voice; and when the voice
     * mod can make no channel, nobody is moved.
     * 离开服务器又回来的成员不在任何群组中，会被放回频道，结束时不为其恢复任何群组；只有存在有语音成员的分组才会创建频道；
     * 语音模组无法创建频道时，没有人被移动。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void voiceChannelsFollowAReconnectAndFailSoft(TestContext context) {
        FakeVoice voice = new FakeVoice();
        SelfSelectVoiceGroups groups = new SelfSelectVoiceGroups(voice);
        UUID witch = voice.player("reconnect-witch");
        UUID other = voice.player("reconnect-other");
        UUID voiceless = id("fake-jiahao-without-voice");
        UUID old = voice.group(witch, other);

        groups.open(Map.of(Seat.WITCH, Set.of(witch), Seat.JIAHAO, Set.of(voiceless)));
        check(voice.created.size() == 1, "no channel for a group nobody with voice is in: " + voice.created);
        UUID channel = voice.groupOf(witch);
        check(channel != null && !channel.equals(old), "the witch is in the channel");

        // She leaves the server: the voice mod forgets her group and drops the emptied channel.
        // 她离开服务器：语音模组忘掉她的群组，并丢弃清空了的频道。
        voice.move(witch, null);
        groups.forget(witch);
        check(!voice.groupExists(channel), "the emptied channel is gone");
        groups.join(witch, Seat.WITCH);
        check(channel.equals(voice.groupOf(witch)) && voice.created.size() == 1,
                "she is put back into the same channel: " + voice.groupOf(witch));

        groups.close(List.of(witch, other));
        check(voice.groupOf(witch) == null && old.equals(voice.groupOf(other)),
                "a player who came back is restored to no group, though the old one still exists");
        check(!voice.groupExists(channel), "the channel is removed");

        voice.refusesChannels = true;
        int moves = voice.moved.size();
        groups.open(Map.of(Seat.WITCH, Set.of(witch)));
        check(voice.moved.size() == moves && voice.groupOf(witch) == null, "without a channel nobody is moved");
        groups.close(List.of(witch));
        check(voice.moved.size() == moves, "and nothing is undone");
        context.complete();
    }

    /**
     * {@link SelfSelectComms} drives the channels: open moves the members in, opening again takes the old channels
     * down before it makes new ones, a voice chat that connects during the opening joins its channel, and close moves
     * everybody back while the opening's rules still hold (so no voice of a channel is public for a moment). The fake
     * replaces the installed voice half for this test only.
     * {@link SelfSelectComms} 驱动频道：打开时把成员移入；再次打开会先拆掉旧频道再创建新的；开局阶段期间才连上的语音会加入自己的
     * 频道；关闭时在开局阶段的规则仍然生效的情况下把所有人移回（因此频道里的声音没有任何一刻是公开的）。假实现只在本测试中替换
     * 已安装的语音部分。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theOpeningDrivesTheVoiceChannels(TestContext context) throws ReflectiveOperationException {
        MinecraftServer server = context.getWorld().getServer();
        Field installed = SelfSelectComms.class.getDeclaredField("voice");
        installed.setAccessible(true);
        Object before = installed.get(null);
        FakeVoice voice = new FakeVoice();
        UUID witch = voice.player("driven-witch");
        UUID late = id("fake-driven-late-witch");
        UUID killer = voice.player("driven-killer");
        UUID outsider = voice.player("driven-outsider");
        try {
            SelfSelectComms.installVoiceBackend(voice);
            SelfSelectComms.voiceConnected(witch);
            check(voice.moved.isEmpty(), "a voice chat that connects outside an opening changes nothing");

            SelfSelectComms.open(server, List.of(witch, late, killer), Map.of(Seat.WITCH, Set.of(witch, late)));
            UUID first = voice.groupOf(witch);
            check(first != null && voice.created.equals(List.of(first)), "open moves the witch into a channel");
            check(voice.groupOf(killer) == null && voice.groupOf(outsider) == null && voice.groupOf(late) == null,
                    "and nobody else");

            // The second witch's voice chat connects now. / 第二名魔女的语音此时才连上。
            voice.withVoice.add(late);
            SelfSelectComms.voiceConnected(late);
            check(first.equals(voice.groupOf(late)), "a voice chat that connects during the opening joins the channel");
            SelfSelectComms.voiceConnected(killer);
            SelfSelectComms.voiceConnected(outsider);
            check(voice.groupOf(killer) == null && voice.groupOf(outsider) == null,
                    "but only for a member of a talk group");

            SelfSelectComms.open(server, List.of(witch, killer), Map.of(Seat.WITCH, Set.of(witch)));
            UUID second = voice.groupOf(witch);
            check(second != null && !second.equals(first) && voice.removed.equals(List.of(first))
                    && voice.groupOf(late) == null, "opening again takes the old channel down first: " + voice.removed);

            SelfSelectComms.close(server);
            check(voice.groupOf(witch) == null && voice.removed.equals(List.of(first, second)),
                    "close moves the witch back and removes the channel");
            check(!voice.movedWhileClosed, "every move happened under the opening's rules: the members leave their"
                    + " channel before the silence ends");
            check(!SelfSelectComms.isOpen(), "then the opening is closed");
        } finally {
            SelfSelectComms.close(server);
            installed.set(null, before);
        }
        context.complete();
    }

    // ---- Helpers / 辅助 ----

    /**
     * A voice mod in memory. Like Simple Voice Chat it drops an emptied temporary group the moment somebody leaves a
     * group, and re-creates a channel when a player is moved into one that was dropped.
     * 内存中的语音模组。与 Simple Voice Chat 一样，它在任何人离开某个群组的那一刻丢弃已清空的临时群组，并在玩家被移入一个已被丢弃的
     * 频道时重建它。
     */
    private static final class FakeVoice implements SelfSelectVoiceBackend {
        final Set<UUID> withVoice = new HashSet<>();
        final List<UUID> created = new ArrayList<>();
        final List<UUID> removed = new ArrayList<>();
        /** The player of every move, in order. / 按顺序记录每次移动的玩家。 */
        final List<UUID> moved = new ArrayList<>();
        boolean refusesChannels;
        boolean removedWithSomebodyInside;
        boolean movedWhileClosed;
        private final Map<UUID, UUID> groupOf = new HashMap<>();
        private final Set<UUID> groups = new HashSet<>();
        private int next;

        UUID player(String name) {
            UUID uuid = id("fake-" + name);
            withVoice.add(uuid);
            return uuid;
        }

        UUID group(UUID... members) {
            UUID group = id("fake-group-" + next++);
            groups.add(group);
            for (UUID member : members) {
                groupOf.put(member, group);
            }
            return group;
        }

        @Override
        public boolean hasVoice(UUID player) {
            return withVoice.contains(player);
        }

        @Override
        public @Nullable UUID groupOf(UUID player) {
            return groupOf.get(player);
        }

        @Override
        public @Nullable UUID createChannel() {
            if (refusesChannels) {
                return null;
            }
            UUID channel = id("fake-channel-" + next++);
            groups.add(channel);
            created.add(channel);
            return channel;
        }

        @Override
        public boolean groupExists(UUID group) {
            return groups.contains(group);
        }

        @Override
        public void move(UUID player, @Nullable UUID group) {
            moved.add(player);
            movedWhileClosed |= !SelfSelectComms.isOpen();
            if (group == null) {
                groupOf.remove(player);
                groups.removeIf(existing -> !groupOf.containsValue(existing));
            } else if (groups.contains(group) || created.contains(group)) {
                groups.add(group);
                groupOf.put(player, group);
            }
        }

        @Override
        public void removeChannel(UUID channel) {
            removedWithSomebodyInside |= groupOf.containsValue(channel);
            groups.remove(channel);
            removed.add(channel);
        }
    }

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(("sparkdlc-gametest-self-select-comms-" + name).getBytes(StandardCharsets.UTF_8));
    }

    private static String name(UUID player, List<UUID> everyone) {
        return "#" + everyone.indexOf(player);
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
