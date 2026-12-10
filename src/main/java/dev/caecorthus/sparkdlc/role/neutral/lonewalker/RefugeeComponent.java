package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeEntryGates;
import dev.caecorthus.sparkdlc.round.revive.FinalDeaths;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The round state of the Refugee trait and the Lone Walker Moment, ported from StarRailExpress' {@code RefugeeComponent}:
 * the revival queue, the Moment's window and the rewind snapshot. Cardinal Components ticks it once per server world tick
 * (it is a {@link ServerTickingComponent}; nothing else ticks it). What happens at a revival, during the Moment and at the
 * rewind is {@link LoneWalkerMomentManager}.
 * <p>
 * Synced to every client: the queued revivals (the dead Refugee's countdown HUD) and the Moment's start and end ticks
 * (the percentage, the blood filter and the music). The rewind snapshot, the clock it restores and the Lone Walkers are
 * server only. Nothing here outlives the round: once the round stops running, everything is dropped.
 * 难民词条与孤行者时刻的回合状态，移植自 StarRailExpress 的 {@code RefugeeComponent}：复活队列、时刻的时间窗与回溯快照。由
 * Cardinal Components 在每个服务端世界 tick 驱动一次（它是 {@link ServerTickingComponent}；没有别处再驱动它）。复活、时刻期间与回溯
 * 时发生的事在 {@link LoneWalkerMomentManager}。
 * 同步给所有客户端的：排队中的复活（死去难民的倒计时 HUD）与时刻的开始、结束 tick（百分比、血色滤镜与音乐）。回溯快照、要恢复的
 * 时钟与孤行者只在服务端。这里的一切都不会活过本局：对局一停止运行就全部丢弃。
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
    /** The last Lone Walker died: rewind on the next tick, outside the kill. / 最后一名孤行者已死：下一 tick 在击杀之外回溯。 */
    private boolean rewindPending;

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

    // ==================== death listener / 死亡监听 ====================

    private static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
        if (!(victim.getWorld() instanceof ServerWorld world) || !GameWorldComponent.KEY.get(world).isRunning()) {
            return;
        }
        RefugeeComponent component = get(world);
        if (component.loneWalkers.contains(victim.getUuid())) {
            component.onLoneWalkerDeath(world);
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
        pendingRevivals.add(new RefugeeData(uuid, now, now + LoneWalkerMomentRules.REVIVE_DELAY_TICKS,
                victim.getPos()));
        victim.sendMessage(Text.translatable("message.sparkdlc.refugee.dormant"), false);
        KEY.sync(world);
    }

    /**
     * A Lone Walker of the Moment died. The Moment goes on while another one lives; otherwise the rewind runs on the next
     * tick, outside the kill that is still being settled.
     * 时刻中的一名孤行者死亡。还有别的孤行者活着时时刻继续；否则在下一 tick、正在结算的击杀之外执行回溯。
     */
    private void onLoneWalkerDeath(ServerWorld serverWorld) {
        if (!isMomentActive() || livingLoneWalker(serverWorld) != null) {
            return;
        }
        rewindPending = true;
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
            // Nothing here belongs to the next round, and the clients drop the HUD, the filter and the music.
            // 这里没有任何东西属于下一局，客户端随之撤下 HUD、滤镜与音乐。
            resetRound();
            return;
        }
        if (rewindPending) {
            rewindPending = false;
            LoneWalkerMomentManager.rewind(serverWorld, this);
        }
        if (isMomentActive() && livingLoneWalker(serverWorld) == null) {
            // A Lone Walker death that never reached KillPlayer.AFTER (the void, a disconnect): end it the same way.
            // 未经过 KillPlayer.AFTER 的孤行者死亡（虚空、断线）：以同样方式结束。
            LoneWalkerMomentManager.rewind(serverWorld, this);
        }
        trackRefugees(serverWorld, game, now);
        tickQueue(serverWorld, game, now);
        if (isMomentActive()) {
            LoneWalkerMomentManager.tickMoment(serverWorld, this, now);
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
        momentEndTick = now + LoneWalkerMomentRules.MOMENT_TICKS;
        lastTime = clockBefore;
        snapshots.clear();
        snapshots.putAll(captured);
        KEY.sync(world);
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

    int lastTime() {
        return lastTime;
    }

    Map<UUID, PlayerStatsBeforeRefugee> snapshots() {
        return Map.copyOf(snapshots);
    }

    /** Close the Moment: window, snapshot and Lone Walkers go; the queue stays. / 关闭时刻：时间窗、快照与孤行者清空；队列保留。 */
    void endMoment() {
        boolean wasActive = isMomentActive();
        momentStartTick = -1L;
        momentEndTick = -1L;
        loneWalkers.clear();
        snapshots.clear();
        rewindPending = false;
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
        rewindPending = false;
        lastTime = 0;
        if (synced) {
            KEY.sync(world);
        }
    }

    // ==================== NBT / sync ====================

    /**
     * Only the synced part is written: the queue's uuids and revival ticks and the Moment's window. Round state is not
     * meant to survive a restart, and a stale copy is dropped on the first tick outside a running round.
     * 只写同步部分：队列的 uuid 与复活 tick，以及时刻的时间窗。回合状态本就不应跨重启保存，过期的副本会在对局未运行时的第一个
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
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup lookup) {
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
