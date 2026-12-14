package dev.caecorthus.sparkdlc.gamemode.selfselect;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Phase;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Seat;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.View;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectGameTest.Table;
import dev.caecorthus.sparkdlc.mixin.wathe.GameFunctionsAccessor;
import dev.caecorthus.sparkdlc.mixin.wathe.MurderGameModeAccessor;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.CustomPayloadC2SPacket;
import net.minecraft.network.packet.s2c.common.CustomPayloadS2CPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectGameTest.attempt;
import static dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectGameTest.hold;
import static dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectGameTest.id;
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
    /** The channel Cardinal Components syncs scoreboard components on. / Cardinal Components 同步计分板组件所用的频道。 */
    private static final Identifier SCOREBOARD_SYNC = Identifier.of("cardinal-components", "scoreboard_sync");

    // Fabric events cannot be unregistered: the listener is registered once and only counts while watching.
    // Fabric 事件无法注销：监听器只注册一次，且仅在观察期间计数。
    private static boolean listening;
    private static boolean watching;
    private static int dealtWhileSilent;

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
            table.traits.setTraitSlotRollChance(1.0f);
            List<ServerPlayerEntity> players = stage.seat(30);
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
            SelfSelectComms.onChat(witchPickers.get(0), "hello");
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
            // A pick is sent to the picker and, in a faction that talks, to the faction: nobody else gets a packet, and
            // a pick that changes nothing sends none. / 一次选择只发给选择者本人，可交流阵营则发给本阵营：其他人不会收到
            // 数据包，没有改变任何东西的选择也不发包。
            require(stage.synced().equals(uuids(players)), "the opening was sent to everyone: "
                    + stage.synced().size() + " players, " + stage.syncCount() + " packets");
            stage.clearSyncs();
            SelfSelectService.choose(witchPickers.get(0), 1);
            require(stage.synced().equals(uuids(witches)) && stage.syncCount() == witches.size(),
                    "a witch's pick is sent to the witches, once each: " + stage.synced().size() + " players, "
                            + stage.syncCount() + " packets");
            stage.clearSyncs();
            SelfSelectService.choose(killerPickers.get(0), 1);
            require(stage.synced().equals(Set.of(killerPickers.get(0).getUuid())) && stage.syncCount() == 1,
                    "a killer's pick is sent to that killer alone: " + stage.synced());
            stage.clearSyncs();
            for (int repeat = 0; repeat < 20; repeat++) {
                SelfSelectService.choose(witchPickers.get(0), 1);
                SelfSelectService.choose(killerPickers.get(0), 1);
                SelfSelectService.choose(lockedWitch, 0);
                SelfSelectService.choose(undercover, 0);
            }
            require(stage.syncCount() == 0, "a repeated pick and a refused pick send nothing: " + stage.syncCount());
            for (ServerPlayerEntity picker : players) {
                if (opening.picks(picker.getUuid())) {
                    require(seenBy(table, picker).picks() && seenBy(table, picker).role() == null,
                            "a picker has an offer and no role yet");
                    SelfSelectService.choose(picker, 0);
                }
            }

            // The countdown goes to everyone once a second, and to nobody in between.
            // 倒计时每秒发给所有人一次，其间不发给任何人。
            stage.clearSyncs();
            hold(table, 19);
            require(stage.syncCount() == 0, "between two seconds nobody is sent the board: " + stage.syncCount());
            hold(table, 1);
            require(stage.synced().equals(uuids(players)) && stage.syncCount() == players.size(),
                    "once a second the countdown goes to everyone: " + stage.syncCount());
            hold(table, SelfSelectComponent.CHOOSE_TICKS - 20);
            require(table.board.phase() == Phase.READING && table.board.ticksLeft() == SelfSelectComponent.READ_TICKS,
                    "after 20 s of held attempts the draw is done");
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
            require(!attempt(table), "the 600th attempt after the first is let through");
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
     * Owner: "卧底开局知道杀手阵营能选的所有身份". Every Undercover of the round that starts is told the killers' offer,
     * also one an admin forced during the opening (who saw no opening screen for it); a player who was the Undercover
     * in the preview and is not one any more is told nothing.
     * 所有者：“卧底开局知道杀手阵营能选的所有身份”。真正开始的这一局里的每一名卧底都会被告知杀手的可选身份，包括在开局阶段才被
     * 管理员强制指定的卧底（他没有在开局界面上看到过）；预览时是卧底、现在已不是的玩家则不会被告知。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void everyUndercoverOfTheRoundIsToldTheKillersOffer(TestContext test) {
        try (Table table = new Table(test); Stage stage = new Stage(table)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = stage.seat(12);
            ServerPlayerEntity dealtUndercover = players.get(2);
            ServerPlayerEntity formerUndercover = players.get(3);
            ServerPlayerEntity lateUndercover = players.get(4);
            Map<ServerPlayerEntity, Role> dealt = new LinkedHashMap<>();
            dealt.put(players.get(0), WatheRoles.KILLER);
            dealt.put(players.get(1), WatheRoles.KILLER);
            dealt.put(dealtUndercover, Noellesroles.UNDERCOVER);
            dealt.put(formerUndercover, Noellesroles.UNDERCOVER);
            players.subList(4, players.size()).forEach(p -> dealt.put(p, WatheRoles.CIVILIAN));
            SelfSelectOpening opening = table.deal(dealt, Map.of(), Set.of(), 29L);
            List<Identifier> offer = opening.groups.get(Seat.KILLER).offeredIds();
            SelfSelectService.open(table.world, opening);
            require(seenBy(table, dealtUndercover).killerOptions().equals(offer)
                            && seenBy(table, lateUndercover).killerOptions().isEmpty(),
                    "during the opening the board shows the killers' offer to the previewed Undercover only");
            hold(table, SelfSelectComponent.TOTAL_TICKS - 1);
            require(!attempt(table), "the start is let through");

            // During the opening an admin changed who the Undercover is. / 管理员在开局阶段改动了卧底人选。
            table.selector.addForcedRole(Noellesroles.UNDERCOVER, lateUndercover.getUuid());
            table.selector.addForcedRole(WatheRoles.CIVILIAN, formerUndercover.getUuid());
            MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, players, table.game);

            require(table.game.getRole(lateUndercover) == Noellesroles.UNDERCOVER
                            && table.game.getRole(dealtUndercover) == Noellesroles.UNDERCOVER
                            && table.game.getRole(formerUndercover) != Noellesroles.UNDERCOVER,
                    "the round starts with the dealt and the forced Undercover");
            for (ServerPlayerEntity player : players) {
                long told = stage.heard(player).stream().filter(UNDERCOVER_LINE::equals).count();
                boolean undercover = player == lateUndercover || player == dealtUndercover;
                require(told == (undercover ? 1 : 0), id(table.game.getRole(player)) + " is told the killers' offer "
                        + told + " times");
            }
        }
        test.complete();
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
     * {@link #close} puts all of it back.
     * 除 {@link Table} 之外，从 Wathe 的就绪名单出发并让玩家能被送达所需的一切：围绕玩家划定的准备区；每名玩家都在原版在线玩家表
     * 与在线玩家列表中（阵营聊天在表中查找接收者，告示板向列表同步），并带有一条记下所收内容的连接。{@link #close} 把这一切恢复
     * 原状。
     */
    private static final class Stage implements AutoCloseable {
        private final Table table;
        private final Map<UUID, ServerPlayerEntity> online;
        private final MapVariablesWorldComponent areas;
        private final Box readyAreaBefore;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();

        Stage(Table table) {
            this.table = table;
            this.online = onlinePlayers(table.world.getServer());
            this.areas = MapVariablesWorldComponent.KEY.get(table.world);
            this.readyAreaBefore = areas.getReadyArea();
        }

        List<ServerPlayerEntity> seat(int count) {
            List<ServerPlayerEntity> players = table.add(count);
            Box ready = null;
            for (ServerPlayerEntity player : players) {
                Box box = player.getBoundingBox();
                ready = ready == null ? box : ready.union(box);
                new Ears(player);
                require(online.putIfAbsent(player.getUuid(), player) == null, "a fresh player joins the online map");
                table.world.getServer().getPlayerManager().getPlayerList().add(player);
                cast.add(player);
                announceChatChannel(player);
            }
            areas.setReadyArea(ready.expand(0.25));
            return players;
        }

        List<SelfSelectChatS2CPayload> lines(ServerPlayerEntity player) {
            return ((Ears) player.networkHandler).lines;
        }

        List<String> heard(ServerPlayerEntity player) {
            return ((Ears) player.networkHandler).heard;
        }

        /** Who was sent the board since the last {@link #clearSyncs}. / 自上次 {@link #clearSyncs} 以来收到过告示板的玩家。 */
        Set<UUID> synced() {
            Set<UUID> synced = new LinkedHashSet<>();
            cast.forEach(player -> {
                if (((Ears) player.networkHandler).boardSyncs > 0) {
                    synced.add(player.getUuid());
                }
            });
            return synced;
        }

        /** How many board packets were sent since the last {@link #clearSyncs}. / 自上次 {@link #clearSyncs} 以来发出的告示板数据包数。 */
        int syncCount() {
            return cast.stream().mapToInt(player -> ((Ears) player.networkHandler).boardSyncs).sum();
        }

        void clearSyncs() {
            cast.forEach(player -> ((Ears) player.networkHandler).boardSyncs = 0);
        }

        boolean noLines() {
            return cast.stream().allMatch(player -> lines(player).isEmpty());
        }

        void clearLines() {
            cast.forEach(player -> lines(player).clear());
        }

        @Override
        public void close() {
            cast.forEach(player -> online.remove(player.getUuid(), player));
            table.world.getServer().getPlayerManager().getPlayerList().removeAll(cast);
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
     * The mock client says it can receive the faction chat line and the sync of scoreboard components (the board
     * is one), as a real client does with {@code minecraft:register}.
     * 假客户端声明自己能接收阵营聊天行与计分板组件的同步（告示板就是其中之一），与真实客户端通过 {@code minecraft:register} 所做的
     * 相同。
     */
    private static void announceChatChannel(ServerPlayerEntity player) {
        PacketByteBuf wire = new PacketByteBuf(Unpooled.buffer());
        wire.writeIdentifier(Identifier.ofVanilla("register"));
        wire.writeBytes((SelfSelectChatS2CPayload.ID.id() + "\0" + SCOREBOARD_SYNC).getBytes(StandardCharsets.US_ASCII));
        player.networkHandler.onCustomPayload(CustomPayloadC2SPacket.CODEC.decode(wire));
        require(ServerPlayNetworking.canSend(player, SelfSelectChatS2CPayload.ID),
                player.getGameProfile().getName() + " can receive the faction chat");
        require(ServerPlayNetworking.canSend(player, SCOREBOARD_SYNC),
                player.getGameProfile().getName() + " can receive the board");
    }

    /**
     * Sends nothing; keeps every faction chat line of the opening and the translation key of every game line, and
     * counts the syncs of the board. Component syncs do not pass through the handler: Fabric's packet sender, which
     * Cardinal Components uses, writes to the connection, so the connection counts them.
     * 不发送；记下开局阶段的每一行阵营聊天、每条游戏文本的翻译键，并统计告示板的同步次数。组件同步不经过处理器：Cardinal
     * Components 所用的 Fabric 数据包发送器直接写入连接，因此由连接来计数。
     */
    private static final class Ears extends ServerPlayNetworkHandler {
        final List<SelfSelectChatS2CPayload> lines = new ArrayList<>();
        final List<String> heard = new ArrayList<>();
        int boardSyncs;

        Ears(ServerPlayerEntity player) {
            super(player.getServer(), new Wire(), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
            ((Wire) connection).ears = this;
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
        }
    }

    /** A connection that goes nowhere and tells its {@link Ears} of every board sync written to it. / 不通向任何地方的连接，把写入其中的每次告示板同步告知其 {@link Ears}。 */
    private static final class Wire extends ClientConnection {
        @Nullable Ears ears;

        Wire() {
            super(NetworkSide.CLIENTBOUND);
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks, boolean flush) {
            if (ears != null && packet instanceof CustomPayloadS2CPacket custom
                    && custom.payload() instanceof ComponentUpdatePayload<?> update
                    && SelfSelectComponent.KEY.getId().equals(update.componentKeyId())) {
                ears.boardSyncs++;
            }
            if (callbacks != null) {
                // The sender releases its buffer here. / 发送方在此释放缓冲区。
                callbacks.onSuccess();
            }
        }
    }
}
