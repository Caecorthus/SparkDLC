package dev.caecorthus.sparkdlc.role.killer.natsume;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

import java.util.UUID;

/**
 * Stable CCA contract {@code sparkdlc:natsume_anan_player} (NEVER_COPY, appended last), on every player. Server
 * authoritative; every deadline is an absolute world tick. On any hypnotised player: the purple task type and its 20 s
 * deadline, then the 15 s item-lock end once it timed out. On 夏目安安 herself: the special-task bit mask, knife-hit
 * count, task remainder towards the next charge, hypnosis charges (0 to 2), the 20 s mania end and the cooldown ready
 * tick. Synced to the owner only: the shown cooldown and purple-task seconds, the purple task, charges, task mask, knife
 * hits and the lock and mania flags; the client never predicts them. Role assignment, Wathe's {@code ResetPlayer},
 * death (unless Last Stand intercepts it) and round end clear everything. The forced-cooldown store
 * {@code sparkdlc:natsume_hypnosis} only ever raises the ready tick.
 * 稳定 CCA 契约 {@code sparkdlc:natsume_anan_player}（NEVER_COPY，追加在最后），每名玩家都有。服务端权威，所有期限都是
 * 绝对世界刻。任何被催眠者身上：紫色任务类型及其 20 秒期限，超时后为 15 秒物品锁的结束刻。夏目安安自己身上：特殊任务位掩码、
 * 持刀击打次数、距下一次催眠次数的任务余数、催眠次数（0 到 2）、20 秒疯魔结束刻与冷却就绪刻。只同步给本人：显示的冷却与
 * 紫色任务秒数、紫色任务、催眠次数、任务掩码、击打次数以及锁与疯魔标志；客户端从不预测。身份分配、Wathe 的
 * {@code ResetPlayer}、死亡（背水一战拦截时除外）与回合结束都会清空全部状态。强制冷却存储
 * {@code sparkdlc:natsume_hypnosis} 只会把就绪刻推后。
 */
public final class NatsumeComponent implements AutoSyncedComponent {
    public static final ComponentKey<NatsumeComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("natsume_anan_player"),
            NatsumeComponent.class
    );
    static final String COOLDOWN_READY_TICK = "CooldownReadyTick";
    /**
     * NBT key of the purple task: Wathe's {@code PlayerMoodComponent.Task} constant name; an int ordinal written by
     * earlier builds of this rework is still read.
     * 紫色任务的 NBT 键：保存 Wathe {@code PlayerMoodComponent.Task} 的常量名；本次重做早期版本写入的整数序号仍可读取。
     */
    static final String PURPLE_TASK = "PurpleTask";

    private final PlayerEntity player;
    /** Server only. / 仅服务端。 */
    long purpleUntil;
    long lockUntil;
    long maniaUntil;
    long corpseTicks;
    long aloneTicks;
    @Nullable UUID watchedCorpse;
    @Nullable dev.doctor4t.wathe.cca.PlayerMoodComponent.Task purpleType;
    int taskMask;
    int activeTaskMask;
    int knifeHits;
    int completedRemainder;
    private int charges;
    private boolean locked;
    private boolean manic;
    private long cooldownReadyTick;
    /** Shown seconds, synced to the owner. / 显示秒数，同步给本人。 */
    private int hypnosisSeconds;
    private int cooldownSeconds;
    /**
     * World tick of the last "blocked" action-bar notice on this side; transient (never synced or saved).
     * 本端上一次"被封锁"动作栏提示的世界刻；仅为临时值（不同步、不存档）。
     */
    private long lastBlockedNoticeTick = -1L;
    /**
     * Server: world tick of the last answered menu request; transient (never synced or saved).
     * 服务端：上一次已应答的菜单请求所在的世界刻；仅为临时值（不同步、不存档）。
     */
    private long lastMenuRequestTick = -1L;

    public NatsumeComponent(PlayerEntity player) {
        this.player = player;
    }

    long lastBlockedNoticeTick() {
        return lastBlockedNoticeTick;
    }

    void markBlockedNotice(long tick) {
        lastBlockedNoticeTick = tick;
    }

    long lastMenuRequestTick() {
        return lastMenuRequestTick;
    }

    void markMenuRequest(long tick) {
        lastMenuRequestTick = tick;
    }

    /**
     * Stable: whether a timed-out purple task is locking this player's items (both sides; the client sees only its own).
     * 稳定接口：紫色任务超时后是否正锁住该玩家的物品（两端可用；客户端只能看到自己的）。
     */
    public boolean isLocked() {
        return locked;
    }

    /**
     * Stable: whole seconds left on the purple task's deadline, 0 without one.
     * 稳定接口：紫色任务期限剩余的整秒，没有紫色任务时为 0。
     */
    public int getHypnosisSeconds() {
        return hypnosisSeconds;
    }

    /** Stable: whole cooldown seconds left for 夏目安安's HUD, 0 when ready. / 稳定接口：夏目安安 HUD 的剩余冷却整秒，就绪为 0。 */
    public int getCooldownSeconds() {
        return cooldownSeconds;
    }

    public @Nullable dev.doctor4t.wathe.cca.PlayerMoodComponent.Task purpleType() { return purpleType; }
    public int charges() { return charges; }
    public int activeTaskMask() { return activeTaskMask; }
    public int knifeHits() { return knifeHits; }
    public boolean isManic() { return manic; }

    void setLock(long until) {
        lockUntil = until;
        locked = until != 0;
        sync();
    }

    void setMania(long until) {
        maniaUntil = until;
        manic = until != 0;
        sync();
    }

    void spendCharge() {
        charges--;
        sync();
    }

    void completeTask(int bit) {
        if ((activeTaskMask & bit) == 0) return;
        activeTaskMask &= ~bit;
        taskMask |= bit;
        completedRemainder++;
        if (completedRemainder == 2) {
            charges = Math.min(2, charges + 1);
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

    void refreshHypnosisSeconds(long now) {
        int next = NatsumeRules.secondsLeft(purpleUntil, now);
        if (next != hypnosisSeconds) {
            hypnosisSeconds = next;
            sync();
        }
    }

    /** The absolute world tick at which hypnosis is ready again. / 催眠再次就绪的绝对世界刻。 */
    public long cooldownReadyTick() {
        return cooldownReadyTick;
    }

    /** Ticks until hypnosis is ready at world time {@code now}; 0 when ready. / 在世界时间 now 时距就绪的刻数，就绪为 0。 */
    public int cooldownRemainingTicks(long now) {
        return (int) Math.clamp(cooldownReadyTick - now, 0L, Integer.MAX_VALUE);
    }

    /**
     * Server only: moves the ready tick (also the forced-cooldown store's writer) and syncs the shown second when it
     * changes. / 仅服务端：设置就绪刻（也是强制冷却存储的写入口），显示秒数变化时同步。
     */
    public void setCooldownReadyTick(long tick) {
        cooldownReadyTick = Math.max(0L, tick);
        refreshCooldownSeconds(player.getWorld().getTime());
    }

    /** Server only: recomputes the shown cooldown second, syncing a change. / 仅服务端：重新计算显示的冷却秒数，有变化时同步。 */
    void refreshCooldownSeconds(long now) {
        int next = NatsumeRules.secondsLeft(cooldownReadyTick, now);
        if (next != cooldownSeconds) {
            cooldownSeconds = next;
            sync();
        }
    }

    /**
     * Server only: clears every field (purple task, item lock, mania, special tasks, charges and cooldown) and syncs.
     * 仅服务端：清除全部字段（紫色任务、物品锁、疯魔、特殊任务、催眠次数与冷却）并同步。
     */
    void clear() {
        cooldownReadyTick = 0;
        cooldownSeconds = 0;
        hypnosisSeconds = 0;
        purpleUntil = 0;
        purpleType = null;
        lockUntil = 0;
        locked = false;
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
        sync();
    }

    void sync() {
        if (player instanceof ServerPlayerEntity) KEY.sync(player);
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity recipient) {
        return recipient == player;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeVarInt(cooldownSeconds);
        buf.writeVarInt(hypnosisSeconds);
        // Ordinal + 1 (0 = none) is fine on the wire, where server and client share one Wathe build; NBT saves the
        // name instead (readPurpleTask). / 序号 + 1（0 表示没有）只用于网络同步，两端使用同一 Wathe 版本；NBT 改存常量名。
        buf.writeVarInt(purpleType == null ? 0 : purpleType.ordinal() + 1);
        buf.writeVarInt(charges);
        buf.writeVarInt(taskMask);
        buf.writeVarInt(knifeHits);
        buf.writeBoolean(locked);
        buf.writeBoolean(manic);
        buf.writeVarInt(activeTaskMask);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        cooldownSeconds = Math.max(0, buf.readVarInt());
        hypnosisSeconds = Math.max(0, buf.readVarInt());
        int type = buf.readVarInt() - 1;
        var types = dev.doctor4t.wathe.cca.PlayerMoodComponent.Task.values();
        purpleType = type >= 0 && type < types.length ? types[type] : null;
        charges = buf.readVarInt();
        taskMask = buf.readVarInt();
        knifeHits = buf.readVarInt();
        locked = buf.readBoolean();
        manic = buf.readBoolean();
        activeTaskMask = buf.isReadable() ? buf.readVarInt() & 15 : 15 & ~taskMask;
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup lookup) {
        // A relog restores every saved deadline as it was (purple task, item lock, mania, cooldown), plus the special
        // task mask, knife hits, remainder and charges; the corpse and alone timers restart from 0. The shown seconds
        // start at 0 and the next server tick recomputes and syncs them; if the player is no longer an active
        // participant by then, that tick drops the purple task and the item lock.
        // 重新登录会按原样恢复所有已保存的期限（紫色任务、物品锁、疯魔、冷却），以及特殊任务掩码、击打次数、余数与催眠次数；
        // 观察尸体与远离他人的计时从 0 重新开始。显示秒数从 0 开始，由下一次服务端 tick 重新计算并同步；若届时该玩家已不是
        // 活跃参与者，该 tick 会清除紫色任务与物品锁。
        purpleUntil = tag.getLong("PurpleUntil");
        purpleType = readPurpleTask(tag);
        lockUntil = tag.getLong("ItemLockUntil");
        locked = lockUntil > 0;
        maniaUntil = tag.getLong("ManiaUntil");
        manic = maniaUntil > 0;
        taskMask = tag.getInt("SpecialTasks") & 15;
        activeTaskMask = tag.getInt("ActiveSpecialTasks") & 15 & ~taskMask;
        knifeHits = Math.clamp(tag.getInt("KnifeHits"), 0, 10);
        charges = Math.clamp(tag.getInt("HypnosisCharges"), 0, 2);
        completedRemainder = Math.clamp(tag.getInt("TaskRemainder"), 0, 1);
        hypnosisSeconds = 0;
        cooldownReadyTick = Math.max(0L, tag.getLong(COOLDOWN_READY_TICK));
        cooldownSeconds = 0;
    }

    /**
     * Reads the saved purple task: a constant name, or a legacy int ordinal; a missing, unknown or out-of-range value
     * reads as none.
     * 读取保存的紫色任务：常量名，或旧的整数序号；缺失、未知或越界的值视为没有。
     */
    static @Nullable dev.doctor4t.wathe.cca.PlayerMoodComponent.Task readPurpleTask(NbtCompound tag) {
        if (tag.contains(PURPLE_TASK, NbtElement.STRING_TYPE)) {
            try {
                return dev.doctor4t.wathe.cca.PlayerMoodComponent.Task.valueOf(tag.getString(PURPLE_TASK));
            } catch (IllegalArgumentException unknown) {
                return null;
            }
        }
        if (tag.contains(PURPLE_TASK, NbtElement.NUMBER_TYPE)) {
            int ordinal = tag.getInt(PURPLE_TASK);
            var types = dev.doctor4t.wathe.cca.PlayerMoodComponent.Task.values();
            return ordinal >= 0 && ordinal < types.length ? types[ordinal] : null;
        }
        return null;
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup lookup) {
        if (purpleType != null) tag.putString(PURPLE_TASK, purpleType.name());
        if (purpleUntil > 0) tag.putLong("PurpleUntil", purpleUntil);
        if (lockUntil > 0) tag.putLong("ItemLockUntil", lockUntil);
        if (maniaUntil > 0) tag.putLong("ManiaUntil", maniaUntil);
        tag.putInt("SpecialTasks", taskMask);
        tag.putInt("ActiveSpecialTasks", activeTaskMask);
        tag.putInt("KnifeHits", knifeHits);
        tag.putInt("HypnosisCharges", charges);
        tag.putInt("TaskRemainder", completedRemainder);
        if (cooldownReadyTick > 0L) {
            tag.putLong(COOLDOWN_READY_TICK, cooldownReadyTick);
        }
    }
}
