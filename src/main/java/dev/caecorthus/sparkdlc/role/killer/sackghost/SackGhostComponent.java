package dev.caecorthus.sparkdlc.role.killer.sackghost;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Stable CCA contract {@code sparkdlc:sack_ghost_player} (NEVER_COPY): the Sack Ghost's state, synced only to its
 * owner. Every timer is a remaining-tick {@link Counter} on the role's clock ({@link SackGhostClock}): the server
 * counts them down from ONE ticker ({@code SackGhostService}) with {@link #tickDown} / {@link #advanceRealm}, which
 * do not sync by themselves except when a counter reaches 0; {@link #syncIfDue} then sends the rest once every 20
 * calls. The client counts down locally between syncs unless {@link #clockPaused} says the clock stands still. Every
 * other setter syncs when it changes something.
 *
 * <p>Saved in NBT (a relog mid-round keeps the progress): stage, fear, population, the draw / realm / substitute-death
 * cooldowns and the Shroud draw. Never saved: an open realm, the shade, Shroud and Echo windows, the threat and the
 * target line (a ghost that leaves ends its realm; the round rebuilds the rest). The fields under "server only" are
 * never synced or saved: they are the bookkeeping of the server streams.</p>
 *
 * <p>Every player has the component (an art works for any holder, and its upkeep keeps its books here); only a Sack
 * Ghost's is ever started ({@link #begin}). Role assignment, Wathe's {@code ResetPlayer} and the round end clear it
 * through {@code SackGhostService.reset}.</p>
 *
 * 稳定 CCA 契约 {@code sparkdlc:sack_ghost_player}（NEVER_COPY）：布袋鬼的状态，只同步给本人。所有计时都是职业时钟
 * （{@link SackGhostClock}）上的剩余刻数 {@link Counter}：服务端由唯一的计时器（{@code SackGhostService}）用 {@link #tickDown} /
 * {@link #advanceRealm} 倒数，它们除了在计数归零时之外不会自行同步；其余由 {@link #syncIfDue} 每 20 次调用发送一次。客户端在两次
 * 同步之间本地倒数，除非 {@link #clockPaused} 表明时钟停走。其他 setter 在确有变化时同步。
 *
 * <p>存入 NBT（局中重新登录保留进度）：阶段、恐惧、人数、抽取 / 里世界 / 替死的冷却以及是否抽到过隐身。从不保存：开启中的里世界、
 * 鬼影、隐身与回响窗口、威胁与目标行（离开的布袋鬼会结束其里世界；其余由对局重建）。“仅服务端”的字段既不同步也不保存：它们是服务端
 * 各部分的账目。</p>
 *
 * <p>每名玩家都有这个组件（诡物谁持有谁能用，其维护账目记在这里）；只有布袋鬼的组件会被启动（{@link #begin}）。身份分配、Wathe 的
 * {@code ResetPlayer} 与回合结束都经 {@code SackGhostService.reset} 清空它。</p>
 */
public final class SackGhostComponent implements AutoSyncedComponent, ClientTickingComponent {
    public static final ComponentKey<SackGhostComponent> KEY = ComponentRegistry.getOrCreate(
            SackGhostRules.PLAYER_COMPONENT_ID, SackGhostComponent.class);

    /**
     * The remaining-tick counters, all on the role's clock. Stable order: it is the order on the wire.
     * 剩余刻数计数，全部走职业时钟。顺序稳定：它就是线路上的顺序。
     */
    public enum Counter {
        /** Until the next draw. Saved. / 距下次抽取。保存。 */
        DRAW_COOLDOWN(true),
        /** Until the realm can open again; starts when a realm ends. Saved. / 距里世界可再次开启；里世界结束时开始。保存。 */
        REALM_COOLDOWN(true),
        /** Left of the open realm; above 0 is "the realm is open". Use {@link #advanceRealm}. / 里世界剩余；大于 0 即开启中。 */
        REALM_REMAINING(false),
        /** Until the next melee hit (soul devour and realm melee share it). / 距下次近战（魂噬与里世界近战共用）。 */
        HIT_COOLDOWN(false),
        /** Until the substitute death is charged again. Saved. / 距替死再次就绪。保存。 */
        ESCAPE_COOLDOWN(true),
        /** Left of the shade after a substitute death. / 替死后鬼影的剩余时间。 */
        ESCAPE_REMAINING(false),
        /** Left of the Shroud. / 隐身的剩余时间。 */
        SHROUD_REMAINING(false),
        /** Left of the Echo's return window. / 回响返回窗口的剩余时间。 */
        ECHO_REMAINING(false);

        private final boolean saved;

        Counter(boolean saved) {
            this.saved = saved;
        }

        String nbtKey() {
            return "Counter" + ordinal();
        }
    }

    /**
     * One enemy on the ghost's target line: SAN 0..100, or {@link #NO_REAL_MOOD} with the virtual health 0..20 the
     * realm melee uses on such a target, and whether this realm has marked it.
     * 布袋鬼目标行上的一名敌人：SAN 0..100，或 {@link #NO_REAL_MOOD} 加上里世界近战对这类目标使用的虚拟血量 0..20，以及本次
     * 里世界是否已标记它。
     */
    public record TargetMood(int san, int virtualHealth, boolean marked) {
        public static final int NO_REAL_MOOD = -1;

        public TargetMood(int san, int virtualHealth) {
            this(san, virtualHealth, false);
        }

        public TargetMood {
            san = san < 0 ? NO_REAL_MOOD : Math.min(san, 100);
            virtualHealth = Math.clamp(virtualHealth, 0, SackGhostRules.VIRTUAL_HEALTH);
        }

        public boolean hasRealMood() {
            return san >= 0;
        }
    }

    private static final Counter[] COUNTERS = Counter.values();
    private static final String STAGE = "Stage";
    private static final String FEAR = "Fear";
    private static final String POPULATION = "Population";
    private static final String SHROUD_DRAWN = "ShroudDrawn";
    private static final int FLAG_BODY_THREAT = 1;
    private static final int FLAG_SHROUD_DRAWN = 2;
    private static final int FLAG_CLOCK_PAUSED = 4;

    private final PlayerEntity player;

    // Synced to the owner. / 同步给本人。
    private int stage;
    private float fear;
    private int population = SackGhostRules.MIN_POPULATION;
    private final int[] counters = new int[COUNTERS.length];
    private int realmDuration;
    private int realmElapsed;
    private int threat;
    private boolean bodyThreat;
    private int markCount;
    private boolean shroudDrawn;
    private boolean clockPaused;
    private Map<Integer, TargetMood> targetMoods = Map.of();

    // Server only: never synced, never saved. / 仅服务端：不同步，不保存。
    private boolean countersDirty;
    private int syncClock;
    private int announcedStage;
    private int bodyEntityId = -1;
    private @Nullable Vec3d bodyOrigin;
    private float bodyYaw;
    private final LinkedHashSet<UUID> marks = new LinkedHashSet<>();
    private final Map<UUID, Integer> virtualHealth = new HashMap<>();
    private @Nullable Vec3d echoOrigin;
    private @Nullable RegistryKey<World> echoWorld;
    private boolean echoConsumes;
    private int wailRemaining;
    private final Map<UUID, Integer> wailExposure = new HashMap<>();
    private final Map<UUID, Integer> parasites = new LinkedHashMap<>();

    public SackGhostComponent(PlayerEntity player) {
        this.player = player;
    }

    // ---- Progress / 进度 ----

    /** 0 = not started this round, else 1..4. / 0 = 本局尚未启动，否则为 1..4。 */
    public int stage() {
        return stage;
    }

    /** Whether the round started this ghost. / 本局是否已启动这名布袋鬼。 */
    public boolean started() {
        return stage > SackGhostRules.STAGE_NOT_STARTED;
    }

    /** Real SAN this ghost removed this round. / 这名布袋鬼本局实际削掉的 SAN。 */
    public float fear() {
        return fear;
    }

    /** The round's starting player count the thresholds and the draw cooldown use. / 门槛与抽取冷却所用的开局人数。 */
    public int population() {
        return population;
    }

    /**
     * Server only: starts the role for this round. Stage 1, no fear, the starting player count, the draw cooldown
     * full, every other counter and flag cleared.
     * 仅服务端：为本局启动该职业。1 阶段、恐惧为 0、记录开局人数、抽取冷却为满，其余计数与标记全部清零。
     */
    public void begin(int population) {
        resetState();
        this.stage = SackGhostRules.MIN_STAGE;
        this.announcedStage = SackGhostRules.MIN_STAGE;
        this.population = Math.max(SackGhostRules.MIN_POPULATION, population);
        counters[Counter.DRAW_COOLDOWN.ordinal()] = SackGhostRules.drawCooldownTicks(this.population);
        sync();
    }

    /**
     * Server only: sets the stage (0..4) and syncs a change; the ticker announces a higher one. For a
     * {@link #started()} component: a stage given to one that never began passes for a start, so the ticker would skip
     * {@link #begin} and its population and draw cooldown.
     * 仅服务端：设置阶段（0..4），有变化时同步；更高的阶段由计时器播报。用于已 {@link #started()} 的组件：给从未启动的组件设置阶段会被
     * 当作已启动，计时器便会跳过 {@link #begin}，缺少其中的人数与抽取冷却。
     */
    public void setStage(int stage) {
        int next = Math.clamp(stage, SackGhostRules.STAGE_NOT_STARTED, SackGhostRules.MAX_STAGE);
        if (next != this.stage) {
            this.stage = next;
            sync();
        }
    }

    /** Server only: sets the fear and syncs a change; the stage is left alone. / 仅服务端：设置恐惧并在变化时同步；不动阶段。 */
    public void setFear(float fear) {
        float next = Float.isFinite(fear) ? Math.max(0.0F, fear) : 0.0F;
        if (next != this.fear) {
            this.fear = next;
            sync();
        }
    }

    public void setPopulation(int population) {
        int next = Math.max(SackGhostRules.MIN_POPULATION, population);
        if (next != this.population) {
            this.population = next;
            sync();
        }
    }

    /**
     * Server only: adds really removed SAN ({@link SackGhostMood#drain}'s answer) to the fear and raises the stage
     * the new total earns (never lowers it). Does nothing for a component that was not started, so an art's holder
     * who is no Sack Ghost may call it. Returns the stage after the call. The fear itself reaches the client with the
     * next {@link #syncIfDue}; a stage change syncs at once. The one who announces a new stage compares
     * {@link #stage()} with {@link #announcedStage()}.
     * 仅服务端：把实际削掉的 SAN（{@link SackGhostMood#drain} 的返回值）计入恐惧，并把阶段提升到新总量对应的阶段（从不降低）。
     * 未启动的组件不做任何事，因此不是布袋鬼的诡物持有者也可以调用。返回调用后的阶段。恐惧本身随下一次 {@link #syncIfDue} 到达客户端；
     * 阶段变化立即同步。负责播报新阶段的一方比较 {@link #stage()} 与 {@link #announcedStage()}。
     */
    public int addFear(float removedSan) {
        if (!started() || !(removedSan > 0.0F) || !Float.isFinite(removedSan)) {
            return stage;
        }
        fear += removedSan;
        countersDirty = true;
        int earned = SackGhostRules.stageForFear(fear, population);
        if (earned > stage) {
            stage = earned;
            sync();
        }
        return stage;
    }

    /** Whether a Shroud was drawn this round (once per round). / 本局是否已抽到过隐身（每局一次）。 */
    public boolean shroudDrawn() {
        return shroudDrawn;
    }

    public void setShroudDrawn(boolean drawn) {
        if (drawn != shroudDrawn) {
            shroudDrawn = drawn;
            sync();
        }
    }

    // ---- Counters / 计数 ----

    /** Remaining ticks of {@code counter}, never negative. / {@code counter} 的剩余刻数，不为负。 */
    public int get(Counter counter) {
        return counters[counter.ordinal()];
    }

    /** Server only: sets a counter exactly (floored at 0) and syncs a change. / 仅服务端：精确设置计数（下限 0），变化时同步。 */
    public void set(Counter counter, int ticks) {
        int next = Math.max(0, ticks);
        if (counters[counter.ordinal()] != next) {
            counters[counter.ordinal()] = next;
            sync();
        }
    }

    /**
     * Server only: one tick off {@code counter}, without a sync of its own. True on the tick it reaches 0, which is
     * synced at once; false when it was already 0 or is still running.
     * 仅服务端：{@code counter} 减一刻，本身不同步。在归零的那一刻返回 true 并立即同步；原本就是 0 或仍在倒数时返回 false。
     */
    public boolean tickDown(Counter counter) {
        int index = counter.ordinal();
        if (counters[index] <= 0) {
            return false;
        }
        counters[index]--;
        if (counters[index] == 0) {
            sync();
            return true;
        }
        countersDirty = true;
        return false;
    }

    /**
     * Server only, once per unpaused server tick, after the tick-downs: syncs what they changed once every
     * {@link SackGhostRules#SYNC_INTERVAL_TICKS} calls.
     * 仅服务端，每个未暂停的服务端刻在各项倒数之后调用一次：每 {@link SackGhostRules#SYNC_INTERVAL_TICKS} 次调用同步一次倒数造成的变化。
     */
    public void syncIfDue() {
        if (++syncClock >= SackGhostRules.SYNC_INTERVAL_TICKS) {
            syncClock = 0;
            if (countersDirty) {
                sync();
            }
        }
    }

    public int drawCooldown() {
        return get(Counter.DRAW_COOLDOWN);
    }

    public void setDrawCooldown(int ticks) {
        set(Counter.DRAW_COOLDOWN, ticks);
    }

    public int realmCooldown() {
        return get(Counter.REALM_COOLDOWN);
    }

    public void setRealmCooldown(int ticks) {
        set(Counter.REALM_COOLDOWN, ticks);
    }

    public int hitCooldown() {
        return get(Counter.HIT_COOLDOWN);
    }

    public void setHitCooldown(int ticks) {
        set(Counter.HIT_COOLDOWN, ticks);
    }

    public int escapeCooldown() {
        return get(Counter.ESCAPE_COOLDOWN);
    }

    public void setEscapeCooldown(int ticks) {
        set(Counter.ESCAPE_COOLDOWN, ticks);
    }

    /** Above 0 while the shade lasts. / 鬼影持续期间大于 0。 */
    public int escapeRemaining() {
        return get(Counter.ESCAPE_REMAINING);
    }

    public void setEscapeRemaining(int ticks) {
        set(Counter.ESCAPE_REMAINING, ticks);
    }

    public int shroudRemaining() {
        return get(Counter.SHROUD_REMAINING);
    }

    public void setShroudRemaining(int ticks) {
        set(Counter.SHROUD_REMAINING, ticks);
    }

    public int echoRemaining() {
        return get(Counter.ECHO_REMAINING);
    }

    public void setEchoRemaining(int ticks) {
        set(Counter.ECHO_REMAINING, ticks);
    }

    /**
     * Whether the role's clock stands still (safe time, time stop, no ACTIVE round); the client stops its local
     * countdown while it does. / 职业时钟是否停走（安全时间、时停、没有 ACTIVE 回合）；停走期间客户端不做本地倒数。
     */
    public boolean clockPaused() {
        return clockPaused;
    }

    /** Server only: the ticker reports the clock; syncs a change. / 仅服务端：计时器报告时钟状态；变化时同步。 */
    public void setClockPaused(boolean paused) {
        if (paused != clockPaused) {
            clockPaused = paused;
            sync();
        }
    }

    // ---- Realm / 里世界 ----

    /** Left of the open realm; 0 when none is open. / 开启中的里世界的剩余时间；没有开启时为 0。 */
    public int realmRemaining() {
        return get(Counter.REALM_REMAINING);
    }

    public boolean realmOpen() {
        return realmRemaining() > 0;
    }

    /** The open realm's full length, fixed at the opening. / 开启中的里世界的总时长，开启时确定。 */
    public int realmDuration() {
        return realmDuration;
    }

    /** Realm ticks since the opening. / 里世界开启以来经过的刻数。 */
    public int realmElapsed() {
        return realmElapsed;
    }

    /** Server only: opens the realm's timer for {@code duration} ticks. / 仅服务端：以 {@code duration} 刻开启里世界计时。 */
    public void openRealm(int duration) {
        int length = Math.max(1, duration);
        counters[Counter.REALM_REMAINING.ordinal()] = length;
        realmDuration = length;
        realmElapsed = 0;
        sync();
    }

    /**
     * Server only: one realm tick (remaining down, elapsed up), without a sync of its own. True on the tick the
     * timer reaches 0 (the natural end), which is synced at once.
     * 仅服务端：里世界走一刻（剩余减一、已过加一），本身不同步。计时归零（自然结束）的那一刻返回 true 并立即同步。
     */
    public boolean advanceRealm() {
        if (!realmOpen()) {
            return false;
        }
        realmElapsed++;
        return tickDown(Counter.REALM_REMAINING);
    }

    /**
     * Server only: the realm's timer is over, whatever ended it. The remaining, duration and elapsed ticks become 0;
     * marks, body and virtual health are the caller's to clear.
     * 仅服务端：里世界计时结束，无论因何结束。剩余、总时长与已过刻数归 0；标记、本体与虚拟血量由调用方清理。
     */
    public void closeRealm() {
        if (realmOpen() || realmDuration != 0 || realmElapsed != 0) {
            counters[Counter.REALM_REMAINING.ordinal()] = 0;
            realmDuration = 0;
            realmElapsed = 0;
            sync();
        }
    }

    // ---- Gun threat / 枪械威胁 ----

    /** 0 none, 1 a gun carried nearby, 2 a gun held nearby. / 0 无，1 附近有人携带枪，2 附近有人手持枪。 */
    public int threat() {
        return threat;
    }

    /** Whether the threat was measured around the body, not the ghost. / 威胁是否以本体而不是鬼为中心测得。 */
    public boolean bodyThreat() {
        return bodyThreat;
    }

    public void setThreat(int threat, boolean aroundBody) {
        int next = Math.clamp(threat, SackGhostRules.THREAT_NONE, SackGhostRules.THREAT_HELD);
        if (next != this.threat || aroundBody != this.bodyThreat) {
            this.threat = next;
            this.bodyThreat = aroundBody;
            sync();
        }
    }

    // ---- Target line / 目标行 ----

    /**
     * Entity id to SAN (or no real mood, with virtual health) of the enemies within 64 blocks, refreshed by the
     * server every 20 ticks; at most 64 entries. Drives the HUD target line and the low-mood instinct highlight.
     * 64 格内敌人的实体 id 到 SAN（或“没有真实心情值”及虚拟血量），服务端每 20 刻刷新；至多 64 项。驱动 HUD 目标行与低心情值的本能高亮。
     */
    public Map<Integer, TargetMood> targetMoods() {
        return targetMoods;
    }

    public @Nullable TargetMood targetMood(int entityId) {
        return targetMoods.get(entityId);
    }

    /** Server only: replaces the map (the first 64 entries are kept) and syncs a change. / 仅服务端：替换整张表（保留前 64 项）。 */
    public void setTargetMoods(Map<Integer, TargetMood> moods) {
        Map<Integer, TargetMood> next = new LinkedHashMap<>();
        for (Map.Entry<Integer, TargetMood> entry : moods.entrySet()) {
            if (next.size() >= SackGhostRules.MAX_TARGET_MOODS) {
                break;
            }
            if (entry.getKey() != null && entry.getValue() != null) {
                next.put(entry.getKey(), entry.getValue());
            }
        }
        if (!next.equals(targetMoods)) {
            targetMoods = Collections.unmodifiableMap(next);
            sync();
        }
    }

    // ---- Marks / 标记 ----

    /**
     * How many players are marked. Who is marked reaches the client only for the enemies on the target line
     * ({@link TargetMood#marked}).
     * 被标记的人数。谁被标记，客户端只能从目标行上的敌人得知（{@link TargetMood#marked}）。
     */
    public int markCount() {
        return markCount;
    }

    /** Server only: the marked players in marking order (read-only view). / 仅服务端：按标记顺序排列的被标记玩家（只读视图）。 */
    public Set<UUID> marks() {
        return Collections.unmodifiableSet(marks);
    }

    public boolean isMarked(UUID victim) {
        return marks.contains(victim);
    }

    /** Server only: marks a player; false when already marked or 128 are. / 仅服务端：标记一名玩家；已标记或已满 128 人时为 false。 */
    public boolean mark(UUID victim) {
        if (marks.size() >= SackGhostRules.MAX_MARKS || !marks.add(victim)) {
            return false;
        }
        syncMarkCount();
        return true;
    }

    public boolean unmark(UUID victim) {
        if (!marks.remove(victim)) {
            return false;
        }
        syncMarkCount();
        return true;
    }

    public void clearMarks() {
        if (!marks.isEmpty()) {
            marks.clear();
            syncMarkCount();
        }
    }

    private void syncMarkCount() {
        if (markCount != marks.size()) {
            markCount = marks.size();
            sync();
        }
    }

    // ---- Server only bookkeeping / 仅服务端的账目 ----

    /** Server only: the last stage whose unlock lines were sent. / 仅服务端：已发送过解锁提示的最后一个阶段。 */
    public int announcedStage() {
        return announcedStage;
    }

    public void setAnnouncedStage(int stage) {
        announcedStage = stage;
    }

    /** Server only: entity id of the body the open realm left behind, or -1. / 仅服务端：开启中的里世界留下的本体实体 id，或 -1。 */
    public int bodyEntityId() {
        return bodyEntityId;
    }

    /** Server only: where the body lies, or null. / 仅服务端：本体所在位置，或 null。 */
    public @Nullable Vec3d bodyOrigin() {
        return bodyOrigin;
    }

    /** Server only: the ghost's yaw at the opening, restored on return. / 仅服务端：开启时布袋鬼的朝向，返回时恢复。 */
    public float bodyYaw() {
        return bodyYaw;
    }

    public void setBody(int entityId, Vec3d origin, float yaw) {
        bodyEntityId = entityId;
        bodyOrigin = origin;
        bodyYaw = yaw;
    }

    public void clearBody() {
        bodyEntityId = -1;
        bodyOrigin = null;
        bodyYaw = 0.0F;
    }

    /** Server only: a no-real-mood target's virtual health this realm (20 until hit). / 仅服务端：本次里世界中该目标的虚拟血量。 */
    public int virtualHealth(UUID target) {
        return virtualHealth.getOrDefault(target, SackGhostRules.VIRTUAL_HEALTH);
    }

    /** Server only: takes {@code damage} off the pool and returns what is left (0 = mark). / 仅服务端：扣除虚拟血量并返回剩余。 */
    public int damageVirtualHealth(UUID target, int damage) {
        int left = Math.max(0, virtualHealth(target) - Math.max(0, damage));
        virtualHealth.put(target, left);
        return left;
    }

    /** Server only: {@code target} is a full target again, as at the round start. / 仅服务端：{@code target} 重新成为满额目标，与开局时相同。 */
    public void forgetVirtualHealth(UUID target) {
        virtualHealth.remove(target);
    }

    public void clearVirtualHealth() {
        virtualHealth.clear();
    }

    /** Server only: where a pending Echo started, or null. / 仅服务端：待返回的回响的起点，或 null。 */
    public @Nullable Vec3d echoOrigin() {
        return echoOrigin;
    }

    public @Nullable RegistryKey<World> echoWorld() {
        return echoWorld;
    }

    /** Server only: the consumption roll made at the Echo's first cast. / 仅服务端：回响第一次施放时掷出的消耗结果。 */
    public boolean echoConsumes() {
        return echoConsumes;
    }

    public void setEcho(Vec3d origin, RegistryKey<World> world, boolean consumes) {
        echoOrigin = origin;
        echoWorld = world;
        echoConsumes = consumes;
    }

    public void clearEcho() {
        echoOrigin = null;
        echoWorld = null;
        echoConsumes = false;
    }

    /** Server only: left of a running Wail (the arts' upkeep counts it). / 仅服务端：进行中的怨声的剩余时间（由诡物维护倒数）。 */
    public int wailRemaining() {
        return wailRemaining;
    }

    public void setWailRemaining(int ticks) {
        wailRemaining = Math.max(0, ticks);
        if (wailRemaining == 0) {
            wailExposure.clear();
        }
    }

    /** Server only: continuous Wail exposure ticks by victim (mutable). / 仅服务端：各受害者连续暴露于怨声的刻数（可变）。 */
    public Map<UUID, Integer> wailExposure() {
        return wailExposure;
    }

    /** Server only: remaining Parasite ticks by victim, in casting order (mutable). / 仅服务端：各受害者的寄生剩余刻数（可变）。 */
    public Map<UUID, Integer> parasites() {
        return parasites;
    }

    // ---- Clear / 清空 ----

    /** Server only: a fresh round, not started; syncs a change. / 仅服务端：新的一局、尚未启动；有变化时同步。 */
    public void clear() {
        if (isBlank()) {
            return;
        }
        resetState();
        sync();
    }

    private boolean isBlank() {
        for (int counter : counters) {
            if (counter != 0) {
                return false;
            }
        }
        return stage == 0 && fear == 0.0F && population == SackGhostRules.MIN_POPULATION && realmDuration == 0
                && realmElapsed == 0 && threat == 0 && !bodyThreat && markCount == 0 && !shroudDrawn && !clockPaused
                && targetMoods.isEmpty() && marks.isEmpty() && virtualHealth.isEmpty() && bodyEntityId == -1
                && echoOrigin == null && wailRemaining == 0 && wailExposure.isEmpty() && parasites.isEmpty()
                && announcedStage == 0;
    }

    private void resetState() {
        stage = SackGhostRules.STAGE_NOT_STARTED;
        fear = 0.0F;
        population = SackGhostRules.MIN_POPULATION;
        java.util.Arrays.fill(counters, 0);
        realmDuration = 0;
        realmElapsed = 0;
        threat = SackGhostRules.THREAT_NONE;
        bodyThreat = false;
        markCount = 0;
        shroudDrawn = false;
        clockPaused = false;
        targetMoods = Map.of();
        announcedStage = SackGhostRules.STAGE_NOT_STARTED;
        marks.clear();
        virtualHealth.clear();
        clearBody();
        clearEcho();
        wailRemaining = 0;
        wailExposure.clear();
        parasites.clear();
    }

    // ---- Sync and storage / 同步与存储 ----

    private void sync() {
        countersDirty = false;
        if (player instanceof ServerPlayerEntity) {
            KEY.sync(player);
        }
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity recipient) {
        return recipient == player;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeByte(stage);
        buf.writeFloat(fear);
        buf.writeVarInt(population);
        for (int counter : counters) {
            buf.writeVarInt(counter);
        }
        buf.writeVarInt(realmDuration);
        buf.writeVarInt(realmElapsed);
        buf.writeByte(threat);
        buf.writeByte((bodyThreat ? FLAG_BODY_THREAT : 0) | (shroudDrawn ? FLAG_SHROUD_DRAWN : 0)
                | (clockPaused ? FLAG_CLOCK_PAUSED : 0));
        buf.writeVarInt(markCount);
        buf.writeByte(targetMoods.size());
        for (Map.Entry<Integer, TargetMood> entry : targetMoods.entrySet()) {
            buf.writeVarInt(entry.getKey());
            buf.writeByte(entry.getValue().san());
            buf.writeByte(entry.getValue().virtualHealth());
            buf.writeBoolean(entry.getValue().marked());
        }
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        stage = Math.clamp(buf.readByte(), SackGhostRules.STAGE_NOT_STARTED, SackGhostRules.MAX_STAGE);
        fear = buf.readFloat();
        population = Math.max(SackGhostRules.MIN_POPULATION, buf.readVarInt());
        for (int i = 0; i < counters.length; i++) {
            counters[i] = Math.max(0, buf.readVarInt());
        }
        realmDuration = Math.max(0, buf.readVarInt());
        realmElapsed = Math.max(0, buf.readVarInt());
        threat = Math.clamp(buf.readByte(), SackGhostRules.THREAT_NONE, SackGhostRules.THREAT_HELD);
        int flags = buf.readByte();
        bodyThreat = (flags & FLAG_BODY_THREAT) != 0;
        shroudDrawn = (flags & FLAG_SHROUD_DRAWN) != 0;
        clockPaused = (flags & FLAG_CLOCK_PAUSED) != 0;
        markCount = Math.max(0, buf.readVarInt());
        int size = Math.min(buf.readUnsignedByte(), SackGhostRules.MAX_TARGET_MOODS);
        Map<Integer, TargetMood> moods = new LinkedHashMap<>();
        for (int i = 0; i < size; i++) {
            int entityId = buf.readVarInt();
            int san = buf.readByte();
            int health = buf.readByte();
            boolean marked = buf.readBoolean();
            moods.put(entityId, new TargetMood(san, health, marked));
        }
        targetMoods = Collections.unmodifiableMap(moods);
    }

    /**
     * The client's local countdown between two syncs: every counter one tick down and the realm's elapsed time one
     * up, unless the server said the clock stands still.
     * 客户端在两次同步之间的本地倒数：每项计数减一刻、里世界已过时间加一刻，除非服务端表明时钟停走。
     */
    @Override
    public void clientTick() {
        if (clockPaused) {
            return;
        }
        if (counters[Counter.REALM_REMAINING.ordinal()] > 0) {
            realmElapsed++;
        }
        for (int i = 0; i < counters.length; i++) {
            if (counters[i] > 0) {
                counters[i]--;
            }
        }
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        resetState();
        stage = Math.clamp(tag.getInt(STAGE), SackGhostRules.STAGE_NOT_STARTED, SackGhostRules.MAX_STAGE);
        announcedStage = stage;
        float savedFear = tag.getFloat(FEAR);
        fear = Float.isFinite(savedFear) ? Math.max(0.0F, savedFear) : 0.0F;
        population = Math.max(SackGhostRules.MIN_POPULATION, tag.getInt(POPULATION));
        shroudDrawn = tag.getBoolean(SHROUD_DRAWN);
        for (Counter counter : COUNTERS) {
            if (counter.saved) {
                counters[counter.ordinal()] = Math.max(0, tag.getInt(counter.nbtKey()));
            }
        }
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (stage == SackGhostRules.STAGE_NOT_STARTED) {
            return;
        }
        tag.putInt(STAGE, stage);
        tag.putFloat(FEAR, fear);
        tag.putInt(POPULATION, population);
        tag.putBoolean(SHROUD_DRAWN, shroudDrawn);
        for (Counter counter : COUNTERS) {
            if (counter.saved && counters[counter.ordinal()] > 0) {
                tag.putInt(counter.nbtKey(), counters[counter.ordinal()]);
            }
        }
    }

    // ---- Core stream: the ticker's own clock / 核心部分：计时器自己的时钟 ----

    // Server only: never synced, never saved, never cleared (only its remainder is read).
    // 仅服务端：不同步、不保存、不清零（只读取它的余数）。
    private int roleClock;

    /**
     * Server only: counts one unpaused tick of the role's ticker and returns the new count. The ticker reads it
     * modulo its intervals (the gun warning every 5 ticks, the target line every 20), so the count itself means
     * nothing and survives a {@link #clear}.
     * 仅服务端：给职业计时器记一个未暂停的刻并返回新的计数。计时器按各自的间隔取余读取它（枪械警示每 5 刻、目标行每 20 刻），因此
     * 计数本身没有含义，{@link #clear} 也不会动它。
     */
    public int advanceRoleClock() {
        return ++roleClock;
    }
}
