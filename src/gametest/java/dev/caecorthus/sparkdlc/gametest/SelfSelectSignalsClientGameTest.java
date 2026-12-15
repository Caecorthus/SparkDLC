package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectChatLog;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectEmoteLog;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectEmoteLog.Line;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectTalkers;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Mate;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Seat;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.View;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectEmote;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * The client's data for the two signals of the self-select opening that the screen draws, as pure rules (no client
 * class is loaded: this runs on the test server): the emote log (what is kept of a relayed emote, that it is emptied
 * exactly when the faction chat's log is, the client's copy of the rate limit) and who of the faction has the
 * microphone open (only members of the roster, for 300 ms after their last frame, written from other threads). The
 * drawing, the network receivers and Simple Voice Chat's events are not covered here.
 * 开局界面要绘制的自选开局阶段两种信号在客户端的数据，以纯规则测试（不加载任何客户端类：运行在测试服务端上）：表情日志（对转发来
 * 的表情保存什么、恰好在阵营聊天日志被清空时清空、限流在客户端的副本），以及本阵营谁开着麦克风（只限名单上的成员，最后一帧之后
 * 持续 300 毫秒，由其他线程写入）。绘制、网络接收器与 Simple Voice Chat 的事件不在此覆盖。
 */
public final class SelfSelectSignalsClientGameTest implements FabricGameTest {
    private static final Identifier NINJA = Identifier.of("sparkdlc", "ninja");
    private static final Identifier GRAND_WITCH = Identifier.of("sparkdlc", "grand_witch");

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theEmoteLogKeepsWhatTheScreenShows(TestContext context) {
        SelfSelectEmoteLog log = new SelfSelectEmoteLog();
        UUID alex = UUID.randomUUID();
        UUID self = UUID.randomUUID();
        int revision = log.revision();

        check(!log.add(alex, "Alex", 0, 12, Optional.empty(), false, 1000L, -1L)
                        && !log.add(alex, "Alex", 0, -1, Optional.empty(), false, 1000L, -1L)
                        && log.lines().isEmpty() && log.revision() == revision,
                "an emote outside the vocabulary is not kept");

        check(log.add(alex, " Al§cex\n ", 0, SelfSelectEmote.THANKS.id(), Optional.of(NINJA), false, 1000L, -1L),
                "a known emote is kept");
        Line thanks = log.lines().getFirst();
        check(thanks.sender().equals(alex) && thanks.name().equals("Alex") && thanks.number() == 0 && !thanks.numbered()
                        && thanks.emote() == SelfSelectEmote.THANKS && thanks.role() == null && !thanks.self()
                        && thanks.arrivedMillis() == 1000L && thanks.sequence() == 0 && thanks.afterChat() == -1L
                        && thanks.translationKey().equals(SelfSelectEmote.THANKS.translationKey()),
                "a named line is plain text, and an emote that names no role keeps none: " + thanks);
        check(log.revision() != revision, "the revision follows the log");

        check(log.add(self, "Steve", 0, SelfSelectEmote.LET_ME_PICK.id(), Optional.of(GRAND_WITCH), true, 1500L, 4L),
                "\"let me pick\" with a role is kept");
        Line pick = log.lines().getLast();
        check(pick.self() && GRAND_WITCH.equals(pick.role()) && pick.afterChat() == 4L && pick.sequence() == 1
                        && pick.translationKey().equals(SelfSelectEmote.LET_ME_PICK.roleTranslationKey()),
                "it keeps the role and takes the caption that names it: " + pick);
        log.add(self, "Steve", 0, SelfSelectEmote.LET_ME_PICK.id(), Optional.empty(), true, 1600L, 4L);
        check(log.lines().getLast().translationKey().equals(SelfSelectEmote.LET_ME_PICK.translationKey()),
                "without a role it takes the plain caption");

        // A killer's line: the number, the number's id, no name. / 杀手的行：编号、编号的 id，没有名字。
        log.add(Mate.numberedId(3), "ignored", 3, SelfSelectEmote.AGREE.id(), Optional.empty(), false, 1700L, -1L);
        Line numbered = log.lines().getLast();
        check(numbered.numbered() && numbered.number() == 3 && numbered.name().isEmpty()
                && numbered.sender().equals(Mate.numberedId(3)), "a numbered line has no name: " + numbered);
        log.add(alex, "", 0, SelfSelectEmote.AGREE.id(), Optional.empty(), false, 1800L, -1L);
        check(log.lines().getLast().name().equals("?"), "a named line without a name shows a placeholder");

        check(log.latestOf(alex) == log.lines().getLast() && log.latestOf(self).arrivedMillis() == 1600L
                        && log.latestOf(Mate.numberedId(3)) == numbered && log.latestOf(UUID.randomUUID()) == null,
                "the newest emote of each sender can be asked for");
        check(log.recent(2000L, 450L).stream().map(Line::arrivedMillis).toList().equals(List.of(1600L, 1700L, 1800L))
                        && log.recent(5000L, 450L).isEmpty() && log.recent(2000L, 5000L).size() == 5,
                "the emotes of the last moments, oldest first: " + log.recent(2000L, 450L));

        for (int more = 0; more < SelfSelectEmoteLog.MAX_LINES + 7; more++) {
            log.add(alex, "Alex", 0, SelfSelectEmote.PIGGY.id(), Optional.empty(), false, 3000L + more, -1L);
        }
        List<Line> kept = log.lines();
        check(kept.size() == SelfSelectEmoteLog.MAX_LINES && kept.getLast().sequence() == SelfSelectEmoteLog.MAX_LINES + 11
                        && kept.getFirst().sequence() == 12,
                "only the newest lines are kept, and a sequence number is never reused: " + kept.size());

        revision = log.revision();
        log.clear();
        check(log.lines().isEmpty() && log.revision() != revision && log.latestOf(alex) == null, "clear empties the log");
        context.complete();
    }

    /**
     * The emote log changes group exactly when the faction chat's log does, and the killers, who have no faction
     * chat, have an emote group of their own.
     * 表情日志恰好在阵营聊天日志更换分组时更换分组；没有阵营聊天的杀手则有自己的表情分组。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theEmoteLogIsEmptiedWithTheFactionChat(TestContext context) {
        UUID self = UUID.randomUUID();
        UUID alex = UUID.randomUUID();
        UUID kim = UUID.randomUUID();
        View witches = view(Seat.WITCH, List.of(new Mate(self, "Steve", -1, null), new Mate(alex, "Alex", -1, null)), 0);
        View picked = view(Seat.WITCH, List.of(new Mate(self, "Steve", 1, null), new Mate(alex, "Alex", 0, GRAND_WITCH)), 0);
        View joined = view(Seat.WITCH, List.of(new Mate(self, "Steve", -1, null), new Mate(alex, "Alex", -1, null),
                new Mate(kim, "Kim", -1, null)), 0);
        View jiahao = view(Seat.JIAHAO, List.of(new Mate(self, "Steve", -1, null), new Mate(alex, "Alex", -1, null)), 0);
        View killers = view(Seat.KILLER, List.of(Mate.numbered(1, -1, null), Mate.numbered(2, -1, null)), 2);
        View killersLater = view(Seat.KILLER, List.of(Mate.numbered(1, 0, NINJA), Mate.numbered(2, 1, null)), 2);
        View oneKillerLeft = view(Seat.KILLER, List.of(Mate.numbered(2, 1, null)), 2);
        View viewer = new View(Seat.VIEWER, List.of(), -1, NINJA, null, List.of(), List.of(), List.of());

        check(SelfSelectEmoteLog.group(witches).equals(SelfSelectChatLog.group(witches))
                        && SelfSelectEmoteLog.group(jiahao).equals(SelfSelectChatLog.group(jiahao)),
                "for a faction that talks the emote group is the chat group");
        check(SelfSelectChatLog.group(killers) == null && SelfSelectEmoteLog.group(killers) != null
                        && SelfSelectEmoteLog.group(killers).seat() == Seat.KILLER
                        && SelfSelectEmoteLog.group(killers).members().equals(Set.of(Mate.numberedId(1), Mate.numberedId(2))),
                "the killers have no chat group and an emote group of their numbers");
        check(SelfSelectEmoteLog.group(viewer) == null && SelfSelectEmoteLog.group(View.NONE) == null,
                "a viewer has neither");

        // Every step of the board, for both logs side by side. / 告示板的每一步，两份日志并排对照。
        SelfSelectChatLog chat = new SelfSelectChatLog();
        SelfSelectEmoteLog emotes = new SelfSelectEmoteLog();
        List<View> steps = List.of(witches, picked, witches, joined, jiahao, jiahao, witches);
        List<Boolean> emptied = new ArrayList<>();
        for (View step : steps) {
            boolean chatChanged = chat.enter(SelfSelectChatLog.group(step));
            boolean emotesChanged = emotes.enter(SelfSelectEmoteLog.group(step));
            check(chatChanged == emotesChanged, "both logs change group at the same step");
            check(chatChanged == (chat.messages().isEmpty()) && chatChanged == emotes.lines().isEmpty(),
                    "a log is empty exactly after a change of group");
            emptied.add(emotesChanged);
            chat.add(alex, "Alex", "hi", self);
            emotes.add(alex, "Alex", 0, SelfSelectEmote.THANKS.id(), Optional.empty(), false, 10L, -1L);
        }
        check(emptied.equals(List.of(true, false, false, true, true, false, true)),
                "a pick or the draw keeps the log; a new member or another faction starts a new one: "
                        + emptied);

        // The killers: a pick or the draw keeps the log, a killer who left starts a new one, the end clears it.
        // 杀手：选择或抽签保留日志，有杀手离开则开始新的一份，结束时清空。
        SelfSelectEmoteLog killerLog = new SelfSelectEmoteLog();
        check(killerLog.enter(SelfSelectEmoteLog.group(killers)), "a killer enters the killers' group");
        killerLog.add(Mate.numberedId(1), "", 1, SelfSelectEmote.AGREE.id(), Optional.empty(), false, 10L, -1L);
        check(!killerLog.enter(SelfSelectEmoteLog.group(killersLater)) && killerLog.lines().size() == 1,
                "a pick and the draw keep the killers' emotes");
        check(killerLog.enter(SelfSelectEmoteLog.group(oneKillerLeft)) && killerLog.lines().isEmpty(),
                "a roster that lost a number starts a new log, as a faction's does");
        killerLog.add(Mate.numberedId(2), "", 2, SelfSelectEmote.AGREE.id(), Optional.empty(), true, 20L, -1L);
        check(killerLog.enter(null) && killerLog.lines().isEmpty(), "leaving the group empties it");

        // The client's copy of the rate limit: two a second. / 限流在客户端的副本：每秒两个。
        SelfSelectEmoteLog limited = new SelfSelectEmoteLog();
        check(SelfSelectEmoteLog.SENDS_PER_WINDOW == 2 && limited.maySend(5000L) && limited.takeSend(5000L)
                && limited.takeSend(5400L), "two sends pass");
        check(!limited.maySend(5900L) && !limited.takeSend(5999L), "a third within a second does not, and is not counted");
        check(limited.maySend(6000L) && limited.takeSend(6000L) && !limited.maySend(6399L) && limited.maySend(6400L),
                "a send is free again a second after it was made");
        limited.clear();
        check(limited.takeSend(6401L) && limited.takeSend(6402L), "a cleared log starts the limit anew");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void talkersAreTheFactionMembersWithAnOpenMicrophone(TestContext context) {
        SelfSelectTalkers talkers = new SelfSelectTalkers();
        UUID self = UUID.randomUUID();
        UUID alex = UUID.randomUUID();
        UUID kim = UUID.randomUUID();
        UUID stranger = UUID.randomUUID();
        long hold = SelfSelectTalkers.HOLD_MILLIS;
        check(hold == 300L, "a speaker stays for 300 ms");

        talkers.heard(alex, 1000L);
        talkers.speaking(1000L);
        check(talkers.talking(1000L).isEmpty() && !talkers.isTalking(alex, 1000L),
                "outside an opening nobody is recorded");

        talkers.enter(self, List.of(alex, self, kim));
        check(talkers.talking(1000L).isEmpty(), "and nothing heard before the opening shows up in it");
        talkers.heard(kim, 2000L);
        talkers.heard(stranger, 2000L);
        talkers.heard(null, 2000L);
        talkers.heard(self, 2000L);
        check(talkers.talking(2000L).equals(Set.of(kim)) && talkers.isTalking(kim, 2000L)
                        && !talkers.isTalking(stranger, 2000L) && !talkers.isTalking(self, 2000L),
                "only another member of the roster is recorded from incoming audio: " + talkers.talking(2000L));
        talkers.speaking(2100L);
        talkers.heard(alex, 2150L);
        check(List.copyOf(talkers.talking(2200L)).equals(List.of(alex, self, kim)),
                "the own microphone counts, and the order is the roster's: " + talkers.talking(2200L));
        check(talkers.talking(2000L + hold - 1).contains(kim) && !talkers.talking(2000L + hold).contains(kim)
                        && talkers.talking(2100L + hold - 1).contains(self) && !talkers.talking(2100L + hold).contains(self),
                "a speaker stops " + hold + " ms after the last frame");
        check(talkers.talking(1900L).isEmpty(), "a time before the frames shows nobody");
        try {
            talkers.talking(2200L).add(stranger);
            throw new GameTestException("the snapshot can be changed");
        } catch (UnsupportedOperationException expected) {
            // A snapshot. / 快照。
        }

        // The roster changes: a member gone stops at once, the others go on. / 名单变化：离开的成员立即消失，其他人继续。
        talkers.heard(kim, 3000L);
        talkers.heard(alex, 3000L);
        talkers.enter(self, List.of(alex, self));
        check(talkers.talking(3001L).equals(Set.of(alex)), "a member no longer listed is not reported: " + talkers.talking(3001L));
        talkers.heard(kim, 3002L);
        check(!talkers.isTalking(kim, 3002L), "nor recorded again");
        talkers.silence();
        check(talkers.talking(3003L).isEmpty(), "a voice chat that reconnects starts from silence");
        talkers.heard(alex, 3004L);
        check(talkers.isTalking(alex, 3005L), "and the roster is still there");

        // A local player who is not listed (the board has not arrived) is never reported. / 不在名单上的本地玩家永远不被报告。
        talkers.enter(self, List.of(alex));
        talkers.speaking(3100L);
        check(!talkers.isTalking(self, 3100L), "the own microphone counts only on the roster");

        talkers.clear();
        talkers.heard(alex, 4000L);
        talkers.speaking(4000L);
        check(talkers.talking(4000L).isEmpty(), "the end of the opening clears it and nothing is recorded after");
        talkers.enter(self, List.of(alex, self));
        talkers.heard(alex, 5000L);
        talkers.enter(self, List.of());
        check(talkers.talking(5000L).isEmpty() && !talkers.isTalking(alex, 5000L), "an empty roster is the same as the end");

        // Written from voice threads while the client thread reads. / 语音线程写入的同时客户端线程读取。
        talkers.enter(self, List.of(alex, self, kim));
        CountDownLatch done = new CountDownLatch(2);
        List<Throwable> failures = new ArrayList<>();
        Thread audio = new Thread(() -> write(done, failures, () -> talkers.heard(alex, 6000L)), "ss-test-audio");
        Thread microphone = new Thread(() -> write(done, failures, () -> talkers.speaking(6000L)), "ss-test-mic");
        audio.start();
        microphone.start();
        try {
            for (int read = 0; read < 2000; read++) {
                Set<UUID> now = talkers.talking(6000L);
                check(Set.of(alex, self).containsAll(now), "only those who talk are ever reported: " + now);
            }
            check(done.await(10, TimeUnit.SECONDS) && failures.isEmpty(), "the writers finish cleanly: " + failures);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GameTestException("interrupted while the writers ran");
        }
        check(talkers.talking(6000L).equals(Set.of(alex, self)), "and what they wrote is there");
        context.complete();
    }

    private static void write(CountDownLatch done, List<Throwable> failures, Runnable frame) {
        try {
            for (int count = 0; count < 5000; count++) {
                frame.run();
            }
        } catch (Throwable failure) {
            synchronized (failures) {
                failures.add(failure);
            }
        } finally {
            done.countDown();
        }
    }

    private static View view(Seat seat, List<Mate> mates, int selfNumber) {
        return new View(seat, List.of(NINJA, GRAND_WITCH), -1, null, null, List.of(), mates, List.of(), selfNumber);
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
