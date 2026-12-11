/*
 * Derived from StarRailExpress PriestHeavenManager and PriestEventHandler at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.priest;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedService;
import dev.caecorthus.sparkdlc.round.clock.RoundClockHolds;
import dev.caecorthus.sparkdlc.round.end.RoundEndClaims;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.event.CheckWinCondition;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The Priest's sequence 「天堂制造」 (StarRailExpress {@code PriestHeavenManager}), server-authoritative. One sequence per
 * server at a time and at most one per round, kept here in a {@link Session}; every client follows it through
 * {@link PriestHeavenStateS2CPacket}.
 *
 * <p><b>Phases.</b> TRANSFORMED (the conversion, {@link PriestConversion}; the Priest types the fifteen lines, the
 * server checks each one in order) → CHANTING ({@link PriestRules#CHANT_TICKS}) → ACCELERATING
 * ({@link PriestRules#ACCEL_TICKS}; the round clock is driven to zero along {@link PriestRules#clockAt}) → FINALE
 * ({@link PriestRules#FINALE_TICKS} at zero) → the round ends as a PASSENGERS win. In TRANSFORMED and CHANTING the
 * sequence is cancelled for good when the Priest dies, leaves, or stops being the Priest; from ACCELERATING on nothing
 * stops it.</p>
 *
 * <p><b>The round's end.</b> Before ACCELERATING every existing mechanic keeps its priority: the sequence only vetoes,
 * at the one place Wathe announces a winner ({@code RoundEndClaims#registerVeto}), a final result that is neither
 * PASSENGERS nor TIME; those two end the round normally, and the sequence ends with the round. From ACCELERATING on
 * the sequence owns the end ({@code RoundEndClaims#registerOwner}): its {@code CheckWinCondition} listener, in the
 * phase {@link #WIN_PHASE} ordered before every other one, blocks every result until the finale is over and then
 * allows PASSENGERS; no Final Moment starts or times out meanwhile, and neither a pending Last Stand nor a Final
 * Moment Loose End vetoes that end.</p>
 *
 * <p><b>The freeze.</b> During ACCELERATING and FINALE every living participant is held where it stands through the
 * time stop's server seams ({@code TimeStops#registerHoldRule}: movement and actions refused), without a time stop:
 * the world keeps ticking, nothing is greyed, voice works. The round clock skips its natural tick on both sides
 * ({@code RoundClockHolds}) and the server writes it every tick, so a clock write by anything else lasts one tick.
 * World day time is never touched (Wathe's maps reset it every tick): the fast-forward of the sky is the client's
 * drawing of {@code accelElapsed}.</p>
 *
 * 神父的流程「天堂制造」（StarRailExpress {@code PriestHeavenManager}），服务端权威。每台服务器同一时间只有一个流程，每局至多
 * 一次，以 {@link Session} 保存在这里；每个客户端通过 {@link PriestHeavenStateS2CPacket} 跟随它。
 *
 * <p><b>阶段。</b>已转变（转变见 {@link PriestConversion}；神父打出十五句台词，服务端按顺序逐句校验）→ 咏诵
 * （{@link PriestRules#CHANT_TICKS}）→ 加速（{@link PriestRules#ACCEL_TICKS}；对局时钟按 {@link PriestRules#clockAt} 被推到零）
 * → 终章（时钟为零，持续 {@link PriestRules#FINALE_TICKS}）→ 对局以乘客胜利结束。已转变与咏诵阶段中，神父死亡、离开或不再是神父
 * 都会让流程永久取消；自加速起没有任何东西能阻止它。</p>
 *
 * <p><b>对局的结束。</b>加速之前，所有既有机制保持优先：流程只在 Wathe 宣布胜者的唯一位置（{@code RoundEndClaims#registerVeto}）
 * 否决既非乘客胜利也非时间耗尽的最终结果；这两种结果照常结束对局，流程随对局一同结束。自加速起流程接管结束
 * （{@code RoundEndClaims#registerOwner}）：它的 {@code CheckWinCondition} 监听器位于排在所有其他阶段之前的 {@link #WIN_PHASE}，
 * 在终章结束前拦下一切结果，之后放行乘客胜利；期间不会开始终局时刻、终局时刻也不会超时结算，背水一战的待复活与终局亡命徒都不
 * 否决这次结束。</p>
 *
 * <p><b>定身。</b>加速与终章期间，每名存活参与者都通过时停的服务端接缝被定在原地（{@code TimeStops#registerHoldRule}：拒绝移动
 * 与行动），但并没有时停：世界照常 tick，没有灰色滤镜，语音正常。对局时钟在两端跳过自然 tick（{@code RoundClockHolds}），由
 * 服务端每 tick 写入，因此其他任何对时钟的写入只能维持一 tick。世界的昼夜时间从不被改动（Wathe 的地图每 tick 都会重置它）：
 * 天空的快进由客户端依据 {@code accelElapsed} 绘制。</p>
 */
public final class PriestHeavenService {
    /**
     * {@code CheckWinCondition} phase of the sequence, ordered before {@link DualFacedService#WIN_PHASE} (which is
     * before every other role phase) and before the default phase: the first listener asked.
     * 流程的 {@code CheckWinCondition} 阶段，排在 {@link DualFacedService#WIN_PHASE}（它先于其他所有职业阶段）与默认阶段之前：
     * 第一个被询问的监听器。
     */
    public static final Identifier WIN_PHASE = SparkDLC.id("priest_heaven_win");

    public static final String TRANSFORM_TITLE_KEY = "message.sparkdlc.priest.transform.title";
    public static final String TRANSFORM_SUBTITLE_KEY = "message.sparkdlc.priest.transform.subtitle";
    /**
     * The two broadcast lines are not sent: every client draws them as a banner at the top of the screen when the
     * state packet carries the matching cue ({@code CUE_TRANSFORM}, {@code CUE_ACCEL}), as StarRailExpress's top
     * broadcast does. Nothing of the sequence is written to the chat.
     * 两条播报不由服务端发送：状态包带有对应提示（{@code CUE_TRANSFORM}、{@code CUE_ACCEL}）时，每个客户端在屏幕顶部以横幅绘制它们，
     * 与 StarRailExpress 的顶部播报一致。流程不向聊天栏写入任何内容。
     */
    public static final String TRANSFORM_BROADCAST_KEY = "message.sparkdlc.priest.transform.broadcast";
    public static final String CHANT_NOT_READY_KEY = "message.sparkdlc.priest.chant.not_ready";
    public static final String CHANT_MISMATCH_KEY = "message.sparkdlc.priest.chant.mismatch";
    public static final String CHANT_NEXT_KEY = "message.sparkdlc.priest.chant.next";
    public static final String CHANT_STARTED_TITLE_KEY = "message.sparkdlc.priest.chant.started.title";
    public static final String CHANT_STARTED_SUBTITLE_KEY = "message.sparkdlc.priest.chant.started.subtitle";
    public static final String ACCEL_TITLE_KEY = "message.sparkdlc.priest.accel.title";
    public static final String ACCEL_SUBTITLE_KEY = "message.sparkdlc.priest.accel.subtitle";
    /** Drawn by the client, like {@link #TRANSFORM_BROADCAST_KEY}. / 与 {@link #TRANSFORM_BROADCAST_KEY} 一样由客户端绘制。 */
    public static final String ACCEL_BROADCAST_KEY = "message.sparkdlc.priest.accel.broadcast";
    public static final String FINALE_TITLE_KEY = "message.sparkdlc.priest.finale.title";
    public static final String FINALE_SUBTITLE_KEY = "message.sparkdlc.priest.finale.subtitle";

    /** The running sequence; server thread (read from the Netty thread only as a null check). / 进行中的流程；服务端线程。 */
    private static volatile @Nullable Session session;
    /** A round gets one sequence: set by the conversion, cleared when the round is over. / 每局只有一次流程。 */
    private static volatile boolean usedThisRound;
    private static boolean registered;

    /** One running sequence. / 一次进行中的流程。 */
    static final class Session {
        final MinecraftServer server;
        final RegistryKey<World> world;
        final UUID priest;
        PriestHeavenPhase phase = PriestHeavenPhase.TRANSFORMED;
        int chantRemain;
        int accelElapsed;
        int accelStartTime;
        int finaleRemain;
        int visualTime;
        /** The finale is over: the round ends at the next win check. / 终章已结束：下一次胜负判定时对局结束。 */
        boolean ended;
        boolean endingCueSent;

        Session(ServerWorld world, UUID priest) {
            this.server = world.getServer();
            this.world = world.getRegistryKey();
            this.priest = priest;
        }
    }

    private PriestHeavenService() {
    }

    /**
     * Start-up: the payloads, the tick, the win rule and the three core hooks, the round and connection lifecycles.
     * 启动：数据包、tick、胜负规则与三个核心钩子，以及对局与连接的生命周期。
     */
    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        PayloadTypeRegistry.playC2S().register(SubmitPriestChantC2SPacket.ID, SubmitPriestChantC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(PriestHeavenStateS2CPacket.ID, PriestHeavenStateS2CPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SubmitPriestChantC2SPacket.ID,
                (payload, context) -> submitLyric(context.player(), payload.text()));
        PriestReplay.register();

        ServerTickEvents.END_WORLD_TICK.register(PriestHeavenService::tick);
        CheckWinCondition.EVENT.addPhaseOrdering(WIN_PHASE, DualFacedService.WIN_PHASE);
        CheckWinCondition.EVENT.addPhaseOrdering(WIN_PHASE, Event.DEFAULT_PHASE);
        CheckWinCondition.EVENT.register(WIN_PHASE, PriestHeavenService::checkWin);
        RoundEndClaims.registerOwner(PriestHeavenService::ownsRoundEnd);
        RoundEndClaims.registerVeto(PriestHeavenService::vetoesRoundEnd);
        RoundClockHolds.register(PriestHeavenView::holdsRoundClock);
        TimeStops.registerHoldRule(PriestHeavenView::holdsStill);

        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> reset(world.getServer(), true));
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> reset(world.getServer(), true));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> reset(server, false));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            Session running = session;
            if (running != null && running.server == server) {
                send(handler.player, stateOf(running, PriestHeavenStateS2CPacket.CUE_NONE));
            }
        });
        // The Priest leaves: a stoppable sequence is over (no second chance); a later phase runs on without it.
        // 神父离开：可中止的流程就此结束（没有第二次机会）；之后的阶段在没有他的情况下继续。
        ServerDisconnectCleanup.register((player, server) -> {
            Session running = session;
            if (running != null && running.server == server && running.priest.equals(player.getUuid())
                    && running.phase.stoppable()) {
                cancel(running);
            }
        });
    }

    // ---- Views / 读取 ----

    /** Server: the phase of the sequence running in {@code world}; IDLE when none. / 服务端：该世界进行中流程的阶段。 */
    public static PriestHeavenPhase phase(@Nullable World world) {
        Session running = session;
        return running != null && world != null && running.world.equals(world.getRegistryKey())
                && running.server == world.getServer() ? running.phase : PriestHeavenPhase.IDLE;
    }

    /** Whether {@code player} is the Priest of the running sequence. / 该玩家是否为进行中流程的神父。 */
    public static boolean isSequencePriest(@Nullable ServerPlayerEntity player) {
        Session running = session;
        return running != null && player != null && running.priest.equals(player.getUuid());
    }

    /** No sequence runs and this round has had none. / 没有流程在进行，且本局尚未有过流程。 */
    static boolean canStartSequence(ServerWorld world) {
        return session == null && !usedThisRound;
    }

    private static @Nullable Session sessionIn(ServerWorld world) {
        Session running = session;
        return running != null && running.server == world.getServer()
                && running.world.equals(world.getRegistryKey()) ? running : null;
    }

    // ---- Start / 开始 ----

    /**
     * The conversion happened: the sequence begins in TRANSFORMED and everyone is told. Called by
     * {@link PriestConversion} only. / 转变已发生：流程从“已转变”开始并通知所有人。只由 {@link PriestConversion} 调用。
     */
    static void begin(ServerWorld world, ServerPlayerEntity priest) {
        Session started = new Session(world, priest.getUuid());
        started.visualTime = GameTimeComponent.KEY.get(world).getTime();
        session = started;
        usedThisRound = true;
        PriestComponent.KEY.get(priest).clear();
        Text title = Text.translatable(TRANSFORM_TITLE_KEY).formatted(Formatting.GOLD, Formatting.BOLD);
        Text subtitle = Text.translatable(TRANSFORM_SUBTITLE_KEY).formatted(Formatting.YELLOW);
        for (ServerPlayerEntity player : world.getPlayers()) {
            showTitle(player, title, subtitle, 10, 80, 20);
        }
        // The cue also puts the broadcast banner on every screen. / 该提示同时让每个屏幕显示播报横幅。
        broadcast(world, started, PriestHeavenStateS2CPacket.CUE_TRANSFORM);
    }

    // ---- Chant / 咏诵 ----

    /**
     * One typed line from a client. Only the sequence's own living Priest, in TRANSFORMED, may chant; the line must be
     * the next one ({@link PriestLyrics#matches}). A wrong line is refused with a hint and changes nothing; the last
     * line starts the chanting. Runs on the server thread (the receiver hands over to it).
     * 客户端打出的一句台词。只有流程自己的存活神父、在“已转变”阶段才能咏诵；台词必须是下一句（{@link PriestLyrics#matches}）。
     * 打错会被拒绝并给出提示，不改变任何状态；最后一句开始咏诵。在服务端线程执行（接收器转交给它）。
     */
    public static void submitLyric(@Nullable ServerPlayerEntity player, @Nullable String text) {
        if (player == null || text == null) {
            return;
        }
        MinecraftServer server = player.getServer();
        if (server != null && !server.isOnThread()) {
            server.execute(() -> submitLyric(player, text));
            return;
        }
        Session running = session;
        if (running == null || running.phase != PriestHeavenPhase.TRANSFORMED
                || !running.priest.equals(player.getUuid())
                || !running.world.equals(player.getWorld().getRegistryKey())
                || !isLivingPriest(player)) {
            player.sendMessage(Text.translatable(CHANT_NOT_READY_KEY).formatted(Formatting.RED), true);
            return;
        }
        PriestComponent state = PriestComponent.KEY.get(player);
        int index = state.lyricIndex();
        if (text.length() > PriestRules.MAX_CHANT_TEXT_LENGTH || !PriestLyrics.matches(index, text)) {
            player.sendMessage(Text.translatable(CHANT_MISMATCH_KEY).formatted(Formatting.RED), true);
            return;
        }
        state.setLyricIndex(index + 1);
        ServerWorld world = player.getServerWorld();
        if (index + 1 >= PriestLyrics.COUNT) {
            startChanting(world, running, player);
        } else {
            player.sendMessage(Text.translatable(CHANT_NEXT_KEY, String.valueOf(index + 2),
                    String.valueOf(PriestLyrics.COUNT)).formatted(Formatting.GOLD), true);
        }
        // The cue is the line just typed (0..14), after the chanting cue for the last one, as upstream.
        // 提示为刚打出的那一句（0..14）；最后一句时排在咏诵提示之后，与上游一致。
        broadcast(world, running, index);
    }

    private static void startChanting(ServerWorld world, Session running, ServerPlayerEntity priest) {
        running.phase = PriestHeavenPhase.CHANTING;
        running.chantRemain = PriestRules.CHANT_TICKS;
        PriestComponent.KEY.get(priest).setAutoSprint(false);
        Text title = Text.translatable(CHANT_STARTED_TITLE_KEY).formatted(Formatting.WHITE, Formatting.BOLD);
        Text subtitle = Text.translatable(CHANT_STARTED_SUBTITLE_KEY).formatted(Formatting.YELLOW);
        for (ServerPlayerEntity player : world.getPlayers()) {
            showTitle(player, title, subtitle, 5, 50, 15);
        }
        broadcast(world, running, PriestHeavenStateS2CPacket.CUE_CHANTING);
    }

    // ---- Tick / 每刻 ----

    /**
     * End of every world tick. Without a sequence: the once-per-second conversion check of an ACTIVE round. With one:
     * advance it in its own world while the round is ACTIVE; a round that is no longer running takes it away.
     * 每个世界 tick 结束时。没有流程：进行中对局每秒一次的转变检查。有流程：对局进行中时在其所在世界推进它；对局不再运行时清除它。
     */
    static void tick(ServerWorld world) {
        Session running = session;
        if (running == null) {
            if (world.getTime() % PriestRules.CONVERSION_CHECK_INTERVAL != PriestRules.CONVERSION_CHECK_OFFSET) {
                return;
            }
            if (!usedThisRound) {
                PriestConversion.tryConvert(world);
            } else if (world == world.getServer().getOverworld()
                    && !GameWorldComponent.KEY.get(world).isRunning()) {
                // A round that ended without Wathe's finish events (a restored world) still frees the next one.
                // 未经 Wathe 结束事件而结束的对局（被还原的世界）同样为下一局解除限制。
                usedThisRound = false;
            }
            return;
        }
        if (running.server != world.getServer() || !running.world.equals(world.getRegistryKey())) {
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!game.isRunning()) {
            reset(world.getServer(), true);
            return;
        }
        if (game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE) {
            advance(world, running);
        }
    }

    /** One tick of the sequence (StarRailExpress {@code tick}). / 流程的一 tick。 */
    static void advance(ServerWorld world, Session running) {
        if (cancelIfPriestGone(world, running)) {
            return;
        }
        switch (running.phase) {
            case CHANTING -> {
                running.chantRemain--;
                if (running.chantRemain <= 0) {
                    startAcceleration(world, running);
                } else if (running.chantRemain % 20 == 0) {
                    broadcast(world, running, PriestHeavenStateS2CPacket.CUE_NONE);
                }
            }
            case ACCELERATING -> {
                running.accelElapsed++;
                if (running.accelElapsed >= PriestRules.ACCEL_TICKS) {
                    startFinale(world, running);
                } else {
                    boolean sync = PriestRules.syncsOnAccelTick(running.accelElapsed);
                    writeClock(world, running, PriestRules.clockAt(running.accelStartTime, running.accelElapsed), sync);
                    if (sync) {
                        broadcast(world, running, PriestHeavenStateS2CPacket.CUE_NONE);
                    }
                }
            }
            case FINALE -> {
                // Anything that wrote the clock since the last tick is undone. / 撤销上一 tick 以来对时钟的任何写入。
                GameTimeComponent clock = GameTimeComponent.KEY.get(world);
                if (clock.time != 0) {
                    writeClock(world, running, 0, true);
                }
                if (!running.ended) {
                    running.finaleRemain--;
                    if (running.finaleRemain <= 0) {
                        running.ended = true;
                        broadcast(world, running, PriestHeavenStateS2CPacket.CUE_NONE);
                    } else if (running.finaleRemain % 10 == 0) {
                        broadcast(world, running, PriestHeavenStateS2CPacket.CUE_NONE);
                    }
                }
            }
            default -> {
            }
        }
    }

    private static void startAcceleration(ServerWorld world, Session running) {
        running.phase = PriestHeavenPhase.ACCELERATING;
        running.chantRemain = 0;
        running.accelElapsed = 0;
        GameTimeComponent clock = GameTimeComponent.KEY.get(world);
        running.accelStartTime = Math.max(0, clock.getTime());
        running.visualTime = running.accelStartTime;
        Text title = Text.translatable(ACCEL_TITLE_KEY).formatted(Formatting.LIGHT_PURPLE, Formatting.BOLD);
        Text subtitle = Text.translatable(ACCEL_SUBTITLE_KEY).formatted(Formatting.GOLD);
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (TimeStops.canAffect(player)) {
                // Held from this tick on: let go, wake up, stop (the time stop's own step). / 自本 tick 起被定住：松手、醒来、停下。
                TimeStops.holdStill(player);
                player.setSprinting(false);
            }
            showTitle(player, title, subtitle, 8, 70, 15);
        }
        PriestReplay.recordAccelerationStarted(world, world.getServer().getPlayerManager().getPlayer(running.priest));
        // The cue also puts the broadcast banner on every screen. / 该提示同时让每个屏幕显示播报横幅。
        broadcast(world, running, PriestHeavenStateS2CPacket.CUE_ACCEL);
    }

    private static void startFinale(ServerWorld world, Session running) {
        running.phase = PriestHeavenPhase.FINALE;
        running.accelElapsed = PriestRules.ACCEL_TICKS;
        running.finaleRemain = PriestRules.FINALE_TICKS;
        writeClock(world, running, 0, true);
        Text title = Text.translatable(FINALE_TITLE_KEY).formatted(Formatting.WHITE, Formatting.BOLD);
        Text subtitle = Text.translatable(FINALE_SUBTITLE_KEY).formatted(Formatting.AQUA);
        for (ServerPlayerEntity player : world.getPlayers()) {
            showTitle(player, title, subtitle, 10, 80, 20);
        }
        broadcast(world, running, PriestHeavenStateS2CPacket.CUE_FINALE);
    }

    /**
     * The field, not {@code setTime}: the natural tick is held on both sides, so the value is synced on the sequence's
     * own cadence only. / 写字段而非 {@code setTime}：两端的自然 tick 都已停住，因此只按流程自己的节奏同步该值。
     */
    private static void writeClock(ServerWorld world, Session running, int time, boolean sync) {
        GameTimeComponent clock = GameTimeComponent.KEY.get(world);
        clock.time = Math.max(0, time);
        running.visualTime = clock.time;
        if (sync) {
            clock.sync();
        }
    }

    // ---- Ends / 结束 ----

    /**
     * TRANSFORMED and CHANTING need a living Priest: dead, gone, in another world or no longer the Priest (a role
     * change, a Final Moment) cancels the sequence. True when it was cancelled.
     * “已转变”与“咏诵”阶段需要一名存活的神父：死亡、离开、身处其他世界或不再是神父（身份变化、终局时刻）都会取消流程。已取消时返回 true。
     */
    private static boolean cancelIfPriestGone(ServerWorld world, Session running) {
        if (!running.phase.stoppable()) {
            return false;
        }
        ServerPlayerEntity priest = world.getServer().getPlayerManager().getPlayer(running.priest);
        if (priest != null && priest.getWorld() == world && isLivingPriest(priest)) {
            return false;
        }
        cancel(running);
        return true;
    }

    private static boolean isLivingPriest(ServerPlayerEntity player) {
        return !player.isSpectator() && GameFunctions.isPlayerPlayingAndAlive(player)
                && PriestRules.isPriest(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }

    /** The sequence stops and the round goes on; the round gets no second one. / 流程中止，对局继续；本局不会再有第二次。 */
    private static void cancel(Session running) {
        if (session != running) {
            return;
        }
        session = null;
        ServerPlayerEntity priest = running.server.getPlayerManager().getPlayer(running.priest);
        if (priest != null) {
            PriestComponent.KEY.get(priest).clear();
        }
        ServerWorld world = running.server.getWorld(running.world);
        if (world != null) {
            for (ServerPlayerEntity player : world.getPlayers()) {
                send(player, PriestHeavenStateS2CPacket.IDLE);
            }
        }
    }

    /**
     * The round is over (finalize, initialize, server stop, a round that stopped running): no sequence, and the next
     * round may have one. / 对局已结束（收尾、初始化、停服、对局不再运行）：清除流程，下一局可以再有一次。
     */
    static void reset(@Nullable MinecraftServer server, boolean tellPlayers) {
        Session running = session;
        if (running != null && running.server != server) {
            return;
        }
        session = null;
        usedThisRound = false;
        if (running == null || !tellPlayers || server == null) {
            return;
        }
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            PriestComponent.KEY.get(player).clear();
            send(player, PriestHeavenStateS2CPacket.IDLE);
        }
    }

    // ---- The round's end / 对局的结束 ----

    private static boolean ownsRoundEnd(ServerWorld world) {
        return phase(world).cinematic();
    }

    /**
     * First listener of the win check. Before ACCELERATING it only refreshes the sequence (a Priest killed earlier in
     * this tick cancels it before anyone reads it) and answers nothing; from ACCELERATING on it is the only answer.
     * 胜负判定的第一个监听器。加速之前它只刷新流程（本 tick 早些时候被杀的神父会在任何人读取之前取消流程），不作答；自加速起它是
     * 唯一的答案。
     */
    private static @Nullable CheckWinCondition.WinResult checkWin(ServerWorld world, GameWorldComponent game,
                                                               GameFunctions.WinStatus currentStatus) {
        Session running = sessionIn(world);
        if (running == null || cancelIfPriestGone(world, running) || !running.phase.cinematic()) {
            return null;
        }
        if (!running.ended) {
            return CheckWinCondition.WinResult.block();
        }
        if (!running.endingCueSent) {
            running.endingCueSent = true;
            broadcast(world, running, PriestHeavenStateS2CPacket.CUE_ENDING);
        }
        return CheckWinCondition.WinResult.allow(GameFunctions.WinStatus.PASSENGERS);
    }

    /**
     * Asked with the final result Wathe is about to announce. PASSENGERS and TIME always pass (the sequence, if any,
     * ends with the round). Anything else is vetoed while a stoppable sequence runs, and, when none has run yet, at the
     * very moment the conversion's census is met (StarRailExpress: the conversion happens instead of that ending).
     * 以 Wathe 即将宣布的最终结果询问。乘客胜利与时间耗尽始终放行（若有流程，它随对局结束）。其他结果在可中止的流程进行期间被否决；
     * 尚未有过流程时，若此刻恰好满足转变的人数条件，也被否决（StarRailExpress：以转变取代那次结束）。
     */
    private static boolean vetoesRoundEnd(ServerWorld world, GameWorldComponent game, GameFunctions.WinStatus status) {
        if (status == GameFunctions.WinStatus.PASSENGERS || status == GameFunctions.WinStatus.TIME
                || status == GameFunctions.WinStatus.NONE) {
            return false;
        }
        Session running = sessionIn(world);
        if (running == null) {
            return session == null && PriestConversion.tryConvert(world);
        }
        return running.phase.stoppable() && !cancelIfPriestGone(world, running);
    }

    // ---- Packets and titles / 数据包与标题 ----

    /** The state packet of a session with a cue. / 某个会话带提示的状态包。 */
    static PriestHeavenStateS2CPacket stateOf(Session running, int cue) {
        ServerPlayerEntity priest = running.server.getPlayerManager().getPlayer(running.priest);
        int lyricIndex = priest == null ? 0 : PriestComponent.KEY.get(priest).lyricIndex();
        return new PriestHeavenStateS2CPacket(running.phase.ordinal(), lyricIndex, Math.max(0, running.chantRemain),
                running.accelElapsed, running.visualTime, cue);
    }

    /** Server: the current state of the sequence in {@code world} without a cue. / 服务端：该世界流程的当前状态（无提示）。 */
    public static PriestHeavenStateS2CPacket currentState(ServerWorld world) {
        Session running = sessionIn(world);
        return running == null ? PriestHeavenStateS2CPacket.IDLE
                : stateOf(running, PriestHeavenStateS2CPacket.CUE_NONE);
    }

    private static void broadcast(ServerWorld world, Session running, int cue) {
        PriestHeavenStateS2CPacket packet = stateOf(running, cue);
        for (ServerPlayerEntity player : world.getPlayers()) {
            send(player, packet);
        }
    }

    private static void send(ServerPlayerEntity player, PriestHeavenStateS2CPacket packet) {
        if (ServerPlayNetworking.canSend(player, PriestHeavenStateS2CPacket.ID)) {
            ServerPlayNetworking.send(player, packet);
        }
    }

    /** StarRailExpress's own title timings, per title. / 各标题使用 StarRailExpress 自己的时长。 */
    private static void showTitle(ServerPlayerEntity player, Text title, Text subtitle, int fadeIn, int stay,
                                  int fadeOut) {
        if (player.networkHandler == null) {
            return;
        }
        player.networkHandler.sendPacket(new TitleFadeS2CPacket(fadeIn, stay, fadeOut));
        player.networkHandler.sendPacket(new SubtitleS2CPacket(subtitle));
        player.networkHandler.sendPacket(new TitleS2CPacket(title));
    }
}
