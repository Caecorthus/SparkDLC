package dev.caecorthus.sparkdlc.role.neutral.koko;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveFrame;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveGame;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveGameKind;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveInput;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveOutcome;
import dev.caecorthus.sparkdlc.role.neutral.koko.net.KokoLiveCloseC2SPayload;
import dev.caecorthus.sparkdlc.role.neutral.koko.net.KokoLiveEndS2CPayload;
import dev.caecorthus.sparkdlc.role.neutral.koko.net.KokoLiveFrameS2CPayload;
import dev.caecorthus.sparkdlc.role.neutral.koko.net.KokoLiveInputC2SPayload;
import dev.caecorthus.sparkdlc.role.neutral.koko.net.KokoLiveOpenS2CPayload;
import dev.caecorthus.sparkdlc.role.AbilityLocks;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.jetbrains.annotations.Nullable;

/**
 * Server side of Koko's live stream: one session per streamer, run on the server's own minigame simulation
 * ({@link KokoLiveGame}); her client only shows frames and sends keys.
 * <ul>
 *   <li>Start ({@link #tryGoLive}, from {@code sparkdlc:use_koko_stream}, the tablet's LIVE button or her ability
 *   key): {@link KokoRules#streamVerdict}, then 60 mana, then a uniformly random game kind, hard when she is cheered
 *   (the mark is consumed), and {@code koko_live_open} to her. A client that cannot receive the open packet is refused
 *   before anything is spent.</li>
 *   <li>Input ({@code koko_live_input}): only from the session's own streamer with the matching session id; the latest
 *   held mask is kept and pressed edges are ORed until the next tick applies them once.</li>
 *   <li>Every server tick: abort on death, a role change, a round that is not ACTIVE, a disconnect or a Taotie's
 *   swallow; otherwise apply the input, advance the game one server tick and send {@code koko_live_frame} to her and
 *   to every viewer (each living split-screen holder and every spectator).</li>
 *   <li>End: SUCCESS pays {@link KokoRules#trafficFor} for the holders alive at settlement, pays each of those holders
 *   {@link KokoRules#HOLDER_SUCCESS_COINS} coins (owner 2026-12-13) and opens her 15 s "see everyone" window; FAILURE
 *   pays the failure rate (no coins); CLOSED ({@code koko_live_close}) and ABORTED pay nothing. Every
 *   end starts the 30 s cooldown and sends {@code koko_live_end} to her and that tick's viewers, plus an action-bar
 *   line to her.</li>
 * </ul>
 * Sessions live in memory only and are dropped when the server stops; role assignment and Wathe's
 * {@code ResetPlayer} abort hers through {@code KokoStreamService.clear}.
 * 可可直播的服务端部分：每名主播一个会话，以服务端自己的小游戏模拟（{@link KokoLiveGame}）运行；她的客户端只显示画面并发送按键。
 * 开始（{@link #tryGoLive}，来自 {@code sparkdlc:use_koko_stream}，即平板 LIVE 按钮或技能键）：{@link KokoRules#streamVerdict}，
 * 然后扣 60 魔力，均匀随机选择小游戏，带应援标记时为困难（标记随之消耗），并向她发送 {@code koko_live_open}。无法接收开场
 * 数据包的客户端在扣除任何东西之前即被拒绝。输入（{@code koko_live_input}）：只接受会话本人且会话 id 匹配的数据包；保留最新
 * 的按住掩码，按下边沿按位或累积，到下一刻统一应用一次。每个服务端刻：死亡、换职业、回合不再是 ACTIVE、断线或被饕餮吞下时
 * 中断；否则应用输入、推进一个服务端刻，并把 {@code koko_live_frame} 发给她和每名观众（每名存活的小分屏持有者与每名旁观者）。
 * 结束：SUCCESS 按结算时存活的持有者人数支付 {@link KokoRules#trafficFor}，并给这些持有者每人
 * {@link KokoRules#HOLDER_SUCCESS_COINS} 金币（所有者 2026-12-13），打开她 15 秒的“看到所有人”窗口；FAILURE 按失败比例支付
 * （没有金币）；CLOSED（{@code koko_live_close}）与 ABORTED 没有流量。每次结束都开始 30 秒冷却，并向她与该刻的观众发送
 * {@code koko_live_end}，另给她一条动作栏提示。会话只存在于内存中，服务器停止时丢弃；身份分配与 Wathe 的
 * {@code ResetPlayer} 通过 {@code KokoStreamService.clear} 中断她的会话。
 */
public final class KokoLiveService {
    private static final Map<UUID, Session> SESSIONS = new LinkedHashMap<>();
    private static int lastSessionId;
    private static boolean registered;

    private KokoLiveService() {
    }

    /** One running stream. Server thread only. / 一场进行中的直播。只在服务端线程使用。 */
    private static final class Session {
        private final UUID streamer;
        private final int id;
        private final KokoLiveGame game;
        private int ticks;
        private int held;
        private int pressed;

        private Session(UUID streamer, int id, KokoLiveGame game) {
            this.streamer = streamer;
            this.id = id;
            this.game = game;
        }
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(KokoLiveService::tick);
        // The streamer leaves: nobody can play her game any more; viewers get the end packet. Her own connection is
        // closing, so she is not sent anything. execute() runs inline on the server thread and hops onto it otherwise.
        // 主播离开：没人能继续玩她的游戏；观众收到结束数据包。她自己的连接正在关闭，因此不再给她发送任何东西。execute() 在
        // 服务端线程上直接执行，否则切换到服务端线程。
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayerEntity player = handler.getPlayer();
            server.execute(() -> {
                Session session = SESSIONS.get(player.getUuid());
                if (session != null) {
                    finish(player, session, KokoLiveEndS2CPayload.RESULT_ABORTED, 0,
                            viewers(player.getServerWorld().getPlayers(), session.streamer), false);
                }
            });
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> SESSIONS.clear());
    }

    /** Whether {@code streamer} has a running session on this server. / {@code streamer} 在本服务器上是否有进行中的会话。 */
    public static boolean hasSession(UUID streamer) {
        return SESSIONS.containsKey(streamer);
    }

    /**
     * Called on the server thread for every go-live request. The payload policy guards already drop most refused
     * requests; this re-checks every gate against server state. A refused request changes nothing.
     * 每个开播请求都在服务端线程调用。数据包策略拦截已丢弃大多数被拒请求；此处按服务端状态重新检查每个门槛。被拒绝的请求不改变
     * 任何东西。
     */
    public static void tryGoLive(@Nullable ServerPlayerEntity player) {
        if (player == null) {
            return;
        }
        ServerWorld world = player.getServerWorld();
        long now = world.getTime();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        KokoComponent state = KokoComponent.KEY.get(player);
        WitchPlayerComponent mana = WitchPlayerComponent.KEY.get(player);
        KokoRules.StreamVerdict verdict = KokoRules.streamVerdict(
                KokoRules.isKoko(game.getRole(player)),
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(),
                AbilityLocks.isControlled(player),
                state.isLive() || SESSIONS.containsKey(player.getUuid()),
                state.cooldownRemaining(now) <= 0,
                GrandWitchFearService.isPlayerFeared(player),
                mana.hasManaSystem() && mana.getMana() >= KokoRules.STREAM_MANA);
        switch (verdict) {
            case USE -> {
                // Without the receiver her client could never play or close the game: refuse before spending.
                // 没有接收器时她的客户端既无法游玩也无法关闭游戏：在扣除之前拒绝。
                if (!ServerPlayNetworking.canSend(player, KokoLiveOpenS2CPayload.ID)) {
                    return;
                }
                // spendMana re-checks the balance; a false answer is the same refusal as NO_MANA.
                // spendMana 会再次核对余额；返回 false 与 NO_MANA 是同一种拒绝。
                if (mana.spendMana(KokoRules.STREAM_MANA)) {
                    start(player, state);
                } else {
                    tellNoMana(player);
                }
            }
            case NO_MANA -> tellNoMana(player);
            case FEARED -> GrandWitchFearService.sendSkillBlocked(player);
            case REFUSE -> {
            }
        }
    }

    private static void start(ServerPlayerEntity player, KokoComponent state) {
        boolean hard = state.cheered();
        KokoLiveGameKind[] kinds = KokoLiveGameKind.values();
        KokoLiveGameKind kind = kinds[player.getRandom().nextInt(kinds.length)];
        KokoLiveGame game = KokoLiveGame.create(kind, hard, player.getRandom().nextLong());
        int id = nextSessionId();
        SESSIONS.put(player.getUuid(), new Session(player.getUuid(), id, game));
        // Consumes the cheered mark. / 消耗应援标记。
        state.startLive(id);
        ServerPlayNetworking.send(player, new KokoLiveOpenS2CPayload(id, game.frame()));
        // Only she hears it: going live no longer exposes her. / 只有她听到：开播不再暴露她。
        player.playSoundToPlayer(SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 0.8F, 1.2F);
        KokoReplay.recordStreamStart(player, kind, hard);
    }

    private static int nextSessionId() {
        lastSessionId = lastSessionId >= Integer.MAX_VALUE - 1 ? 1 : lastSessionId + 1;
        return lastSessionId;
    }

    private static void tellNoMana(ServerPlayerEntity player) {
        player.sendMessage(Text.translatable("message.sparkdlc.koko.no_mana", KokoRules.STREAM_MANA)
                .formatted(Formatting.RED), true);
    }

    /**
     * {@code koko_live_input}, server thread: stores the keys of her own running session; anything else is ignored.
     * {@code koko_live_input}，服务端线程：只保存她自己进行中会话的按键；其余一律忽略。
     */
    static void onInput(ServerPlayerEntity player, KokoLiveInputC2SPayload payload) {
        Session session = SESSIONS.get(player.getUuid());
        if (session == null || session.id != payload.sessionId()) {
            return;
        }
        session.held = payload.held() & KokoLiveInput.ALL;
        session.pressed |= payload.pressed() & KokoLiveInput.ALL;
    }

    /** {@code koko_live_close}, server thread: ends her matching session as CLOSED. / 以 CLOSED 结束她匹配的会话。 */
    static void onClose(ServerPlayerEntity player, KokoLiveCloseC2SPayload payload) {
        Session session = SESSIONS.get(player.getUuid());
        if (session != null && session.id == payload.sessionId()) {
            finish(player, session, KokoLiveEndS2CPayload.RESULT_CLOSED, 0,
                    viewers(player.getServerWorld().getPlayers(), session.streamer), true);
        }
    }

    /**
     * Role assignment and {@code ResetPlayer} ({@code KokoStreamService.clear}): aborts her session, if any, before her
     * component is cleared.
     * 身份分配与 {@code ResetPlayer}（{@code KokoStreamService.clear}）：在清空她的组件之前中断她的会话（如有）。
     */
    static void abort(ServerPlayerEntity player) {
        Session session = SESSIONS.get(player.getUuid());
        if (session != null) {
            finish(player, session, KokoLiveEndS2CPayload.RESULT_ABORTED, 0,
                    viewers(player.getServerWorld().getPlayers(), session.streamer), true);
        }
    }

    private static void tick(MinecraftServer server) {
        if (SESSIONS.isEmpty()) {
            return;
        }
        for (Session session : List.copyOf(SESSIONS.values())) {
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(session.streamer);
            if (player == null) {
                // A backstop for a streamer gone without a disconnect event. / 主播未经断线事件就消失时的兜底。
                SESSIONS.remove(session.streamer);
                sendEnd(viewers(server.getPlayerManager().getPlayerList(), session.streamer), session,
                        KokoLiveEndS2CPayload.RESULT_ABORTED, 0);
                continue;
            }
            List<ServerPlayerEntity> viewers = viewers(player.getServerWorld().getPlayers(), session.streamer);
            if (!mayContinue(player, session)) {
                finish(player, session, KokoLiveEndS2CPayload.RESULT_ABORTED, 0, viewers, true);
                continue;
            }
            session.game.applyInput(session.held, session.pressed);
            session.pressed = 0;
            session.game.serverTick();
            session.ticks++;
            KokoLiveFrame frame = session.game.frame();
            KokoLiveFrameS2CPayload payload = new KokoLiveFrameS2CPayload(session.id, frame);
            send(player, payload);
            for (ServerPlayerEntity viewer : viewers) {
                send(viewer, payload);
            }
            KokoLiveOutcome outcome = session.game.outcome();
            if (outcome == KokoLiveOutcome.RUNNING && session.ticks >= KokoRules.STREAM_MAX_TICKS) {
                // Time is up: a failure (see KokoRules#STREAM_MAX_TICKS). / 时间到：按失败结算（见 STREAM_MAX_TICKS）。
                outcome = KokoLiveOutcome.FAILURE;
            }
            if (outcome != KokoLiveOutcome.RUNNING) {
                settle(player, session, outcome, viewers);
            }
        }
    }

    /**
     * Death, a role change, the round's end, a Taotie's swallow, or a component that no longer names this session.
     * 死亡、换职业、对局结束、被饕餮吞下，或组件已不再指向这个会话。
     */
    private static boolean mayContinue(ServerPlayerEntity player, Session session) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getServerWorld());
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(player)
                && KokoRules.isKoko(game.getRole(player))
                && !NoellesTaotieSeekerBridge.isSwallowed(player)
                // An alive spectator (pulled into a Rift Gate) cannot keep streaming, as she could not start one.
                // 存活的旁观者（被拉进裂隙门）不能继续直播，正如她不能在那里开播。
                && !player.isSpectator()
                && KokoComponent.KEY.get(player).liveSessionId() == session.id;
    }

    private static void settle(ServerPlayerEntity player, Session session, KokoLiveOutcome outcome,
                               List<ServerPlayerEntity> viewers) {
        ServerWorld world = player.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        List<ServerPlayerEntity> holders = KokoSplitScreenService.holders(world, game);
        int traffic = KokoRules.trafficFor(outcome, holders.size(), session.game.hard());
        KokoComponent state = KokoComponent.KEY.get(player);
        state.addTraffic(traffic);
        KokoSplitScreenService.payHolders(holders, KokoRules.holderCoinsFor(outcome));
        boolean success = outcome == KokoLiveOutcome.SUCCESS;
        if (success) {
            state.startInstinctAll(world.getTime());
        }
        finish(player, session, success ? KokoLiveEndS2CPayload.RESULT_SUCCESS : KokoLiveEndS2CPayload.RESULT_FAILURE,
                traffic, viewers, true);
        player.playSoundToPlayer(success ? SoundEvents.ENTITY_PLAYER_LEVELUP : SoundEvents.BLOCK_NOTE_BLOCK_BASS.value(),
                SoundCategory.PLAYERS, 0.8F, success ? 1.2F : 0.6F);
        KokoSpeedService.checkUnlock(player, state, game.getAllPlayers().size());
    }

    /**
     * Every end: drops the session, starts the 30 s cooldown, tells her and the viewers, and records the replay line.
     * 每次结束：移除会话、开始 30 秒冷却、通知她与观众，并记录回放。
     */
    private static void finish(ServerPlayerEntity player, Session session, byte result, int traffic,
                               List<ServerPlayerEntity> viewers, boolean tellStreamer) {
        SESSIONS.remove(session.streamer);
        KokoComponent.KEY.get(player).endLive(player.getServerWorld().getTime());
        List<ServerPlayerEntity> recipients = new ArrayList<>(viewers.size() + 1);
        if (tellStreamer) {
            recipients.add(player);
            player.sendMessage(resultLine(result, traffic), true);
        }
        recipients.addAll(viewers);
        sendEnd(recipients, session, result, traffic);
        KokoReplay.recordStreamEnd(player, result, traffic);
    }

    private static Text resultLine(byte result, int traffic) {
        return switch (result) {
            case KokoLiveEndS2CPayload.RESULT_SUCCESS ->
                    Text.translatable("message.sparkdlc.koko.live.success", traffic).withColor(KokoRules.COLOR);
            case KokoLiveEndS2CPayload.RESULT_FAILURE ->
                    Text.translatable("message.sparkdlc.koko.live.failure", traffic).formatted(Formatting.GOLD);
            case KokoLiveEndS2CPayload.RESULT_CLOSED ->
                    Text.translatable("message.sparkdlc.koko.live.closed").formatted(Formatting.GRAY);
            default -> Text.translatable("message.sparkdlc.koko.live.aborted").formatted(Formatting.RED);
        };
    }

    private static void sendEnd(List<ServerPlayerEntity> recipients, Session session, byte result, int traffic) {
        KokoLiveEndS2CPayload payload = new KokoLiveEndS2CPayload(session.id, result, traffic);
        for (ServerPlayerEntity recipient : recipients) {
            send(recipient, payload);
        }
    }

    /**
     * Who watches a stream besides the streamer: every living split-screen holder
     * ({@link KokoSplitScreenService#isHolder}) and every spectator that is not a living participant (a dead
     * participant or a spectator-mode player). Never the streamer herself.
     * 除主播外谁在观看直播：每名存活的小分屏持有者（{@link KokoSplitScreenService#isHolder}）与每名不是存活参与者的旁观者
     * （已死亡的参与者或旁观模式玩家）。从不包括主播本人。
     */
    private static List<ServerPlayerEntity> viewers(List<ServerPlayerEntity> candidates, UUID streamer) {
        List<ServerPlayerEntity> viewers = new ArrayList<>();
        for (ServerPlayerEntity candidate : candidates) {
            if (candidate.getUuid().equals(streamer)) {
                continue;
            }
            boolean spectator = candidate.isSpectator() && !GameFunctions.isPlayerPlayingAndAlive(candidate);
            if (spectator || KokoSplitScreenService.isHolder(candidate,
                    GameWorldComponent.KEY.get(candidate.getWorld()))) {
                viewers.add(candidate);
            }
        }
        return viewers;
    }

    private static void send(ServerPlayerEntity player, CustomPayload payload) {
        if (ServerPlayNetworking.canSend(player, payload.getId())) {
            ServerPlayNetworking.send(player, payload);
        }
    }
}
