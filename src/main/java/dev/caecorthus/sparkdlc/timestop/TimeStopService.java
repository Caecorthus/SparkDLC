/*
 * Derived from StarRailExpress TimeStopEffect at commit 398b503c46e278a11b310343c47264121cebacea (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.timestop;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.event.InteractionLockGuards;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.caecorthus.sparkdlc.timestop.net.TimeStopSyncS2CPayload;
import dev.caecorthus.sparkdlc.util.MomentTitle;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerTickManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The time stop ("The World"), adapted from StarRailExpress' {@code TimeStopEffect} and its end-of-stop tick. One stop
 * at a time per server, held here as a {@link Session}; {@link TimeStops} is its contract.
 *
 * <p><b>The world.</b> Like StarRailExpress, the stop freezes the server's {@link ServerTickManager}: non-player
 * entities (thrown knives, grenades, projectiles, bodies), block entities, scheduled block ticks and the day cycle
 * stand still and resume afterwards, and vanilla sends the frozen state to every client. Players keep ticking (vanilla
 * never skips them), so movers act normally and the frozen are held by {@link #isFrozen} gates instead. The manager's
 * state before the stop is remembered and put back at the end: an admin's {@code /tick freeze} from before survives
 * (an admin {@code /tick freeze} typed during the stop cannot be told apart from the stop's own and is lifted with
 * it).</p>
 *
 * <p><b>The round clock.</b> Wathe's {@code GameTimeComponent} is a world component; Cardinal Components ticks world
 * components at the end of every world tick whether or not the tick manager is frozen, so without help the round
 * clock would keep running through the stop. StarRailExpress added the stop's length to the clock up front; here the
 * clock is held still instead, one tick at a time ({@link #holdRoundClock}, before the worlds tick), so the stop costs
 * the round no time and the clock never jumps. The clients hold their copy still the same way (the client half of this
 * feature), and the clock is synced once at the end so every client agrees again.</p>
 *
 * <p><b>Ends.</b> At the end of its length, when the round is no longer ACTIVE (a win, an admin stop, a reset), when
 * the owner leaves or is no longer a living participant, at Wathe's round finalize and initialize, and at server stop.
 * Every end puts the tick manager back, syncs the clock and tells every client.</p>
 *
 * 时停（「The World」），改编自 StarRailExpress 的 {@code TimeStopEffect} 及其结束时停的 tick。每台服务器同一时间只有一次时停，
 * 以 {@link Session} 保存在这里；{@link TimeStops} 是它的契约。
 *
 * <p><b>世界。</b>与 StarRailExpress 一样，时停冻结服务器的 {@link ServerTickManager}：非玩家实体（飞刀、手雷、弹射物、尸体）、
 * 方块实体、计划方块刻与昼夜循环都静止，结束后恢复，原版会把冻结状态发给每个客户端。玩家照常 tick（原版从不跳过玩家），因此
 * 可行动者正常行动，被冻结者改由 {@link #isFrozen} 闸门拦住。时停前管理器的状态会被记住并在结束时恢复：时停前管理员执行的
 * {@code /tick freeze} 得以保留（时停期间输入的 {@code /tick freeze} 无法与时停自身的冻结区分，会随时停一起解除）。</p>
 *
 * <p><b>对局时钟。</b>Wathe 的 {@code GameTimeComponent} 是世界组件；Cardinal Components 在每次世界 tick 结束时都会 tick 世界组件，
 * 无论 tick 管理器是否冻结，因此若不处理，对局时钟会在时停中继续走。StarRailExpress 在开始时把时停时长加到时钟上；这里改为逐刻
 * 让时钟停住（{@link #holdRoundClock}，在各世界 tick 之前），时停不消耗对局时间，时钟也不会跳变。客户端以同样方式让自己的副本
 * 停住（本功能的客户端部分），结束时再同步一次时钟，使所有客户端重新一致。</p>
 *
 * <p><b>结束。</b>时长用完时；对局不再是 ACTIVE 时（胜负已分、管理员停止、重置）；发起者离开或不再是存活参与者时；Wathe 的
 * 对局收尾与初始化时；服务器停止时。每种结束都会恢复 tick 管理器、同步时钟并通知每个客户端。</p>
 */
public final class TimeStopService {
    /**
     * Interaction-lock phase of the frozen (item use, block use, entity use, attacks), ordered before the default
     * phase like the stuns' phases. / 被冻结者的交互锁阶段（使用物品、方块、实体与攻击），与各定身阶段一样排在默认阶段之前。
     */
    public static final Identifier LOCK_PHASE = SparkDLC.id("time_stop");
    private static final List<TimeStops.MoverRule> MOVER_RULES = new CopyOnWriteArrayList<>();
    /**
     * Rules of other features that hold a player still the way a stop does, without a stop ({@link TimeStops
     * #registerHoldRule}). / 其他功能登记的规则：像时停那样让玩家停住，但并不发起时停（{@link TimeStops#registerHoldRule}）。
     */
    private static final List<java.util.function.Predicate<ServerPlayerEntity>> HOLD_RULES =
            new CopyOnWriteArrayList<>();
    private static volatile @Nullable Session session;
    private static boolean registered;

    /**
     * One running time stop. / 一次进行中的时停。
     *
     * @param server              the server it runs on / 所在服务器
     * @param world               the owner's world, whose round and clock it follows / 发起者所在世界，时停跟随其对局与时钟
     * @param owner               the player who stopped time / 停止时间的玩家
     * @param movers              who moves; {@link #revokeMovement} removes from it, {@link #grantMovement} adds to it
     *                            / 可行动者；{@link #revokeMovement} 从中移除，{@link #grantMovement} 向其中添加
     * @param totalTicks          the stop's length / 时停总时长
     * @param tickManagerWasFrozen the tick manager's frozen state before the stop / 时停前 tick 管理器是否已冻结
     */
    private record Session(MinecraftServer server, RegistryKey<World> world, UUID owner, Set<UUID> movers,
                           int totalTicks, int[] remaining, boolean tickManagerWasFrozen) {
        int remainingTicks() {
            return remaining[0];
        }
    }

    private TimeStopService() {
    }

    /**
     * Start-up: the sounds, the tick, round, join, disconnect and stop listeners, and the interaction lock.
     * 启动：声音、tick、对局、加入、断线与停服监听器，以及交互锁。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        SparkDlcSounds.registerTimeStopSounds();
        ServerTickEvents.START_SERVER_TICK.register(TimeStopService::holdRoundClock);
        ServerTickEvents.END_SERVER_TICK.register(TimeStopService::tick);
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> endOn(world.getServer()));
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> endOn(world.getServer()));
        ServerLifecycleEvents.SERVER_STOPPING.register(TimeStopService::endQuietly);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            Session running = session;
            if (running != null && running.server() == server) {
                send(handler.player, syncOf(running));
            }
        });
        ServerDisconnectCleanup.register((player, server) -> {
            Session running = session;
            if (running != null && running.server() == server && running.owner().equals(player.getUuid())) {
                end(running, true);
            }
        });
        // The five vanilla interaction callbacks refuse a frozen player, before every other listener; a mover or a
        // player outside the stop always gets PASS. Server-authoritative (a client player is never frozen here; its
        // own keys are already released by the client half).
        // 五个原版交互回调拒绝被冻结的玩家，先于其他所有监听器；可行动者与时停之外的玩家始终得到 PASS。服务端权威（客户端玩家
        // 在这里永远不算被冻结；其按键已由客户端部分松开）。
        // The same lock also refuses a player a registered hold rule holds (isHeld).
        // 同一把锁也拒绝被已登记的定身规则定住的玩家（isHeld）。
        InteractionLockGuards.register(LOCK_PHASE, TimeStopService::isHeldServerPlayer,
                InteractionLockGuards.BareHandBlockUse.REFUSED);
    }

    // ---- Contract / 契约 ----

    /** See {@link TimeStops#registerMoverRule}. / 见 {@link TimeStops#registerMoverRule}。 */
    public static void registerMoverRule(TimeStops.MoverRule rule) {
        MOVER_RULES.add(java.util.Objects.requireNonNull(rule, "rule"));
    }

    /** See {@link TimeStops#start}. / 见 {@link TimeStops#start}。 */
    public static boolean start(ServerPlayerEntity owner, int ticks, Text title) {
        return start(owner, ticks, title, () -> {});
    }

    public static boolean start(ServerPlayerEntity owner, int ticks, Text title, Runnable spend) {
        MinecraftServer server = owner.getServer();
        if (server == null || session != null || ticks <= 0 || !TimeStopRules.isAffected(owner)) {
            return false;
        }
        ServerWorld world = owner.getServerWorld();
        if (GameWorldComponent.KEY.get(world).getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            return false;
        }
        List<ServerPlayerEntity> players = new ArrayList<>(server.getPlayerManager().getPlayerList());
        // Read off the server thread too (the voice chat handlers), so a concurrent set.
        // 也会在服务端线程之外读取（语音处理器），因此使用并发集合。
        Set<UUID> movers = ConcurrentHashMap.newKeySet();
        movers.add(owner.getUuid());
        for (ServerPlayerEntity player : players) {
            if (player != owner && TimeStopRules.isAffected(player) && admittedByRule(player, owner)) {
                movers.add(player.getUuid());
            }
        }
        ServerTickManager tickManager = server.getTickManager();
        Session started = new Session(server, world.getRegistryKey(), owner.getUuid(), movers, ticks,
                new int[]{ticks}, tickManager.isFrozen());
        session = started;
        spend.run();
        for (ServerPlayerEntity player : players) {
            if (isFrozen(player)) {
                holdStill(player);
            }
        }
        tickManager.setFrozen(true);
        TimeStopSyncS2CPayload sync = syncOf(started);
        for (ServerPlayerEntity player : players) {
            playCue(player, SparkDlcSounds.TIME_STOP);
            MomentTitle.show(player, title, null);
            send(player, sync);
        }
        return true;
    }

    /** See {@link TimeStops#isActive}. / 见 {@link TimeStops#isActive}。 */
    public static boolean isActive(@Nullable ServerPlayerEntity anyPlayer) {
        Session running = session;
        return running != null && anyPlayer != null && anyPlayer.getServer() == running.server();
    }

    /** See {@link TimeStops#isFrozen}. / 见 {@link TimeStops#isFrozen}。 */
    public static boolean isFrozen(@Nullable ServerPlayerEntity player) {
        Session running = session;
        return running != null && player != null && player.getServer() == running.server()
                && TimeStopRules.isFrozen(player, true, running.movers());
    }

    /** See {@link TimeStops#registerHoldRule}. / 见 {@link TimeStops#registerHoldRule}。 */
    public static void registerHoldRule(java.util.function.Predicate<ServerPlayerEntity> rule) {
        HOLD_RULES.add(java.util.Objects.requireNonNull(rule, "rule"));
    }

    /**
     * Whether the player's movement and actions are refused right now: frozen by the running time stop, or held by a
     * registered hold rule. The three server seams of the freeze ask this (move packets, drop and hand swap, the
     * floating counter in {@code TimeStopNetworkHandlerMixin}; action payloads in {@code TimeStopPayloadGuardMixin}; the
     * interaction lock). Everything that belongs to a real stop only (the tick manager, the round clock, voice, the
     * features that ask {@link TimeStops#isFrozen}) keeps asking {@link #isFrozen}.
     * 玩家此刻的移动与行动是否被拒绝：被进行中的时停冻结，或被已登记的定身规则定住。冻结的三处服务端接缝询问它（
     * {@code TimeStopNetworkHandlerMixin} 中的移动包、丢弃与换手、悬空计数；{@code TimeStopPayloadGuardMixin} 中的动作数据包；
     * 交互锁）。只属于真正时停的部分（tick 管理器、对局时钟、语音、询问 {@link TimeStops#isFrozen} 的功能）仍询问
     * {@link #isFrozen}。
     */
    public static boolean isHeld(@Nullable ServerPlayerEntity player) {
        if (player == null) {
            return false;
        }
        if (isFrozen(player)) {
            return true;
        }
        for (java.util.function.Predicate<ServerPlayerEntity> rule : HOLD_RULES) {
            if (rule.test(player)) {
                return true;
            }
        }
        return false;
    }

    /** See {@link TimeStops#revokeMovement}. / 见 {@link TimeStops#revokeMovement}。 */
    public static void revokeMovement(@Nullable ServerPlayerEntity player) {
        Session running = session;
        if (running == null || player == null || player.getServer() != running.server()
                || !running.movers().remove(player.getUuid())) {
            return;
        }
        if (isFrozen(player)) {
            holdStill(player);
        }
        broadcast(running, syncOf(running));
    }

    /** See {@link TimeStops#grantMovement}. / 见 {@link TimeStops#grantMovement}。 */
    public static void grantMovement(@Nullable ServerPlayerEntity player) {
        Session running = session;
        if (running == null || player == null || player.getServer() != running.server()
                || !running.movers().add(player.getUuid())) {
            return;
        }
        broadcast(running, syncOf(running));
    }

    /** Ticks left in the running stop, or 0. / 当前时停剩余的刻数，没有时停时为 0。 */
    public static int remainingTicks(@Nullable ServerPlayerEntity anyPlayer) {
        Session running = session;
        return isActive(anyPlayer) && running != null ? running.remainingTicks() : 0;
    }

    // ---- Tick and ends / tick 与结束 ----

    /**
     * Start of every server tick, before the worlds tick: hold Wathe's round clock still for one tick (the world tick
     * that follows takes the tick back off). / 每个服务端 tick 开始、各世界 tick 之前：让 Wathe 的对局时钟停住一刻（随后的世界
     * tick 会把这一刻减掉）。
     */
    public static void holdRoundClock(MinecraftServer server) {
        Session running = session;
        if (running == null || running.server() != server) {
            return;
        }
        ServerWorld world = server.getWorld(running.world());
        if (world == null || !GameWorldComponent.KEY.get(world).isRunning()) {
            return;
        }
        GameTimeComponent clock = GameTimeComponent.KEY.get(world);
        if (clock.time > 0) {
            // The field, not setTime: no sync for a value every client is holding still too.
            // 写字段而非 setTime：每个客户端也在同样停住时钟，无需同步。
            clock.time++;
        }
    }

    /**
     * End of every server tick: end the stop when its round, its owner or its length is gone; otherwise count down.
     * 每个服务端 tick 结束：对局、发起者或时长不在时结束时停；否则倒数。
     */
    public static void tick(MinecraftServer server) {
        Session running = session;
        if (running == null || running.server() != server) {
            return;
        }
        ServerWorld world = server.getWorld(running.world());
        ServerPlayerEntity owner = server.getPlayerManager().getPlayer(running.owner());
        if (world == null || GameWorldComponent.KEY.get(world).getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                || owner == null || !GameFunctions.isPlayerPlayingAndAlive(owner)) {
            end(running, true);
            return;
        }
        if (--running.remaining()[0] <= 0) {
            end(running, true);
        }
    }

    /** Ends the stop running on {@code server}, if any, telling every client. / 结束该服务器上的时停（若有）并通知所有客户端。 */
    public static void endOn(@Nullable MinecraftServer server) {
        Session running = session;
        if (running != null && running.server() == server) {
            end(running, true);
        }
    }

    /** Server stop: end without sending anything. / 停服：结束且不发送任何内容。 */
    private static void endQuietly(MinecraftServer server) {
        Session running = session;
        if (running != null && running.server() == server) {
            end(running, false);
        }
    }

    private static synchronized void end(Session running, boolean tellPlayers) {
        if (session != running) {
            return;
        }
        session = null;
        MinecraftServer server = running.server();
        ServerTickManager tickManager = server.getTickManager();
        if (!running.tickManagerWasFrozen() && tickManager.isFrozen()) {
            tickManager.setFrozen(false);
        }
        if (!tellPlayers) {
            return;
        }
        ServerWorld world = server.getWorld(running.world());
        if (world != null) {
            GameTimeComponent.KEY.get(world).sync();
        }
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            playCue(player, SparkDlcSounds.TIME_START);
            send(player, TimeStopSyncS2CPayload.INACTIVE);
        }
    }

    // ---- Helpers / 辅助 ----

    private static boolean admittedByRule(ServerPlayerEntity player, ServerPlayerEntity owner) {
        for (TimeStops.MoverRule rule : MOVER_RULES) {
            if (rule.movesDuring(player, owner)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isHeldServerPlayer(PlayerEntity player) {
        return player instanceof ServerPlayerEntity serverPlayer && isHeld(serverPlayer);
    }

    /**
     * A newly frozen player lets go of what it uses, wakes up and stops where it stands (StarRailExpress
     * {@code triggerStart}). / 刚被冻结的玩家松开正在使用的物品、醒来并停在原地（StarRailExpress {@code triggerStart}）。
     */
    public static void holdStill(ServerPlayerEntity player) {
        player.stopUsingItem();
        if (player.isSleeping()) {
            player.wakeUp();
        }
        player.setVelocity(Vec3d.ZERO);
        player.velocityModified = true;
    }

    private static TimeStopSyncS2CPayload syncOf(Session running) {
        return new TimeStopSyncS2CPayload(true, List.copyOf(running.movers()), Math.max(0, running.remainingTicks()),
                running.totalTicks());
    }

    private static void broadcast(Session running, TimeStopSyncS2CPayload payload) {
        for (ServerPlayerEntity player : running.server().getPlayerManager().getPlayerList()) {
            send(player, payload);
        }
    }

    private static void send(ServerPlayerEntity player, TimeStopSyncS2CPayload payload) {
        if (ServerPlayNetworking.canSend(player, TimeStopSyncS2CPayload.ID)) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    /** Every player hears the cue at its own ear (StarRailExpress {@code playNotifySound}). / 每名玩家在自己耳边听到提示音。 */
    private static void playCue(ServerPlayerEntity player, SoundEvent sound) {
        player.playSoundToPlayer(sound, SoundCategory.PLAYERS, 1.0F, 1.0F);
    }
}
