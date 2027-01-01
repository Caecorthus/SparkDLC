package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.economy.KillerTeamEconomyWorldComponent;
import dev.caecorthus.sparkdlc.role.RoleWinPhase;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeEntryGates;
import dev.caecorthus.sparkdlc.role.special.wraith.conversion.WraithConversion;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.launcher.PotionLauncherLoad;
import dev.caecorthus.sparkdlc.round.end.RoundEndClaims;
import dev.caecorthus.sparkdlc.round.revive.FinalDeaths;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.event.CheckWinCondition;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.music.MusicMomentType;
import org.agmas.noellesroles.music.WorldMusicComponent;
import org.agmas.noellesroles.survivalmaster.SurvivalMasterPlayerComponent;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The round state of the Refugee trait and the Lone Walker Moment, ported from StarRailExpress' {@code RefugeeComponent}:
 * the revival queue, the Moment's window and the rewind snapshot. Cardinal Components ticks it once per server world tick
 * (it is a {@link ServerTickingComponent}; nothing else ticks it). What happens at a revival, during the Moment and at the
 * rewind is {@link LoneWalkerMomentManager}.
 * <p>
 * Synced to every client: the queued revivals (the dead Refugee's countdown HUD), the Moment's start and end ticks
 * (the percentage, the blood filter and the music) and the Moment's watchers (the players killed during it, whose
 * client restricts what they can see). The rewind snapshot, the clock it restores and the Lone
 * Walkers are server only. Nothing here outlives the round: once the round stops running, everything is dropped.
 * 难民词条与孤行者时刻的回合状态，移植自 StarRailExpress 的 {@code RefugeeComponent}：复活队列、时刻的时间窗与回溯快照。由
 * Cardinal Components 在每个服务端世界 tick 驱动一次（它是 {@link ServerTickingComponent}；没有别处再驱动它）。复活、时刻期间与回溯
 * 时发生的事在 {@link LoneWalkerMomentManager}。
 * 同步给所有客户端的：排队中的复活（死去难民的倒计时 HUD）、时刻的开始与结束 tick（百分比、血色滤镜与音乐），以及时刻的观看者
 * （时刻中被杀的玩家，其客户端据此限制旁观视野）。回溯快照、要恢复的时钟与孤行者只在服务端。这里的一切都不会活过本局：对局一停止运行就全部丢弃。
 */
public final class RefugeeComponent implements AutoSyncedComponent, ServerTickingComponent {

    public static final ComponentKey<RefugeeComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("refugee"), RefugeeComponent.class);

    private final World world;
    /** Dead Refugees waiting to come back. Synced (uuid and revival tick). / 等待归来的死去难民。同步（uuid 与复活 tick）。 */
    private final List<RefugeeData> pendingRevivals = new ArrayList<>();
    /** Players whose Refugee death was queued this round: one comeback per trait. / 本局已排过队的难民：每个词条只归来一次。 */
    private final Set<UUID> spentRefugees = new HashSet<>();
    /**
     * Living holders of the trait seen this round, for the fallback scan of deaths that never reach
     * {@code KillPlayer.AFTER}. / 本局见过的存活词条持有者，供兜底扫描那些不经过 {@code KillPlayer.AFTER} 的死亡。
     */
    private final Set<UUID> knownRefugees = new HashSet<>();

    /** First tick of the running Moment, {@code -1} when none. Synced. / 当前时刻的开始 tick，没有时为 -1。同步。 */
    private long momentStartTick = -1L;
    /** The timeout tick, start + 150 s. Synced. / 超时 tick，开始 + 150 秒。同步。 */
    private long momentEndTick = -1L;
    /** The Lone Walkers of this Moment, first one is the camera focus. / 本次时刻的孤行者，第一个是镜头焦点。 */
    private final Set<UUID> loneWalkers = new LinkedHashSet<>();
    /** Round clock when the Moment opened; the rewind sets it back. / 时刻开启时的回合时钟；回溯时设回。 */
    private int lastTime;
    /** Every player alive when the Moment opened, the rewind target. / 时刻开启时所有存活玩家，回溯目标。 */
    private final Map<UUID, PlayerStatsBeforeRefugee> snapshots = new LinkedHashMap<>();
    private final LoneWalkerWorldSnapshot worldSnapshot = new LoneWalkerWorldSnapshot();
    /** The last Lone Walker died: rewind on the next tick, outside the kill. / 最后一名孤行者已死：下一 tick 在击杀之外回溯。 */
    private boolean rewindPending;
    private boolean passengerVictoryPending;
    private boolean finalMomentAtStart;
    private int copTrackAtStart;
    /**
     * The killer team's shared purse when the Moment opened (owner 2026-12-12: "孤行者时刻回溯不会回溯团队经济"); the
     * rewind puts it back. / 时刻开启时杀手团队的共享钱包（所有者 2026-12-12：“孤行者时刻回溯不会回溯团队经济”）；回溯时放回。
     */
    private int teamPurseAtStart;
    /**
     * The Moment's watchers: snapshotted players who are dead now, so killed during the Moment and due back at the
     * rewind. Their view is held on the Lone Walker and they get no instinct and no spectator outlines until then
     * (owner 2026-12-11), so nobody scouts the train as a ghost and returns with it. Kept by
     * {@link LoneWalkerMomentManager#tickWatchers}. Synced.
     * 时刻的观看者：拍过快照、此刻已死亡的玩家，即在时刻中被杀、回溯时会归来的人。在那之前他们的视角被固定在孤行者身上，并且没有
     * 本能与旁观者高亮（所有者 2026-12-11），这样没有人能以灵魂状态侦察列车再带着情报归来。由
     * {@link LoneWalkerMomentManager#tickWatchers} 维护。同步。
     * <p>One immutable set, swapped in whole: the client asks it from several threads at once (the outline check also
     * runs on Entity Culling's thread). / 一个整体替换的不可变集合：客户端会同时从多个线程询问它（描边判定也在 Entity Culling 的线程
     * 上运行）。
     */
    private volatile Set<UUID> watchers = Set.of();
    // Voice runs off-thread. Include deaths without a rewind snapshot, before the first watcher tick.
    // 语音运行在另一线程。死亡当刻就隔离，包括没有回溯快照的人，不等观看者名单更新。
    private final Set<UUID> momentDeaths = ConcurrentHashMap.newKeySet();
    private boolean localChatBlocked;

    public RefugeeComponent(World world) {
        this.world = world;
    }

    public static RefugeeComponent get(World world) {
        return KEY.get(world);
    }

    /**
     * Start-up: the death listener (it observes deaths; it is no protection) and the timeout reason as trait-terminal,
     * so no trait saves the Lone Walker from the Moment's end.
     * 启动：死亡监听（只观察死亡，不是保护），并把超时死因登记为天赋终结，任何词条都救不了到点的孤行者。
     */
    public static void register() {
        KillPlayer.AFTER.register(RefugeeComponent::afterKill);
        // Keep Wathe in charge of the announcement, rewards and replay. A Priest already ending the round wins priority.
        // 胜利公告、奖励与回放仍走 Wathe 的正常结算。已接管结局的神父优先。
        RoundEndClaims.registerOwner(world -> get(world).passengerVictoryPending);
        RoleWinPhase.REFUGEE.register((world, game, status) -> get(world).checkMomentWin(world, game));
        SparkTraitsApi.registerLastStandRevival(RefugeeComponent::captureLateRevival);
        ServerLifecycleEvents.SERVER_STARTING.register(server ->
                SparkTraitsApi.registerTerminalDeathReason(LoneWalkerMomentRules.TIMEOUT_DEATH_REASON));
    }

    /** Whether a Lone Walker Moment is running in this world; both sides, null-safe. / 该世界是否正处于孤行者时刻；两端通用，可为空。 */
    public static boolean isMomentActive(@Nullable World world) {
        RefugeeComponent component = world == null ? null : KEY.getNullable(world);
        return component != null && component.isMomentActive();
    }

    public boolean isMomentActive() {
        return momentStartTick >= 0L;
    }

    public long momentStartTick() {
        return momentStartTick;
    }

    public long momentEndTick() {
        return momentEndTick;
    }

    /** Ticks before {@code uuid} comes back, {@code -1} when nothing is queued. Both sides. / 该玩家距归来的 tick 数，未排队为 -1。两端通用。 */
    public int countdownTicksFor(UUID uuid, long now) {
        for (RefugeeData data : pendingRevivals) {
            if (data.uuid().equals(uuid)) {
                return (int) Math.max(0L, data.revivalTick() - now);
            }
        }
        return -1;
    }

    public boolean hasPending(UUID uuid) {
        return countdownTicksFor(uuid, 0L) >= 0;
    }

    public boolean isLoneWalkerOfMoment(UUID uuid) {
        return loneWalkers.contains(uuid);
    }

    /**
     * Whether {@code uuid} is a watcher of the running Moment: killed during it, view held on the Lone Walker, no
     * instinct and no spectator outlines. Both sides. / 该玩家是否是当前时刻的观看者：在时刻中被杀，视角固定在孤行者身上，没有本能与
     * 旁观者高亮。两端通用。
     */
    public boolean isWatcher(UUID uuid) {
        return isMomentActive() && watchers.contains(uuid);
    }

    /** {@link #isWatcher(UUID)} for a player, null-safe; both sides. / 针对玩家的 {@link #isWatcher(UUID)}，可为空；两端通用。 */
    public static boolean isWatcher(@Nullable PlayerEntity player) {
        RefugeeComponent component = player == null ? null : KEY.getNullable(player.getWorld());
        return component != null && component.isWatcher(player.getUuid());
    }

    /**
     * A watcher keeps their own appearance and body. An unidentified body is hidden until its owner is known.
     * 观看者仍能看到自己的皮肤和尸体。尸体主人尚未同步时先隐藏。
     */
    public static boolean hidesSkinAndBody(@Nullable PlayerEntity viewer, @Nullable UUID owner) {
        return isWatcher(viewer) && !viewer.getUuid().equals(owner);
    }

    public void recordMomentDeath(UUID uuid) {
        if (isMomentActive()) {
            momentDeaths.add(uuid);
            // Do not leave a held Tab key a tick to expose the living before the camera settles.
            // 不等下一刻固定镜头，避免按住 Tab 的死者先看到存活名单。
            if (snapshots.containsKey(uuid) && !loneWalkers.contains(uuid)) {
                Set<UUID> next = new LinkedHashSet<>(watchers);
                next.add(uuid);
                setWatchers(next);
            } else {
                KEY.sync(world);
            }
        }
    }

    public boolean blocksLocalChat() {
        return isMomentActive() && localChatBlocked;
    }

    /** Dead players cannot exchange messages if either died in the Moment. / 死者双方有一人在时刻中死亡就不能互通消息。 */
    public static boolean blocksDeadChat(ServerPlayerEntity recipient, UUID sender) {
        RefugeeComponent component = get(recipient.getWorld());
        UUID listener = recipient.getUuid();
        if (sender.equals(listener) || !component.isolates(listener, sender)) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(recipient.getWorld());
        return game.isPlayerDead(listener) && game.isPlayerDead(sender);
    }

    /**
     * Wathe puts the dead in a group. Also cover spectator relays without reading Wathe's mutable dead list here.
     * Wathe 将死者拉进语音组。也拦截旁观者之间的转发，不在语音线程读取 Wathe 的可变死亡名单。
     */
    public static boolean blocksDeadVoice(ServerPlayerEntity recipient, @Nullable ServerPlayerEntity speaker,
                                          boolean group) {
        if (!group && (speaker == null || !speaker.isSpectator() || !recipient.isSpectator())) {
            return false;
        }
        return get(recipient.getWorld()).isolates(recipient.getUuid(), speaker == null ? null : speaker.getUuid());
    }

    private boolean isolates(UUID listener, @Nullable UUID sender) {
        return momentDeaths.contains(listener) || (sender != null && momentDeaths.contains(sender));
    }

    // ==================== death listener / 死亡监听 ====================

    private static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
        if (!(victim.getWorld() instanceof ServerWorld world) || !GameWorldComponent.KEY.get(world).isRunning()) {
            return;
        }
        RefugeeComponent component = get(world);
        // Nobody becomes a Wraith while a Lone Walker is in play (owner 2026-12-12: "孤行者期间应该不会有人变冤魂"): any
        // death while the Moment runs (a Lone Walker's own, one without a snapshot, one by anybody's hand), in the
        // wait for the Final Moment Loose End's passenger win, and any kill by a Lone Walker. Conversion can run before
        // the next tick: cancel either stage of the death, in either listener order.
        // 孤行者在场期间不会有人变成冤魂（所有者 2026-12-12：“孤行者期间应该不会有人变冤魂”）：时刻进行中的任何死亡（孤行者自己的、
        // 没有快照的人的、任何人下手的）、等待终局亡命徒的乘客胜利期间的死亡，以及孤行者造成的任何击杀。转化可能先于下一 tick
        // 执行：无论两个死亡监听按何顺序执行，都撤销本次死亡的任一阶段。
        if (component.isMomentActive() || component.passengerVictoryPending
                || (killer != null
                        && LoneWalkerRules.isLoneWalker(GameWorldComponent.KEY.get(world).getRole(killer)))) {
            WraithConversion.clearPlayer(victim);
        }
        if (component.loneWalkers.contains(victim.getUuid())) {
            component.onLoneWalkerDeath(world, killer);
            return;
        }
        // A final death is no Refugee's return (the trait is not spent on it either). / 终局死亡不会让难民归来（词条也不因此消耗）。
        if (FinalDeaths.isSealed(victim.getUuid())) {
            return;
        }
        if (!component.spentRefugees.contains(victim.getUuid())
                && SparkTraitsApi.heldTraitAtDeath(victim, TraitIds.REFUGEE)) {
            component.queue(victim, world.getTime());
        }
    }

    /** Queue a dead Refugee; the trait is spent from here on. / 让死去的难民排队；此后该词条即已消耗。 */
    void queue(ServerPlayerEntity victim, long now) {
        UUID uuid = victim.getUuid();
        if (!spentRefugees.add(uuid)) {
            return;
        }
        // A Wraith would keep its isolation after promotion and be unable to hit living players.
        // 难民若先转成冤魂，归来后仍会受冤魂隔离规则限制，无法命中活人。
        WraithConversion.clearPlayer(victim);
        pendingRevivals.add(new RefugeeData(uuid, now, now + LoneWalkerMomentRules.REVIVE_DELAY_TICKS,
                victim.getPos()));
        victim.sendMessage(Text.translatable("message.sparkdlc.refugee.dormant"), false);
        KEY.sync(world);
    }

    private void onLoneWalkerDeath(ServerWorld serverWorld, @Nullable ServerPlayerEntity killer) {
        if (!isMomentActive() || livingLoneWalker(serverWorld) != null) {
            return;
        }
        if (killer != null && killer.getServerWorld() == serverWorld
                && SparkTraitsApi.isFinalMomentLooseEnd(killer)
                && !RoundEndClaims.isOwned(serverWorld)) {
            // Never restore the victims between the decisive hit and Wathe's next win check.
            // 终局亡命徒击杀最后一名孤行者后，等 Wathe 下一次胜负检查，期间不复活死者。
            claimPassengerVictory(serverWorld);
            return;
        }
        rewindPending = true;
    }

    private void claimPassengerVictory(ServerWorld serverWorld) {
        Set<UUID> held = watchers();
        endMoment();
        passengerVictoryPending = true;
        LoneWalkerMomentManager.releaseWatchers(serverWorld, held);
    }

    // Wathe can check victory after the last death but before the component tick restores the other sides.
    // Wathe 可能在最后一名孤行者死亡后、组件回溯其他阵营之前检查胜负。
    private CheckWinCondition.@Nullable WinResult checkMomentWin(ServerWorld world, GameWorldComponent game) {
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            return null;
        }
        if (isMomentActive() && survivalCompleted(world, game)) {
            claimPassengerVictory(world);
        }
        if (passengerVictoryPending) {
            return CheckWinCondition.WinResult.allow(GameFunctions.WinStatus.PASSENGERS);
        }
        return isMomentActive() && livingLoneWalker(world) == null ? CheckWinCondition.WinResult.block() : null;
    }

    // NoellesRoles normally checks this in the default phase, behind the Lone Walker's veto.
    // NoellesRoles 通常在默认阶段检查生存时刻，排在孤行者的胜利阻断之后。
    private static boolean survivalCompleted(ServerWorld world, GameWorldComponent game) {
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (game.isRole(player, Noellesroles.SURVIVAL_MASTER) && GameFunctions.isPlayerPlayingAndAlive(player)
                    && SurvivalMasterPlayerComponent.KEY.get(player).hasSurvivalMomentCompleted()) {
                return !RoundEndClaims.isOwned(world);
            }
        }
        return false;
    }

    // A Last Stand already pending at the opening had no living snapshot. Capture the legitimate revival
    // before it can turn into a Final Moment Loose End. Never overwrite an existing pre-death snapshot.
    // 开场前已触发背水的玩家当时仍在假死，复活时补拍快照，避免保存终局强化。已有的开场快照优先。
    private static void captureLateRevival(ServerPlayerEntity player) {
        RefugeeComponent component = get(player.getServerWorld());
        UUID uuid = player.getUuid();
        if (component.isMomentActive() && !component.loneWalkers.contains(uuid)) {
            component.snapshots.computeIfAbsent(uuid, ignored -> PlayerStatsBeforeRefugee.capture(player));
        }
    }

    // ==================== tick / 每 tick ====================

    @Override
    public void serverTick() {
        if (world instanceof ServerWorld serverWorld) {
            tickAt(serverWorld, serverWorld.getTime());
        }
    }

    /** One tick at {@code now}. / 在 {@code now} 时刻执行一次 tick。 */
    void tickAt(ServerWorld serverWorld, long now) {
        GameWorldComponent game = GameWorldComponent.KEY.get(serverWorld);
        if (!game.isRunning()) {
            // Nothing here belongs to the next round, and the clients drop the HUD, the filter and the music; a watcher
            // gets their own view back. / 这里没有任何东西属于下一局，客户端随之撤下 HUD、滤镜与音乐；观看者拿回自己的视角。
            Set<UUID> held = watchers();
            resetRound();
            LoneWalkerMomentManager.releaseWatchers(serverWorld, held);
            return;
        }
        if (passengerVictoryPending) return;
        // A Lone Walker death that never reached KillPlayer.AFTER (the void, a disconnect): end it the same way.
        // 未经过 KillPlayer.AFTER 的孤行者死亡（虚空、断线）：以同样方式结束。
        boolean rewind = rewindPending || isMomentActive() && livingLoneWalker(serverWorld) == null;
        if ((rewind || isMomentActive() && now >= momentEndTick) && survivalCompleted(serverWorld, game)) {
            claimPassengerVictory(serverWorld);
            return;
        }
        if (rewind) {
            LoneWalkerMomentManager.rewind(serverWorld, this);
        }
        trackRefugees(serverWorld, game, now);
        tickQueue(serverWorld, game, now);
        if (isMomentActive()) {
            LoneWalkerMomentManager.tickMoment(serverWorld, this, now);
        }
        if (isMomentActive()) {
            boolean released = momentDeaths.removeIf(uuid -> !game.isPlayerDead(uuid));
            Set<UUID> previous = watchers;
            LoneWalkerMomentManager.tickWatchers(serverWorld, this);
            if (released && watchers == previous) {
                KEY.sync(world);
            }
        }
    }

    /**
     * Remember the living holders, and queue a remembered one Wathe lists dead without the death having reached
     * {@code KillPlayer.AFTER} (checked once a second).
     * 记住存活的持有者；若 Wathe 已把记住的持有者列为死亡、而那次死亡没有到达 {@code KillPlayer.AFTER}，则补排队（每秒检查一次）。
     */
    private void trackRefugees(ServerWorld serverWorld, GameWorldComponent game, long now) {
        for (ServerPlayerEntity player : serverWorld.getPlayers()) {
            if (GameFunctions.isPlayerPlayingAndAlive(player)
                    && SparkTraitsApi.hasActiveTrait(player, TraitIds.REFUGEE)) {
                knownRefugees.add(player.getUuid());
            }
        }
        if (now % 20 != 0) {
            return;
        }
        for (ServerPlayerEntity player : serverWorld.getPlayers()) {
            UUID uuid = player.getUuid();
            if (knownRefugees.contains(uuid) && !spentRefugees.contains(uuid) && game.isPlayerDead(uuid)) {
                queue(player, now);
            }
        }
    }

    private void tickQueue(ServerWorld serverWorld, GameWorldComponent game, long now) {
        if (pendingRevivals.isEmpty()) {
            return;
        }
        boolean changed = false;
        for (RefugeeData data : new ArrayList<>(pendingRevivals)) {
            ServerPlayerEntity player = serverWorld.getServer().getPlayerManager().getPlayer(data.uuid());
            if (player == null || player.isDisconnected() || player.getServerWorld() != serverWorld) {
                // An offline Refugee keeps the entry and comes back on reconnect. / 离线的难民保留条目，重连后归来。
                continue;
            }
            if (GameFunctions.isPlayerPlayingAndAlive(player)) {
                // Brought back some other way in the meantime: the comeback is spent. / 期间以其他方式复活：归来作废。
                pendingRevivals.remove(data);
                changed = true;
                continue;
            }
            if (now >= data.revivalTick()
                    && DecreeEntryGates.blocksRevival(null, serverWorld, data.deathPos())) {
                // Decree Mage 禁止复活: the Refugee fell where a domain now lies, so the comeback is put off, not
                // spent; this queue asks again every tick until the domain is gone.
                // 律令法师“禁止复活”：难民倒下的地方此刻位于领域内，归来被暂缓而不是作废；本队列每刻再问，直到领域消失。
                continue;
            }
            if (now >= data.revivalTick()) {
                pendingRevivals.remove(data);
                changed = true;
                try {
                    LoneWalkerMomentManager.open(serverWorld, this, player, data, now);
                } catch (RuntimeException exception) {
                    SparkDLC.LOGGER.error("Failed to revive Refugee {} as the Lone Walker",
                            player.getGameProfile().getName(), exception);
                }
            } else if (LoneWalkerMomentRules.isCountdownReminder(now, data.revivalTick())) {
                player.sendMessage(Text.translatable("message.sparkdlc.refugee.countdown",
                        LoneWalkerMomentRules.secondsLeft(now, data.revivalTick())), true);
            }
        }
        if (changed) {
            KEY.sync(world);
        }
    }

    /** The living Lone Walker of the Moment, the focus first; null when all are down. / 时刻中存活的孤行者（焦点优先）；全倒下时为 null。 */
    @Nullable ServerPlayerEntity livingLoneWalker(ServerWorld serverWorld) {
        for (UUID uuid : loneWalkers) {
            ServerPlayerEntity player = serverWorld.getServer().getPlayerManager().getPlayer(uuid);
            if (player != null && !player.isDisconnected() && GameFunctions.isPlayerPlayingAndAlive(player)) {
                return player;
            }
        }
        return null;
    }

    // ==================== Moment state, written by the manager / 时刻状态，由管理器写入 ====================

    /** Open the Moment's window and remember the clock it rewinds to. / 打开时刻的时间窗并记下回溯要恢复的时钟。 */
    void startMoment(long now, int clockBefore, Map<UUID, PlayerStatsBeforeRefugee> captured) {
        momentStartTick = now;
        finalMomentAtStart = SparkTraitsApi.isFinalMomentActive(world);
        WorldMusicComponent music = WorldMusicComponent.KEY.get(world);
        copTrackAtStart = music.getCurrentMoment() == MusicMomentType.CORRUPT_COP_MOMENT ? music.getMusicIndex() : 0;
        teamPurseAtStart = KillerTeamEconomyWorldComponent.KEY.get(world).getBalance();
        momentEndTick = now + LoneWalkerMomentRules.MOMENT_TICKS;
        lastTime = clockBefore;
        snapshots.clear();
        snapshots.putAll(captured);
        KEY.sync(world);
    }

    /** A rewind returns the launcher, not a TR already fired. / 回溯归还炮筒，不退已经打出的 TR 弹。 */
    public void onTrFired(ServerPlayerEntity shooter) {
        PlayerStatsBeforeRefugee snapshot = snapshots.get(shooter.getUuid());
        if (snapshot != null) {
            PotionLauncherLoad.spendFiredTr(snapshot.inventory(), shooter);
        }
    }

    void addLoneWalker(UUID uuid) {
        loneWalkers.add(uuid);
    }

    Set<UUID> loneWalkers() {
        return Set.copyOf(loneWalkers);
    }

    @Nullable UUID focus() {
        return loneWalkers.isEmpty() ? null : loneWalkers.iterator().next();
    }

    boolean finalMomentAtStart() {
        return finalMomentAtStart;
    }

    int copTrackAtStart() {
        return copTrackAtStart;
    }

    int teamPurseAtStart() {
        return teamPurseAtStart;
    }

    int lastTime() {
        return lastTime;
    }

    LoneWalkerWorldSnapshot worldSnapshot() {
        return worldSnapshot;
    }

    Map<UUID, PlayerStatsBeforeRefugee> snapshots() {
        return Map.copyOf(snapshots);
    }

    /** The snapshotted players, without a copy (asked every tick). / 拍过快照的玩家，不复制（每 tick 询问）。 */
    Set<UUID> snapshotIds() {
        return Collections.unmodifiableSet(snapshots.keySet());
    }

    Set<UUID> watchers() {
        return watchers;
    }

    /**
     * Replaces the watchers and syncs when they changed; answers the players who are watchers no longer.
     * 替换观看者，有变化时同步；返回不再是观看者的玩家。
     */
    Set<UUID> setWatchers(Set<UUID> next) {
        if (watchers.equals(next)) {
            return Set.of();
        }
        Set<UUID> released = new LinkedHashSet<>(watchers);
        released.removeAll(next);
        watchers = Set.copyOf(next);
        KEY.sync(world);
        return released;
    }

    /**
     * Close the Moment: window, snapshot, Lone Walkers and watchers go; the queue stays.
     * 关闭时刻：时间窗、快照、孤行者与观看者清空；队列保留。
     */
    void endMoment() {
        boolean wasActive = isMomentActive();
        momentStartTick = -1L;
        momentEndTick = -1L;
        loneWalkers.clear();
        snapshots.clear();
        worldSnapshot.clear();
        watchers = Set.of();
        momentDeaths.clear();
        rewindPending = false;
        finalMomentAtStart = false;
        copTrackAtStart = 0;
        teamPurseAtStart = 0;
        if (wasActive) {
            KEY.sync(world);
        }
    }

    /** Drop the whole round's state. / 丢弃整局状态。 */
    void resetRound() {
        boolean synced = isMomentActive() || !pendingRevivals.isEmpty();
        pendingRevivals.clear();
        spentRefugees.clear();
        knownRefugees.clear();
        momentStartTick = -1L;
        momentEndTick = -1L;
        loneWalkers.clear();
        snapshots.clear();
        worldSnapshot.clear();
        watchers = Set.of();
        momentDeaths.clear();
        rewindPending = false;
        passengerVictoryPending = false;
        finalMomentAtStart = false;
        copTrackAtStart = 0;
        teamPurseAtStart = 0;
        lastTime = 0;
        if (synced) {
            KEY.sync(world);
        }
    }

    // ==================== NBT / sync ====================

    /**
     * Only the synced part is written: the queue's uuids and revival ticks, the Moment's window and its watchers. Round
     * state is not meant to survive a restart, and a stale copy is dropped on the first tick outside a running round.
     * 只写同步部分：队列的 uuid 与复活 tick、时刻的时间窗及其观看者。回合状态本就不应跨重启保存，过期的副本会在对局未运行时的第一个
     * tick 被丢弃。
     */
    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup lookup) {
        NbtList list = new NbtList();
        for (RefugeeData data : pendingRevivals) {
            NbtCompound entry = new NbtCompound();
            entry.putUuid("uuid", data.uuid());
            entry.putLong("time", data.revivalTick());
            list.add(entry);
        }
        tag.put("pending", list);
        tag.putLong("momentStart", momentStartTick);
        tag.putLong("momentEnd", momentEndTick);
        NbtList watching = new NbtList();
        for (UUID uuid : watchers) {
            watching.add(NbtHelper.fromUuid(uuid));
        }
        tag.put("watchers", watching);
    }

    // Only the recipient needs to know, including deaths with no rewind snapshot. Keep the CCA NBT envelope.
    // 只同步本人是否禁用聊天栏，包括没有回溯快照的死者。沿用 CCA 的 NBT 格式。
    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        NbtCompound tag = new NbtCompound();
        writeToNbt(tag, buf.getRegistryManager());
        if (momentDeaths.contains(recipient.getUuid())) {
            tag.putBoolean("chatBlocked", true);
        }
        buf.writeNbt(tag);
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup lookup) {
        localChatBlocked = tag.getBoolean("chatBlocked");
        pendingRevivals.clear();
        NbtList list = tag.getList("pending", NbtCompound.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            NbtCompound entry = list.getCompound(i);
            long revival = entry.getLong("time");
            pendingRevivals.add(new RefugeeData(entry.getUuid("uuid"),
                    revival - LoneWalkerMomentRules.REVIVE_DELAY_TICKS, revival, Vec3d.ZERO));
        }
        momentStartTick = tag.contains("momentStart") ? tag.getLong("momentStart") : -1L;
        momentEndTick = tag.contains("momentEnd") ? tag.getLong("momentEnd") : -1L;
        Set<UUID> watching = new HashSet<>();
        for (NbtElement element : tag.getList("watchers", NbtElement.INT_ARRAY_TYPE)) {
            watching.add(NbtHelper.toUuid(element));
        }
        watchers = Set.copyOf(watching);
    }

    /**
     * One queued comeback.
     * 一条排队中的归来。
     *
     * @param deathTick   world tick of the death that queued it; bodies from then on are the Refugee's own
     *                    / 触发排队的死亡所在的世界 tick；此后的尸体才是难民自己的
     * @param revivalTick world tick of the revival / 复活所在的世界 tick
     * @param deathPos    where the Refugee fell, the spawn when the map has no room spawn / 难民倒下处；地图没有房间出生点时的出生位置
     */
    public record RefugeeData(UUID uuid, long deathTick, long revivalTick, Vec3d deathPos) {
    }
}
