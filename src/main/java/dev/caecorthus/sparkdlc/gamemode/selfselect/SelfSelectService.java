package dev.caecorthus.sparkdlc.gamemode.selfselect;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.component.WitchWorldComponent;
import dev.caecorthus.sparkdlc.gamemode.DrawPreview;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Phase;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Seat;
import dev.caecorthus.sparkdlc.mixin.wathe.GameFunctionsAccessor;
import dev.caecorthus.sparkdlc.trait.api.PlannedRoundTraits;
import dev.caecorthus.sparkdlc.util.RoleDisplayTextRules;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * The self-select game mode ({@code sparkdlc:self_select_murder}, owner 2026-12-14): a classic murder round whose
 * start is held for {@link SelfSelectComponent#TOTAL_TICKS} behind Wathe's black fade while every player sits in a
 * black screen. The killers, the Witch faction and Team Jiahao pick their role from the roles
 * offered to their group; everyone else reads the guide of the role and traits they were dealt.
 * 自选模式（{@code sparkdlc:self_select_murder}，所有者 2026-12-14）：一局经典谋杀，开局在 Wathe 的黑屏之后被按住
 * {@link SelfSelectComponent#TOTAL_TICKS} 刻，期间所有玩家停在一个全黑界面里。杀手、魔女阵营与嘉豪阵营从本分组可选的
 * 身份中自选；其余玩家阅读自己发到的身份与词条的指南。
 * <p>
 * Flow, counted in server ticks with a held start attempt: the first attempt runs the preview draw and the trait plan
 * ({@link SelfSelectDraw#preview}) and opens the board. After the faction reveal, picks are open for
 * {@link SelfSelectComponent#CHOOSE_TICKS},
 * then the lottery settles them ({@link SelfSelectDraw#settle}) and everyone reads their final role and traits for
 * {@link SelfSelectComponent#READ_TICKS}; then the start runs once, as in a classic round, except that every
 * participant's role is dealt right after Wathe's forced roles ({@link #dealFinalRoles}) and the traits are the ones
 * shown ({@link #takePinnedTraits}). Every start step therefore sees only the final role, and nothing is taken back.
 * 流程（按“有开局尝试被按住的服务器刻”计数）：第一次尝试运行预览抽取与词条规划（{@link SelfSelectDraw#preview}）并打开告示板；
 * 展示阵营后开放选择 {@link SelfSelectComponent#CHOOSE_TICKS} 刻，随后抽签决定结果（{@link SelfSelectDraw#settle}），所有人阅读自己的
 * 最终身份与词条 {@link SelfSelectComponent#READ_TICKS} 刻；之后开局像经典局一样只运行一次，区别仅在于每名参与者的身份紧接
 * Wathe 的强制身份发放（{@link #dealFinalRoles}），词条即展示过的那些（{@link #takePinnedTraits}）。因此开局的每一步都只看到
 * 最终身份，没有任何东西需要收回。
 */
public final class SelfSelectService {

    /** The mode id. / 模式 id。 */
    public static final Identifier MODE_ID = SparkDLC.id("self_select_murder");

    private static GameMode mode;

    /** The one opening that is running, and the server it runs on. Server only. / 正在进行的那一次开局阶段，以及它所在的服务器。仅服务端。 */
    private static @Nullable SelfSelectOpening opening;
    private static @Nullable MinecraftServer openingServer;

    /** The trait plan of the opening whose roles were just dealt, for the trait step of the same start. / 刚发完身份的那次开局阶段的词条方案，供同一次开局的词条步骤取用。 */
    private static @Nullable PlannedRoundTraits pinnedTraits;
    private static @Nullable RegistryKey<World> pinnedWorld;
    private static int pinnedTick;
    /**
     * What the killers of that opening were offered, for the Undercovers of the same start; kept apart from the trait
     * plan because the trait step takes its plan earlier in the start than the Undercovers are told.
     * 那次开局阶段杀手的可选名单，供同一次开局的卧底得知；与词条方案分开保存，因为在同一次开局中，词条步骤取走方案的时刻早于告知
     * 卧底的时刻。
     */
    private static @Nullable KillerOffer pinnedKillerOffer;

    private record KillerOffer(List<Role> roles, RegistryKey<World> world, int tick) {
    }

    private SelfSelectService() {
    }

    public static void register() {
        mode = WatheGameModes.registerGameMode(MODE_ID, new SelfSelectGameMode(MODE_ID));
        PayloadTypeRegistry.playC2S().register(SelfSelectChoiceC2SPayload.ID, SelfSelectChoiceC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(SelfSelectChatC2SPayload.ID, SelfSelectChatC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(SelfSelectChatS2CPayload.ID, SelfSelectChatS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(SelfSelectEmoteC2SPayload.ID, SelfSelectEmoteC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(SelfSelectEmoteS2CPayload.ID, SelfSelectEmoteS2CPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SelfSelectChoiceC2SPayload.ID, (payload, context) ->
                choose(context.player(), payload.index()));
        ServerPlayNetworking.registerGlobalReceiver(SelfSelectChatC2SPayload.ID, (payload, context) ->
                SelfSelectComms.onChat(context.player(), payload.text()));
        ServerPlayNetworking.registerGlobalReceiver(SelfSelectEmoteC2SPayload.ID, (payload, context) ->
                emote(context.player(), payload.emote(), payload.option()));
        ServerTickEvents.END_SERVER_TICK.register(SelfSelectService::dropAbandonedOpening);
        // Fabric may fire DISCONNECT on the network thread; the opening and its communication rules change on the
        // server thread only. execute() runs at once on the server thread and otherwise queues, well before the same
        // player can log in again. / Fabric 可能在网络线程触发 DISCONNECT；开局阶段及其交流规则只在服务端线程上变更。
        // execute() 在服务端线程上立即执行，否则排队，远早于同一名玩家能够重新登录。
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID player = handler.getPlayer().getUuid();
            server.execute(() -> left(server, player));
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> forget());
    }

    /** Whether the round of this world is (or is about to be) a self-select round. / 该世界的对局是否为（或即将成为）自选局。 */
    public static boolean isSelfSelectRound(GameWorldComponent game) {
        return mode != null && game.getGameMode() == mode;
    }

    /**
     * Whether a self-select round is starting or running in any world of the server. The admin promotion locks
     * ({@code /sparkdlc forceAccompliceRole}, {@code /sparkdlc forcePromotion}) are refused meanwhile: in this mode
     * the players' own picks decide.
     * 服务器的任一世界中是否有自选局正在开局或进行。其间管理员的晋升锁定（{@code /sparkdlc forceAccompliceRole}、
     * {@code /sparkdlc forcePromotion}）会被拒绝：在本模式下由玩家自己的选择决定。
     */
    public static boolean isRoundInProgress(MinecraftServer server) {
        for (ServerWorld world : server.getWorlds()) {
            GameWorldComponent game = GameWorldComponent.KEY.get(world);
            if (isSelfSelectRound(game) && game.getGameStatus() != GameWorldComponent.GameStatus.INACTIVE) {
                return true;
            }
        }
        return false;
    }

    /**
     * Called at the head of every {@code GameFunctions.initializeGame}; returns whether this start attempt is held.
     * The opening's clock moves once per server tick, whatever the number of attempts in it: in the tick the opening
     * begins, the map workflow's dispatch and the match copy's own tick both attempt the start.
     * 在每次 {@code GameFunctions.initializeGame} 开头调用；返回本次开局尝试是否被按住。无论一刻内有多少次尝试，开局阶段的计时
     * 每个服务器刻只走一次：在开局阶段开始的那一刻，地图流程的分发与比赛副本自己的 tick 都会尝试开局。
     */
    public static boolean holdStart(ServerWorld world) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!isSelfSelectRound(game)) {
            return false;
        }
        MinecraftServer server = world.getServer();
        SelfSelectComponent board = board(server);
        SelfSelectOpening current = current(server);
        if (current == null) {
            return begin(world, game, board);
        }
        if (!world.getRegistryKey().equals(current.worldKey)) {
            // A second self-select round elsewhere waits for this opening to finish.
            // 其他维度的第二个自选局等待本次开局阶段结束。
            return true;
        }
        int now = server.getTicks();
        if (board.phase() == Phase.READY) {
            current.lastHoldTick = now;
            return false;
        }
        if (current.lastHoldTick == now) {
            // A second attempt in the same tick: held, and the clock already moved (or was set) in this tick.
            // 同一刻内的又一次尝试：照样按住，但计时在这一刻已经走过（或刚被设定）。
            return true;
        }
        current.lastHoldTick = now;
        holdInPlace(world, current.anchors);
        int ticksLeft = board.ticksLeft() - 1;
        if (ticksLeft <= 0) {
            // The opening is over: this very attempt runs the real start, which deals the final roles.
            // 开局阶段结束：就在这一次尝试中运行真正的开局，由它发放最终身份。
            publish(board, current, Phase.READY, 0);
            SelfSelectComms.close(server);
            return false;
        }
        if (ticksLeft == SelfSelectComponent.READ_TICKS) {
            // The draw reads the picks themselves, so one made since the last tick counts although it was never sent.
            // 抽签读取的是选择本身，因此上一刻之后才做出的选择虽然从未发出，同样算数。
            SelfSelectDraw.settle(current, world, game, new Random(world.getRandom().nextLong()));
            publish(board, current, Phase.READING, ticksLeft);
            return true;
        }
        countDown(board, current, ticksLeft);
        return true;
    }

    /**
     * The whole board to everyone: a phase change (the deal, the draw, the end) or a change of the participants.
     * Never held back, and it carries every pick, so no pick is left to send.
     * 把整块告示板发给所有人：阶段变化（发牌、抽签、结束）或参与者变化。从不延后；它带着全部选择，因此不再有待发的选择。
     */
    private static void publish(SelfSelectComponent board, SelfSelectOpening current, Phase phase, int ticksLeft) {
        board.publish(phase, ticksLeft, current.views());
        current.picksSent();
    }

    /**
     * One tick of the countdown, and the picks made since the last one, sent once whatever their number: to their
     * audience only ({@link SelfSelectOpening#takePickAudience}), or inside the countdown's own sync in the one tick
     * of a second that goes to everyone anyway.
     * 倒计时的一刻，以及自上一刻以来做出的选择：无论有多少次都只发送一次，且只发给其受众
     * （{@link SelfSelectOpening#takePickAudience}）；若恰逢每秒发给所有人的那一刻，则并入倒计时自己的那次同步。
     */
    private static void countDown(SelfSelectComponent board, SelfSelectOpening current, int ticksLeft) {
        Set<UUID> audience = current.takePickAudience();
        boolean toEveryone = ticksLeft % 20 == 0;
        if (audience.isEmpty()) {
            board.countDownTo(ticksLeft, toEveryone);
        } else if (toEveryone) {
            board.publish(board.phase(), ticksLeft, current.views());
        } else {
            board.countDownTo(ticksLeft, false);
            board.publishTo(current.views(), audience);
        }
    }

    private static boolean begin(ServerWorld world, GameWorldComponent game, SelfSelectComponent board) {
        MinecraftServer server = world.getServer();
        List<ServerPlayerEntity> players = GameFunctionsAccessor.sparkdlc$getReadyPlayerList(world);
        if (players.isEmpty()) {
            return false;
        }
        SelfSelectOpening dealt = SelfSelectDraw.preview(world, game, players);
        if (dealt.seats.isEmpty()) {
            // The draw dealt nobody: nothing to show, start as a classic round would.
            // 抽取没有给任何人发身份：无可展示，像经典局一样开局。
            return false;
        }
        open(world, dealt);
        return true;
    }

    /**
     * Starts the opening: the silence and the faction channels, and the board with every participant's view.
     * 开始开局阶段：沉默与阵营频道，以及载有每名参与者视图的告示板。
     */
    static void open(ServerWorld world, SelfSelectOpening dealt) {
        MinecraftServer server = world.getServer();
        dealt.lastHoldTick = server.getTicks();
        opening = dealt;
        openingServer = server;
        Map<Seat, Set<UUID>> talkGroups = new LinkedHashMap<>();
        dealt.seats.forEach((player, seat) -> {
            if (seat.talks()) {
                talkGroups.computeIfAbsent(seat, ignored -> new LinkedHashSet<>()).add(player);
            }
        });
        // The numbered killers are a signal group only: emotes, no text line and no voice.
        // 有编号的杀手只是信号分组：只有表情，没有文字频道，也没有语音。
        SelfSelectComms.open(server, List.copyOf(dealt.seats.keySet()), talkGroups, dealt.killerNumbers);
        publish(board(server), dealt, Phase.CHOOSING, SelfSelectComponent.TOTAL_TICKS);
    }

    /**
     * A pick from a client: taken only while picks are open, from a player who picks, for an index of that group's
     * offered list. The last pick counts, and it counts at once. A pick equal to the one already held is dropped, so
     * repeating it costs nothing; a new one is sent to the picker and the picker's faction seat (the Witch faction,
     * Team Jiahao, or the killers, whose numbered roster shows what each number wants), and to nobody else. It is sent with the next held tick, not here ({@link #countDown}): a client alternating between
     * two roles would otherwise have every view rebuilt and its whole faction synced for each packet it sends.
     * 来自客户端的一次选择：仅在选择开放期间接受，且玩家是自选者、下标落在该分组提供的名单之内。以最后一次选择为准，且立即生效。
     * 与已持有的选择相同的选择会被丢弃，因此重复发送没有任何代价；新的选择只发给选择者本人及其阵营分组（魔女阵营、嘉豪阵营，或杀手——
     * 其编号名单显示每个编号想选什么），不发给其他任何人。它随下一个被按住的刻发出，而不是在这里（{@link #countDown}）：否则在两个身份之间来回切换的客户端，每发一个包都会让
     * 服务端重建全部视图并同步其整个阵营。
     */
    static void choose(ServerPlayerEntity player, int index) {
        MinecraftServer server = player.getServer();
        SelfSelectOpening current = server == null ? null : current(server);
        if (current == null) {
            return;
        }
        SelfSelectComponent board = board(server);
        UUID uuid = player.getUuid();
        Seat seat = current.seats.get(uuid);
        SelfSelectOpening.Group group = seat == null ? null : current.groups.get(seat);
        if (board.phase() != Phase.CHOOSING || board.showingFaction() || group == null || !current.picks(uuid)
                || index < 0 || index >= group.offered().size()) {
            return;
        }
        current.pick(uuid, index);
    }

    /**
     * An emote from a client (owner 2026-12-14): taken while the opening is on screen (picks open or the final roles
     * being read), for an emote of the vocabulary.
     * {@code option} names a role of the sender's own offer and only {@link SelfSelectEmote#LET_ME_PICK} may carry
     * one ("请让我选<身份>！"): on that emote an index outside the sender's offer drops the whole packet (a member who
     * keeps the dealt role has no offer, so can only send it with no role), on any other emote the index is ignored.
     * The role, not the index, is what is relayed. Who may send (the members of the three faction seats, never a
     * viewer), who it reaches and how often one sender may send is {@link SelfSelectComms#onEmote}'s part.
     * 来自客户端的一个表情（所有者 2026-12-14）：仅在开局阶段展示期间（选择开放中或正在阅读最终身份）接受，表情须在词汇表内。{@code option} 点名发送者自己可选名单中的一个身份，只有
     * {@link SelfSelectEmote#LET_ME_PICK} 可以携带（“请让我选<身份>！”）：对该表情，下标不在发送者的可选名单内时整个包被丢弃
     * （保留发到身份的成员没有可选名单，因此只能不点名地发送）；对其他表情，下标被忽略。转发的是身份而不是下标。谁可以发送（三个阵营分组的
     * 成员，旁观者永远不行）、它能到达谁、同一发送者多久能发一次，由 {@link SelfSelectComms#onEmote} 负责。
     */
    static void emote(ServerPlayerEntity player, int emoteId, int option) {
        MinecraftServer server = player.getServer();
        SelfSelectOpening current = server == null ? null : current(server);
        SelfSelectEmote emote = SelfSelectEmote.byId(emoteId);
        if (current == null || emote == null || !board(server).showingSheet()) {
            return;
        }
        Optional<Identifier> role = Optional.empty();
        if (emote.namesRole() && option != SelfSelectEmoteC2SPayload.NO_OPTION) {
            Role named = current.offered(player.getUuid(), option);
            if (named == null) {
                return;
            }
            role = Optional.of(named.identifier());
        }
        SelfSelectComms.onEmote(player, emote, role);
    }

    /**
     * A player left the server during the opening. The communication rules forget them first
     * ({@link SelfSelectComms#forget}), then the opening does ({@link SelfSelectOpening#forget}), and the others'
     * rosters are brought up to date. If they come back before the opening ends they are an outsider: no view, no
     * silence, no faction chat or voice. The opening goes on for everybody else; when too few are left for the mode,
     * Wathe or the map workflow stops attempting the start and the opening is dropped as abandoned.
     * 一名玩家在开局阶段离开了服务器。交流规则先忘掉他（{@link SelfSelectComms#forget}），随后开局阶段忘掉他
     * （{@link SelfSelectOpening#forget}），并更新其他人的名单。若他在开局阶段结束前回来，就是局外人：没有视图、不被沉默、也没有
     * 阵营聊天或语音。开局阶段对其余所有人照常进行；剩下的人数不足以开局时，Wathe 或地图流程会停止尝试开局，开局阶段随即作为
     * 被放弃的阶段被丢弃。
     */
    static void left(MinecraftServer server, UUID player) {
        SelfSelectComms.forget(player);
        SelfSelectOpening current = current(server);
        if (current == null || !current.seats.containsKey(player)) {
            return;
        }
        current.forget(player);
        SelfSelectComponent board = board(server);
        if (board.isOpen()) {
            publish(board, current, board.phase(), board.ticksLeft());
        }
    }

    /**
     * Deals every participant's final role, right after Wathe's forced roles: a viewer the role the preview dealt, a
     * picker the role they picked or drew; a witch whose role is reached by promotion starts as the Bewitched with the
     * promotion locked to that role (the lock is written here, before the finish-initialize step arms the pending
     * locks; locks an admin set before the round are dropped). A role an admin forced meanwhile wins: that player
     * keeps it, the role the opening had for them is free again, and whoever holds a role the forced one takes,
     * excludes or switches off draws again ({@link SelfSelectDraw#reconcile}); the Conscience compensation and the
     * pairings are not planned again for an admin's edit during the opening. A player who joined during the opening
     * is dealt by the draw as usual. Ends the opening and hands its trait plan to the trait step of this same start,
     * which fits the traits of anyone whose role is no longer the one they were checked for.
     * 紧接 Wathe 的强制身份之后发放每名参与者的最终身份：观看者为预览发到的身份，自选者为选到或抽到的身份；身份需要晋升才能得到的
     * 魔女以魔化使开局，晋升锁定为该身份（锁定在此写入，早于初始化完成步骤启用待生效锁定；开局前由管理员设置的锁定被丢弃）。管理员
     * 在此期间强制的身份优先：该玩家保留它，开局阶段原本为他确定的身份重新变为可得；自己的身份被强制身份拿走、与之互斥或因之不能
     * 出现的人重新抽取（{@link SelfSelectDraw#reconcile}）；善良补偿与配对不会因管理员在开局阶段的改动而重新规划。开局阶段中加入
     * 的玩家照常由抽取发牌。随后结束开局阶段，并把词条方案交给同一次开局的词条步骤，由它为身份已不同于校验时身份的玩家重新校验词条。
     */
    public static void dealFinalRoles(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players) {
        if (DrawPreview.isPreviewing() || !isSelfSelectRound(game)) {
            return;
        }
        MinecraftServer server = world.getServer();
        SelfSelectOpening current = current(server);
        SelfSelectComponent board = board(server);
        if (current == null || board.phase() != Phase.READY || !world.getRegistryKey().equals(current.worldKey)) {
            return;
        }
        WitchWorldComponent witchWorld = WitchWorldComponent.KEY.get(server.getOverworld());
        witchWorld.clearPendingForcedAccompliceRoles();
        // Whatever the role map holds before the opening deals anything was put there by an admin: the opening's
        // roles are weighed against it first.
        // 在开局阶段发放任何身份之前，身份表里已有的身份都是管理员放进去的：先把开局阶段的身份与之对照。
        SelfSelectDraw.reconcile(current, game, players, new Random(world.getRandom().nextLong()));
        for (ServerPlayerEntity player : players) {
            UUID uuid = player.getUuid();
            if (current.startRole(uuid) == null || game.hasAnyRole(player)) {
                continue;
            }
            game.addRole(player, current.startRole(uuid));
            Role finalRole = current.finalRole(uuid);
            if (current.startsAsBewitched(uuid, finalRole)) {
                witchWorld.setPendingForcedAccompliceRole(uuid, finalRole.identifier());
            }
        }
        SelfSelectOpening.Group killers = current.groups.get(Seat.KILLER);
        pinnedKillerOffer = killers == null ? null
                : new KillerOffer(killers.offered(), current.worldKey, server.getTicks());
        pinnedTraits = current.traits;
        pinnedWorld = current.worldKey;
        pinnedTick = server.getTicks();
        opening = null;
        openingServer = null;
        board.clear();
    }

    /**
     * Owner: "卧底开局知道杀手阵营能选的所有身份". Called when the role draw of the real start has dealt everyone and
     * every role is final: each Undercover of the round is told what the killers were offered, one chat line, so the
     * list outlives the opening screen. That includes an Undercover an admin forced during the opening, who was shown
     * nothing.
     * 所有者：“卧底开局知道杀手阵营能选的所有身份”。在真正开局的身份抽取结束、所有身份都已确定时调用：把杀手可选的身份用一行聊天
     * 消息告知本局的每一名卧底，让这份名单在开局界面关闭后仍可查看。其中包括在开局阶段才被管理员强制指定、因而什么都没看到的卧底。
     */
    public static void tellUndercovers(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players) {
        KillerOffer pinned = pinnedKillerOffer;
        if (DrawPreview.isPreviewing() || pinned == null) {
            return;
        }
        boolean sameTick = world.getServer().getTicks() == pinned.tick();
        if (sameTick && !world.getRegistryKey().equals(pinned.world())) {
            // Another world's start in the tick of the deal: the list waits for its own start.
            // 发牌的同一刻里另一个世界的开局：名单留给它自己的开局。
            return;
        }
        // Told once; a list whose start never got this far is dropped by the next start that does.
        // 只告知一次；开局没能走到这一步的名单，由下一次走到这里的开局丢弃。
        pinnedKillerOffer = null;
        if (!sameTick) {
            return;
        }
        List<Role> offer = pinned.roles();
        MutableText roles = Text.empty();
        for (int i = 0; i < offer.size(); i++) {
            if (i > 0) {
                roles.append(Text.translatable("message.sparkdlc.self_select.undercover_killer_options.separator"));
            }
            roles.append(Text.translatable(RoleDisplayTextRules.roleTranslationKey(offer.get(i))));
        }
        Text line = Text.translatable("message.sparkdlc.self_select.undercover_killer_options", roles);
        for (ServerPlayerEntity player : players) {
            if (game.getRole(player) == Noellesroles.UNDERCOVER) {
                player.sendMessage(line, false);
            }
        }
    }

    /**
     * The trait step of the round start asks whether this start has a plan made ahead: the plan of the opening whose
     * roles {@link #dealFinalRoles} dealt a moment ago in this same start, once; null for every other start.
     * 开局的词条步骤询问本次开局是否有提前制定的方案：即 {@link #dealFinalRoles} 在同一次开局中刚发完身份的那次开局阶段的方案，
     * 只给一次；其他任何开局都返回 null。
     */
    public static @Nullable PlannedRoundTraits takePinnedTraits(ServerWorld world) {
        PlannedRoundTraits plan = pinnedTraits;
        if (plan == null) {
            return null;
        }
        boolean sameTick = world.getServer().getTicks() == pinnedTick;
        boolean mine = sameTick && world.getRegistryKey().equals(pinnedWorld);
        if (sameTick && !mine) {
            // Another world's start in the tick of the deal: the plan waits for its own start.
            // 发牌的同一刻里另一个世界的开局：方案留给它自己的开局。
            return null;
        }
        // Taken once; a plan whose start never reached the trait step is dropped by the next start that asks.
        // 只取一次；开局未能到达词条步骤的方案，由下一次询问的开局丢弃。
        pinnedTraits = null;
        pinnedWorld = null;
        return mine ? plan : null;
    }

    /**
     * Keeps every participant where the preview found them, so the ready list Wathe reads at the real start is the one
     * the roles were dealt to.
     * 让每名参与者留在预览时的位置，使 Wathe 真正开局时读取的就绪名单就是发牌时的那一份。
     */
    private static void holdInPlace(ServerWorld world, Map<UUID, Vec3d> anchors) {
        for (ServerPlayerEntity player : world.getPlayers()) {
            Vec3d anchor = anchors.get(player.getUuid());
            if (anchor != null && player.getPos().squaredDistanceTo(anchor) > 0.01D) {
                player.requestTeleport(anchor.x, anchor.y, anchor.z);
                player.setVelocity(Vec3d.ZERO);
                player.velocityModified = true;
            }
        }
    }

    /**
     * An opening whose start Wathe no longer attempts (the round was stopped or reset, the world unloaded) is dropped:
     * the board closes on every client, the silence ends and nothing is dealt. Nothing has to be given back: the plan
     * took no pending trait lock from anybody.
     * Wathe 不再尝试开局的开局阶段（对局被停止或重置、世界被卸载）会被丢弃：所有客户端的告示板关闭，沉默结束，不发放任何东西。
     * 没有需要归还的东西：方案没有从任何人身上取走待生效词条锁定。
     */
    static void dropAbandonedOpening(MinecraftServer server) {
        SelfSelectOpening current = current(server);
        if (current == null || server.getTicks() - current.lastHoldTick <= 1) {
            return;
        }
        opening = null;
        openingServer = null;
        SelfSelectComms.close(server);
        board(server).clear();
    }

    /** The running opening of this server, null when none runs. / 该服务器上正在进行的开局阶段；没有时为 null。 */
    static @Nullable SelfSelectOpening current(MinecraftServer server) {
        if (opening != null && openingServer != server) {
            // Left behind by a server that is gone. / 由已经不存在的服务器遗留。
            forget();
        }
        return opening;
    }

    private static void forget() {
        opening = null;
        openingServer = null;
        pinnedTraits = null;
        pinnedWorld = null;
        pinnedKillerOffer = null;
    }

    static SelfSelectComponent board(MinecraftServer server) {
        return SelfSelectComponent.KEY.get(server.getScoreboard());
    }

    /** An anchor is lost on disconnect, even if the player rejoins. / 断线时移除锚点，即使重连也不恢复。 */
    public static boolean holdsPlayer(GameWorldComponent game, ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        SelfSelectOpening current = current(world.getServer());
        return isSelfSelectRound(game) && current != null && world.getRegistryKey().equals(current.worldKey)
                && board(world.getServer()).isOpen() && current.anchors.containsKey(player.getUuid());
    }
}
