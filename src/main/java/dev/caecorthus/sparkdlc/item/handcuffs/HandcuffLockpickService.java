package dev.caecorthus.sparkdlc.item.handcuffs;

import dev.caecorthus.sparkdlc.item.rope.RopeTargeting;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerCarry;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.random.Random;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server half of the lock-picking game a cuffed player plays to break their own Handcuffs (owner 2026-12-16). The
 * server owns the attempt: it draws the pins, keeps the clock and judges every click
 * ({@link HandcuffLockRules}); the wearer's screen only shows what the state packets say. Nothing here reads a role.
 * <p>One attempt per player. It is dropped, and answered {@code CLOSED}, the moment the wearer may no longer pick
 * ({@link #mayPick}); the payload policy lets the packet through in every state for that reason, because the screen
 * waits for an answer to each click and the same packet carries the give-up.
 * 被铐玩家为挣脱自己的手铐而玩的开锁小游戏的服务端部分（所有者 2026-12-16）。尝试由服务端掌管：抽取弹子、计时并裁决每次点击
 * （{@link HandcuffLockRules}）；佩戴者的界面只展示状态包的内容。这里从不读取职业。
 * <p>每名玩家同时只有一次尝试。佩戴者不再能撬锁的那一刻（{@link #mayPick}），尝试被丢弃并答复 {@code CLOSED}；数据包策略因此在
 * 任何状态下都放行该包：界面要等到每次点击的答复，而放弃也由同一个包传达。
 */
public final class HandcuffLockpickService {
    /** An attempt left open this long fails by itself: two minutes. / 一次尝试开着超过这个时长即自行失败：两分钟。 */
    public static final int MAX_ATTEMPT_TICKS = 120 * 20;
    /**
     * The running attempt's clock is sent this often, half a second: the screen counts client ticks, which run ahead
     * of a lagging server, and a click judged against a clock that drifted away from the shown pick is a strike.
     * 进行中尝试的时钟每隔这么久发送一次（半秒）：界面按客户端刻计数，服务端卡顿时会跑在前面，而对着已偏离所示拨片的时钟裁决的点击
     * 会算作失误。
     */
    public static final int CLOCK_SYNC_TICKS = 10;
    public static final String FAILED_KEY = "message.sparkdlc.handcuffs.pick_failed";
    public static final String CANNOT_PICK_KEY = "message.sparkdlc.handcuffs.cannot_pick";

    /** Server thread only. / 仅服务端线程。 */
    private static final Map<UUID, Attempt> ATTEMPTS = new HashMap<>();
    /** Server thread only: the last session number handed to each player, so a late click never fits a newer attempt. / 仅服务端线程：发给每名玩家的最后一个会话号，迟到的点击因此对不上更新的尝试。 */
    private static final Map<UUID, Integer> SESSIONS = new HashMap<>();
    private static boolean registered;

    private HandcuffLockpickService() {
    }

    /** One pin: the pick's speed and the notch. / 一个弹子：拨片速度与缺口。 */
    private record Pin(int speed, int target, int width) {
    }

    private static final class Attempt {
        private final int session;
        private final Pin[] pins;
        private int pin;
        private int strikes;
        private int elapsed;
        /** {@link #elapsed} at the last judged click; one click is judged per server tick. / 上一次被裁决的点击所在的 {@link #elapsed}；每个服务端刻只裁决一次点击。 */
        private int judgedAt = -1;

        private Attempt(int session, Pin[] pins) {
            this.session = session;
            this.pins = pins;
        }
    }

    /** Payload types, the receiver and the clock; called from {@code net.SparkDlcPackets}. / 数据包类型、接收器与计时；由 {@code net.SparkDlcPackets} 调用。 */
    public static synchronized void registerPayloads() {
        if (registered) {
            return;
        }
        registered = true;
        PayloadTypeRegistry.playC2S().register(HandcuffLockpickC2SPacket.ID, HandcuffLockpickC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(HandcuffLockpickS2CPacket.ID, HandcuffLockpickS2CPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(HandcuffLockpickC2SPacket.ID,
                (payload, context) -> receive(context.player(), payload));
        ServerTickEvents.END_SERVER_TICK.register(HandcuffLockpickService::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            ATTEMPTS.clear();
            SESSIONS.clear();
        });
    }

    /** Server thread: one packet of {@code player} about their own lock. / 服务端线程：{@code player} 关于自己那把锁的一个数据包。 */
    public static void receive(ServerPlayerEntity player, HandcuffLockpickC2SPacket packet) {
        switch (packet.action()) {
            case HandcuffLockpickC2SPacket.OPEN -> open(player);
            case HandcuffLockpickC2SPacket.PICK -> pick(player, packet.session(), packet.tick());
            case HandcuffLockpickC2SPacket.CLOSE -> giveUp(player, packet.session());
            default -> { }
        }
    }

    /**
     * Server only: a new pair went on. An attempt still running was on a pair taken off in this tick; it ends,
     * answered {@code CLOSED}.
     * 仅服务端：新的一副手铐戴上了。仍在进行的尝试针对的是本刻刚被取下的那副；它随之结束，答复 {@code CLOSED}。
     */
    static void closeFor(ServerPlayerEntity player) {
        Attempt attempt = ATTEMPTS.get(player.getUuid());
        if (attempt != null) {
            end(player, attempt, HandcuffLockpickS2CPacket.CLOSED, false);
        }
    }

    /**
     * The wearer gave up attempt {@code session}. A screen replaced by a newer attempt gives up its own, so a close
     * naming an older session leaves the running one alone.
     * 佩戴者放弃了第 {@code session} 次尝试。被更新的尝试替换的界面放弃的是它自己那次，因此指明旧会话的关闭不影响正在进行的那次。
     */
    private static void giveUp(ServerPlayerEntity player, int session) {
        Attempt attempt = ATTEMPTS.get(player.getUuid());
        if (attempt != null && attempt.session == session) {
            ATTEMPTS.remove(player.getUuid());
        }
    }

    /**
     * Whether {@code player} may work on the lock now: cuffed, playing and alive, and not held, hidden or controlled
     * by anything (the Taser's stun list, the Rope's control list, a time stop, a partygoer's carry). Cuffed hands
     * are no obstacle; that is the point.
     * {@code player} 此刻能否撬锁：被铐、参与对局且存活，并且没有被任何东西定住、隐藏或控制（电击枪的眩晕清单、绳索的受控清单、
     * 时停、派对客的搬运）。被铐住的双手不构成阻碍，这正是它的用处。
     */
    public static boolean mayPick(ServerPlayerEntity player) {
        return Handcuffs.isCuffed(player)
                && GameFunctions.isPlayerPlayingAndAlive(player)
                && !player.isSpectator()
                && !ControlExpertStun.isStunned(player)
                && !RopeTargeting.isControlled(player)
                && !TimeStops.isFrozen(player)
                && !PartygoerCarry.isCarried(player);
    }

    /** A new attempt, replacing a running one. / 开始一次新尝试，替换正在进行的那次。 */
    private static void open(ServerPlayerEntity player) {
        ATTEMPTS.remove(player.getUuid());
        if (!mayPick(player)) {
            if (Handcuffs.isCuffed(player)) {
                player.sendMessage(Text.translatable(CANNOT_PICK_KEY), true);
            }
            return;
        }
        int session = SESSIONS.merge(player.getUuid(), 1, Integer::sum);
        Attempt attempt = new Attempt(session, drawPins(player.getServerWorld().getRandom()));
        ATTEMPTS.put(player.getUuid(), attempt);
        send(player, attempt, HandcuffLockpickS2CPacket.PLAYING, false);
    }

    private static Pin[] drawPins(Random random) {
        Pin[] pins = new Pin[HandcuffLockRules.PINS];
        for (int i = 0; i < pins.length; i++) {
            pins[i] = new Pin(
                    random.nextBetween(HandcuffLockRules.MIN_SPEED, HandcuffLockRules.MAX_SPEED),
                    random.nextBetween(HandcuffLockRules.MIN_TARGET, HandcuffLockRules.MAX_TARGET),
                    random.nextBetween(HandcuffLockRules.MIN_WIDTH, HandcuffLockRules.MAX_WIDTH));
        }
        return pins;
    }

    /**
     * One click. It must name the running attempt, and only the first click of a server tick is judged; a later one
     * in the same tick is answered with the state unchanged, so the screen, which waits for an answer to each click,
     * never waits for good. The click is judged where the wearer's screen showed the pick, within the allowed lag
     * ({@link HandcuffLockRules#judgedTick}).
     * 一次点击。它必须指明正在进行的那次尝试，且每个服务端刻只裁决第一次点击；同一刻里之后的点击以不变的状态作答，因此等待每次点击
     * 答复的界面不会永远等下去。点击按佩戴者界面所示的拨片位置裁决，但不超过允许的延迟（{@link HandcuffLockRules#judgedTick}）。
     */
    private static void pick(ServerPlayerEntity player, int session, int claimedTick) {
        Attempt attempt = ATTEMPTS.get(player.getUuid());
        if (attempt == null || attempt.session != session) {
            return;
        }
        if (!mayPick(player)) {
            end(player, attempt, HandcuffLockpickS2CPacket.CLOSED, false);
            return;
        }
        if (attempt.judgedAt == attempt.elapsed) {
            send(player, attempt, HandcuffLockpickS2CPacket.PLAYING, false);
            return;
        }
        attempt.judgedAt = attempt.elapsed;
        Pin pin = attempt.pins[attempt.pin];
        int position = HandcuffLockRules.position(
                HandcuffLockRules.judgedTick(claimedTick, attempt.elapsed), pin.speed());
        if (!HandcuffLockRules.sets(position, pin.target(), pin.width())) {
            attempt.strikes++;
            if (attempt.strikes >= HandcuffLockRules.MAX_STRIKES) {
                end(player, attempt, HandcuffLockpickS2CPacket.FAILED, false);
                player.sendMessage(Text.translatable(FAILED_KEY), true);
            } else {
                send(player, attempt, HandcuffLockpickS2CPacket.PLAYING, false);
            }
            return;
        }
        attempt.strikes = 0;
        if (attempt.pin + 1 < attempt.pins.length) {
            attempt.pin++;
            send(player, attempt, HandcuffLockpickS2CPacket.PLAYING, true);
            return;
        }
        end(player, attempt, HandcuffLockpickS2CPacket.SOLVED, true);
        HandcuffsService.breakCuffs(player);
    }

    /**
     * END_SERVER_TICK: the attempts' clocks, sent every {@link #CLOCK_SYNC_TICKS}.
     * 服务端刻末：各次尝试的计时，每 {@link #CLOCK_SYNC_TICKS} 刻发送一次。
     */
    public static void tick(MinecraftServer server) {
        if (ATTEMPTS.isEmpty()) {
            return;
        }
        for (Map.Entry<UUID, Attempt> entry : List.copyOf(ATTEMPTS.entrySet())) {
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(entry.getKey());
            Attempt attempt = entry.getValue();
            if (player == null) {
                ATTEMPTS.remove(entry.getKey());
            } else if (!mayPick(player)) {
                end(player, attempt, HandcuffLockpickS2CPacket.CLOSED, false);
            } else if (++attempt.elapsed > MAX_ATTEMPT_TICKS) {
                end(player, attempt, HandcuffLockpickS2CPacket.FAILED, false);
                player.sendMessage(Text.translatable(FAILED_KEY), true);
            } else if (attempt.elapsed % CLOCK_SYNC_TICKS == 0) {
                send(player, attempt, HandcuffLockpickS2CPacket.CLOCK, false);
            }
        }
    }

    private static void end(ServerPlayerEntity player, Attempt attempt, byte status, boolean lastPickSet) {
        ATTEMPTS.remove(player.getUuid());
        send(player, attempt, status, lastPickSet);
    }

    private static void send(ServerPlayerEntity player, Attempt attempt, byte status, boolean lastPickSet) {
        Pin pin = attempt.pins[attempt.pin];
        ServerPlayNetworking.send(player, new HandcuffLockpickS2CPacket(attempt.session, status, attempt.pin,
                attempt.strikes, attempt.elapsed, pin.speed(), pin.target(), pin.width(), lastPickSet));
    }
}
