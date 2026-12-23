package dev.caecorthus.sparkdlc.role.killer.natsume;

import dev.caecorthus.sparkdlc.cooldown.api.RoleSkillCooldownStore;
import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTasks;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Stable CCA contract {@code sparkdlc:natsume_anan_player} (NEVER_COPY, appended last), on every player. Server
 * authoritative; every deadline is an absolute world tick. On any hypnotised player (any role): the hypnosis end tick,
 * its caster and world, whether the window keeps the blindness for its whole length (skill 1) or not (Book Fangs), and
 * whether her purple tasks follow when it runs out; on any player: the purple-task mask (bit {@code 1 << ordinal} of
 * Wathe's {@code PlayerMoodComponent.Task}). On 夏目安安 herself: the special-task bit mask, knife-hit count, task
 * remainder towards the next charge, hypnosis charges (0 to {@link NatsumeRules#MAX_CHARGES}), the 20 s mania end and
 * the two cooldown ready ticks (hypnosis and Book Fangs). Synced to the owner only: the shown seconds of both cooldowns
 * and of the hypnosis, the purple mask, charges, special-task masks, knife hits and the mania flag; the client never
 * predicts them. {@link #isHypnotised()} and {@link #isLocked()} read the shown hypnosis second on both sides, so the
 * item and skill locks and the HUD agree with the server. Role assignment, Wathe's {@code ResetPlayer}, death (unless
 * Last Stand intercepts it) and round end clear everything. The forced-cooldown stores {@code sparkdlc:natsume_hypnosis}
 * and {@code sparkdlc:natsume_book_fangs} only ever raise their ready tick. Also on her: the task marks of her skill-1
 * casts ({@link NatsumeTaskMarks}; marked player and deadline tick, server only, never saved), of which the owner
 * receives only the marked players, appended last to the sync packet, for her pink instinct outline.
 * 稳定 CCA 契约 {@code sparkdlc:natsume_anan_player}（NEVER_COPY，追加在最后），每名玩家都有。服务端权威，所有期限都是绝对
 * 世界刻。任何被催眠者身上（任何职业）：催眠结束刻、施放者与所在世界、窗口是否在整个时长内保持失明（技能一）或否（书页尖牙），
 * 以及窗口结束时是否接着获得她的紫色任务；任何玩家身上：紫色任务掩码（Wathe {@code PlayerMoodComponent.Task} 的
 * {@code 1 << ordinal} 位）。夏目安安自己身上：特殊任务位掩码、持刀击打次数、距下一次催眠次数的任务余数、催眠次数（0 到
 * {@link NatsumeRules#MAX_CHARGES}）、20 秒疯魔结束刻，以及两个冷却就绪刻（催眠与书页尖牙）。只同步给本人：两个冷却与催眠的
 * 显示秒数、紫色掩码、催眠次数、特殊任务掩码、击打次数以及疯魔标志；客户端从不预测。{@link #isHypnotised()} 与
 * {@link #isLocked()} 在两端都读取显示的催眠秒数，因此道具与技能锁、HUD 与服务端一致。身份分配、Wathe 的 {@code ResetPlayer}、
 * 死亡（背水一战拦截时除外）与回合结束都会清空全部状态。强制冷却存储 {@code sparkdlc:natsume_hypnosis} 与
 * {@code sparkdlc:natsume_book_fangs} 只会把各自的就绪刻推后。她身上还有技能一施放的任务标记（{@link NatsumeTaskMarks}；被标记者
 * 与期限刻，仅服务端，不存档），本人只收到被标记者名单（追加在同步包末尾），用于她的粉色本能描边。
 */
public final class NatsumeComponent implements AutoSyncedComponent {
    public static final ComponentKey<NatsumeComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("natsume_anan_player"),
            NatsumeComponent.class
    );
    static final String COOLDOWN_READY_TICK = "CooldownReadyTick";
    static final String FANGS_COOLDOWN_READY_TICK = "FangsCooldownReadyTick";
    /**
     * NBT key of the purple tasks: a list of Wathe {@code PlayerMoodComponent.Task} constant names.
     * 紫色任务的 NBT 键：Wathe {@code PlayerMoodComponent.Task} 常量名的列表。
     */
    static final String PURPLE_TASKS = "PurpleTasks";
    /**
     * Migration: the single purple task of the PR #21 rework (a constant name, or an int ordinal of its earliest
     * builds); read as a one-bit mask when {@link #PURPLE_TASKS} is absent, never written.
     * 迁移：PR #21 重做的单个紫色任务（常量名，或其最早版本写入的整数序号）；没有 {@link #PURPLE_TASKS} 时读作只有一位的掩码，
     * 不再写入。
     */
    static final String LEGACY_PURPLE_TASK = "PurpleTask";
    private static final int ALL_PURPLE = (1 << ExtraMoodTasks.builtIns().length) - 1; // purple tasks are Wathe's own four / 紫色任务只有 Wathe 的四种

    private final PlayerEntity player;
    /** Server only: hypnosis window. / 仅服务端：催眠窗口。 */
    private long hypnosisEndTick;
    private @Nullable UUID hypnosisCaster;
    private @Nullable RegistryKey<World> hypnosisWorld;
    private boolean blindWholeWindow;
    private boolean purpleOnEnd;
    /** Server only: 夏目安安's special tasks and mania. / 仅服务端：夏目安安的特殊任务与疯魔。 */
    long maniaUntil;
    long corpseTicks;
    long aloneTicks;
    @Nullable UUID watchedCorpse;
    int taskMask;
    int activeTaskMask;
    int knifeHits;
    int completedRemainder;
    private int charges;
    private boolean manic;
    private long cooldownReadyTick;
    private long fangsCooldownReadyTick;
    private int purpleMask;
    /** Shown seconds, synced to the owner. / 显示秒数，同步给本人。 */
    private int hypnosisSeconds;
    private int cooldownSeconds;
    private int fangsCooldownSeconds;
    /** Server only: her task marks, marked player → deadline tick. / 仅服务端：她的任务标记，被标记者 → 期限刻。 */
    private final Map<UUID, Long> taskMarks = new LinkedHashMap<>();
    /**
     * Client copy of the marked players, replaced whole on each sync: the instinct listener may read it off the client
     * thread (Entity Culling), so it is an immutable set behind a volatile field.
     * 被标记者的客户端副本，每次同步整体替换：本能监听器可能在客户端线程之外（Entity Culling）读取它，因此是 volatile 字段后的
     * 不可变集合。
     */
    private volatile Set<UUID> shownTaskMarks = Set.of();
    /**
     * World tick of the last "blocked" action-bar notice on this side; transient (never synced or saved).
     * 本端上一次"被封锁"动作栏提示的世界刻；仅为临时值（不同步、不存档）。
     */
    private long lastBlockedNoticeTick = -1L;

    public NatsumeComponent(PlayerEntity player) {
        this.player = player;
    }

    long lastBlockedNoticeTick() {
        return lastBlockedNoticeTick;
    }

    void markBlockedNotice(long tick) {
        lastBlockedNoticeTick = tick;
    }

    // ---- Hypnosis / 催眠 ----

    /**
     * Stable: whether this player is hypnotised right now (both sides; the client sees only its own).
     * 稳定接口：该玩家此刻是否被催眠（两端可用；客户端只能看到自己的）。
     */
    public boolean isHypnotised() {
        return hypnosisSeconds > 0;
    }

    /**
     * Stable: whether items, attacks and role skills are locked out. Owner decision: every hypnotised player is
     * locked, whatever their faction, so this equals {@link #isHypnotised()}.
     * 稳定接口：道具、攻击与职业技能是否被封锁。所有者决定：无论阵营，被催眠者一律被封锁，因此与 {@link #isHypnotised()} 相同。
     */
    public boolean isLocked() {
        return isHypnotised();
    }

    /** Stable: whole hypnosis seconds left, 0 when not hypnotised. / 稳定接口：剩余催眠整秒，未被催眠为 0。 */
    public int getHypnosisSeconds() {
        return hypnosisSeconds;
    }

    /** Server only: whether a hypnosis window is stored. / 仅服务端：是否存有催眠窗口。 */
    boolean hasHypnosis() {
        return hypnosisEndTick > 0L;
    }

    long hypnosisEndTick() {
        return hypnosisEndTick;
    }

    @Nullable UUID hypnosisCaster() {
        return hypnosisCaster;
    }

    @Nullable RegistryKey<World> hypnosisWorld() {
        return hypnosisWorld;
    }

    /** Server only: whether the window refreshes blindness for its whole length. / 仅服务端：窗口是否全程刷新失明。 */
    boolean blindWholeWindow() {
        return blindWholeWindow;
    }

    /**
     * Server only: whether her purple tasks are assigned when this window runs out naturally.
     * 仅服务端：此窗口自然结束时是否发放她的紫色任务。
     */
    boolean purpleOnEnd() {
        return purpleOnEnd;
    }

    /** Server only; the Bell Ringer's Echo clears it. / 仅服务端；敲钟人的回响会清除它。 */
    void setPurpleOnEnd(boolean value) {
        purpleOnEnd = value;
    }

    /**
     * Server only: starts (or extends, never shortens) the hypnosis window ending at {@code endTick} and syncs the
     * shown second at once, so the locks hold from the cast onwards. Both flags are sticky: once true, they stay true
     * until this window ends. The caster is the latest one ({@code null} for none).
     * 仅服务端：开始（或延长，绝不缩短）在 {@code endTick} 结束的催眠窗口，并立即同步显示秒数，使封锁从施放起即生效。两个标志
     * 都是粘性的：一旦为 true，直到本窗口结束都保持 true。施放者为最近一次的施放者（没有时为 {@code null}）。
     */
    void startHypnosis(@Nullable UUID caster, RegistryKey<World> world, long endTick, long now,
                       boolean blindWhole, boolean purple) {
        hypnosisEndTick = Math.max(hypnosisEndTick, endTick);
        hypnosisCaster = caster;
        hypnosisWorld = world;
        blindWholeWindow |= blindWhole;
        purpleOnEnd |= purple;
        refreshHypnosisSeconds(now);
    }

    /**
     * Server only: recomputes the shown hypnosis second at world time {@code now}; true (and synced) when it changed.
     * 仅服务端：按世界时间 {@code now} 重新计算显示的催眠秒数；有变化时返回 true 并同步。
     */
    boolean refreshHypnosisSeconds(long now) {
        int next = hasHypnosis() ? NatsumeRules.secondsLeft(hypnosisEndTick, now) : 0;
        if (next == hypnosisSeconds) {
            return false;
        }
        hypnosisSeconds = next;
        sync();
        return true;
    }

    /** Server only: drops the hypnosis window and its flags, and syncs. / 仅服务端：清除催眠窗口及其标志并同步。 */
    void endHypnosis() {
        hypnosisEndTick = 0L;
        hypnosisCaster = null;
        hypnosisWorld = null;
        blindWholeWindow = false;
        purpleOnEnd = false;
        if (hypnosisSeconds != 0) {
            hypnosisSeconds = 0;
            sync();
        }
    }

    // ---- Purple tasks / 紫色任务 ----

    /** Stable: purple-task mask, bit {@code 1 << Task.ordinal()}. / 稳定接口：紫色任务掩码，位为 {@code 1 << Task.ordinal()}。 */
    public int purpleMask() {
        return purpleMask;
    }

    /** Stable: whether {@code task} is one of this player's purple tasks. / 稳定接口：{@code task} 是否为该玩家的紫色任务。 */
    public boolean hasPurple(@Nullable PlayerMoodComponent.Task task) {
        return task != null && (purpleMask & (1 << task.ordinal())) != 0;
    }

    /** Stable: whether any purple task is pending. / 稳定接口：是否有未完成的紫色任务。 */
    public boolean hasAnyPurple() {
        return purpleMask != 0;
    }

    /** Server only: sets the purple mask (unknown bits dropped) and syncs a change. / 仅服务端：设置紫色掩码（丢弃未知位），有变化时同步。 */
    void setPurpleMask(int mask) {
        int next = mask & ALL_PURPLE;
        if (next != purpleMask) {
            purpleMask = next;
            sync();
        }
    }

    // ---- Special tasks, charges and mania / 特殊任务、催眠次数与疯魔 ----

    public int charges() { return charges; }
    public int activeTaskMask() { return activeTaskMask; }
    public int taskMask() { return taskMask; }
    public int knifeHits() { return knifeHits; }
    public boolean isManic() { return manic; }

    void setMania(long until) {
        maniaUntil = until;
        manic = until != 0;
        sync();
    }

    void spendCharge() {
        charges = Math.max(0, charges - 1);
        sync();
    }

    void completeTask(int bit) {
        if ((activeTaskMask & bit) == 0) return;
        activeTaskMask &= ~bit;
        taskMask |= bit;
        completedRemainder++;
        if (completedRemainder == 2) {
            charges = Math.min(NatsumeRules.MAX_CHARGES, charges + 1);
            completedRemainder = 0;
        }
        if (taskMask == 15) resetSpecialTasks();
        sync();
    }

    int resetSpecialTasks() {
        int unfinished = Integer.bitCount(activeTaskMask);
        activeTaskMask = 0;
        taskMask = 0;
        knifeHits = 0;
        corpseTicks = 0;
        watchedCorpse = null;
        aloneTicks = 0;
        return unfinished;
    }

    // ---- Task marks / 任务标记 ----

    /**
     * Stable: whether {@code target} carries her task mark. Server: the truth; client: the owner's synced copy (empty
     * on every other client). Safe to call off the client thread.
     * 稳定接口：{@code target} 是否带有她的任务标记。服务端：真值；客户端：本人收到的副本（其他客户端上为空）。可在客户端线程
     * 之外调用。
     */
    public boolean hasTaskMark(UUID target) {
        return player.getWorld().isClient ? shownTaskMarks.contains(target) : taskMarks.containsKey(target);
    }

    /** Server only, read-only: marked player → deadline tick. / 仅服务端，只读：被标记者 → 期限刻。 */
    Map<UUID, Long> taskMarks() {
        return Collections.unmodifiableMap(taskMarks);
    }

    /**
     * Server only: marks {@code target} until {@code deadline} (a mark already there starts again), syncing a new
     * mark. / 仅服务端：标记 {@code target} 直到 {@code deadline}（已有的标记重新计时），新增标记时同步。
     */
    void putTaskMark(UUID target, long deadline) {
        if (taskMarks.put(target, deadline) == null) {
            sync();
        }
    }

    /** Server only: drops the mark on {@code target}; true (and synced) when there was one. / 仅服务端：移除标记，存在时返回 true 并同步。 */
    boolean removeTaskMark(UUID target) {
        if (taskMarks.remove(target) == null) {
            return false;
        }
        sync();
        return true;
    }

    /** Server only: drops every mark, silently. / 仅服务端：静默移除全部标记。 */
    void clearTaskMarks() {
        if (!taskMarks.isEmpty()) {
            taskMarks.clear();
            sync();
        }
    }

    // ---- Cooldowns / 冷却 ----

    /** Stable: whole hypnosis cooldown seconds left for 夏目安安's HUD, 0 when ready. / 稳定接口：催眠剩余冷却整秒，就绪为 0。 */
    public int getCooldownSeconds() {
        return cooldownSeconds;
    }

    /** Stable: whole Book Fangs cooldown seconds left, 0 when ready. / 稳定接口：书页尖牙剩余冷却整秒，就绪为 0。 */
    public int getFangsCooldownSeconds() {
        return fangsCooldownSeconds;
    }

    /** The absolute world tick at which hypnosis is ready again. / 催眠再次就绪的绝对世界刻。 */
    public long cooldownReadyTick() {
        return cooldownReadyTick;
    }

    /** Ticks until hypnosis is ready at world time {@code now}; 0 when ready. / 在世界时间 now 时距催眠就绪的刻数，就绪为 0。 */
    public int cooldownRemainingTicks(long now) {
        return RoleSkillCooldownStore.remainingUntil(cooldownReadyTick, now);
    }

    /**
     * Server only: moves the hypnosis ready tick (also the forced-cooldown store's writer) and syncs the shown second
     * when it changes. / 仅服务端：设置催眠就绪刻（也是强制冷却存储的写入口），显示秒数变化时同步。
     */
    public void setCooldownReadyTick(long tick) {
        cooldownReadyTick = Math.max(0L, tick);
        refreshCooldownSeconds(player.getWorld().getTime());
    }

    /** The absolute world tick at which Book Fangs is ready again. / 书页尖牙再次就绪的绝对世界刻。 */
    public long fangsCooldownReadyTick() {
        return fangsCooldownReadyTick;
    }

    /** Ticks until Book Fangs is ready at world time {@code now}; 0 when ready. / 距书页尖牙就绪的刻数，就绪为 0。 */
    public int fangsCooldownRemainingTicks(long now) {
        return RoleSkillCooldownStore.remainingUntil(fangsCooldownReadyTick, now);
    }

    /**
     * Server only: moves the Book Fangs ready tick (also its forced-cooldown store's writer), syncing a shown change.
     * 仅服务端：设置书页尖牙就绪刻（也是其强制冷却存储的写入口），显示秒数变化时同步。
     */
    public void setFangsCooldownReadyTick(long tick) {
        fangsCooldownReadyTick = Math.max(0L, tick);
        refreshCooldownSeconds(player.getWorld().getTime());
    }

    /**
     * Server only: recomputes both shown cooldown seconds, syncing once on any change.
     * 仅服务端：重新计算两个显示的冷却秒数，有变化时同步一次。
     */
    void refreshCooldownSeconds(long now) {
        int next = NatsumeRules.secondsLeft(cooldownReadyTick, now);
        int nextFangs = NatsumeRules.secondsLeft(fangsCooldownReadyTick, now);
        if (next != cooldownSeconds || nextFangs != fangsCooldownSeconds) {
            cooldownSeconds = next;
            fangsCooldownSeconds = nextFangs;
            sync();
        }
    }

    /**
     * Server only: clears every field (hypnosis, purple mask, mania, special tasks, charges and both cooldowns) and
     * syncs. Wathe's own task map is not touched here: {@code NatsumePurpleTasks.clear} removes the purple tasks first.
     * 仅服务端：清除全部字段（催眠、紫色掩码、疯魔、特殊任务、催眠次数与两个冷却）并同步。这里不改动 Wathe 自己的任务表：
     * 紫色任务先由 {@code NatsumePurpleTasks.clear} 移除。
     */
    void clear() {
        hypnosisEndTick = 0L;
        hypnosisCaster = null;
        hypnosisWorld = null;
        blindWholeWindow = false;
        purpleOnEnd = false;
        hypnosisSeconds = 0;
        cooldownReadyTick = 0L;
        cooldownSeconds = 0;
        fangsCooldownReadyTick = 0L;
        fangsCooldownSeconds = 0;
        purpleMask = 0;
        maniaUntil = 0;
        manic = false;
        activeTaskMask = 0;
        taskMask = 0;
        knifeHits = 0;
        completedRemainder = 0;
        charges = 0;
        corpseTicks = 0;
        aloneTicks = 0;
        watchedCorpse = null;
        taskMarks.clear();
        sync();
    }

    void sync() {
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
        buf.writeVarInt(cooldownSeconds);
        buf.writeVarInt(fangsCooldownSeconds);
        buf.writeVarInt(hypnosisSeconds);
        // Bit mask over Task ordinals: fine on the wire, where server and client share one Wathe build; NBT saves the
        // names instead. / 以 Task 序号为位的掩码只用于网络同步，两端使用同一 Wathe 版本；NBT 改存常量名。
        buf.writeVarInt(purpleMask);
        buf.writeVarInt(charges);
        buf.writeVarInt(taskMask);
        buf.writeVarInt(activeTaskMask);
        buf.writeVarInt(knifeHits);
        buf.writeBoolean(manic);
        buf.writeVarInt(taskMarks.size());
        for (UUID target : taskMarks.keySet()) {
            buf.writeUuid(target);
        }
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        cooldownSeconds = Math.max(0, buf.readVarInt());
        fangsCooldownSeconds = Math.max(0, buf.readVarInt());
        hypnosisSeconds = Math.max(0, buf.readVarInt());
        purpleMask = buf.readVarInt() & ALL_PURPLE;
        charges = buf.readVarInt();
        taskMask = buf.readVarInt() & 15;
        activeTaskMask = buf.readVarInt() & 15;
        knifeHits = buf.readVarInt();
        manic = buf.readBoolean();
        // Appended last (2026-12-14): a server of an older build sends nothing here, which reads as no mark.
        // 追加在末尾（2026-12-14）：旧版本服务端在此不发送任何内容，读作没有标记。
        if (!buf.isReadable()) {
            shownTaskMarks = Set.of();
            return;
        }
        int marks = buf.readVarInt();
        UUID[] marked = new UUID[Math.max(0, marks)];
        for (int index = 0; index < marked.length; index++) {
            marked[index] = buf.readUuid();
        }
        shownTaskMarks = Set.of(marked);
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup lookup) {
        // A relog never resumes a hypnosis (old rule; the disconnect already ended it), so purpleOnEnd is not saved
        // either: without a window there is nothing for it to wait on. Restored as saved: both cooldown ready ticks, the
        // purple mask, mania, the special-task masks, knife hits, remainder and charges; the corpse and alone timers
        // restart from 0. The shown seconds start at 0 and the next server tick recomputes and syncs them. Keys of the
        // PR #21 item lock and purple deadline ("ItemLockUntil", "PurpleUntil") are ignored.
        // 重新登录绝不恢复催眠（旧规则；断线时已结束），因此 purpleOnEnd 也不保存：没有窗口，它就没有可等待的对象。按原样恢复：
        // 两个冷却就绪刻、紫色掩码、疯魔、特殊任务掩码、击打次数、余数与催眠次数；观察尸体与远离他人的计时从 0 重新开始。显示秒数
        // 从 0 开始，由下一次服务端 tick 重新计算并同步。PR #21 的物品锁与紫色期限键（"ItemLockUntil"、"PurpleUntil"）被忽略。
        hypnosisEndTick = 0L;
        hypnosisCaster = null;
        hypnosisWorld = null;
        blindWholeWindow = false;
        purpleOnEnd = false;
        hypnosisSeconds = 0;
        purpleMask = readPurpleMask(tag);
        maniaUntil = tag.getLong("ManiaUntil");
        manic = maniaUntil > 0;
        taskMask = tag.getInt("SpecialTasks") & 15;
        activeTaskMask = tag.getInt("ActiveSpecialTasks") & 15 & ~taskMask;
        knifeHits = Math.clamp(tag.getInt("KnifeHits"), 0, 10);
        charges = Math.clamp(tag.getInt("HypnosisCharges"), 0, NatsumeRules.MAX_CHARGES);
        completedRemainder = Math.clamp(tag.getInt("TaskRemainder"), 0, 1);
        cooldownReadyTick = Math.max(0L, tag.getLong(COOLDOWN_READY_TICK));
        cooldownSeconds = 0;
        fangsCooldownReadyTick = Math.max(0L, tag.getLong(FANGS_COOLDOWN_READY_TICK));
        fangsCooldownSeconds = 0;
        // Task marks are never saved: like the hypnosis window, they do not outlive the session.
        // 任务标记从不存档：与催眠窗口一样，不会延续到会话之外。
        taskMarks.clear();
    }

    /**
     * Reads the saved purple mask: the {@link #PURPLE_TASKS} name list (unknown names skipped), or else the legacy
     * single {@link #LEGACY_PURPLE_TASK} as a one-bit mask; nothing readable gives 0.
     * 读取保存的紫色掩码：{@link #PURPLE_TASKS} 常量名列表（跳过未知名称），否则把旧的单个 {@link #LEGACY_PURPLE_TASK} 读作只有
     * 一位的掩码；都不可读时为 0。
     */
    static int readPurpleMask(NbtCompound tag) {
        if (tag.contains(PURPLE_TASKS, NbtElement.LIST_TYPE)) {
            int mask = 0;
            NbtList names = tag.getList(PURPLE_TASKS, NbtElement.STRING_TYPE);
            for (int index = 0; index < names.size(); index++) {
                PlayerMoodComponent.Task task = taskByName(names.getString(index));
                if (task != null) {
                    mask |= 1 << task.ordinal();
                }
            }
            return mask & ALL_PURPLE;
        }
        PlayerMoodComponent.Task legacy = readLegacyPurpleTask(tag);
        return legacy == null ? 0 : 1 << legacy.ordinal() & ALL_PURPLE;
    }

    /**
     * The PR #21 single purple task: a constant name, or an int ordinal; missing, unknown or out of range reads as none.
     * PR #21 的单个紫色任务：常量名或整数序号；缺失、未知或越界视为没有。
     */
    static @Nullable PlayerMoodComponent.Task readLegacyPurpleTask(NbtCompound tag) {
        if (tag.contains(LEGACY_PURPLE_TASK, NbtElement.STRING_TYPE)) {
            return taskByName(tag.getString(LEGACY_PURPLE_TASK));
        }
        if (tag.contains(LEGACY_PURPLE_TASK, NbtElement.NUMBER_TYPE)) {
            int ordinal = tag.getInt(LEGACY_PURPLE_TASK);
            var types = PlayerMoodComponent.Task.values();
            return ordinal >= 0 && ordinal < types.length ? types[ordinal] : null;
        }
        return null;
    }

    private static @Nullable PlayerMoodComponent.Task taskByName(String name) {
        try {
            return PlayerMoodComponent.Task.valueOf(name);
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup lookup) {
        if (purpleMask != 0) {
            NbtList names = new NbtList();
            for (PlayerMoodComponent.Task task : PlayerMoodComponent.Task.values()) {
                if (hasPurple(task)) {
                    names.add(NbtString.of(task.name()));
                }
            }
            tag.put(PURPLE_TASKS, names);
        }
        if (maniaUntil > 0) tag.putLong("ManiaUntil", maniaUntil);
        tag.putInt("SpecialTasks", taskMask);
        tag.putInt("ActiveSpecialTasks", activeTaskMask);
        tag.putInt("KnifeHits", knifeHits);
        tag.putInt("HypnosisCharges", charges);
        tag.putInt("TaskRemainder", completedRemainder);
        if (cooldownReadyTick > 0L) {
            tag.putLong(COOLDOWN_READY_TICK, cooldownReadyTick);
        }
        if (fangsCooldownReadyTick > 0L) {
            tag.putLong(FANGS_COOLDOWN_READY_TICK, fangsCooldownReadyTick);
        }
    }
}
