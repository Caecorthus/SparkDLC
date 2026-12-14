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
 * Flow, counted in held start attempts like dual select: the first attempt runs the preview draw and the trait plan
 * ({@link SelfSelectDraw#preview}) and opens the board; picks are open for {@link SelfSelectComponent#CHOOSE_TICKS},
 * then the lottery settles them ({@link SelfSelectDraw#settle}) and everyone reads their final role and traits for
 * {@link SelfSelectComponent#READ_TICKS}; then the start runs once, as in a classic round, except that every
 * participant's role is dealt right after Wathe's forced roles ({@link #dealFinalRoles}) and the traits are the ones
 * shown ({@link #takePinnedTraits}). Every start step therefore sees only the final role, and nothing is taken back.
 * 流程（与双选一样按被按住的开局尝试计数）：第一次尝试运行预览抽取与词条规划（{@link SelfSelectDraw#preview}）并打开告示板；
 * 选择开放 {@link SelfSelectComponent#CHOOSE_TICKS} 刻，随后抽签决定结果（{@link SelfSelectDraw#settle}），所有人阅读自己的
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

    private SelfSelectService() {
    }

    public static void register() {
        mode = WatheGameModes.registerGameMode(MODE_ID, new SelfSelectGameMode(MODE_ID));
        PayloadTypeRegistry.playC2S().register(SelfSelectChoiceC2SPayload.ID, SelfSelectChoiceC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(SelfSelectChatC2SPayload.ID, SelfSelectChatC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(SelfSelectChatS2CPayload.ID, SelfSelectChatS2CPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SelfSelectChoiceC2SPayload.ID, (payload, context) ->
                choose(context.player(), payload.index()));
        ServerPlayNetworking.registerGlobalReceiver(SelfSelectChatC2SPayload.ID, (payload, context) ->
                SelfSelectComms.onChat(context.player(), payload.text()));
        ServerTickEvents.END_SERVER_TICK.register(SelfSelectService::dropAbandonedOpening);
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
     * 在每次 {@code GameFunctions.initializeGame} 开头调用；返回本次开局尝试是否被按住。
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
        current.lastHoldTick = server.getTicks();
        if (board.phase() == Phase.READY) {
            return false;
        }
        holdInPlace(world, current.anchors);
        int ticksLeft = board.ticksLeft() - 1;
        if (ticksLeft <= 0) {
            // The opening is over: this very attempt runs the real start, which deals the final roles.
            // 开局阶段结束：就在这一次尝试中运行真正的开局，由它发放最终身份。
            board.publish(Phase.READY, 0, current.views());
            SelfSelectComms.close(server);
            return false;
        }
        if (ticksLeft == SelfSelectComponent.READ_TICKS) {
            SelfSelectDraw.settle(current, world, game, new Random(world.getRandom().nextLong()));
            board.publish(Phase.READING, ticksLeft, current.views());
            return true;
        }
        board.countDownTo(ticksLeft, ticksLeft % 20 == 0);
        return true;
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
            dealt.traits.giveBackConsumedLocks(server);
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
        SelfSelectComms.open(server, List.copyOf(dealt.seats.keySet()), talkGroups);
        board(server).publish(Phase.CHOOSING, SelfSelectComponent.TOTAL_TICKS, dealt.views());
    }

    /**
     * A pick from a client: taken only while picks are open, from a player whose seat picks, for an index of that
     * group's offered list. The last pick counts; the group sees it at once.
     * 来自客户端的一次选择：仅在选择开放期间接受，且玩家所在分组可以自选、下标落在该分组提供的名单之内。以最后一次选择为准；
     * 本分组立即看到。
     */
    static void choose(ServerPlayerEntity player, int index) {
        MinecraftServer server = player.getServer();
        SelfSelectOpening current = server == null ? null : current(server);
        if (current == null) {
            return;
        }
        SelfSelectComponent board = board(server);
        Seat seat = current.seats.get(player.getUuid());
        SelfSelectOpening.Group group = seat == null ? null : current.groups.get(seat);
        if (board.phase() != Phase.CHOOSING || group == null || !seat.picks()
                || index < 0 || index >= group.offered().size()) {
            return;
        }
        current.picks.put(player.getUuid(), index);
        board.publish(Phase.CHOOSING, board.ticksLeft(), current.views());
    }

    /**
     * Deals every participant's final role, right after Wathe's forced roles: a viewer the role the preview dealt, a
     * picker the role they picked or drew; a witch whose role is reached by promotion starts as the Bewitched with the
     * promotion locked to that role (the lock is written here, before the finish-initialize step arms the pending
     * locks; locks an admin set before the round are dropped). A role an admin forced meanwhile wins; a player who
     * joined during the opening is dealt by the draw as usual. Ends the opening and hands its trait plan to the trait
     * step of this same start.
     * 紧接 Wathe 的强制身份之后发放每名参与者的最终身份：观看者为预览发到的身份，自选者为选到或抽到的身份；身份需要晋升才能得到的
     * 魔女以魔化使开局，晋升锁定为该身份（锁定在此写入，早于初始化完成步骤启用待生效锁定；开局前由管理员设置的锁定被丢弃）。管理员
     * 在此期间强制的身份优先；开局阶段中加入的玩家照常由抽取发牌。随后结束开局阶段，并把词条方案交给同一次开局的词条步骤。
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
        for (ServerPlayerEntity player : players) {
            UUID uuid = player.getUuid();
            Role start = current.startRole(uuid);
            if (start == null || game.hasAnyRole(player)) {
                continue;
            }
            game.addRole(player, start);
            Role finalRole = current.finalRole(uuid);
            if (current.startsAsBewitched(uuid, finalRole)) {
                witchWorld.setPendingForcedAccompliceRole(uuid, finalRole.identifier());
            }
            if (start == Noellesroles.UNDERCOVER) {
                tellUndercover(player, current);
            }
        }
        pinnedTraits = current.traits;
        pinnedWorld = current.worldKey;
        pinnedTick = server.getTicks();
        opening = null;
        openingServer = null;
        board.clear();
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
     * Owner: "卧底开局知道杀手阵营能选的所有身份": one chat line at the start, so the list outlives the opening screen.
     * 所有者：“卧底开局知道杀手阵营能选的所有身份”：开局时发一行聊天消息，让这份名单在开局界面关闭后仍可查看。
     */
    private static void tellUndercover(ServerPlayerEntity player, SelfSelectOpening current) {
        SelfSelectOpening.Group killers = current.groups.get(Seat.KILLER);
        if (killers == null || killers.offered().isEmpty()) {
            return;
        }
        MutableText roles = Text.empty();
        for (int i = 0; i < killers.offered().size(); i++) {
            if (i > 0) {
                roles.append(Text.translatable("message.sparkdlc.self_select.undercover_killer_options.separator"));
            }
            roles.append(Text.translatable(RoleDisplayTextRules.roleTranslationKey(killers.offered().get(i))));
        }
        player.sendMessage(Text.translatable("message.sparkdlc.self_select.undercover_killer_options", roles), false);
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
     * the board closes on every client, the silence ends, nothing is dealt, and the pending trait locks the plan
     * consumed go back to their players.
     * Wathe 不再尝试开局的开局阶段（对局被停止或重置、世界被卸载）会被丢弃：所有客户端的告示板关闭，沉默结束，不发放任何东西，
     * 方案消耗掉的待生效词条锁定归还给各自的玩家。
     */
    static void dropAbandonedOpening(MinecraftServer server) {
        SelfSelectOpening current = current(server);
        if (current == null || server.getTicks() - current.lastHoldTick <= 1) {
            return;
        }
        opening = null;
        openingServer = null;
        SelfSelectComms.close(server);
        current.traits.giveBackConsumedLocks(server);
        board(server).clear();
    }

    private static @Nullable SelfSelectOpening current(MinecraftServer server) {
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
    }

    /** The server's view of the running opening, for the comms and the tests of this package. / 服务端所见的进行中的开局阶段，供本包的交流部分与测试使用。 */
    static @Nullable SelfSelectOpening opening(MinecraftServer server) {
        return current(server);
    }

    static SelfSelectComponent board(MinecraftServer server) {
        return SelfSelectComponent.KEY.get(server.getScoreboard());
    }
}
