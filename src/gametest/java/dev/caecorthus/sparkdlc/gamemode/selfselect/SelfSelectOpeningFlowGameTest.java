package dev.caecorthus.sparkdlc.gamemode.selfselect;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.gamemode.DrawPreview;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Mate;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Phase;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Seat;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.View;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectGameTest.Table;
import dev.caecorthus.sparkdlc.mixin.wathe.GameFunctionsAccessor;
import dev.caecorthus.sparkdlc.mixin.wathe.MurderGameModeAccessor;
import dev.caecorthus.sparkdlc.round.mapcontrol.MapControl;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.impl.networking.ChannelInfoHolder;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkPhase;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.NetworkState;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.listener.ServerPlayPacketListener;
import net.minecraft.network.message.MessageType;
import net.minecraft.network.message.SignedMessage;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.common.CustomPayloadS2CPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.network.state.PlayStateFactories;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.internal.base.ComponentUpdatePayload;

import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import static dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectGameTest.attempt;
import static dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectGameTest.hold;
import static dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectGameTest.id;
import static dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectGameTest.openForPicks;
import static dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectGameTest.record;
import static dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectGameTest.require;
import static dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectGameTest.requireStarted;
import static dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectGameTest.seenBy;
import static dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectGameTest.uuids;

/**
 * The self-select opening as one piece, with nothing stubbed: Wathe's held start attempts drive
 * {@link SelfSelectService#holdStart} from the first one (the ready list, the real draw, the real trait plan), the
 * real {@link SelfSelectComms} carries the silence and the faction chat, and the real start deals what the board
 * showed. Two openings are played: one that reaches its start (the Witch faction, with a member an admin decided
 * for) and one that Wathe stops attempting (Team Jiahao). The players are in vanilla's list of online players with a
 * connection that keeps what it is sent, so the tests also see who is sent the board and when. The start attempts are
 * made by hand, each standing for a server tick; that Wathe and the map workflow really make one every tick is
 * proven in {@code SlimeMapFlowGameTest}.
 * 作为一个整体的自选开局阶段，没有任何替身：Wathe 被按住的开局尝试从第一次起驱动 {@link SelfSelectService#holdStart}（就绪名单、
 * 真实抽取、真实词条方案），真实的 {@link SelfSelectComms} 负责沉默与阵营聊天，真正的开局发放告示板展示过的内容。共进行两次开局
 * 阶段：一次走到开局（魔女阵营，含一名管理员已替其决定的成员），一次被 Wathe 放弃（嘉豪阵营）。玩家位于原版在线玩家列表中，并带有
 * 一条记下所收内容的连接，因此测试还能看到告示板在何时发给了谁。开局尝试由测试逐次手动发起，每一次代表一个服务器刻；Wathe 与
 * 地图流程确实每刻尝试一次，由 {@code SlimeMapFlowGameTest} 证明。
 */
public final class SelfSelectOpeningFlowGameTest implements FabricGameTest {
    private static final String UNDERCOVER_LINE = "message.sparkdlc.self_select.undercover_killer_options";
    /** The protocol the server's login switches a connection to. / 服务器的登录处理把连接切换到的协议。 */
    private static final NetworkState.Factory<ServerPlayPacketListener, RegistryByteBuf> PLAY = PlayStateFactories.C2S;
    /** The channel Cardinal Components syncs scoreboard components on. / Cardinal Components 同步计分板组件所用的频道。 */
    private static final Identifier SCOREBOARD_SYNC = Identifier.of("cardinal-components", "scoreboard_sync");

    // Fabric events cannot be unregistered: the listener is registered once and only counts while watching.
    // Fabric 事件无法注销：监听器只注册一次，且仅在观察期间计数。
    private static boolean listening;
    private static boolean watching;
    private static int dealtWhileSilent;

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void skippingBoardingStartsWithTheFullSheetClock(TestContext test) {
        var state = MapControl.state(test.getWorld().getServer());
        boolean previous = state.openingAnimation();
        try (Table table = new Table(test); Stage stage = new Stage(table)) {
            stage.seat(12);
            state.setOpeningAnimation(false);
            require(attempt(table) && table.board.showingSheet()
                            && table.board.ticksLeft() == SelfSelectComponent.SHEET_TICKS,
                    "the sheet opens immediately with all selection and reading time left");
            state.setOpeningAnimation(true);
            hold(table, SelfSelectComponent.CHOOSE_TICKS);
            require(table.board.phase() == Phase.READING && table.board.ticksLeft() == SelfSelectComponent.READ_TICKS,
                    "turning boarding back on does not change this opening");
        } finally {
            state.setOpeningAnimation(previous);
        }
        test.complete();
    }

    /**
     * From the first held attempt to the running round. While the opening is on, every participant outside a talk
     * group is silent, the witches (the member who keeps a forced role included) talk among themselves, and a line of
     * faction chat reaches the witches only. The attempt that ends the opening closes the communication rules before
     * any role is dealt; the start then deals exactly the roles and traits the board showed.
     * 从第一次被按住的尝试到对局开始。开局阶段进行期间，不在可交流分组中的每名参与者都保持沉默，魔女们（含保留强制身份的成员）
     * 彼此交流，一行阵营聊天只到达魔女。结束开局阶段的那次尝试在发放任何身份之前就关闭交流规则；随后的开局发放的正是告示板展示过的
     * 身份与词条。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aWholeOpeningFromTheFirstHeldAttemptToTheStart(TestContext test) {
        try (Table table = new Table(test); Stage stage = new Stage(table)) {
            MinecraftServer server = table.world.getServer();
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = stage.seat(30);
            TraitPlayerComponent.KEY.get(players.get(0)).addPendingTrait(TraitIds.CHILDISH);
            // Only two special killers stay in the pool, both ordinary seats, so that some killer picks.
            // 池中只留两个特殊杀手，且都是普通座位，从而必有杀手自选。
            List<Role> specials = table.specialKillers(players, List.of());
            require(specials.size() >= 2, "the test needs two special killers, found " + specials.size());
            table.enableOnly(List.of(), specials.subList(0, 2));
            ServerPlayerEntity lockedWitch = players.get(0);
            ServerPlayerEntity undercover = players.get(1);
            table.selector.addForcedRole(SparkDlcRoles.grandWitch(), lockedWitch.getUuid());
            table.selector.addForcedRole(Noellesroles.UNDERCOVER, undercover.getUuid());
            require(GameFunctionsAccessor.sparkdlc$getReadyPlayerList(table.world).equals(players),
                    "Wathe's ready list is the table");
            require(!SelfSelectComms.isOpen() && table.board.phase() == Phase.IDLE, "nothing is open before the start");

            // The first held attempt deals the preview and opens everything. / 第一次被按住的尝试完成预览发牌并打开一切。
            require(attempt(table), "the first start attempt is held");
            SelfSelectOpening opening = SelfSelectService.current(server);
            require(opening != null && table.board.phase() == Phase.CHOOSING
                            && table.board.ticksLeft() == SelfSelectComponent.TOTAL_TICKS,
                    "the first attempt opens the opening with the whole time left");
            require(opening.seats.keySet().equals(uuids(players)), "every ready player takes part");
            require(players.stream().noneMatch(table.game::hasAnyRole), "the preview dealt nothing for real");

            List<ServerPlayerEntity> witches = seated(players, opening, Seat.WITCH);
            List<ServerPlayerEntity> witchPickers = witches.stream().filter(w -> opening.picks(w.getUuid())).toList();
            List<ServerPlayerEntity> killerPickers = seated(players, opening, Seat.KILLER);
            List<ServerPlayerEntity> outsiders = players.stream()
                    .filter(player -> !opening.seats.get(player.getUuid()).talks()).toList();
            require(witches.contains(lockedWitch) && !opening.picks(lockedWitch.getUuid()) && witchPickers.size() == 2
                            && witches.size() == 3,
                    "the forced Grand Witch sits with the two witches the draw added, and does not pick: " + witches.size()
                            + " witches, " + witchPickers.size() + " pick");
            require(!killerPickers.isEmpty() && killerPickers.stream().allMatch(k -> opening.picks(k.getUuid())),
                    "some killer picks");
            require(seated(players, opening, Seat.JIAHAO).isEmpty(), "one third faction a round: no Team Jiahao here");

            // The real communication rules. / 真实的交流规则。
            require(SelfSelectComms.isOpen(), "the first attempt opens the communication rules");
            for (ServerPlayerEntity player : players) {
                UUID uuid = player.getUuid();
                boolean witch = witches.contains(player);
                require(SelfSelectComms.isParticipant(uuid), player.getName().getString() + " is a participant");
                require(SelfSelectFlowAccess.silenced(uuid) == !witch
                                && SelfSelectComms.talkGroupOf(uuid) == (witch ? Seat.WITCH : null),
                        id(opening.dealt.get(uuid)) + " is " + (witch ? "in the witches' group" : "silent") + ": "
                                + SelfSelectComms.talkGroupOf(uuid));
                require(SelfSelectComms.mayHear(lockedWitch.getUuid(), uuid) == witch
                                && SelfSelectComms.mayHear(witchPickers.get(0).getUuid(), uuid) == witch
                                && !SelfSelectComms.mayHear(killerPickers.get(0).getUuid(), uuid),
                        "a witch is heard by the witches only, a killer by nobody");
            }

            ServerPlayerEntity witchPicker = witchPickers.get(0);
            ServerPlayerEntity killerPicker = killerPickers.get(0);
            require(table.board.showingFaction() && seenBy(table, witchPicker).seat() == Seat.WITCH
                            && Noellesroles.UNDERCOVER.identifier().equals(seenBy(table, undercover).role()),
                    "pickers and viewers have their own view from the first tick of the reveal");
            hold(table, DrawPreview.FACTION_TICKS - 1);
            SelfSelectService.choose(witchPicker, 1);
            SelfSelectService.emote(killerPicker, SelfSelectEmote.THANKS.id(), -1);
            SelfSelectComms.onChat(witchPicker, "early");
            require(table.board.showingFaction() && !opening.picks.containsKey(witchPicker.getUuid())
                            && stage.emotesAre(List.of(), List.of()) && stage.noLines(),
                    "the last tick of the faction reveal accepts no sheet input");
            stage.clearSyncs();
            hold(table, 1);
            require(table.board.showingSheet() && table.board.chooseTicksLeft() == SelfSelectComponent.CHOOSE_TICKS,
                    "after the entrance the whole pick window is available");
            SelfSelectComms.onChat(witchPicker, "hello");
            SelfSelectChatS2CPayload hello = new SelfSelectChatS2CPayload(witchPickers.get(0).getUuid(),
                    witchPickers.get(0).getGameProfile().getName(), "hello");
            require(witches.stream().allMatch(witch -> stage.lines(witch).equals(List.of(hello))),
                    "a witch's line reaches every witch, the locked member included");
            require(outsiders.stream().allMatch(outsider -> stage.lines(outsider).isEmpty()),
                    "and nobody outside the faction");
            stage.clearLines();
            SelfSelectComms.onChat(lockedWitch, "here");
            require(witches.stream().allMatch(witch -> stage.lines(witch).size() == 1)
                            && outsiders.stream().allMatch(outsider -> stage.lines(outsider).isEmpty()),
                    "the locked member talks to the faction too");
            stage.clearLines();
            SelfSelectComms.onChat(killerPickers.get(0), "psst");
            SelfSelectComms.onChat(undercover, "psst");
            require(stage.noLines(), "a killer and a viewer have no faction chat");

            // What the board shows while picks are open. / 选择开放期间告示板展示的内容。
            View lockedView = seenBy(table, lockedWitch);
            require(lockedView.seat() == Seat.WITCH && !lockedView.picks()
                            && SparkDlcRoles.grandWitch().identifier().equals(lockedView.role())
                            && lockedView.traits().equals(opening.traits.shownTraitsOf(lockedWitch.getUuid()))
                            && mateIds(lockedView).equals(uuids(witches)),
                    "the locked witch reads her role and traits from the first tick and sees the faction: " + lockedView);
            View undercoverView = seenBy(table, undercover);
            require(undercoverView.seat() == Seat.VIEWER
                            && undercoverView.killerOptions().equals(opening.groups.get(Seat.KILLER).offeredIds()),
                    "the Undercover is shown what the killers may pick");
            // A pick is recorded at once and sent with the next held tick: to the picker's faction seat (the faction
            // that talks, or the numbered killers). Nobody else gets a packet. / 选择立即记录，并随下一个被按住的刻发出：
            // 发给选择者所在的阵营分组（可交流阵营，或有编号的杀手）。其他人不会收到数据包。
            require(stage.synced().equals(uuids(players)), "the opening was sent to everyone: "
                    + stage.synced().size() + " players, " + stage.syncCount() + " packets");
            stage.clearSyncs();
            SelfSelectService.choose(witchPicker, 1);
            require(opening.picks.get(witchPicker.getUuid()) == 1 && stage.syncCount() == 0
                            && seenBy(table, witchPicker).choice() == -1,
                    "a pick is recorded at once and sent to nobody yet: " + stage.syncCount() + " packets");
            hold(table, 1);
            require(stage.synced().equals(uuids(witches)) && stage.syncCount() == witches.size(),
                    "with the next tick a witch's pick is sent to the witches, once each: " + stage.synced().size()
                            + " players, " + stage.syncCount() + " packets");
            require(witches.stream().allMatch(witch -> choiceOf(seenBy(table, witch), witchPicker) == 1),
                    "and every witch's roster carries it");
            stage.clearSyncs();
            SelfSelectService.choose(killerPicker, 1);
            hold(table, 1);
            require(stage.synced().equals(uuids(killerPickers)) && stage.syncCount() == killerPickers.size()
                            && seenBy(table, killerPicker).choice() == 1,
                    "a killer's pick is sent to the killers, whose roster shows it by number, once each: "
                            + stage.synced());
            stage.clearSyncs();
            for (int repeat = 0; repeat < 20; repeat++) {
                SelfSelectService.choose(witchPicker, 1);
                SelfSelectService.choose(killerPicker, 1);
                SelfSelectService.choose(lockedWitch, 0);
                SelfSelectService.choose(undercover, 0);
            }
            hold(table, 1);
            require(stage.syncCount() == 0, "a repeated pick and a refused pick send nothing: " + stage.syncCount());
            // A client that keeps changing its pick: however many packets it sends in a tick, the faction is sent the
            // board once, with the last pick; a pick that ends the tick where it was sent is sent to nobody.
            // 不断改选的客户端：一刻之内无论发来多少个包，本阵营只收到一次告示板，带着最后的选择；刻末回到已发出选择的改选
            // 不发给任何人。
            for (int flip = 0; flip < 50; flip++) {
                SelfSelectService.choose(witchPicker, 0);
                SelfSelectService.choose(witchPicker, 1);
                SelfSelectService.choose(killerPicker, 0);
                SelfSelectService.choose(killerPicker, 1);
            }
            require(stage.syncCount() == 0, "no pick is sent off the tick: " + stage.syncCount());
            hold(table, 1);
            require(stage.syncCount() == 0, "a pick changed and changed back within a tick is news for nobody: "
                    + stage.syncCount());
            for (int flip = 0; flip < 50; flip++) {
                SelfSelectService.choose(witchPicker, 1);
                SelfSelectService.choose(witchPicker, 0);
                SelfSelectService.choose(killerPicker, 1);
                SelfSelectService.choose(killerPicker, 0);
            }
            hold(table, 1);
            Set<UUID> flipAudience = new LinkedHashSet<>(uuids(witches));
            flipAudience.addAll(uuids(killerPickers));
            require(stage.synced().equals(flipAudience) && stage.syncCount() == flipAudience.size(),
                    "a hundred changed picks in one tick are one packet for each of their audience: "
                            + stage.synced().size() + " players, " + stage.syncCount() + " packets");
            require(seenBy(table, witchPicker).choice() == 0 && seenBy(table, killerPicker).choice() == 0
                            && choiceOf(seenBy(table, lockedWitch), witchPicker) == 0,
                    "and what is sent is the last pick");
            for (ServerPlayerEntity picker : players) {
                if (opening.picks(picker.getUuid())) {
                    require(seenBy(table, picker).picks() && seenBy(table, picker).role() == null,
                            "a picker has an offer and no role yet");
                    SelfSelectService.choose(picker, 0);
                }
            }

            // The countdown goes to everyone once a second, and to nobody in between; a pick made in the tick before
            // rides in that packet instead of costing its audience a second one.
            // 倒计时每秒发给所有人一次，其间不发给任何人；前一刻做出的选择搭这个包发出，而不是让其受众多收一个包。
            hold(table, 1);
            stage.clearSyncs();
            hold(table, 13);
            require(table.board.ticksLeft() == SelfSelectComponent.SHEET_TICKS - 19 && stage.syncCount() == 0,
                    "between two seconds nobody is sent the board: " + stage.syncCount());
            SelfSelectService.choose(witchPicker, 1);
            hold(table, 1);
            require(stage.synced().equals(uuids(players)) && stage.syncCount() == players.size(),
                    "once a second the countdown goes to everyone, once each: " + stage.syncCount());
            require(witches.stream().allMatch(witch -> choiceOf(seenBy(table, witch), witchPicker) == 1),
                    "and it carries the pick made since the last tick");
            stage.clearSyncs();
            hold(table, 1);
            require(stage.syncCount() == 0, "which is not sent a second time: " + stage.syncCount());
            SelfSelectService.choose(witchPicker, 0);

            // The last tick in which picks are open: a pick made after it was never sent, and the draw still counts
            // it. The draw itself goes to everyone at once. / 选择开放的最后一刻：此后做出的选择从未发出，抽签照样算数。
            // 抽签结果本身立即发给所有人。
            hold(table, SelfSelectComponent.CHOOSE_TICKS - 22);
            require(table.board.phase() == Phase.CHOOSING
                            && table.board.ticksLeft() == SelfSelectComponent.READ_TICKS + 1,
                    "one tick before the draw picks are still open");
            SelfSelectOpening.Group killerGroup = opening.groups.get(Seat.KILLER);
            int blankIndex = killerGroup.offered().indexOf(killerGroup.blank());
            require(blankIndex > 0 && seenBy(table, killerPicker).choice() == 0, "the killer holds another pick");
            stage.clearSyncs();
            SelfSelectService.choose(killerPicker, blankIndex);
            require(stage.syncCount() == 0, "the last pick is not sent on its own");
            hold(table, 1);
            require(table.board.phase() == Phase.READING && table.board.ticksLeft() == SelfSelectComponent.READ_TICKS,
                    "after 20 s of picking the draw is done");
            require(opening.drawn.get(killerPicker.getUuid()) == killerGroup.blank()
                            && killerGroup.blank().identifier().equals(seenBy(table, killerPicker).role()),
                    "the pick made after the last tick of the choice is the one the draw settled: "
                            + id(opening.drawn.get(killerPicker.getUuid())));
            require(stage.synced().equals(uuids(players)) && stage.syncCount() == players.size(),
                    "the draw goes to everyone in its own tick, once each: " + stage.syncCount());
            Map<UUID, Role> expected = new LinkedHashMap<>();
            Map<UUID, List<Identifier>> planned = new LinkedHashMap<>();
            Map<UUID, View> shown = new LinkedHashMap<>();
            for (ServerPlayerEntity player : players) {
                UUID uuid = player.getUuid();
                View view = seenBy(table, player);
                Role start = opening.startRole(uuid);
                require(start != null && view.role() != null
                                && start.identifier().equals(view.startsAs() != null ? view.startsAs() : view.role())
                                && view.traits().equals(opening.traits.shownTraitsOf(uuid)),
                        "the board shows " + player.getName().getString() + " the role and traits of the plan: " + view);
                expected.put(uuid, start);
                planned.put(uuid, opening.traits.traitsOf(uuid));
                shown.put(uuid, view);
            }
            require(planned.values().stream().anyMatch(traits -> !traits.isEmpty()), "the plan holds traits");
            for (ServerPlayerEntity witch : witchPickers) {
                View view = shown.get(witch.getUuid());
                require(SparkDlcRoles.bewitched().identifier().equals(view.startsAs())
                                && opening.finalRole(witch.getUuid()).identifier().equals(view.role()),
                        "a witch who picked starts as the Bewitched of her pick: " + view);
            }
            require(expected.get(lockedWitch.getUuid()) == SparkDlcRoles.grandWitch()
                    && shown.get(lockedWitch.getUuid()).startsAs() == null, "the locked witch stays the Grand Witch");

            hold(table, SelfSelectComponent.READ_TICKS - 1);
            require(table.board.phase() == Phase.READING && table.board.ticksLeft() == 1 && SelfSelectComms.isOpen()
                            && SelfSelectFlowAccess.silenced(killerPickers.get(0).getUuid()),
                    "the silence lasts to the last held attempt");

            // The attempt that is let through: the rules are closed before anything is dealt.
            // 被放行的那次尝试：交流规则在发放任何东西之前就已关闭。
            require(!attempt(table), "the first attempt after reading is let through");
            require(table.board.phase() == Phase.READY && SelfSelectService.current(server) == opening,
                    "the opening waits for the start of this very attempt");
            require(!SelfSelectComms.isOpen(), "the communication rules are closed before the start deals roles");
            require(players.stream().noneMatch(table.game::hasAnyRole), "no role is dealt yet");
            for (ServerPlayerEntity player : players) {
                UUID uuid = player.getUuid();
                require(!SelfSelectFlowAccess.silenced(uuid) && !SelfSelectComms.isParticipant(uuid)
                        && SelfSelectComms.talkGroupOf(uuid) == null, "nobody is silenced or grouped any more");
            }
            SelfSelectComms.onChat(witchPickers.get(0), "late");
            require(stage.noLines(), "the faction chat ended with the opening");

            watchDeals();
            try {
                record(() -> MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world,
                        GameFunctionsAccessor.sparkdlc$getReadyPlayerList(table.world), table.game));
            } finally {
                watching = false;
            }
            require(dealtWhileSilent == 0, dealtWhileSilent + " roles were dealt while the silence was still on");

            requireStarted(table, players, expected, planned);
            require(!SelfSelectComms.isOpen() && players.stream().noneMatch(p -> SelfSelectFlowAccess.silenced(p.getUuid())),
                    "after the start nobody is silenced");
            for (ServerPlayerEntity player : players) {
                View view = shown.get(player.getUuid());
                Identifier start = view.startsAs() != null ? view.startsAs() : view.role();
                require(table.game.getRole(player).identifier().equals(start),
                        player.getName().getString() + " starts as " + id(table.game.getRole(player))
                                + ", the board showed " + start);
                require(TraitPlayerComponent.KEY.get(player).getActiveTraitIds().containsAll(view.traits()),
                        player.getName().getString() + " starts without a trait the board showed: " + view.traits());
                require(!seenBy(table, player).concerns(), "the opening screen is closed");
            }
            for (ServerPlayerEntity witch : witchPickers) {
                require(opening.finalRole(witch.getUuid()).identifier()
                                .equals(table.witchWorld.getPendingForcedAccompliceRoles().get(witch.getUuid())),
                        "the witch's pick is her promotion lock");
            }
            require(!table.witchWorld.getPendingForcedAccompliceRoles().containsKey(lockedWitch.getUuid()),
                    "the locked witch has no promotion lock");
            require(stage.heard(undercover).contains(UNDERCOVER_LINE),
                    "the forced Undercover is told the killers' offer at the start: " + stage.heard(undercover));
            require(players.stream().filter(player -> player != undercover)
                    .noneMatch(player -> stage.heard(player).contains(UNDERCOVER_LINE)), "and nobody else is");
        }
        test.complete();
    }

    /**
     * An opening begun by a held attempt and then abandoned by Wathe: the communication rules close, the board
     * clears, nothing is dealt, and the pending trait lock the plan read is still on its player. Team Jiahao talks
     * meanwhile, its forced Corrupt Cop included. The next start attempt begins a fresh opening.
     * 由一次被按住的尝试开始、随后被 Wathe 放弃的开局阶段：交流规则关闭，告示板清空，不发放任何东西，方案读取过的待生效词条锁定
     * 仍在玩家身上。其间嘉豪阵营（含被强制指定的黑警）可以交流。下一次开局尝试开始一个全新的开局阶段。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anOpeningWatheStopsAttemptingClosesEverything(TestContext test) {
        try (Table table = new Table(test); Stage stage = new Stage(table)) {
            MinecraftServer server = table.world.getServer();
            List<ServerPlayerEntity> players = stage.seat(20);
            ServerPlayerEntity cop = players.get(0);
            ServerPlayerEntity traitLocked = players.get(1);
            table.selector.addForcedRole(Noellesroles.CORRUPT_COP, cop.getUuid());
            TraitPlayerComponent lockedTraits = TraitPlayerComponent.KEY.get(traitLocked);
            lockedTraits.addPendingTrait(TraitIds.CHILDISH);

            require(attempt(table), "the first start attempt is held");
            SelfSelectOpening opening = SelfSelectService.current(server);
            require(opening != null && table.board.phase() == Phase.CHOOSING, "the opening runs");
            require(!table.selector.forcedRoles.getOrDefault(Noellesroles.CORRUPT_COP, List.of()).contains(cop.getUuid()),
                    "the opening reserves the original lock until the start or abandonment");
            List<ServerPlayerEntity> jiahao = seated(players, opening, Seat.JIAHAO);
            require(jiahao.size() == 2 && jiahao.contains(cop) && !opening.picks(cop.getUuid()),
                    "the forced Corrupt Cop sits with the partner the draw added, and does not pick: " + jiahao.size());
            ServerPlayerEntity partner = jiahao.get(jiahao.get(0) == cop ? 1 : 0);
            require(opening.picks(partner.getUuid()) && seenBy(table, partner).picks()
                            && !seenBy(table, partner).options().contains(Noellesroles.CORRUPT_COP.identifier()),
                    "the partner picks, and is not offered the role the Corrupt Cop keeps");
            View copView = seenBy(table, cop);
            require(copView.seat() == Seat.JIAHAO && !copView.picks()
                            && Noellesroles.CORRUPT_COP.identifier().equals(copView.role())
                            && mateIds(copView).equals(uuids(jiahao)),
                    "the Corrupt Cop reads his role and sees the faction: " + copView);
            require(seated(players, opening, Seat.WITCH).isEmpty(), "one third faction a round: no witches here");
            for (ServerPlayerEntity player : players) {
                boolean talks = jiahao.contains(player);
                require(SelfSelectComms.isParticipant(player.getUuid())
                                && SelfSelectFlowAccess.silenced(player.getUuid()) == !talks
                                && SelfSelectComms.talkGroupOf(player.getUuid()) == (talks ? Seat.JIAHAO : null),
                        id(opening.dealt.get(player.getUuid())) + " is " + (talks ? "in Team Jiahao's group" : "silent"));
            }
            hold(table, DrawPreview.FACTION_TICKS);
            SelfSelectComms.onChat(cop, "plan");
            require(jiahao.stream().allMatch(member -> stage.lines(member).size() == 1)
                            && players.stream().filter(player -> !jiahao.contains(player))
                            .allMatch(player -> stage.lines(player).isEmpty()),
                    "the Corrupt Cop's line reaches Team Jiahao only");
            stage.clearLines();
            require(List.copyOf(lockedTraits.getPendingTraitIds()).equals(List.of(TraitIds.CHILDISH))
                            && opening.traits.entry(traitLocked.getUuid()).pendingLocks().equals(List.of(TraitIds.CHILDISH)),
                    "the plan read the pending trait lock and left it on its player");

            hold(table, 5);
            SelfSelectService.dropAbandonedOpening(server);
            require(SelfSelectService.current(server) == opening && SelfSelectComms.isOpen(),
                    "an opening whose start was attempted this tick goes on");

            // Wathe made no attempt for two ticks (the round was stopped, the world went away).
            // Wathe 已有两刻没有再尝试（对局被停止，或世界不在了）。
            opening.lastHoldTick = server.getTicks() - 2;
            SelfSelectService.dropAbandonedOpening(server);
            require(SelfSelectService.current(server) == null && table.board.phase() == Phase.IDLE,
                    "the abandoned opening is dropped and the board cleared");
            require(!SelfSelectComms.isOpen(), "the communication rules are closed");
            for (ServerPlayerEntity player : players) {
                UUID uuid = player.getUuid();
                require(!SelfSelectFlowAccess.silenced(uuid) && !SelfSelectComms.isParticipant(uuid)
                        && SelfSelectComms.talkGroupOf(uuid) == null, "nobody is silenced or grouped any more");
                require(!seenBy(table, player).concerns(), "the opening screen is closed");
            }
            SelfSelectComms.onChat(cop, "late");
            require(stage.noLines(), "the faction chat ended with the opening");
            require(List.copyOf(lockedTraits.getPendingTraitIds()).equals(List.of(TraitIds.CHILDISH)),
                    "the pending trait lock is still on its player: " + lockedTraits.getPendingTraitIds());
            require(players.stream().noneMatch(table.game::hasAnyRole), "nothing was dealt");
            require(table.selector.forcedRoles.getOrDefault(Noellesroles.CORRUPT_COP, List.of()).contains(cop.getUuid()),
                    "the admin's forced role still waits for a start");
            require(SelfSelectService.takePinnedTraits(table.world) == null, "no trait plan waits for a start");

            // The next start attempt begins anew. / 下一次开局尝试重新开始。
            require(attempt(table), "the next start attempt is held again");
            SelfSelectOpening next = SelfSelectService.current(server);
            require(next != null && next != opening && table.board.phase() == Phase.CHOOSING
                            && table.board.ticksLeft() == SelfSelectComponent.TOTAL_TICKS && SelfSelectComms.isOpen()
                            && SelfSelectComms.talkGroupOf(cop.getUuid()) == Seat.JIAHAO,
                    "a fresh opening with the whole time left");
            require(List.copyOf(lockedTraits.getPendingTraitIds()).equals(List.of(TraitIds.CHILDISH))
                            && next.traits.entry(traitLocked.getUuid()).pendingLocks().equals(List.of(TraitIds.CHILDISH)),
                    "whose plan reads the same trait lock");
        }
        test.complete();
    }

    /**
     * Only this round's Undercover sees the killers' offer, on the board and in chat. Locks added during the
     * opening belong to the next round. / 只有本局卧底能在告示板和聊天中看到杀手可选身份；开局期间新增的锁定留给下一局。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void everyUndercoverOfTheRoundIsToldTheKillersOffer(TestContext test) {
        try (Table table = new Table(test); Stage stage = new Stage(table)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = stage.seat(12);
            ServerPlayerEntity dealtUndercover = players.get(2);
            ServerPlayerEntity lateUndercover = players.get(3);
            Map<ServerPlayerEntity, Role> dealt = new LinkedHashMap<>();
            dealt.put(players.get(0), WatheRoles.KILLER);
            dealt.put(players.get(1), WatheRoles.KILLER);
            dealt.put(dealtUndercover, Noellesroles.UNDERCOVER);
            players.subList(3, players.size()).forEach(p -> dealt.put(p, WatheRoles.CIVILIAN));
            SelfSelectOpening opening = table.deal(dealt, Map.of(), Set.of(), 29L);
            List<Identifier> offer = opening.groups.get(Seat.KILLER).offeredIds();
            SelfSelectService.open(table.world, opening);
            require(seenBy(table, dealtUndercover).killerOptions().equals(offer)
                            && seenBy(table, lateUndercover).killerOptions().isEmpty(),
                    "during the opening the board shows the killers' offer to the previewed Undercover only");
            table.selector.addForcedRole(Noellesroles.UNDERCOVER, lateUndercover.getUuid());
            table.selector.addForcedRole(WatheRoles.CIVILIAN, dealtUndercover.getUuid());
            hold(table, SelfSelectComponent.TOTAL_TICKS - 1);
            require(!attempt(table), "the start is let through");
            MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, players, table.game);

            require(table.game.getRole(lateUndercover) == WatheRoles.CIVILIAN
                            && table.game.getRole(dealtUndercover) == Noellesroles.UNDERCOVER,
                    "the late swap cannot change who starts as the Undercover");
            require(table.selector.forcedRoles.getOrDefault(Noellesroles.UNDERCOVER, List.of())
                            .contains(lateUndercover.getUuid())
                            && table.selector.forcedRoles.getOrDefault(WatheRoles.CIVILIAN, List.of())
                            .contains(dealtUndercover.getUuid()), "both locks wait for the next round");
            for (ServerPlayerEntity player : players) {
                long told = stage.heard(player).stream().filter(UNDERCOVER_LINE::equals).count();
                boolean undercover = player == dealtUndercover;
                require(told == (undercover ? 1 : 0), id(table.game.getRole(player)) + " is told the killers' offer "
                        + told + " times");
            }
        }
        test.complete();
    }

    /**
     * A participant whose connection drops during the opening and who logs in again before it ends, through the
     * server's own disconnect and login paths. The opening forgot them when they left, so they come back as an
     * outsider like any late joiner: no view, no role to come, free to write in public, outside their former
     * faction's chat and voice relay, and no pick of theirs is taken. Their former mates go on without them.
     * 一名参与者在开局阶段掉线，并在阶段结束前重新登录，走的是服务器自己的断线与登录路径。他离开时开局阶段已经忘掉了他，因此他
     * 回来时与任何中途加入的玩家一样是局外人：没有视图、不会被发身份、可以公开发言、不在原阵营的聊天与语音转发之内，他的选择也
     * 不被接受。原来的队友照常继续。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aParticipantWhoReconnectsDuringTheOpeningIsAnOutsider(TestContext test) {
        try (Table table = new Table(test); Stage stage = new Stage(table)) {
            MinecraftServer server = table.world.getServer();
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = stage.seat(30);
            List<Role> specials = table.specialKillers(players, List.of());
            require(specials.size() >= 2, "the test needs two special killers, found " + specials.size());
            table.enableOnly(List.of(), specials.subList(0, 2));
            ServerPlayerEntity lockedWitch = players.get(0);
            table.selector.addForcedRole(SparkDlcRoles.grandWitch(), lockedWitch.getUuid());

            require(attempt(table), "the first start attempt is held");
            SelfSelectOpening opening = SelfSelectService.current(server);
            require(opening != null && table.board.phase() == Phase.CHOOSING, "the opening runs");
            List<ServerPlayerEntity> witches = seated(players, opening, Seat.WITCH);
            List<ServerPlayerEntity> witchPickers = witches.stream().filter(w -> opening.picks(w.getUuid())).toList();
            List<ServerPlayerEntity> killerPickers = seated(players, opening, Seat.KILLER);
            require(witchPickers.size() == 2 && witches.contains(lockedWitch) && !killerPickers.isEmpty(),
                    "two witches pick beside the locked one, and some killer picks");
            ServerPlayerEntity witch = witchPickers.get(0);
            ServerPlayerEntity mate = witchPickers.get(1);
            ServerPlayerEntity killer = killerPickers.get(0);
            List<ServerPlayerEntity> staying = players.stream().filter(p -> p != witch && p != killer).toList();
            Set<UUID> witchesLeft = Set.of(mate.getUuid(), lockedWitch.getUuid());
            hold(table, DrawPreview.FACTION_TICKS);
            SelfSelectService.choose(witch, 0);
            SelfSelectService.choose(killer, 0);
            hold(table, 1);
            require(SelfSelectComms.talkGroupOf(witch.getUuid()) == Seat.WITCH && SelfSelectFlowAccess.silenced(killer.getUuid())
                            && !mayWrite(witch) && !mayWrite(killer)
                            && SelfSelectComms.voiceRecipients(mate.getUuid()).equals(Set.of(witch.getUuid(), lockedWitch.getUuid())),
                    "while they are there the witch is in her faction and the killer silent");
            stage.heard(witch).clear();
            stage.heard(killer).clear();

            // The connection drops: the server's own disconnect path. / 掉线：服务器自己的断线路径。
            stage.disconnect(witch);
            stage.disconnect(killer);
            for (ServerPlayerEntity gone : List.of(witch, killer)) {
                UUID uuid = gone.getUuid();
                require(!opening.seats.containsKey(uuid) && !seenBy(table, gone).concerns(),
                        "the opening forgot " + gone.getName().getString());
                require(!SelfSelectComms.isParticipant(uuid) && SelfSelectComms.talkGroupOf(uuid) == null,
                        "and so did the communication rules");
            }
            require(mateIds(seenBy(table, mate)).equals(witchesLeft) && mateIds(seenBy(table, lockedWitch)).equals(witchesLeft),
                    "the witches' roster lost the one who left");
            require(SelfSelectComms.voiceRecipients(mate.getUuid()).equals(Set.of(lockedWitch.getUuid())),
                    "and so did their voice relay");

            // They log in again: the server's own login path. / 重新登录：服务器自己的登录路径。
            ServerPlayerEntity witchBack = stage.reconnect(witch);
            ServerPlayerEntity killerBack = stage.reconnect(killer);
            require(server.getPlayerManager().getPlayer(witch.getUuid()) == witchBack
                            && server.getPlayerManager().getPlayer(killer.getUuid()) == killerBack,
                    "the server lists both again");
            require(table.board.phase() == Phase.CHOOSING && SelfSelectService.current(server) == opening
                    && SelfSelectComms.isOpen(), "the opening goes on");
            stage.clearLines();
            for (ServerPlayerEntity back : List.of(witchBack, killerBack)) {
                UUID uuid = back.getUuid();
                String who = back.getName().getString();
                require(!SelfSelectComms.isParticipant(uuid) && SelfSelectComms.talkGroupOf(uuid) == null
                        && !SelfSelectFlowAccess.silenced(uuid), who + " is back as an outsider");
                require(mayWrite(back) && !stage.heard(back).contains(SelfSelectComms.SILENT_KEY),
                        who + " may write in public: " + stage.heard(back));
                require(!seenBy(table, back).concerns() && !opening.seats.containsKey(uuid)
                        && !SelfSelectFlowAccess.startRoles(server).containsKey(uuid), who + " has no view and no role to come");
                require(SelfSelectComms.voiceRecipients(uuid).isEmpty()
                                && staying.stream().noneMatch(other -> SelfSelectComms.mayHear(uuid, other.getUuid())
                                || SelfSelectComms.mayHear(other.getUuid(), uuid)),
                        who + " neither hears nor is heard by anybody of the opening");
                SelfSelectService.choose(back, 1);
                require(!opening.picks.containsKey(uuid), who + " picks nothing");
            }
            require(SelfSelectComms.voiceRecipients(mate.getUuid()).equals(Set.of(lockedWitch.getUuid())),
                    "the witches' voice relay still leaves her out");
            SelfSelectComms.onChat(witchBack, "back");
            SelfSelectComms.onChat(killerBack, "back");
            require(stage.noLines(), "a line from the witch who came back is relayed to nobody");
            SelfSelectComms.onChat(mate, "who is there");
            require(stage.lines(mate).size() == 1 && stage.lines(lockedWitch).size() == 1
                            && stage.lines(witchBack).isEmpty() && stage.lines(killerBack).isEmpty(),
                    "and the faction's lines no longer reach her: " + stage.lines(witchBack));
            // A mate's pick goes to the witches who are left. / 队友的选择只发给留下的魔女。
            stage.clearSyncs();
            SelfSelectService.choose(mate, 1);
            hold(table, 1);
            require(stage.synced().equals(witchesLeft), "a mate's pick is sent to the witches who are left: " + stage.synced());

            // Through the draw to the end: nothing brings them back in. / 经过抽签直到结束：没有任何东西把他们重新拉进来。
            hold(table, SelfSelectComponent.CHOOSE_TICKS - 2);
            require(table.board.phase() == Phase.READING, "the draw is done");
            for (ServerPlayerEntity back : List.of(witchBack, killerBack)) {
                UUID uuid = back.getUuid();
                require(!seenBy(table, back).concerns() && !opening.drawn.containsKey(uuid)
                                && !SelfSelectComms.isParticipant(uuid) && SelfSelectComms.talkGroupOf(uuid) == null,
                        back.getName().getString() + " is still an outsider after the draw");
            }
            require(mateIds(seenBy(table, mate)).equals(witchesLeft), "the roster of the draw is the witches who stayed");
            require(staying.stream().allMatch(player -> SelfSelectComms.isParticipant(player.getUuid())
                    && seenBy(table, player).role() != null), "everybody who stayed is still held and reads a role");
            hold(table, SelfSelectComponent.READ_TICKS - 1);
            require(!attempt(table) && !SelfSelectComms.isOpen(), "the opening ends for everybody");
        }
        test.complete();
    }

    /**
     * A player who logs in while the opening runs, through the server's own login path, is an outsider: no view, no
     * silence, no faction, no pick, and nothing the opening sends concerns them. That such a player is routed to the
     * lobby and stays out of the round's roster is the map workflow's part ({@code SlimeMapFlowGameTest}).
     * 在开局阶段进行期间通过服务器自己的登录路径进服的玩家是局外人：没有视图、不被沉默、没有阵营、不能选择，开局阶段发出的任何
     * 内容都与他无关。这样的玩家被送往大厅并留在对局名单之外，属于地图流程的部分（{@code SlimeMapFlowGameTest}）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPlayerWhoJoinsDuringTheOpeningIsAnOutsider(TestContext test) {
        try (Table table = new Table(test); Stage stage = new Stage(table)) {
            MinecraftServer server = table.world.getServer();
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = stage.seat(20);
            require(attempt(table), "the first start attempt is held");
            SelfSelectOpening opening = SelfSelectService.current(server);
            require(opening != null && opening.seats.keySet().equals(uuids(players)), "the table takes part");
            hold(table, DrawPreview.FACTION_TICKS + 5);

            ServerPlayerEntity late = stage.join("ss-late");
            UUID uuid = late.getUuid();
            require(server.getPlayerManager().getPlayer(uuid) == late, "the server lists the late joiner");
            require(SelfSelectService.current(server) == opening && opening.seats.keySet().equals(uuids(players)),
                    "the opening is the table's alone");
            require(!seenBy(table, late).concerns() && !SelfSelectComms.isParticipant(uuid)
                            && SelfSelectComms.talkGroupOf(uuid) == null && mayWrite(late)
                            && !stage.heard(late).contains(SelfSelectComms.SILENT_KEY),
                    "the late joiner has no view and is not silenced");
            SelfSelectService.choose(late, 0);
            SelfSelectComms.onChat(late, "hello");
            require(!opening.picks.containsKey(uuid) && stage.noLines(), "and neither picks nor talks to a faction");

            hold(table, SelfSelectComponent.CHOOSE_TICKS - 5);
            require(table.board.phase() == Phase.READING && !seenBy(table, late).concerns()
                            && !SelfSelectFlowAccess.startRoles(server).containsKey(uuid)
                            && !SelfSelectFlowAccess.plannedTraits(server).containsKey(uuid),
                    "the draw settles nothing for the late joiner");
            require(players.stream().allMatch(player -> seenBy(table, player).role() != null), "and a role for everyone else");
        }
        test.complete();
    }

    /**
     * Owner 2026-12-14: "杀手也是可以看到队友的（但只会显示 1、2、3、4 这种数字）". Every killer who sits as a killer has a
     * number, dealt in a shuffled order by the opening's own random; a killer's view lists the killers by number with
     * what each wants and, after the draw, what each got. Neither the built view nor the encoded packet a killer is
     * sent holds a player's UUID or name. A killer's pick goes to every killer and to nobody else. A killer who leaves
     * is gone from the roster and nobody is renumbered. Being numbered opens no channel but the emotes: the killers
     * have no faction chat and no voice, and stay silent in public.
     * 所有者 2026-12-14：“杀手也是可以看到队友的（但只会显示 1、2、3、4 这种数字）”。坐在杀手分组的每名杀手各有一个编号，由开局
     * 阶段自己的随机源按打乱的顺序发放；杀手的视图按编号列出杀手们：每个编号想选什么，抽签后拿到了什么。无论是构建出的视图还是
     * 发给杀手的编码后数据包，都不含任何玩家的 UUID 或名字。杀手的选择发给每一名杀手，不发给其他任何人。离开的杀手从名单上消失，
     * 其他人不重新编号。有编号并不打开表情之外的任何通道：杀手没有阵营聊天、没有语音，在公共频道里保持沉默。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void killersSeeEachOtherOnlyAsNumbers(TestContext test) {
        try (Table table = new Table(test); Stage stage = new Stage(table)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = stage.seat(16);
            List<ServerPlayerEntity> killers = List.copyOf(players.subList(0, 4));
            ServerPlayerEntity conscience = players.get(4);
            ServerPlayerEntity grandWitch = players.get(5);
            ServerPlayerEntity bewitched = players.get(6);
            ServerPlayerEntity undercover = players.get(7);
            Map<ServerPlayerEntity, Role> dealt = new LinkedHashMap<>();
            killers.forEach(killer -> dealt.put(killer, WatheRoles.KILLER));
            dealt.put(conscience, WatheRoles.KILLER);
            dealt.put(grandWitch, SparkDlcRoles.grandWitch());
            dealt.put(bewitched, SparkDlcRoles.bewitched());
            dealt.put(undercover, Noellesroles.UNDERCOVER);
            players.subList(8, players.size()).forEach(player -> dealt.put(player, WatheRoles.CIVILIAN));
            Map<UUID, List<Identifier>> traits = Map.of(conscience.getUuid(), List.of(TraitIds.CONSCIENCE));

            // The numbering is the opening's random and nothing else: the same seed numbers the same way, and over
            // a few seeds it is not the order of the ready list.
            // 编号只取决于开局阶段的随机源：相同的种子给出相同的编号，换几个种子，编号就不再是就绪名单的顺序。
            List<Integer> seatOrder = List.of(1, 2, 3, 4);
            boolean shuffled = false;
            for (long seed = 1; seed <= 8; seed++) {
                List<Integer> first = numbersOf(table.deal(dealt, traits, Set.of(), seed), killers);
                require(new TreeSet<>(first).equals(new TreeSet<>(seatOrder)), "seed " + seed + " numbers 1 to 4: " + first);
                require(first.equals(numbersOf(table.deal(dealt, traits, Set.of(), seed), killers)),
                        "the same seed numbers the killers the same way");
                shuffled |= !first.equals(seatOrder);
            }
            require(shuffled, "the numbers are shuffled, not the order of the ready list");

            SelfSelectOpening opening = table.deal(dealt, traits, Set.of(), 23L);
            openForPicks(table, opening);
            Map<UUID, Integer> numbers = new LinkedHashMap<>(opening.killerNumbers);
            require(numbers.keySet().equals(uuids(killers)) && opening.seats.get(conscience.getUuid()) == Seat.VIEWER,
                    "exactly the killers who sit as killers are numbered; the Conscience killer is a viewer: " + numbers);
            require(opening.groups.get(Seat.KILLER).offered().size() >= 2, "the killers have an offer");

            byte[] anyName = "ss-".getBytes(StandardCharsets.UTF_8);
            byte[] witchWire = boardBytes(table, grandWitch);
            require(holds(witchWire, bytes(bewitched.getUuid())) && holds(witchWire, anyName),
                    "a faction that knows its members is sent their ids and names (so the search below can find one)");
            for (ServerPlayerEntity killer : killers) {
                View view = seenBy(table, killer);
                require(view.seat() == Seat.KILLER && view.picks() && view.selfNumber() == numbers.get(killer.getUuid())
                        && view.equals(opening.views().get(killer.getUuid())), "a killer knows their own number: " + view);
                requireNumbered(view.mates(), seatOrder);
                require(view.mates().stream().allMatch(mate -> mate.choice() == -1 && mate.role() == null),
                        "while picks are open and nobody picked, a number shows nothing: " + view.mates());
                requireNoPlayerIn(table, killer, players, anyName);
            }
            for (ServerPlayerEntity other : List.of(conscience, undercover, players.get(8))) {
                View view = seenBy(table, other);
                require(view.seat() == Seat.VIEWER && view.mates().isEmpty() && view.selfNumber() == 0,
                        "a viewer, a Conscience killer included, has no roster and no number: " + view);
            }
            View witchView = seenBy(table, grandWitch);
            require(witchView.selfNumber() == 0 && witchView.mates().size() == 2
                            && witchView.mates().stream().noneMatch(Mate::numbered),
                    "a faction that talks is listed by name, not by number: " + witchView.mates());

            // A killer's pick: to the killers, once each, under the picker's number.
            // 杀手的选择：发给杀手们，每人一次，显示在选择者的编号下。
            ServerPlayerEntity picker = killers.get(0);
            int pickerNumber = numbers.get(picker.getUuid());
            stage.clearSyncs();
            SelfSelectService.choose(picker, 1);
            hold(table, 1);
            require(stage.synced().equals(uuids(killers)) && stage.syncCount() == killers.size(),
                    "a killer's pick is sent to every killer and nobody else: " + stage.synced().size() + " players, "
                            + stage.syncCount() + " packets");
            for (ServerPlayerEntity killer : killers) {
                View view = seenBy(table, killer);
                require(view.choice() == (killer == picker ? 1 : -1), "only the picker's own pick changed");
                for (Mate mate : view.mates()) {
                    require(mate.choice() == (mate.number() == pickerNumber ? 1 : -1),
                            "the roster shows the pick under number " + pickerNumber + " only: " + view.mates());
                }
                requireNoPlayerIn(table, killer, players, anyName);
            }

            // Numbered, and still without a channel. / 有了编号，仍然没有任何频道。
            for (ServerPlayerEntity killer : killers) {
                UUID uuid = killer.getUuid();
                require(SelfSelectFlowAccess.silenced(uuid) && SelfSelectComms.talkGroupOf(uuid) == null
                                && SelfSelectComms.signalGroupOf(uuid) == Seat.KILLER
                                && SelfSelectComms.voiceRecipients(uuid).isEmpty() && !mayWrite(killer)
                                && killers.stream().noneMatch(other -> SelfSelectComms.mayHear(uuid, other.getUuid())),
                        killer.getName().getString() + " is silent in chat and voice, to the other killers too");
                SelfSelectComms.onChat(killer, "psst");
            }
            require(stage.noLines(), "the killers have no faction chat");
            require(SelfSelectComms.signalGroupOf(conscience.getUuid()) == null
                    && SelfSelectComms.signalGroupOf(undercover.getUuid()) == null
                    && SelfSelectComms.signalGroupOf(grandWitch.getUuid()) == Seat.WITCH,
                    "a viewer is in no signal group; a witch's is her talk group");

            // One of them leaves: gone from the roster, and a number keeps meaning the same killer.
            // 其中一人离开：从名单上消失，而每个编号仍指同一名杀手。
            ServerPlayerEntity gone = killers.get(1);
            int goneNumber = numbers.get(gone.getUuid());
            List<ServerPlayerEntity> left = killers.stream().filter(killer -> killer != gone).toList();
            List<Integer> leftNumbers = seatOrder.stream().filter(number -> number != goneNumber).toList();
            stage.disconnect(gone);
            require(!opening.killerNumbers.containsKey(gone.getUuid())
                            && SelfSelectComms.signalGroupOf(gone.getUuid()) == null,
                    "the killer who left has no number any more");
            for (ServerPlayerEntity killer : left) {
                View view = seenBy(table, killer);
                require(view.selfNumber() == numbers.get(killer.getUuid())
                                && opening.killerNumbers.get(killer.getUuid()).equals(numbers.get(killer.getUuid())),
                        "nobody is renumbered: " + opening.killerNumbers);
                requireNumbered(view.mates(), leftNumbers);
                require(view.mates().stream().allMatch(mate -> mate.choice() == (mate.number() == pickerNumber ? 1 : -1)),
                        "the picks stay under their numbers: " + view.mates());
            }
            SelfSelectEmoteS2CPayload thanks = new SelfSelectEmoteS2CPayload(Mate.numberedId(pickerNumber), "",
                    pickerNumber, SelfSelectEmote.THANKS.id(), Optional.empty());
            SelfSelectService.emote(picker, SelfSelectEmote.THANKS.id(), -1);
            require(stage.emotesAre(left, List.of(thanks)), "an emote reaches the killers who are left, under the number");
            stage.clearEmotes();
            ServerPlayerEntity back = stage.reconnect(gone);
            SelfSelectService.emote(back, SelfSelectEmote.THANKS.id(), -1);
            require(stage.emotesAre(List.of(), List.of()) && stage.emotes(back).isEmpty()
                            && SelfSelectComms.signalGroupOf(back.getUuid()) == null && !seenBy(table, back).concerns(),
                    "the killer who comes back is an outsider: no number, no emote");
            stage.clearSyncs();
            SelfSelectService.choose(left.get(1), 0);
            hold(table, 1);
            require(stage.synced().equals(uuids(left)), "a pick now goes to the killers who are left: " + stage.synced());

            // After the draw every number shows the role it got. / 抽签之后，每个编号显示它拿到的身份。
            hold(table, SelfSelectComponent.CHOOSE_TICKS - 2);
            require(table.board.phase() == Phase.READING, "the draw is done");
            for (ServerPlayerEntity killer : left) {
                View view = seenBy(table, killer);
                requireNumbered(view.mates(), leftNumbers);
                for (ServerPlayerEntity mate : left) {
                    Identifier role = opening.finalRole(mate.getUuid()).identifier();
                    require(role.equals(view.mates().get(leftNumbers.indexOf(numbers.get(mate.getUuid()))).role()),
                            "number " + numbers.get(mate.getUuid()) + " shows the role its killer got: " + view.mates());
                }
                require(opening.finalRole(killer.getUuid()).identifier().equals(view.role()), "and the killer reads their own");
                requireNoPlayerIn(table, killer, players, anyName);
            }
        }
        test.complete();
    }

    /**
     * The killers' roster is the whole team (owner 2026-12-14): a killer who keeps the dealt role, because an admin
     * decided for them or because the role is dealt together with a partner's, is a member of the killers' seat who
     * does not pick, exactly as a locked member of the Witch faction or of Team Jiahao keeps the faction seat. They
     * have a number, are sent the roster and the picks, send and receive emotes, and their entry shows the kept role
     * from the first tick (the faction rule for a member who does not pick). They never pick, their role stays
     * reserved in the offer and in the draw, and they are as silent as every killer. The killer carrying Conscience
     * is the one killer who is not on the roster (owner).
     * 杀手的名单就是整支队伍（所有者 2026-12-14）：保留发到身份的杀手（管理员已替其决定，或该身份与搭档的身份一同发放）是杀手分组中
     * 不自选的成员，与被锁定的魔女阵营或嘉豪阵营成员保留阵营分组完全相同。他们有编号、会收到名单与各人的选择、能收发表情，他们的
     * 记录从第一刻起就显示所保留的身份（阵营对不自选成员的规则）。他们永远不自选，其身份在生成选项与抽签时依旧被占用，并且与每名
     * 杀手一样保持沉默。带【善良】的杀手是唯一不在名单上的杀手（所有者）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void killersWhoKeepTheirRoleAreOnTheRoster(TestContext test) {
        try (Table table = new Table(test); Stage stage = new Stage(table)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = stage.seat(16);
            List<ServerPlayerEntity> pickers = List.copyOf(players.subList(0, 2));
            ServerPlayerEntity locked = players.get(2);
            ServerPlayerEntity dio = players.get(3);
            ServerPlayerEntity jotaro = players.get(4);
            ServerPlayerEntity conscience = players.get(5);
            ServerPlayerEntity civilian = players.get(6);
            List<Role> specials = table.specialKillers(players, List.of(SparkDlcRoles.dio(), SparkDlcRoles.jotaro()));
            require(!specials.isEmpty(), "the test needs a special killer");
            Role lockedRole = specials.getFirst();
            Map<ServerPlayerEntity, Role> dealt = new LinkedHashMap<>();
            pickers.forEach(picker -> dealt.put(picker, WatheRoles.KILLER));
            dealt.put(locked, lockedRole);
            dealt.put(dio, SparkDlcRoles.dio());
            dealt.put(jotaro, SparkDlcRoles.jotaro());
            dealt.put(conscience, WatheRoles.KILLER);
            players.subList(6, players.size()).forEach(player -> dealt.put(player, WatheRoles.CIVILIAN));
            SelfSelectOpening opening = table.deal(dealt, Map.of(conscience.getUuid(), List.of(TraitIds.CONSCIENCE)),
                    Set.of(locked.getUuid()), 41L);
            openForPicks(table, opening);

            List<ServerPlayerEntity> kept = List.of(locked, dio);
            List<ServerPlayerEntity> team = List.of(pickers.get(0), pickers.get(1), locked, dio);
            Map<UUID, Integer> numbers = new LinkedHashMap<>(opening.killerNumbers);
            require(numbers.keySet().equals(uuids(team)) && new TreeSet<>(numbers.values()).equals(new TreeSet<>(List.of(1, 2, 3, 4))),
                    "the two who pick, the locked killer and the tied killer are numbered 1 to 4, and nobody else: " + numbers);
            require(opening.seats.get(conscience.getUuid()) == Seat.VIEWER && opening.killerNumber(conscience.getUuid()) == 0
                            && opening.seats.get(jotaro.getUuid()) == Seat.VIEWER,
                    "the Conscience killer is a viewer without a number; the partner is no killer");
            SelfSelectOpening.Group group = opening.groups.get(Seat.KILLER);
            require(group.pickers().equals(pickers.stream().map(ServerPlayerEntity::getUuid).toList()) && opening.pickers.equals(uuids(pickers))
                            && !group.specials().contains(lockedRole) && !group.specials().contains(SparkDlcRoles.dio()),
                    "only the two open seats pick, and the kept roles are in nobody's offer: " + group.offeredIds());

            // What each of them is sent. / 他们各自收到什么。
            List<Mate> roster = seenBy(table, pickers.get(0)).mates();
            requireNumbered(roster, List.of(1, 2, 3, 4));
            for (ServerPlayerEntity member : team) {
                Mate entry = roster.get(numbers.get(member.getUuid()) - 1);
                require(entry.choice() == -1 && (kept.contains(member)
                                ? dealt.get(member).identifier().equals(entry.role()) : entry.role() == null),
                        "while picks are open an entry shows a role only for a member who keeps it: " + entry);
                View view = seenBy(table, member);
                require(view.seat() == Seat.KILLER && view.selfNumber() == numbers.get(member.getUuid())
                                && view.mates().equals(roster) && view.equals(opening.views().get(member.getUuid())),
                        "every member of the team is sent the same roster and the own number: " + view);
                requireNoPlayerIn(table, member, players, "ss-".getBytes(StandardCharsets.UTF_8));
            }
            for (ServerPlayerEntity member : kept) {
                View view = seenBy(table, member);
                require(!view.picks() && view.options().isEmpty() && view.choice() == -1
                                && dealt.get(member).identifier().equals(view.role()),
                        "a killer who keeps the dealt role is offered nothing and reads it from the first tick: " + view);
            }
            for (ServerPlayerEntity other : List.of(conscience, jotaro, civilian)) {
                View view = seenBy(table, other);
                require(view.seat() == Seat.VIEWER && view.mates().isEmpty() && view.selfNumber() == 0,
                        "nobody else has a roster or a number: " + view);
            }

            // Picks: a picker's goes to the whole team; a member who keeps the dealt role cannot make one.
            // 选择：自选者的选择发给整支队伍；保留发到身份的成员无法选择。
            stage.clearSyncs();
            kept.forEach(member -> SelfSelectService.choose(member, 0));
            hold(table, 1);
            require(stage.syncCount() == 0 && kept.stream().noneMatch(member -> opening.picks.containsKey(member.getUuid())),
                    "a pick from a killer who keeps the dealt role is refused and sent to nobody");
            SelfSelectService.choose(pickers.get(0), 0);
            hold(table, 1);
            int pickerNumber = numbers.get(pickers.get(0).getUuid());
            require(stage.synced().equals(uuids(team)) && stage.syncCount() == team.size(),
                    "a pick is sent to the whole team, once each: " + stage.synced().size() + " players, "
                            + stage.syncCount() + " packets");
            for (ServerPlayerEntity member : team) {
                for (Mate mate : seenBy(table, member).mates()) {
                    require(mate.choice() == (mate.number() == pickerNumber ? 0 : -1),
                            "the team sees the pick under number " + pickerNumber + ": " + mate);
                }
            }

            // Silent like every killer, with the emotes as the only channel. / 与每名杀手一样沉默，表情是唯一的通道。
            for (ServerPlayerEntity member : kept) {
                UUID uuid = member.getUuid();
                require(SelfSelectFlowAccess.silenced(uuid) && SelfSelectComms.talkGroupOf(uuid) == null
                                && SelfSelectComms.signalGroupOf(uuid) == Seat.KILLER
                                && SelfSelectComms.voiceRecipients(uuid).isEmpty() && !mayWrite(member),
                        "a killer who keeps the dealt role has no chat and no voice");
            }
            require(SelfSelectComms.signalGroupOf(conscience.getUuid()) == null
                    && SelfSelectFlowAccess.silenced(conscience.getUuid()), "the Conscience killer has no channel at all");
            int let = SelfSelectEmote.LET_ME_PICK.id();
            int lockedNumber = numbers.get(locked.getUuid());
            int dioNumber = numbers.get(dio.getUuid());
            SelfSelectService.emote(locked, let, 0);
            SelfSelectService.emote(dio, let, 0);
            SelfSelectService.emote(conscience, SelfSelectEmote.THANKS.id(), -1);
            SelfSelectService.emote(jotaro, SelfSelectEmote.THANKS.id(), -1);
            require(stage.emotesAre(List.of(), List.of()),
                    "without an offer no role can be named, and a Conscience killer or a partner sends nothing");
            SelfSelectService.emote(locked, SelfSelectEmote.SUPPORT.id(), -1);
            require(stage.emotesAre(team, List.of(new SelfSelectEmoteS2CPayload(Mate.numberedId(lockedNumber), "",
                            lockedNumber, SelfSelectEmote.SUPPORT.id(), Optional.empty()))),
                    "a locked killer's emote reaches the team under the number: " + stage.emotes(locked));
            stage.clearEmotes();
            SelfSelectService.emote(dio, let, -1);
            require(stage.emotesAre(team, List.of(new SelfSelectEmoteS2CPayload(Mate.numberedId(dioNumber), "",
                            dioNumber, let, Optional.empty()))),
                    "a tied killer's too, \"let me pick\" without a role: " + stage.emotes(dio));
            stage.clearEmotes();
            SelfSelectService.emote(pickers.get(1), SelfSelectEmote.AGREE.id(), -1);
            require(stage.emotes(locked).size() == 1 && stage.emotes(dio).size() == 1 && stage.emotes(conscience).isEmpty(),
                    "and they are sent the others' emotes");
            stage.clearEmotes();

            // The draw: they are in no lottery and keep the role, which every number now shows.
            // 抽签：他们不参与任何抽签并保留身份，此时每个编号都显示身份。
            hold(table, SelfSelectComponent.CHOOSE_TICKS);
            require(table.board.phase() == Phase.READING && opening.drawn.keySet().equals(uuids(pickers)),
                    "only the two who pick drew: " + opening.drawn.keySet());
            require(opening.drawn.values().stream().noneMatch(role -> role == lockedRole || role == SparkDlcRoles.dio()),
                    "and none of them a role a teammate keeps: " + opening.drawn);
            for (ServerPlayerEntity member : team) {
                View view = seenBy(table, member);
                Role expected = kept.contains(member) ? dealt.get(member) : opening.drawn.get(member.getUuid());
                require(expected.identifier().equals(view.role())
                                && expected.identifier().equals(view.mates().get(view.selfNumber() - 1).role())
                                && view.mates().stream().allMatch(mate -> mate.role() != null)
                                && view.mates().equals(seenBy(table, pickers.get(0)).mates()),
                        "once drawn, every number shows its killer's role: " + view);
            }
        }
        test.complete();
    }

    /**
     * Owner 2026-12-14: "能不能多来一个沟通的方式？（杀手阵营也可以用）就是一个 emoji 选项" and "请让我选（选择一个身份）！".
     * Through the server's real entry, in a running opening: an emote goes to the sender's seat group (the sender
     * included) and to nobody else, a killer's under the number and a witch's under her name; the first emote may
     * name a role of the sender's own offer, relayed as that role; an index outside the offer drops the packet, and
     * an index on any other emote is ignored. A member who keeps the dealt role has no offer and can only send it
     * without a role; a viewer (a locked killer and the Undercover included) sends nothing. Emotes are taken while
     * picks are open and while the final roles are read, two a second per sender, and not after the opening.
     * 所有者 2026-12-14：“能不能多来一个沟通的方式？（杀手阵营也可以用）就是一个 emoji 选项”与“请让我选（选择一个身份）！”。
     * 经由服务端的真实入口，在进行中的开局阶段里：表情发给发送者所在的阵营分组（含发送者本人），不发给其他任何人；杀手的以编号
     * 发出，魔女的以名字发出；第一个表情可以点名发送者自己可选名单中的一个身份，并以该身份转发；下标不在名单内则整个包被丢弃，
     * 其他表情上的下标被忽略。保留发到身份的成员没有可选名单，只能不点名地发送；观看者（包括被锁定的杀手与卧底）什么也发不出。
     * 表情在选择开放期间与阅读最终身份期间都可发送，每名发送者每秒两个，开局阶段结束后不再接受。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void emotesStayInsideTheSendersSeatGroup(TestContext test) {
        try (Table table = new Table(test); Stage stage = new Stage(table)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = stage.seat(16);
            List<ServerPlayerEntity> killers = List.copyOf(players.subList(0, 3));
            ServerPlayerEntity lockedKiller = players.get(3);
            ServerPlayerEntity grandWitch = players.get(4);
            ServerPlayerEntity bewitched = players.get(5);
            ServerPlayerEntity lockedWitch = players.get(6);
            ServerPlayerEntity undercover = players.get(7);
            ServerPlayerEntity civilian = players.get(8);
            List<ServerPlayerEntity> witches = List.of(grandWitch, bewitched, lockedWitch);
            Map<ServerPlayerEntity, Role> dealt = new LinkedHashMap<>();
            killers.forEach(killer -> dealt.put(killer, WatheRoles.KILLER));
            dealt.put(lockedKiller, WatheRoles.KILLER);
            dealt.put(grandWitch, SparkDlcRoles.grandWitch());
            dealt.put(bewitched, SparkDlcRoles.bewitched());
            dealt.put(lockedWitch, SparkDlcRoles.bewitched());
            dealt.put(undercover, Noellesroles.UNDERCOVER);
            players.subList(8, players.size()).forEach(player -> dealt.put(player, WatheRoles.CIVILIAN));
            SelfSelectOpening opening = table.deal(dealt, Map.of(),
                    Set.of(lockedKiller.getUuid(), lockedWitch.getUuid()), 29L);
            openForPicks(table, opening);
            List<Identifier> killerOffer = opening.groups.get(Seat.KILLER).offeredIds();
            List<Identifier> witchOffer = opening.groups.get(Seat.WITCH).offeredIds();
            require(killerOffer.size() >= 2 && witchOffer.size() >= 2 && !killerOffer.get(1).equals(witchOffer.get(1)),
                    "both groups have an offer: " + killerOffer + " / " + witchOffer);
            require(opening.seats.get(lockedKiller.getUuid()) == Seat.KILLER && !opening.picks(lockedKiller.getUuid())
                            && opening.seats.get(lockedWitch.getUuid()) == Seat.WITCH && !opening.picks(lockedWitch.getUuid()),
                    "the locked killer and the locked witch keep their seats and have no offer");
            // Who a killer's emote reaches: the whole seat, the member who keeps the dealt role included.
            // 杀手的表情能到达谁：整个分组，包括保留发到身份的成员。
            List<ServerPlayerEntity> team = new ArrayList<>(killers);
            team.add(lockedKiller);
            ServerPlayerEntity first = killers.get(0);
            ServerPlayerEntity second = killers.get(1);
            ServerPlayerEntity third = killers.get(2);
            int firstNumber = opening.killerNumber(first.getUuid());
            int secondNumber = opening.killerNumber(second.getUuid());
            int let = SelfSelectEmote.LET_ME_PICK.id();

            // Dropped whole, before the rate limit counts anything. / 整个被丢弃，且不计入限流。
            SelfSelectService.emote(first, SelfSelectEmote.values().length, -1);
            SelfSelectService.emote(first, -1, -1);
            SelfSelectService.emote(first, let, killerOffer.size());
            SelfSelectService.emote(first, let, -2);
            SelfSelectService.emote(lockedWitch, let, 0);
            SelfSelectService.emote(lockedKiller, let, 0);
            for (ServerPlayerEntity viewer : List.of(undercover, civilian)) {
                SelfSelectService.emote(viewer, SelfSelectEmote.THANKS.id(), -1);
                SelfSelectService.emote(viewer, let, 0);
            }
            require(stage.emotesAre(List.of(), List.of()),
                    "an emote outside the vocabulary, a role outside the sender's offer and a viewer's emote reach nobody");

            // A killer's emote: to the killers' seat, under the number. / 杀手的表情：发给杀手分组，带编号。
            SelfSelectService.emote(first, SelfSelectEmote.THANKS.id(), -1);
            require(stage.emotesAre(team, List.of(new SelfSelectEmoteS2CPayload(Mate.numberedId(firstNumber), "",
                            firstNumber, SelfSelectEmote.THANKS.id(), Optional.empty()))),
                    "a killer's emote reaches every numbered killer, the sender included, and names nobody: "
                            + stage.emotes(first));
            stage.clearEmotes();
            SelfSelectService.emote(first, let, 1);
            require(stage.emotesAre(team, List.of(new SelfSelectEmoteS2CPayload(Mate.numberedId(firstNumber), "",
                            firstNumber, let, Optional.of(killerOffer.get(1))))),
                    "\"let me pick\" is relayed with the role at that index of the sender's offer: " + stage.emotes(second));
            stage.clearEmotes();
            SelfSelectService.emote(first, SelfSelectEmote.AGREE.id(), -1);
            require(stage.emotesAre(List.of(), List.of()), "a third emote within a second is dropped");
            SelfSelectService.emote(second, SelfSelectEmote.AGREE.id(), 0);
            SelfSelectService.emote(second, SelfSelectEmote.REFUSE.id(), killerOffer.size() + 5);
            require(stage.emotesAre(team, List.of(
                            new SelfSelectEmoteS2CPayload(Mate.numberedId(secondNumber), "", secondNumber,
                                    SelfSelectEmote.AGREE.id(), Optional.empty()),
                            new SelfSelectEmoteS2CPayload(Mate.numberedId(secondNumber), "", secondNumber,
                                    SelfSelectEmote.REFUSE.id(), Optional.empty()))),
                    "the limit is per sender, and an index on any other emote is ignored, inside the offer or not: "
                            + stage.emotes(first));
            stage.clearEmotes();

            // A witch's emote: to the witches, by name; the role is read against the witches' offer.
            // 魔女的表情：发给魔女们，带名字；身份对照的是魔女的可选名单。
            SelfSelectService.emote(bewitched, let, 1);
            require(stage.emotesAre(witches, List.of(new SelfSelectEmoteS2CPayload(bewitched.getUuid(),
                            bewitched.getGameProfile().getName(), 0, let, Optional.of(witchOffer.get(1))))),
                    "a witch's emote reaches the witches, the locked member included, under her name: "
                            + stage.emotes(grandWitch));
            stage.clearEmotes();
            SelfSelectService.emote(lockedWitch, let, -1);
            require(stage.emotesAre(witches, List.of(new SelfSelectEmoteS2CPayload(lockedWitch.getUuid(),
                            lockedWitch.getGameProfile().getName(), 0, let, Optional.empty()))),
                    "a member without an offer sends \"let me pick\" without a role");
            stage.clearEmotes();
            int lockedNumber = opening.killerNumber(lockedKiller.getUuid());
            SelfSelectService.emote(lockedKiller, let, -1);
            require(lockedNumber > 0 && stage.emotesAre(team, List.of(new SelfSelectEmoteS2CPayload(
                            Mate.numberedId(lockedNumber), "", lockedNumber, let, Optional.empty()))),
                    "a locked killer sends it the same way, under the number: " + stage.emotes(first));
            stage.clearEmotes();

            // The phase is a rule of its own: with the board showing no opening nothing is taken, although the
            // communication rules are still open (the service closes both in one call, so only a test sees this).
            // 阶段是一条独立的规则：告示板不在展示开局阶段时什么都不接受，即使交流规则仍然开着（服务在同一次调用里同时关闭两者，
            // 因此只有测试能看到这种状态）。
            table.board.publish(Phase.READY, 0, opening.views());
            require(SelfSelectComms.isOpen() && SelfSelectComms.signalGroupOf(third.getUuid()) == Seat.KILLER,
                    "the communication rules still know the killer");
            SelfSelectService.emote(third, SelfSelectEmote.THANKS.id(), -1);
            require(stage.emotesAre(List.of(), List.of()), "no emote is taken while the board shows no opening");
            table.board.publish(Phase.CHOOSING, SelfSelectComponent.SHEET_TICKS, opening.views());

            // While the final roles are read. / 阅读最终身份期间。
            hold(table, SelfSelectComponent.CHOOSE_TICKS);
            require(table.board.phase() == Phase.READING, "the draw is done");
            int thirdNumber = opening.killerNumber(third.getUuid());
            SelfSelectService.emote(third, SelfSelectEmote.VETERAN.id(), -1);
            SelfSelectService.emote(third, let, 0);
            require(stage.emotesAre(team, List.of(
                            new SelfSelectEmoteS2CPayload(Mate.numberedId(thirdNumber), "", thirdNumber,
                                    SelfSelectEmote.VETERAN.id(), Optional.empty()),
                            new SelfSelectEmoteS2CPayload(Mate.numberedId(thirdNumber), "", thirdNumber, let,
                                    Optional.of(killerOffer.get(0))))),
                    "emotes go on while the final roles are read: " + stage.emotes(third));
            stage.clearEmotes();

            hold(table, SelfSelectComponent.READ_TICKS - 1);
            require(!attempt(table) && table.board.phase() == Phase.READY, "the opening is over");
            SelfSelectService.emote(grandWitch, SelfSelectEmote.THANKS.id(), -1);
            require(stage.emotesAre(List.of(), List.of()), "the emotes ended with the opening");
        }
        test.complete();
    }

    /** The numbers of {@code killers}, in the order given. / {@code killers} 的编号，按给定顺序。 */
    private static List<Integer> numbersOf(SelfSelectOpening opening, List<ServerPlayerEntity> killers) {
        return killers.stream().map(killer -> opening.killerNumber(killer.getUuid())).toList();
    }

    /** A roster of exactly these numbers, in order, each entry nameless and under the number's own id. / 恰好由这些编号按顺序组成的名单，每条记录都没有名字，id 为编号自己的 id。 */
    private static void requireNumbered(List<Mate> mates, List<Integer> numbers) {
        require(mates.stream().map(Mate::number).toList().equals(numbers), "the roster lists " + numbers + ": " + mates);
        for (Mate mate : mates) {
            require(mate.numbered() && mate.name().isEmpty() && mate.id().equals(Mate.numberedId(mate.number()))
                    && mate.id().version() == 0, "a numbered mate has no name and no player's id: " + mate);
        }
    }

    /**
     * The encoded board packet {@code recipient} is sent holds the UUID of no player of the table and no name.
     * 发给 {@code recipient} 的编码后告示板数据包中，不含本桌任何玩家的 UUID，也不含任何名字。
     */
    private static void requireNoPlayerIn(Table table, ServerPlayerEntity recipient, List<ServerPlayerEntity> players,
                                          byte[] anyName) {
        byte[] wire = boardBytes(table, recipient);
        for (ServerPlayerEntity player : players) {
            require(!holds(wire, bytes(player.getUuid())), "the packet of " + recipient.getGameProfile().getName()
                    + " holds the UUID of " + player.getGameProfile().getName());
        }
        require(!holds(wire, anyName), "the packet of " + recipient.getGameProfile().getName() + " holds a name");
    }

    /** The board's sync packet for {@code recipient}, as encoded. / 发给 {@code recipient} 的告示板同步包（编码后的字节）。 */
    private static byte[] boardBytes(Table table, ServerPlayerEntity recipient) {
        RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), table.world.getRegistryManager());
        try {
            table.board.writeSyncPacket(buf, recipient);
            byte[] wire = new byte[buf.readableBytes()];
            buf.readBytes(wire);
            return wire;
        } finally {
            buf.release();
        }
    }

    /** A UUID as the packet codec writes it. / 数据包编码写出的 UUID 字节。 */
    private static byte[] bytes(UUID id) {
        return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
    }

    private static boolean holds(byte[] wire, byte[] part) {
        for (int at = 0; at + part.length <= wire.length; at++) {
            int same = 0;
            while (same < part.length && wire[at + same] == part[same]) {
                same++;
            }
            if (same == part.length) {
                return true;
            }
        }
        return false;
    }

    /** Whether vanilla chat lets this player's line through (the gate every public line passes). / 原版聊天是否放行该玩家的发言（所有公共发言都经过的关卡）。 */
    private static boolean mayWrite(ServerPlayerEntity sender) {
        return ServerMessageEvents.ALLOW_CHAT_MESSAGE.invoker().allowChatMessage(
                SignedMessage.ofUnsigned(sender.getUuid(), "hello"), sender,
                MessageType.params(MessageType.CHAT, sender));
    }

    /** The live pick of {@code member} on this view's roster; -2 when they are not on it. / 该视图的名单上 {@code member} 的实时选择；不在名单上时为 -2。 */
    private static int choiceOf(View view, ServerPlayerEntity member) {
        return view.mates().stream().filter(mate -> mate.id().equals(member.getUuid()))
                .mapToInt(SelfSelectComponent.Mate::choice).findFirst().orElse(-2);
    }

    private static Set<UUID> mateIds(View view) {
        Set<UUID> ids = new LinkedHashSet<>();
        view.mates().forEach(mate -> ids.add(mate.id()));
        return ids;
    }

    private static List<ServerPlayerEntity> seated(List<ServerPlayerEntity> players, SelfSelectOpening opening, Seat seat) {
        return players.stream().filter(player -> opening.seats.get(player.getUuid()) == seat).toList();
    }

    /** Counts, until {@link #watching} is switched off, the roles dealt while the silence is still on. / 在 {@link #watching} 关闭之前，统计沉默尚未结束时发放的身份数。 */
    private static void watchDeals() {
        if (!listening) {
            listening = true;
            RoleAssigned.EVENT.register((player, role) -> {
                if (watching && SelfSelectComms.isOpen()) {
                    dealtWhileSilent++;
                }
            });
        }
        dealtWhileSilent = 0;
        watching = true;
    }

    /**
     * What the table needs beyond {@link Table} to run from Wathe's ready list with players who can be reached: the
     * ready area drawn around the players, each of them in vanilla's map and list of online players (the faction chat
     * looks its recipients up in the map, the board syncs to the list) with a connection that keeps what it is sent.
     * It can also drop a player's connection and log a player in through the server's own paths. {@link #close} puts
     * all of it back.
     * 除 {@link Table} 之外，从 Wathe 的就绪名单出发并让玩家能被送达所需的一切：围绕玩家划定的准备区；每名玩家都在原版在线玩家表
     * 与在线玩家列表中（阵营聊天在表中查找接收者，告示板向列表同步），并带有一条记下所收内容的连接。它还能通过服务器自己的路径让
     * 玩家掉线、让玩家登录。{@link #close} 把这一切恢复原状。
     */
    private static final class Stage implements AutoCloseable {
        private final Table table;
        private final MinecraftServer server;
        private final Map<UUID, ServerPlayerEntity> online;
        private final MapVariablesWorldComponent areas;
        private final Box readyAreaBefore;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        /** Players the server's login path brought in; the disconnect path takes them out again. / 经服务器登录路径进服的玩家；由断线路径再送出去。 */
        private final List<ServerPlayerEntity> loggedIn = new ArrayList<>();
        private final Map<ServerPlayerEntity, Wire> wires = new LinkedHashMap<>();

        Stage(Table table) {
            this.table = table;
            this.server = table.world.getServer();
            this.online = onlinePlayers(server);
            this.areas = MapVariablesWorldComponent.KEY.get(table.world);
            this.readyAreaBefore = areas.getReadyArea();
        }

        List<ServerPlayerEntity> seat(int count) {
            List<ServerPlayerEntity> players = table.add(count);
            Box ready = null;
            for (ServerPlayerEntity player : players) {
                Box box = player.getBoundingBox();
                ready = ready == null ? box : ready.union(box);
                // As the server's login does: a play handler on the connection, and the connection listening to it.
                // 与服务器的登录处理相同：连接上挂一个游戏阶段处理器，连接再把它设为监听者。
                Wire wire = new Wire();
                wire.transitionInbound(PLAY.bind(RegistryByteBuf.makeFactory(server.getRegistryManager())),
                        new ServerPlayNetworkHandler(server, wire, player,
                                ConnectedClientData.createDefault(player.getGameProfile(), false)));
                wires.put(player, wire);
                require(online.putIfAbsent(player.getUuid(), player) == null, "a fresh player joins the online map");
                server.getPlayerManager().getPlayerList().add(player);
                cast.add(player);
                requireChannels(player);
            }
            areas.setReadyArea(ready.expand(0.25));
            return players;
        }

        /**
         * The player's connection drops, as the server meets it: the socket closes, at which Fabric fires its
         * disconnect event for every listener of the mod, and the server's network tick then hands the closed
         * connection to vanilla's clean-up, which takes the player out of the world and of the lists of online
         * players.
         * 该玩家掉线，按服务器遇到的方式：套接字关闭，此时 Fabric 为本模组的每个监听器触发断线事件；随后服务器的网络 tick 把这条
         * 已关闭的连接交给原版的清理流程，由它把玩家移出世界与在线玩家列表。
         */
        void disconnect(ServerPlayerEntity player) {
            wires.get(player).drop();
            require(server.getPlayerManager().getPlayer(player.getUuid()) == null
                            && !server.getPlayerManager().getPlayerList().contains(player) && player.isRemoved(),
                    player.getGameProfile().getName() + " is gone from the server");
            loggedIn.remove(player);
        }

        /** The player who left logs in again: a new entity of the same profile. / 离开的玩家重新登录：同一档案的新实体。 */
        ServerPlayerEntity reconnect(ServerPlayerEntity gone) {
            return logIn(gone.getGameProfile());
        }

        /** A player nobody has seen logs in. / 一名从未出现过的玩家登录。 */
        ServerPlayerEntity join(String name) {
            return logIn(new GameProfile(UUID.randomUUID(), name));
        }

        /**
         * Vanilla's own login of a play connection ({@code PlayerManager.onPlayerConnect}): the saved player data,
         * the lists of online players, the world, and Fabric's join event for every listener of the mod. The
         * connection's socket goes nowhere and it keeps what it is sent.
         * 原版对游戏连接的登录处理（{@code PlayerManager.onPlayerConnect}）：存档中的玩家数据、在线玩家列表、世界，以及为本模组
         * 每个监听器触发的 Fabric 进服事件。连接的套接字不通向任何地方，只记下发给它的内容。
         */
        private ServerPlayerEntity logIn(GameProfile profile) {
            ServerPlayerEntity player = new ServerPlayerEntity(server, table.world, profile,
                    SyncedClientOptions.createDefault());
            Wire wire = new Wire();
            wires.put(player, wire);
            loggedIn.add(player);
            server.getPlayerManager().onPlayerConnect(wire, player, ConnectedClientData.createDefault(profile, false));
            require(server.getPlayerManager().getPlayerList().contains(player) && !player.isRemoved(),
                    profile.getName() + " is logged in");
            requireChannels(player);
            return player;
        }

        List<SelfSelectChatS2CPayload> lines(ServerPlayerEntity player) {
            return wires.get(player).lines;
        }

        List<String> heard(ServerPlayerEntity player) {
            return wires.get(player).heard;
        }

        List<SelfSelectEmoteS2CPayload> emotes(ServerPlayerEntity player) {
            return wires.get(player).emotes;
        }

        /** Whether exactly {@code recipients} were each sent exactly {@code expected}, and nobody else an emote. / 是否恰好 {@code recipients} 各收到恰好 {@code expected}，其他人没有收到任何表情。 */
        boolean emotesAre(Collection<ServerPlayerEntity> recipients, List<SelfSelectEmoteS2CPayload> expected) {
            for (Map.Entry<ServerPlayerEntity, Wire> entry : wires.entrySet()) {
                if (!entry.getValue().emotes.equals(recipients.contains(entry.getKey()) ? expected : List.of())) {
                    return false;
                }
            }
            return true;
        }

        void clearEmotes() {
            wires.values().forEach(wire -> wire.emotes.clear());
        }

        /** Who was sent the board since the last {@link #clearSyncs}. / 自上次 {@link #clearSyncs} 以来收到过告示板的玩家。 */
        Set<UUID> synced() {
            Set<UUID> synced = new LinkedHashSet<>();
            wires.forEach((player, wire) -> {
                if (wire.boardSyncs > 0) {
                    synced.add(player.getUuid());
                }
            });
            return synced;
        }

        /** How many board packets were sent since the last {@link #clearSyncs}. / 自上次 {@link #clearSyncs} 以来发出的告示板数据包数。 */
        int syncCount() {
            return wires.values().stream().mapToInt(wire -> wire.boardSyncs).sum();
        }

        void clearSyncs() {
            wires.values().forEach(wire -> wire.boardSyncs = 0);
        }

        boolean noLines() {
            return wires.values().stream().allMatch(wire -> wire.lines.isEmpty());
        }

        void clearLines() {
            wires.values().forEach(wire -> wire.lines.clear());
        }

        @Override
        public void close() {
            for (ServerPlayerEntity player : List.copyOf(loggedIn)) {
                disconnect(player);
            }
            cast.forEach(player -> online.remove(player.getUuid(), player));
            server.getPlayerManager().getPlayerList().removeAll(cast);
            areas.setReadyArea(readyAreaBefore);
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
     * What the stand-in client says it can receive, as a real client of the mod does with {@code minecraft:register}
     * before it enters the play protocol: the faction chat line and every component sync of Cardinal Components (the
     * board is a scoreboard component). A client without the component channels is kicked by the first sync.
     * 替身客户端声明自己能接收的内容，与真实的模组客户端在进入游戏协议之前通过 {@code minecraft:register} 所做的相同：阵营聊天行，
     * 以及 Cardinal Components 的每一种组件同步（告示板是计分板组件）。没有组件频道的客户端会在第一次同步时被踢出。
     */
    private static final List<Identifier> CLIENT_CHANNELS = List.of(SelfSelectChatS2CPayload.ID.id(),
            SelfSelectEmoteS2CPayload.ID.id(), SCOREBOARD_SYNC,
            Identifier.of("cardinal-components", "team_sync"), Identifier.of("cardinal-components", "entity_sync"),
            Identifier.of("cardinal-components", "world_sync"));

    private static void requireChannels(ServerPlayerEntity player) {
        require(ServerPlayNetworking.canSend(player, SelfSelectChatS2CPayload.ID),
                player.getGameProfile().getName() + " can receive the faction chat");
        require(ServerPlayNetworking.canSend(player, SCOREBOARD_SYNC),
                player.getGameProfile().getName() + " can receive the board");
    }

    /**
     * A server-side connection whose socket is a channel that goes nowhere. It keeps every faction chat line of the
     * opening and the translation key of every game line written to it, and counts the syncs of the board: whatever
     * the server sends a player, through the network handler or (as Cardinal Components does for component syncs)
     * through Fabric's packet sender, is written to the connection. Everything else is the real connection: the
     * server's login path switches it to the play protocol, and it can be dropped as a socket drops.
     * 一条服务端连接，其套接字是一个不通向任何地方的通道。它记下写入其中的开局阶段每一行阵营聊天、每条游戏文本的翻译键，并统计
     * 告示板的同步次数：服务器发给玩家的一切，无论经由网络处理器，还是（像 Cardinal Components 同步组件那样）经由 Fabric 的
     * 数据包发送器，都会写入连接。其余部分就是真实的连接：服务器的登录路径把它切换到游戏协议，它也能像套接字断开那样掉线。
     */
    private static final class Wire extends ClientConnection {
        final List<SelfSelectChatS2CPayload> lines = new ArrayList<>();
        final List<SelfSelectEmoteS2CPayload> emotes = new ArrayList<>();
        final List<String> heard = new ArrayList<>();
        int boardSyncs;
        private final EmbeddedChannel socket;

        Wire() {
            super(NetworkSide.SERVERBOUND);
            socket = new EmbeddedChannel(this);
            // Where Fabric keeps the channels a client declared before the play protocol; the play handler takes
            // them from here when it is made. / Fabric 在此保存客户端在进入游戏协议之前声明的频道；游戏阶段处理器创建时从这里取走。
            ((ChannelInfoHolder) (Object) this).fabric_getPendingChannelsNames(NetworkPhase.PLAY).addAll(CLIENT_CHANNELS);
        }

        /**
         * The socket closes (the connection goes inactive, where Fabric fires the disconnect event), then what the
         * server's network tick does with every connection it finds closed.
         * 套接字关闭（连接变为不活动，Fabric 在此触发断线事件），随后执行服务器的网络 tick 对每条已关闭连接所做的处理。
         */
        void drop() {
            socket.close();
            handleDisconnection();
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks, boolean flush) {
            if (packet instanceof CustomPayloadS2CPacket custom) {
                if (custom.payload() instanceof SelfSelectChatS2CPayload line) {
                    lines.add(line);
                }
                if (custom.payload() instanceof SelfSelectEmoteS2CPayload emote) {
                    emotes.add(emote);
                }
                if (custom.payload() instanceof ComponentUpdatePayload<?> update
                        && SelfSelectComponent.KEY.getId().equals(update.componentKeyId())) {
                    boardSyncs++;
                }
            }
            if (packet instanceof GameMessageS2CPacket message
                    && message.content().getContent() instanceof TranslatableTextContent text) {
                heard.add(text.getKey());
            }
            if (callbacks != null) {
                // The sender releases its buffer here. / 发送方在此释放缓冲区。
                callbacks.onSuccess();
            }
        }
    }
}
